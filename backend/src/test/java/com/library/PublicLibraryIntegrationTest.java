package com.library;

import com.library.book.Book;
import com.library.book.BookRepository;
import com.library.category.Category;
import com.library.category.CategoryRepository;
import com.library.chapter.Chapter;
import com.library.chapter.ChapterRepository;
import com.library.common.enums.BookLanguage;
import com.library.common.enums.PublishStatus;
import java.net.CookieManager;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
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

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private HttpClient http;

    @BeforeEach
    void setUp() {
        http = HttpClient.newBuilder().cookieHandler(new CookieManager()).followRedirects(HttpClient.Redirect.NEVER).build();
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

        Chapter pubCh4 = new Chapter(null, pubBook, 4, "chuong-4", "Chương 4 Công Bố",
            "Đoạn văn chứa <script>alert('xss')</script> phải hiển thị nguyên văn.");
        pubCh4.setPublishStatus(PublishStatus.PUBLISHED);
        pubCh4.setFirstPublishedAt(Instant.parse("2026-11-21T08:00:00Z"));
        chapterRepository.saveAndFlush(pubCh4);

        // Hidden book with a PUBLISHED chapter must still block reading (BR-23)
        Book hiddenBook = new Book(null, "Sách Đã Ẩn " + suffix, "sach-da-an-" + suffix, "Ẩn danh", BookLanguage.VI, "Ẩn");
        hiddenBook.setCategories(Set.of(cat));
        hiddenBook.setPublishStatus(PublishStatus.HIDDEN);
        hiddenBook = bookRepository.saveAndFlush(hiddenBook);
        Chapter pubInHiddenBook = new Chapter(null, hiddenBook, 1, "chuong-1-an", "Chương 1", "Bí mật");
        pubInHiddenBook.setPublishStatus(PublishStatus.PUBLISHED);
        pubInHiddenBook.setFirstPublishedAt(Instant.parse("2026-11-20T08:00:00Z"));
        chapterRepository.saveAndFlush(pubInHiddenBook);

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
        assertThat(searchData.get(0).path("publishedChapterCount").asLong()).isEqualTo(2L);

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
        assertThat(detail.path("publishedChapterCount").asLong()).isEqualTo(2L);

        // 6. Published book TOC returns ONLY published chapters (no content leaked)
        HttpResponse<String> tocRes = get("/api/v1/books/" + pubBook.getSlug() + "/chapters?page=1&pageSize=50");
        assertThat(tocRes.statusCode()).isEqualTo(200);
        JsonNode toc = json(tocRes).path("data");
        assertThat(toc.size()).isEqualTo(2);
        assertThat(toc.get(0).path("chapterSlug").asString()).isEqualTo("chuong-1");
        assertThat(toc.get(1).path("chapterSlug").asString()).isEqualTo("chuong-4");
        assertThat(toc.get(0).has("content")).isFalse();
        assertThat(get("/api/v1/books/" + pubBook.getSlug() + "/chapters?page=2").statusCode()).isEqualTo(404);

        // 7. Slice 07: Reading chapter 1 skips draft/hidden chapters 2 & 3 -> nextChapter is chuong-4 (BR-11)
        HttpResponse<String> readCh1 = get("/api/v1/books/" + pubBook.getSlug() + "/chapters/chuong-1");
        assertThat(readCh1.statusCode()).isEqualTo(200);
        JsonNode ch1Data = json(readCh1).path("data");
        assertThat(ch1Data.path("previousChapter").isNull()).isTrue();
        assertThat(ch1Data.path("nextChapter").path("chapterSlug").asString()).isEqualTo("chuong-4");
        assertThat(ch1Data.path("tocChapters").size()).isEqualTo(2);

        HttpResponse<String> readCh4 = get("/api/v1/books/" + pubBook.getSlug() + "/chapters/chuong-4");
        assertThat(readCh4.statusCode()).isEqualTo(200);
        JsonNode ch4Data = json(readCh4).path("data");
        assertThat(ch4Data.path("previousChapter").path("chapterSlug").asString()).isEqualTo("chuong-1");
        assertThat(ch4Data.path("nextChapter").isNull()).isTrue();
        assertThat(ch4Data.path("content").asString()).contains("<script>alert('xss')</script>");

        // Direct URL access to Draft/Hidden chapter OR Published chapter of Hidden book -> 404 (BR-10 / BR-23)
        assertThat(get("/api/v1/books/" + pubBook.getSlug() + "/chapters/chuong-2-draft").statusCode()).isEqualTo(404);
        assertThat(get("/api/v1/books/" + pubBook.getSlug() + "/chapters/chuong-3-hidden").statusCode()).isEqualTo(404);
        assertThat(get("/api/v1/books/" + hiddenBook.getSlug() + "/chapters/chuong-1-an").statusCode()).isEqualTo(404);
    }

    @Test
    void ranksBooksByViewsForEachPeriodAndFeatured() throws Exception {
        String suffix = UUID.randomUUID().toString().substring(0, 6);
        Category category = categoryRepository.save(
            new Category(null, "Xếp hạng " + suffix, "xep-hang-" + suffix, null)
        );
        Book todayBook = rankingBook(category, "hom-nay", PublishStatus.PUBLISHED, true);
        Book recentBook = rankingBook(category, "tuan-nay", PublishStatus.PUBLISHED, false);
        Book olderBook = rankingBook(category, "truoc-day", PublishStatus.PUBLISHED, false);
        Book hiddenBook = rankingBook(category, "an", PublishStatus.HIDDEN, true);

        LocalDate today = LocalDate.now(ZoneId.of("Asia/Ho_Chi_Minh"));
        jdbcTemplate.update("INSERT INTO book_daily_views (book_id, view_date, view_count) VALUES (?, ?, ?)",
            recentBook.getId(), today.minusDays(6), 10L);
        jdbcTemplate.update("INSERT INTO book_daily_views (book_id, view_date, view_count) VALUES (?, ?, ?)",
            olderBook.getId(), today.minusDays(7), 25L);
        jdbcTemplate.update("INSERT INTO book_daily_views (book_id, view_date, view_count) VALUES (?, ?, ?)",
            hiddenBook.getId(), today, 100L);

        assertThat(get("/api/v1/books/" + todayBook.getSlug()).statusCode()).isEqualTo(200);
        assertThat(recordBookView(todayBook.getSlug()).statusCode()).isEqualTo(204);
        assertThat(recordBookView(todayBook.getSlug()).statusCode()).isEqualTo(204);
        assertThat(recordBookView(hiddenBook.getSlug()).statusCode()).isEqualTo(404);

        String booksPath = "/api/v1/books?category=" + category.getSlug();
        JsonNode day = json(get(booksPath + "&sort=views&period=day")).path("data");
        assertThat(day.size()).isEqualTo(3);
        assertThat(day.get(0).path("slug").asString()).isEqualTo(todayBook.getSlug());
        assertThat(day.get(0).path("viewCount").asLong()).isEqualTo(2L);
        assertThat(day.get(1).path("viewCount").asLong()).isZero();
        assertThat(day.get(2).path("viewCount").asLong()).isZero();

        JsonNode week = json(get(booksPath + "&sort=views&period=week")).path("data");
        assertThat(week.get(0).path("slug").asString()).isEqualTo(recentBook.getSlug());
        assertThat(week.get(0).path("viewCount").asLong()).isEqualTo(10L);
        assertThat(week.get(1).path("slug").asString()).isEqualTo(todayBook.getSlug());
        assertThat(week.get(2).path("viewCount").asLong()).isZero();

        JsonNode all = json(get(booksPath + "&sort=views&period=all")).path("data");
        assertThat(all.get(0).path("slug").asString()).isEqualTo(olderBook.getSlug());
        assertThat(all.get(0).path("viewCount").asLong()).isEqualTo(25L);
        assertThat(json(get(booksPath + "&sort=featured")).path("data")).isEqualTo(all);
        assertThat(get(booksPath + "&sort=views&period=month").statusCode()).isEqualTo(422);
    }

    private Book rankingBook(Category category, String suffix, PublishStatus status, boolean featured) {
        Book book = new Book(null, suffix, category.getSlug() + "-" + suffix, "Tác giả", BookLanguage.VI, "Mô tả");
        book.setCategories(Set.of(category));
        book.setPublishStatus(status);
        book.setFeatured(featured);
        return bookRepository.saveAndFlush(book);
    }

    private HttpResponse<String> recordBookView(String slug) throws Exception {
        JsonNode csrf = json(get("/api/v1/auth/csrf")).path("data");
        HttpRequest request = HttpRequest.newBuilder()
            .uri(URI.create("http://localhost:" + port + "/api/v1/books/" + slug + "/views"))
            .header(csrf.path("headerName").asString(), csrf.path("token").asString())
            .POST(HttpRequest.BodyPublishers.noBody())
            .build();
        return http.send(request, HttpResponse.BodyHandlers.ofString());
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
