package com.library.book;

import com.library.common.api.ApiException;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.net.URI;
import java.nio.ByteBuffer;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilderFactory;
import org.springframework.http.HttpStatus;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;
import org.xml.sax.helpers.DefaultHandler;

final class DocumentImportParser {
    private static final int MAX_FILE_BYTES = 2 * 1024 * 1024;
    private static final int MAX_ARCHIVE_BYTES = 16 * 1024 * 1024;
    private static final int MAX_ARCHIVE_FILES = 1024;
    private static final int MAX_CHAPTERS = 200;
    private static final int MAX_CHAPTER_BYTES = 512 * 1024;
    private static final Pattern HEADING = Pattern.compile("(?iu)^\\s*(?:chương|chapter|phần|part)\\s+(?:\\d+|[ivxlcdm]+)\\b.*$");
    private static final Set<String> BLOCKS = Set.of("p", "div", "section", "li", "blockquote", "h1", "h2", "h3", "h4", "pre");
    private static final Set<String> OMIT_HTML = Set.of("script", "style", "nav", "head", "svg");

    private DocumentImportParser() {}

    static List<Chapter> parse(String filename, byte[] bytes) {
        if (bytes.length > MAX_FILE_BYTES) {
            throw new ApiException(HttpStatus.CONTENT_TOO_LARGE, "IMPORT_TOO_LARGE", "Tệp nhập vượt quá 2 MiB.");
        }
        String name = filename == null ? "" : filename.toLowerCase(Locale.ROOT);
        try {
            List<Chapter> chapters;
            if (name.endsWith(".txt")) {
                String text = StandardCharsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT)
                    .decode(ByteBuffer.wrap(bytes)).toString();
                chapters = split(clean(text).lines().map(line -> new Paragraph(line, HEADING.matcher(line).matches())).toList(), "\n");
            } else if (name.endsWith(".docx")) {
                Document doc = xml(required(unzip(bytes), "word/document.xml"), false);
                chapters = readWord(doc);
            } else if (name.endsWith(".epub")) {
                chapters = readEpub(unzip(bytes));
            } else {
                throw new ApiException(HttpStatus.UNSUPPORTED_MEDIA_TYPE, "IMPORT_FORMAT", "Chọn tệp TXT, DOCX hoặc EPUB.");
            }
            if (chapters.isEmpty() || chapters.size() > MAX_CHAPTERS) {
                throw invalid("Tệp cần chứa từ 1 đến 200 chương có nội dung.");
            }
            return List.copyOf(chapters);
        } catch (ApiException error) {
            throw error;
        } catch (Exception error) {
            throw invalid("Tệp không đúng định dạng, bị hỏng hoặc chứa nội dung không hỗ trợ.");
        }
    }

    private static List<Chapter> readWord(Document doc) {
        NodeList nodes = doc.getElementsByTagNameNS("*", "p");
        List<Paragraph> paragraphs = new ArrayList<>();
        for (int i = 0; i < nodes.getLength(); i++) {
            Element paragraph = (Element) nodes.item(i);
            NodeList runs = paragraph.getElementsByTagNameNS("*", "t");
            StringBuilder text = new StringBuilder();
            for (int j = 0; j < runs.getLength(); j++) text.append(runs.item(j).getTextContent());
            Element style = first(paragraph, "pStyle");
            String name = style == null ? "" : style.getAttributeNS(paragraph.getNamespaceURI(), "val");
            String value = clean(text.toString()).strip();
            paragraphs.add(new Paragraph(value, Set.of("Heading1", "Heading2").contains(name) || HEADING.matcher(value).matches()));
        }
        return split(paragraphs, "\n\n");
    }

    private static List<Chapter> split(List<Paragraph> lines, String separator) {
        List<Chapter> chapters = new ArrayList<>();
        String title = "Toàn văn";
        List<String> body = new ArrayList<>();
        for (Paragraph line : lines) {
            if (line.heading()) {
                add(chapters, title, String.join(separator, body));
                title = line.text().strip();
                body.clear();
            } else {
                body.add(line.text());
            }
        }
        add(chapters, title, String.join(separator, body));
        return chapters;
    }

    private static List<Chapter> readEpub(Map<String, byte[]> entries) throws Exception {
        Element container = xml(required(entries, "META-INF/container.xml"), false).getDocumentElement();
        String packagePath = normalized(first(container, "rootfile").getAttribute("full-path"));
        Element book = xml(required(entries, packagePath), false).getDocumentElement();
        NodeList items = first(book, "manifest").getElementsByTagNameNS("*", "item");
        Map<String, String> documents = new HashMap<>();
        for (int i = 0; i < items.getLength(); i++) {
            Element item = (Element) items.item(i);
            String type = item.getAttribute("media-type");
            if (type.equals("application/xhtml+xml") || type.equals("text/html")) {
                URI href = URI.create(item.getAttribute("href"));
                if (!href.isAbsolute() && href.getAuthority() == null && href.getPath() != null) {
                    documents.put(item.getAttribute("id"), normalized(Path.of(packagePath).resolveSibling(href.getPath()).toString()));
                }
            }
        }
        NodeList refs = first(book, "spine").getElementsByTagNameNS("*", "itemref");
        List<Chapter> chapters = new ArrayList<>();
        for (int i = 0; i < refs.getLength(); i++) {
            Element ref = (Element) refs.item(i);
            if ("no".equals(ref.getAttribute("linear"))) continue;
            String file = documents.get(ref.getAttribute("idref"));
            if (file == null) continue;
            Element page = xml(required(entries, file), true).getDocumentElement();
            Element body = first(page, "body");
            if (body == null) continue;
            Element heading = first(body, "h1");
            if (heading == null) heading = first(body, "h2");
            Element title = heading == null ? first(page, "title") : heading;
            StringBuilder text = new StringBuilder();
            collect(body, heading, text, 0);
            add(chapters, title == null ? "Chương " + (chapters.size() + 1) : title.getTextContent(), text.toString());
        }
        return chapters;
    }

    private static void collect(Node node, Element skip, StringBuilder out, int depth) {
        if (depth > 128) throw invalid("Tài liệu có cấu trúc lồng quá sâu.");
        if (node == skip) return;
        if (node.getNodeType() == Node.TEXT_NODE || node.getNodeType() == Node.CDATA_SECTION_NODE) {
            out.append(node.getNodeValue().replaceAll("\\s+", " "));
            return;
        }
        String name = node.getLocalName();
        if (name != null && OMIT_HTML.contains(name)) return;
        if ("br".equals(name)) out.append('\n');
        boolean block = name != null && BLOCKS.contains(name);
        if (block && !out.isEmpty()) out.append("\n\n");
        for (Node child = node.getFirstChild(); child != null; child = child.getNextSibling()) {
            collect(child, skip, out, depth + 1);
        }
        if (block) out.append("\n\n");
    }

    private static void add(List<Chapter> chapters, String title, String content) {
        String text = clean(content).strip();
        if (text.isEmpty()) return;
        if (chapters.size() >= MAX_CHAPTERS || text.getBytes(StandardCharsets.UTF_8).length > MAX_CHAPTER_BYTES) {
            throw invalid("Tối đa 200 chương và 512 KiB văn bản mỗi chương.");
        }
        int number = chapters.size() + 1;
        String chapterTitle = clean(title).replaceAll("\\s+", " ").strip();
        if (chapterTitle.isEmpty()) chapterTitle = "Chương " + number;
        if (chapterTitle.length() > 255) {
            int end = Character.isHighSurrogate(chapterTitle.charAt(253)) ? 253 : 254;
            chapterTitle = chapterTitle.substring(0, end).stripTrailing() + "…";
        }
        chapters.add(new Chapter(number, chapterTitle, text));
    }

    private static Map<String, byte[]> unzip(byte[] bytes) throws IOException {
        Map<String, byte[]> files = new HashMap<>();
        int remaining = MAX_ARCHIVE_BYTES;
        int count = 0;
        try (ZipInputStream zip = new ZipInputStream(new ByteArrayInputStream(bytes))) {
            for (ZipEntry entry; (entry = zip.getNextEntry()) != null; ) {
                if (++count > MAX_ARCHIVE_FILES) throw invalid("Tệp nén chứa quá nhiều thành phần.");
                if (!entry.isDirectory()) {
                    byte[] value = zip.readNBytes(remaining + 1);
                    remaining -= value.length;
                    if (remaining < 0) throw invalid("Tệp nén quá lớn khi giải nén.");
                    if (files.put(normalized(entry.getName()), value) != null) throw invalid("Tệp nén có tên thành phần trùng.");
                }
            }
        }
        return files;
    }

    private static String normalized(String value) {
        Path location = Path.of(value.replace('\\', '/')).normalize();
        if (location.isAbsolute() || location.startsWith("..") || location.toString().isEmpty()) {
            throw invalid("Đường dẫn trong tài liệu không hợp lệ.");
        }
        return location.toString().replace('\\', '/');
    }

    private static Document xml(byte[] bytes, boolean allowDoctype) throws Exception {
        DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
        factory.setNamespaceAware(true);
        factory.setXIncludeAware(false);
        factory.setExpandEntityReferences(false);
        factory.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
        factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", !allowDoctype);
        factory.setFeature("http://apache.org/xml/features/nonvalidating/load-external-dtd", false);
        factory.setFeature("http://xml.org/sax/features/external-general-entities", false);
        factory.setFeature("http://xml.org/sax/features/external-parameter-entities", false);
        factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_DTD, "");
        factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_SCHEMA, "");
        factory.setAttribute("jdk.xml.maxElementDepth", 128);
        var builder = factory.newDocumentBuilder();
        builder.setErrorHandler(new DefaultHandler());
        return builder.parse(new ByteArrayInputStream(bytes));
    }

    private static Element first(Element document, String tag) {
        return (Element) document.getElementsByTagNameNS("*", tag).item(0);
    }

    private static byte[] required(Map<String, byte[]> entries, String filename) throws IOException {
        byte[] data = entries.get(filename);
        if (data == null) throw new IOException("Document part missing");
        return data;
    }

    private static String clean(String text) {
        String normalized = text.replace("\r\n", "\n").replace('\r', '\n');
        if (normalized.startsWith("\uFEFF")) normalized = normalized.substring(1);
        if (normalized.indexOf('\0') >= 0) throw invalid("Văn bản chứa ký tự không hợp lệ.");
        return Normalizer.normalize(normalized, Normalizer.Form.NFC);
    }

    private static ApiException invalid(String message) {
        return new ApiException(HttpStatus.UNPROCESSABLE_CONTENT, "IMPORT_INVALID", message);
    }

    record Chapter(int number, String title, String content) {}
    private record Paragraph(String text, boolean heading) {}
}
