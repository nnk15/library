package com.library.media;

import com.library.common.api.ApiException;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.zip.CRC32;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Unit tests for CoverImageProcessor (Architecture v1.3 §5.2):
 * - JPEG, PNG (opaque & alpha), and TwelveMonkeys WebP (opaque & alpha) decoding -> clean JPEG/PNG re-encode
 * - Magic bytes sniffing rejecting SVG/text disguises (415)
 * - Corrupt payload rejection (422)
 * - > 2 MiB rejection (413)
 * - > 12 MP decompression-bomb rejection via header inspection before decode (422)
 * - EXIF/trailing payload stripping on re-encode
 */
class CoverImageProcessorTest {

    // Canonical 1x1 opaque lossy VP8 WebP
    private static final byte[] OPAQUE_WEBP = Base64.getDecoder().decode(
        "UklGRh4AAABXRUJQVlA4TBEAAAAvAAAAAAfQ//73v/+BiOh/AAA="
    );

    // Canonical 1x1 transparent WebP (VP8X + ALPH + VP8)
    private static final byte[] ALPHA_WEBP = Base64.getDecoder().decode(
        "UklGRkoAAABXRUJQVlA4WAoAAAAQAAAAAAAAAAAAQUxQSAwAAAARBxAR/Q9ERP8DAABWUDggGAAAABQBAJ0BKgEAAQAAAP4AAA3AAP7mtQAAAA=="
    );

    private final CoverImageProcessor processor = new CoverImageProcessor();

    @Test
    void processesJpegAndStripsTrailingPayloadMetadata() throws Exception {
        byte[] cleanJpeg = createImageBytes(40, 60, false, "jpg");
        byte[] marker = "SECRET_EXIF_TRAILER_MARKER".getBytes(StandardCharsets.UTF_8);
        ByteArrayOutputStream tainted = new ByteArrayOutputStream();
        tainted.write(cleanJpeg);
        tainted.write(marker);

        CoverImageProcessor.ProcessedImage result = processor.processBytes(tainted.toByteArray());
        assertThat(result.contentType()).isEqualTo("image/jpeg");
        assertThat(result.extension()).isEqualTo("jpg");
        assertThat(result.width()).isEqualTo(40);
        assertThat(result.height()).isEqualTo(60);
        assertThat(CoverImageProcessor.sniffMagicBytes(result.bytes())).isEqualTo(CoverImageProcessor.InputFormat.JPEG);
        assertThat(new String(result.bytes(), StandardCharsets.ISO_8859_1))
            .doesNotContain("SECRET_EXIF_TRAILER_MARKER");
    }

    @Test
    void processesOpaquePngToJpegAndTransparentPngToPng() throws Exception {
        byte[] opaquePng = createImageBytes(24, 36, false, "png");
        CoverImageProcessor.ProcessedImage opaqueResult = processor.processBytes(opaquePng);
        assertThat(opaqueResult.contentType()).isEqualTo("image/jpeg");
        assertThat(opaqueResult.extension()).isEqualTo("jpg");

        byte[] transparentPng = createImageBytes(24, 36, true, "png");
        CoverImageProcessor.ProcessedImage alphaResult = processor.processBytes(transparentPng);
        assertThat(alphaResult.contentType()).isEqualTo("image/png");
        assertThat(alphaResult.extension()).isEqualTo("png");
        BufferedImage decoded = ImageIO.read(new ByteArrayInputStream(alphaResult.bytes()));
        assertThat(decoded).isNotNull();
        assertThat((decoded.getRGB(0, 0) >>> 24) & 0xFF).isLessThan(255);
    }

    @Test
    void processesWebPWithTwelveMonkeysToJpegOrPng() throws Exception {
        CoverImageProcessor.ProcessedImage opaqueWebp = processor.processBytes(OPAQUE_WEBP);
        assertThat(opaqueWebp.contentType()).isEqualTo("image/jpeg");
        assertThat(opaqueWebp.extension()).isEqualTo("jpg");
        assertThat(opaqueWebp.width()).isEqualTo(1);
        assertThat(opaqueWebp.height()).isEqualTo(1);

        CoverImageProcessor.ProcessedImage alphaWebp = processor.processBytes(ALPHA_WEBP);
        assertThat(alphaWebp.contentType()).isEqualTo("image/png");
        assertThat(alphaWebp.extension()).isEqualTo("png");
        assertThat(alphaWebp.width()).isEqualTo(1);
        assertThat(alphaWebp.height()).isEqualTo(1);
    }

