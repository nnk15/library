package com.library;

import com.library.book.Book;
import com.library.book.BookRepository;
import com.library.category.Category;
import com.library.category.CategoryRepository;
import com.library.chapter.Chapter;
import com.library.chapter.ChapterRepository;
import com.library.common.enums.BookLanguage;
import com.library.common.enums.PublishStatus;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Instant;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Integration tests for Slice 06 — Public Library catalog, detail, TOC,
 * accent-insensitive search, category filter, featured/latest sort, pagination 404,
 * and BR-09/10/23 hiding of Draft/Hidden books & chapters.
 */
@Import(TestcontainersConfiguration.class)
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class PublicLibraryIntegrationTest {

    @LocalServerPort
    private int port;

    @Autowired
    private CategoryRepository categoryRepository;

    @Autowired
    private BookRepository bookRepository;

    @Autowired
    private ChapterRepository chapterRepository;

    @Autowired
    private ObjectMapper objectMapper;

    private HttpClient http;

    @BeforeEach
    void setUp() {
        http = HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NEVER).build();
    }

    @Test
    void publicCatalogDetailAndTocEnforceBr09Br10SearchSortAndOutOfRange404() throws Exception {
        String suffix = UUID.randomUUID().toString().substring(0, 6);
        Category cat = categoryRepository.save(new Category(null, "Văn học Pub " + suffix, "van-hoc-pub-" + suffix, null));

        // Published featured book with 1 published chapter + 1 draft chapter + 1 hidden chapter
        Book pubBook = new Book(null, "Đất Rừng Phương Nam " + suffix, "dat-rung-phuong-nam-" + suffix,
            "Đoàn Giỏi", BookLanguage.VI, "Tác phẩm văn học miền Nam.");
        pubBook.setCategories(Set.of(cat));
        pubBook.setFeatured(true);
        pubBook.setPublishStatus(PublishStatus.PUBLISHED);
        pubBook.setLatestChapterAt(Instant.parse("2026-11-20T08:00:00Z"));
        pubBook = bookRepository.saveAndFlush(pubBook);

        Chapter pubCh = new Chapter(null, pubBook, 1, "chuong-1", "Chương 1 Công Bố", "Nội dung công khai");
        pubCh.setPublishStatus(PublishStatus.PUBLISHED);
        pubCh.setFirstPublishedAt(Instant.parse("2026-11-20T08:00:00Z"));
        chapterRepository.saveAndFlush(pubCh);

        Chapter draftCh = new Chapter(null, pubBook, 2, "chuong-2-draft", "Chương 2 Nháp", "Nháp bí mật");
        draftCh.setPublishStatus(PublishStatus.DRAFT);
        chapterRepository.saveAndFlush(draftCh);

        Chapter hiddenCh = new Chapter(null, pubBook, 3, "chuong-3-hidden", "Chương 3 Ẩn", "Ẩn bí mật");
        hiddenCh.setPublishStatus(PublishStatus.HIDDEN);
        chapterRepository.saveAndFlush(hiddenCh);

        // Hidden book & Draft book must NEVER appear publicly (BR-09 / BR-10)
        Book hiddenBook = new Book(null, "Sách Đã Ẩn " + suffix, "sach-da-an-" + suffix, "Ẩn danh", BookLanguage.VI, "Ẩn");
        hiddenBook.setCategories(Set.of(cat));
        hiddenBook.setPublishStatus(PublishStatus.HIDDEN);
        bookRepository.saveAndFlush(hiddenBook);

        Book draftBook = new Book(null, "Sách Nháp " + suffix, "sach-nhap-" + suffix, "Ẩn danh", BookLanguage.VI, "Nháp");
        draftBook.setCategories(Set.of(cat));
        draftBook.setPublishStatus(PublishStatus.DRAFT);
        bookRepository.saveAndFlush(draftBook);

        // 1. Accent-insensitive search + category filter returns only pubBook
        HttpResponse<String> searchRes = get("/api/v1/books?q=doan%20gioi&category=" + cat.getSlug() + "&sort=featured");
        assertThat(searchRes.statusCode()).isEqualTo(200);
        assertThat(searchRes.headers().firstValue("cache-control").orElse("")).contains("no-store");
        JsonNode searchData = json(searchRes).path("data");
        assertThat(searchData.size()).isEqualTo(1);
        assertThat(searchData.get(0).path("slug").asString()).isEqualTo(pubBook.getSlug());
        assertThat(searchData.get(0).path("publishedChapterCount").asLong()).isEqualTo(1L);

        // 2. Unknown category -> 404 CATEGORY_NOT_FOUND
        assertThat(get("/api/v1/books?category=khong-ton-tai-" + suffix).statusCode()).isEqualTo(404);

        // 3. Out-of-range page -> 404 PAGE_NOT_FOUND (§2.3.3)
        assertThat(get("/api/v1/books?category=" + cat.getSlug() + "&page=2").statusCode()).isEqualTo(404);

        // 4. Hidden/Draft book detail & TOC -> 404 (BR-10)
        assertThat(get("/api/v1/books/" + hiddenBook.getSlug()).statusCode()).isEqualTo(404);
        assertThat(get("/api/v1/books/" + draftBook.getSlug()).statusCode()).isEqualTo(404);
        assertThat(get("/api/v1/books/" + hiddenBook.getSlug() + "/chapters").statusCode()).isEqualTo(404);

        // 5. Published book detail returns firstChapterSlug & publishedChapterCount = 1
        HttpResponse<String> detailRes = get("/api/v1/books/" + pubBook.getSlug());
        assertThat(detailRes.statusCode()).isEqualTo(200);
        JsonNode detail = json(detailRes).path("data");
        assertThat(detail.path("firstChapterSlug").asString()).isEqualTo("chuong-1");
        assertThat(detail.path("publishedChapterCount").asLong()).isEqualTo(1L);

        // 6. Published book TOC returns ONLY published chapters (no content leaked)
        HttpResponse<String> tocRes = get("/api/v1/books/" + pubBook.getSlug() + "/chapters?page=1&pageSize=50");
        assertThat(tocRes.statusCode()).isEqualTo(200);
        JsonNode toc = json(tocRes).path("data");
        assertThat(toc.size()).isEqualTo(1);
        assertThat(toc.get(0).path("chapterSlug").asString()).isEqualTo("chuong-1");
        assertThat(toc.get(0).has("content")).isFalse();
        assertThat(get("/api/v1/books/" + pubBook.getSlug() + "/chapters?page=2").statusCode()).isEqualTo(404);
    }

    private HttpResponse<String> get(String path) throws Exception {
        HttpRequest req = HttpRequest.newBuilder()
            .uri(URI.create("http://localhost:" + port + path))
            .header("Accept", "application/json")
            .GET()
            .build();
        return http.send(req, HttpResponse.BodyHandlers.ofString());
    }

    private JsonNode json(HttpResponse<String> res) throws Exception {
        return objectMapper.readTree(res.body());
    }
}
