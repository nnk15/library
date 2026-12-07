package com.library.book;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.library.common.api.ApiException;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.junit.jupiter.api.Test;

class DocumentImportParserTest {
    @Test
    void splitsUtf8VietnameseChapterHeadings() throws Exception {
        var chapters = DocumentImportParser.parse("sach.txt",
            "Chương 1: Mở đầu\r\nDòng thứ nhất.\r\n\r\nChương 2\r\nDòng thứ hai.".getBytes(StandardCharsets.UTF_8));
        assertThat(chapters).extracting(DocumentImportParser.Chapter::title)
            .containsExactly("Chương 1: Mở đầu", "Chương 2");
        assertThat(chapters).extracting(DocumentImportParser.Chapter::content)
            .containsExactly("Dòng thứ nhất.", "Dòng thứ hai.");
    }

    @Test
    void readsDocxChapterHeadingAndTextRuns() throws Exception {
        byte[] docx = archive(Map.of("word/document.xml", """
            <w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main">
              <w:body>
                <w:p><w:pPr><w:pStyle w:val="Heading1"/></w:pPr><w:r><w:t>Chuyện ở làng</w:t></w:r></w:p>
                <w:p><w:r><w:t>Xin </w:t></w:r><w:r><w:t>chào.</w:t></w:r></w:p>
              </w:body>
            </w:document>
            """));
        var chapter = DocumentImportParser.parse("sample.docx", docx).getFirst();
        assertThat(chapter.title()).isEqualTo("Chuyện ở làng");
        assertThat(chapter.content()).isEqualTo("Xin chào.");
    }

    @Test
    void readsEpubChaptersInSpineOrder() throws Exception {
        Map<String, String> entries = new LinkedHashMap<>();
        entries.put("META-INF/container.xml", "<container><rootfiles><rootfile full-path='book/content.opf'/></rootfiles></container>");
        entries.put("book/content.opf", """
            <package><manifest>
              <item id="last" href="last.xhtml" media-type="application/xhtml+xml"/>
              <item id="first" href="first.xhtml" media-type="application/xhtml+xml"/>
            </manifest><spine><itemref idref="first"/><itemref idref="last"/></spine></package>
            """);
        entries.put("book/last.xhtml", "<html><body><h1>Hai</h1><p>Nội dung hai.</p></body></html>");
        entries.put("book/first.xhtml", "<html><body><h1>Một</h1><p>Nội dung một.</p></body></html>");
        assertThat(DocumentImportParser.parse("sample.epub", archive(entries)))
            .extracting(DocumentImportParser.Chapter::title).containsExactly("Một", "Hai");
    }

    @Test
    void rejectsBlankTextWithoutProducingAnEmptyChapter() {
        assertThatThrownBy(() -> DocumentImportParser.parse("blank.txt", " \n".getBytes(StandardCharsets.UTF_8)))
            .isInstanceOf(ApiException.class);
    }

    private static byte[] archive(Map<String, String> documents) throws Exception {
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(output)) {
            for (var file : documents.entrySet()) {
                zip.putNextEntry(new ZipEntry(file.getKey()));
                zip.write(file.getValue().getBytes(StandardCharsets.UTF_8));
                zip.closeEntry();
            }
        }
        return output.toByteArray();
    }
}