    @Test
    void rejectsSvgTextDisguiseCorruptImageOversizedFileAndDecompressionBomb() {
        byte[] svgBytes = "<svg xmlns=\"http://www.w3.org/2000/svg\"><script>alert(1)</script></svg>"
            .getBytes(StandardCharsets.UTF_8);
        assertThatThrownBy(() -> processor.processBytes(svgBytes))
            .isInstanceOf(ApiException.class)
            .satisfies(ex -> assertThat(((ApiException) ex).getStatus()).isEqualTo(HttpStatus.UNSUPPORTED_MEDIA_TYPE));

        byte[] corruptJpeg = new byte[] {
            (byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0,
            0x00, 0x10, 0x4A, 0x46, 0x49, 0x46, 0x00, 0x01, 0x01, 0x00, 0x00
        };
        assertThatThrownBy(() -> processor.processBytes(corruptJpeg))
            .isInstanceOf(ApiException.class)
            .satisfies(ex -> assertThat(((ApiException) ex).getStatus()).isEqualTo(HttpStatus.UNPROCESSABLE_CONTENT));

        byte[] overTwoMiB = new byte[CoverImageProcessor.MAX_INPUT_BYTES + 1];
        overTwoMiB[0] = (byte) 0xFF;
        overTwoMiB[1] = (byte) 0xD8;
        overTwoMiB[2] = (byte) 0xFF;
        assertThatThrownBy(() -> processor.processBytes(overTwoMiB))
            .isInstanceOf(ApiException.class)
            .satisfies(ex -> assertThat(((ApiException) ex).getStatus()).isEqualTo(HttpStatus.CONTENT_TOO_LARGE));

        // Craft a minimal valid PNG header claiming 4000 x 4000 = 16 MP (> 12 MP) without allocating pixels
        byte[] bombHeaderPng = craftMinimalPngHeader(4000, 4000);
        assertThatThrownBy(() -> processor.processBytes(bombHeaderPng))
            .isInstanceOf(ApiException.class)
            .satisfies(ex -> {
                ApiException apiEx = (ApiException) ex;
                assertThat(apiEx.getStatus()).isEqualTo(HttpStatus.UNPROCESSABLE_CONTENT);
                assertThat(apiEx.getMessage()).contains("12 megapixel");
            });
    }

    private byte[] createImageBytes(int width, int height, boolean withTransparency, String format) throws IOException {
        BufferedImage img = new BufferedImage(
            width,
            height,
            withTransparency ? BufferedImage.TYPE_INT_ARGB : BufferedImage.TYPE_INT_RGB
        );
        Graphics2D g = img.createGraphics();
        try {
            if (withTransparency) {
                g.setColor(new Color(49, 92, 76, 128));
            } else {
                g.setColor(new Color(49, 92, 76));
            }
            g.fillRect(0, 0, width, height);
        } finally {
            g.dispose();
        }
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(img, format, out);
        return out.toByteArray();
    }

    private byte[] craftMinimalPngHeader(int width, int height) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        // PNG signature
        out.writeBytes(new byte[] {(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A});
        // IHDR chunk: 13 bytes data
        ByteBuffer ihdrData = ByteBuffer.allocate(13);
        ihdrData.putInt(width);
        ihdrData.putInt(height);
        ihdrData.put((byte) 8); // bit depth
        ihdrData.put((byte) 2); // RGB
        ihdrData.put((byte) 0); // compression
        ihdrData.put((byte) 0); // filter
        ihdrData.put((byte) 0); // interlace
        writeChunk(out, "IHDR", ihdrData.array());
        writeChunk(out, "IEND", new byte[0]);
        return out.toByteArray();
    }

    private void writeChunk(ByteArrayOutputStream out, String type, byte[] data) {
        byte[] typeBytes = type.getBytes(StandardCharsets.US_ASCII);
        out.writeBytes(ByteBuffer.allocate(4).putInt(data.length).array());
        out.writeBytes(typeBytes);
        out.writeBytes(data);
        CRC32 crc = new CRC32();
        crc.update(typeBytes);
        crc.update(data);
        out.writeBytes(ByteBuffer.allocate(4).putInt((int) crc.getValue()).array());
    }
}
