package com.library.media;

import com.library.common.api.ApiException;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.geom.AffineTransform;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Iterator;
import java.util.Locale;
import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.ImageWriteParam;
import javax.imageio.ImageWriter;
import javax.imageio.stream.ImageInputStream;
import javax.imageio.stream.ImageOutputStream;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;

/**
 * Validates and sanitizes uploaded book cover images (Architecture v1.3 §5.2, FR-11, BR-20):
 * - Enforces <= 2 MiB input size
 * - Sniffs strict magic bytes (JPEG, PNG, WebP) ignoring client Content-Type / filename
 * - Checks header dimensions BEFORE pixel allocation (<= 12 MP decompression-bomb guard)
 * - Performs real ImageIO / TwelveMonkeys decode
 * - Re-encodes clean bitmap to JPEG (opaque) or PNG (transparent alpha), stripping EXIF/XMP/trailing payloads
 */
@Component
public class CoverImageProcessor {

    public static final int MAX_INPUT_BYTES = 2 * 1024 * 1024; // 2 MiB
    public static final int MAX_OUTPUT_BYTES = 3 * 1024 * 1024; // 3 MiB safety cap
    public static final long MAX_PIXELS = 12_000_000L; // 12 MP
    public static final int MAX_DIMENSION = 12_000;
    private static final float JPEG_QUALITY = 0.85f;
    private static final Color PAPER_FALLBACK_BG = new Color(0xFF, 0xFC, 0xF5);

    static {
        ImageIO.scanForPlugins();
    }

    public enum InputFormat {
        JPEG, PNG, WEBP
    }

    public record ProcessedImage(
        byte[] bytes,
        String contentType,
        String extension,
        int width,
        int height
    ) {
    }

    public ProcessedImage process(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new ApiException(
                HttpStatus.UNPROCESSABLE_CONTENT,
                "INVALID_IMAGE",
                "Vui lòng chọn tệp ảnh bìa hợp lệ (JPEG, PNG hoặc WebP)."
            );
        }
        if (file.getSize() > MAX_INPUT_BYTES) {
            throw fileTooLarge();
        }
        try {
            return processBytes(file.getBytes());
        } catch (IOException ex) {
            throw new ApiException(
                HttpStatus.UNPROCESSABLE_CONTENT,
                "INVALID_IMAGE",
                "Không thể đọc tệp ảnh tải lên. Vui lòng thử lại."
            );
        }
    }

    public ProcessedImage processBytes(byte[] rawBytes) {
        if (rawBytes == null || rawBytes.length == 0) {
            throw new ApiException(
                HttpStatus.UNPROCESSABLE_CONTENT,
                "INVALID_IMAGE",
                "Tệp ảnh bìa không được rỗng."
            );
        }
        if (rawBytes.length > MAX_INPUT_BYTES) {
            throw fileTooLarge();
        }

        InputFormat detected = sniffMagicBytes(rawBytes);
        if (detected == null) {
            throw new ApiException(
                HttpStatus.UNSUPPORTED_MEDIA_TYPE,
                "UNSUPPORTED_MEDIA_TYPE",
                "Chỉ chấp nhận ảnh bìa định dạng JPEG, PNG hoặc WebP."
            );
        }

        BufferedImage decoded = decodeSafely(rawBytes, detected);
        if (detected == InputFormat.JPEG) {
            int orientation = readJpegExifOrientation(rawBytes);
            if (orientation >= 2 && orientation <= 8) {
                decoded = applyExifOrientation(decoded, orientation);
            }
        }
        boolean preserveAlpha = detected != InputFormat.JPEG && hasActualTransparency(decoded);

        byte[] encoded = preserveAlpha ? encodePng(decoded) : encodeJpeg(decoded);
        if (encoded.length == 0 || encoded.length > MAX_OUTPUT_BYTES) {
            throw new ApiException(
                HttpStatus.UNPROCESSABLE_CONTENT,
                "INVALID_IMAGE",
                "Ảnh bìa sau khi xử lý vượt quá giới hạn dung lượng cho phép."
            );
        }

        return new ProcessedImage(
            encoded,
            preserveAlpha ? "image/png" : "image/jpeg",
            preserveAlpha ? "png" : "jpg",
            decoded.getWidth(),
            decoded.getHeight()
        );
    }

    public static InputFormat sniffMagicBytes(byte[] bytes) {
        if (bytes == null || bytes.length < 12) {
            return null;
        }
        // JPEG: FF D8 FF
        if ((bytes[0] & 0xFF) == 0xFF
            && (bytes[1] & 0xFF) == 0xD8
            && (bytes[2] & 0xFF) == 0xFF) {
            return InputFormat.JPEG;
        }
        // PNG: 89 50 4E 47 0D 0A 1A 0A
        if ((bytes[0] & 0xFF) == 0x89
            && bytes[1] == 0x50
            && bytes[2] == 0x4E
            && bytes[3] == 0x47
            && bytes[4] == 0x0D
            && bytes[5] == 0x0A
            && bytes[6] == 0x1A
            && bytes[7] == 0x0A) {
            return InputFormat.PNG;
        }
        // WebP: "RIFF" <4 bytes size> "WEBP"
        if (bytes[0] == 'R' && bytes[1] == 'I' && bytes[2] == 'F' && bytes[3] == 'F'
            && bytes[8] == 'W' && bytes[9] == 'E' && bytes[10] == 'B' && bytes[11] == 'P') {
            return InputFormat.WEBP;
        }
        return null;
    }

    private BufferedImage decodeSafely(byte[] rawBytes, InputFormat expectedFormat) {
        try (ImageInputStream iis = ImageIO.createImageInputStream(new ByteArrayInputStream(rawBytes))) {
            if (iis == null) {
                throw invalidImage("Không thể đọc dữ liệu ảnh bìa.");
            }
            Iterator<ImageReader> readers = ImageIO.getImageReaders(iis);
            ImageReader selected = null;
            while (readers.hasNext()) {
                ImageReader candidate = readers.next();
                if (matchesFormat(candidate.getFormatName(), expectedFormat)) {
                    selected = candidate;
                    break;
                }
                candidate.dispose();
            }
            if (selected == null) {
                throw invalidImage("Ảnh bìa không hợp lệ hoặc không thể giải mã đúng định dạng.");
            }

            try {
                selected.setInput(iis, true, true);
                int width = selected.getWidth(0);
                int height = selected.getHeight(0);
                if (width <= 0 || height <= 0
                    || width > MAX_DIMENSION
                    || height > MAX_DIMENSION
                    || (long) width * (long) height > MAX_PIXELS) {
                    throw invalidImage("Kích thước ảnh vượt quá giới hạn cho phép (tối đa 12 megapixel).");
                }

                BufferedImage image = selected.read(0);
                if (image == null || image.getWidth() <= 0 || image.getHeight() <= 0) {
                    throw invalidImage("Tệp ảnh bìa bị hỏng và không thể giải mã.");
                }
                return image;
            } finally {
                selected.dispose();
            }
        } catch (ApiException ex) {
            throw ex;
        } catch (IOException | RuntimeException ex) {
            throw invalidImage("Tệp ảnh bìa bị hỏng hoặc không đúng chuẩn định dạng.");
        }
    }

    private boolean matchesFormat(String readerFormatName, InputFormat expected) {
        if (readerFormatName == null) {
            return false;
        }
        String norm = readerFormatName.trim().toLowerCase(Locale.ROOT);
        return switch (expected) {
            case JPEG -> norm.equals("jpeg") || norm.equals("jpg");
            case PNG -> norm.equals("png");
            case WEBP -> norm.equals("webp");
        };
    }

    private boolean hasActualTransparency(BufferedImage image) {
        if (!image.getColorModel().hasAlpha()) {
            return false;
        }
        int width = image.getWidth();
        int height = image.getHeight();
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                int alpha = (image.getRGB(x, y) >>> 24) & 0xFF;
                if (alpha < 0xFF) {
                    return true;
                }
            }
        }
        return false;
    }

    private byte[] encodePng(BufferedImage source) {
        BufferedImage clean = new BufferedImage(source.getWidth(), source.getHeight(), BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = clean.createGraphics();
        try {
            g.drawImage(source, 0, 0, null);
        } finally {
            g.dispose();
        }
        try (ByteArrayOutputStream baos = new ByteArrayOutputStream()) {
            boolean written = ImageIO.write(clean, "png", baos);
            if (!written) {
                throw new IllegalStateException("PNG ImageWriter unavailable");
            }
            return baos.toByteArray();
        } catch (IOException ex) {
            throw invalidImage("Không thể mã hóa lại ảnh PNG.");
        }
    }

    private byte[] encodeJpeg(BufferedImage source) {
        BufferedImage clean = new BufferedImage(source.getWidth(), source.getHeight(), BufferedImage.TYPE_INT_RGB);
        Graphics2D g = clean.createGraphics();
        try {
            g.setColor(PAPER_FALLBACK_BG);
            g.fillRect(0, 0, clean.getWidth(), clean.getHeight());
            g.drawImage(source, 0, 0, null);
        } finally {
            g.dispose();
        }

        Iterator<ImageWriter> writers = ImageIO.getImageWritersByFormatName("jpeg");
        if (!writers.hasNext()) {
            throw new IllegalStateException("JPEG ImageWriter unavailable");
        }
        ImageWriter writer = writers.next();
        try (ByteArrayOutputStream baos = new ByteArrayOutputStream();
             ImageOutputStream ios = ImageIO.createImageOutputStream(baos)) {
            writer.setOutput(ios);
            ImageWriteParam param = writer.getDefaultWriteParam();
            if (param.canWriteCompressed()) {
                param.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
                param.setCompressionQuality(JPEG_QUALITY);
            }
            writer.write(null, new IIOImage(clean, null, null), param);
            ios.flush();
            return baos.toByteArray();
        } catch (IOException ex) {
            throw invalidImage("Không thể mã hóa lại ảnh JPEG.");
        } finally {
            writer.dispose();
        }
    }

    /**
     * Reads EXIF IFD0 Orientation tag (0x0112, values 1..8) from JPEG APP1 segment.
     * Supports both Little-Endian ("II") and Big-Endian ("MM") TIFF byte orders.
     * Returns 1 (normal) if no valid EXIF Orientation tag is present.
     */
    public static int readJpegExifOrientation(byte[] bytes) {
        if (bytes == null || bytes.length < 4
            || (bytes[0] & 0xFF) != 0xFF || (bytes[1] & 0xFF) != 0xD8) {
            return 1;
        }
        int pos = 2;
        while (pos + 1 < bytes.length) {
            // Skip any 0xFF fill bytes before marker
            while (pos < bytes.length && (bytes[pos] & 0xFF) == 0xFF) {
                pos++;
            }
            if (pos >= bytes.length) {
                return 1;
            }
            int marker = bytes[pos++] & 0xFF;
            if (marker == 0xDA || marker == 0xD9) { // SOS or EOI
                return 1;
            }
            if (marker == 0x01 || (marker >= 0xD0 && marker <= 0xD8)) { // standalone markers
                continue;
            }
            if (pos + 2 > bytes.length) {
                return 1;
            }
            int segLen = ((bytes[pos] & 0xFF) << 8) | (bytes[pos + 1] & 0xFF);
            if (segLen < 2 || pos + segLen > bytes.length) {
                return 1;
            }
            int payloadStart = pos + 2;
            int payloadLen = segLen - 2;
            if (marker == 0xE1 && payloadLen >= 14
                && bytes[payloadStart] == 'E'
                && bytes[payloadStart + 1] == 'x'
                && bytes[payloadStart + 2] == 'i'
                && bytes[payloadStart + 3] == 'f'
                && bytes[payloadStart + 4] == 0
                && bytes[payloadStart + 5] == 0) {
                int orientation = parseTiffOrientation(bytes, payloadStart + 6, payloadStart + payloadLen);
                if (orientation >= 1 && orientation <= 8) {
                    return orientation;
                }
            }
            pos += segLen;
        }
        return 1;
    }

    private static int parseTiffOrientation(byte[] bytes, int tiffStart, int limit) {
        if (tiffStart + 8 > limit) {
            return 1;
        }
        boolean littleEndian;
        if (bytes[tiffStart] == 'I' && bytes[tiffStart + 1] == 'I') {
            littleEndian = true;
        } else if (bytes[tiffStart] == 'M' && bytes[tiffStart + 1] == 'M') {
            littleEndian = false;
        } else {
            return 1;
        }
        if (readUInt16(bytes, tiffStart + 2, littleEndian) != 0x002A) {
            return 1;
        }
        long ifdOffset = readUInt32(bytes, tiffStart + 4, littleEndian);
        if (ifdOffset < 8 || tiffStart + ifdOffset + 2 > limit) {
            return 1;
        }
        int ifdPos = (int) (tiffStart + ifdOffset);
        int entryCount = Math.min(readUInt16(bytes, ifdPos, littleEndian), 256);
        int cursor = ifdPos + 2;
        for (int i = 0; i < entryCount && cursor + 12 <= limit; i++, cursor += 12) {
            int tag = readUInt16(bytes, cursor, littleEndian);
            if (tag == 0x0112) { // Orientation
                int type = readUInt16(bytes, cursor + 2, littleEndian);
                long count = readUInt32(bytes, cursor + 4, littleEndian);
                if (type == 3 && count == 1) {
                    int value = readUInt16(bytes, cursor + 8, littleEndian);
                    return (value >= 1 && value <= 8) ? value : 1;
                }
            }
        }
        return 1;
    }

    private static int readUInt16(byte[] b, int offset, boolean littleEndian) {
        if (littleEndian) {
            return (b[offset] & 0xFF) | ((b[offset + 1] & 0xFF) << 8);
        }
        return ((b[offset] & 0xFF) << 8) | (b[offset + 1] & 0xFF);
    }

    private static long readUInt32(byte[] b, int offset, boolean littleEndian) {
        if (littleEndian) {
            return (b[offset] & 0xFFL)
                | ((b[offset + 1] & 0xFFL) << 8)
                | ((b[offset + 2] & 0xFFL) << 16)
                | ((b[offset + 3] & 0xFFL) << 24);
        }
        return ((b[offset] & 0xFFL) << 24)
            | ((b[offset + 1] & 0xFFL) << 16)
            | ((b[offset + 2] & 0xFFL) << 8)
            | (b[offset + 3] & 0xFFL);
    }

    private BufferedImage applyExifOrientation(BufferedImage src, int orientation) {
        int w = src.getWidth();
        int h = src.getHeight();
        boolean swapAxes = orientation >= 5 && orientation <= 8;
        int outW = swapAxes ? h : w;
        int outH = swapAxes ? w : h;

        AffineTransform tx = switch (orientation) {
            case 2 -> new AffineTransform(-1, 0, 0, 1, w, 0);    // Flip horizontal
            case 3 -> new AffineTransform(-1, 0, 0, -1, w, h);   // Rotate 180
            case 4 -> new AffineTransform(1, 0, 0, -1, 0, h);    // Flip vertical
            case 5 -> new AffineTransform(0, 1, 1, 0, 0, 0);     // Transpose
            case 6 -> new AffineTransform(0, 1, -1, 0, h, 0);    // Rotate 90 CW
            case 7 -> new AffineTransform(0, -1, -1, 0, h, w);   // Transverse
            case 8 -> new AffineTransform(0, -1, 1, 0, 0, w);    // Rotate 270 CW
            default -> new AffineTransform();
        };

        BufferedImage rotated = new BufferedImage(outW, outH, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = rotated.createGraphics();
        try {
            g.setColor(PAPER_FALLBACK_BG);
            g.fillRect(0, 0, outW, outH);
            g.drawImage(src, tx, null);
        } finally {
            g.dispose();
        }
        return rotated;
    }

    private ApiException fileTooLarge() {
        return new ApiException(
            HttpStatus.CONTENT_TOO_LARGE,
            "FILE_TOO_LARGE",
            "Tệp ảnh bìa vượt quá dung lượng tối đa cho phép (2 MB)."
        );
    }

    private ApiException invalidImage(String message) {
        return new ApiException(HttpStatus.UNPROCESSABLE_CONTENT, "INVALID_IMAGE", message);
    }
}
