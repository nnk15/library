package com.library;

import com.library.user.User;
import com.library.user.UserRepository;
import com.library.user.UserRole;
import java.net.CookieManager;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.TemporalAdjusters;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import static org.assertj.core.api.Assertions.assertThat;

@Import(TestcontainersConfiguration.class)
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = "spring.application.name=library-feedback-test")
class FeedbackAnalyticsIntegrationTest {

    private static final String PASSWORD = "FeedbackTest#2026!";

    @LocalServerPort int port;
    @Autowired JdbcTemplate jdbc;
    @Autowired ObjectMapper json;
    @Autowired UserRepository users;
    @Autowired PasswordEncoder passwords;

    @Test
    void ratingUpsertsPerReaderAndStaysWithinThePublishedBookOrChapter() throws Exception {
        UUID book = book("published", "Rating Fixture", "Fixture Author");
        UUID otherBook = book("published", "Other Book", "Fixture Author");
        UUID chapter = chapter(book, "published");
        UUID hidden = chapter(book, "hidden");
        UUID foreign = chapter(otherBook, "published");
        Browser reader = login(UserRole.READER);
        Browser otherReader = login(UserRole.READER);
        Browser guest = new Browser();
        String rating = accountFeedback(book) + "/rating";

        assertThat(reader.send("PUT", rating, Map.of("score", 0)).statusCode()).isEqualTo(422);
        assertThat(reader.send("PUT", rating, Map.of("score", 6)).statusCode()).isEqualTo(422);
        assertThat(reader.send("PUT", rating, Map.of("score", 2.5)).statusCode()).isEqualTo(422);
        assertThat(reader.send("PUT", rating, Map.of("score", 1)).statusCode()).isEqualTo(200);
        assertThat(reader.send("PUT", rating, Map.of("score", 5)).statusCode()).isEqualTo(200);
        assertThat(otherReader.send("PUT", rating, Map.of("score", 3)).statusCode()).isEqualTo(200);
        assertThat(reader.send("PUT", rating + "?chapterId=" + chapter, Map.of("score", 2)).statusCode()).isEqualTo(200);
        assertThat(reader.send("PUT", rating + "?chapterId=" + foreign, Map.of("score", 2)).statusCode()).isEqualTo(404);
        assertThat(reader.send("PUT", rating + "?chapterId=" + hidden, Map.of("score", 2)).statusCode()).isEqualTo(404);
        assertThat(guest.send("PUT", rating, Map.of("score", 4)).statusCode()).isEqualTo(401);
        assertThat(reader.get(rating).path("score").asInt()).isEqualTo(5);
        assertThat(otherReader.get(rating).path("score").asInt()).isEqualTo(3);
        JsonNode bookRating = guest.get(publicFeedback(book)).path("rating");
        assertThat(bookRating.path("count").asLong()).isEqualTo(2);
        assertThat(bookRating.path("average").asDouble()).isEqualTo(4.0);
        JsonNode chapterRating = guest.get(publicFeedback(book) + "?chapterId=" + chapter).path("rating");
        assertThat(chapterRating.path("count").asLong()).isEqualTo(1);
        assertThat(chapterRating.path("average").asDouble()).isEqualTo(2.0);

        jdbc.update("UPDATE books SET publish_status = 'hidden' WHERE id = ?", book);
        assertThat(guest.send("GET", publicFeedback(book), null).statusCode()).isEqualTo(404);
        assertThat(reader.send("PUT", rating + "?chapterId=" + chapter, Map.of("score", 4)).statusCode()).isEqualTo(404);
    }

    @Test
    void moderationHidesAThreadAndReportsRemainAvailableToAdminsOnly() throws Exception {
        UUID book = book("published", "Comment Fixture", "Fixture Author");
        UUID chapter = chapter(book, "published");
        Browser reader = login(UserRole.READER);
        Browser reporter = login(UserRole.READER);
        Browser admin = login(UserRole.ADMIN);
        Browser guest = new Browser();
        String comments = accountFeedback(book) + "/comments";
        String root = reader.created(comments, Map.of("body", "Book discussion"));
        String reply = reporter.created(comments, Map.of("body", "Book reply", "parentId", root));
        String replies = publicFeedback(book) + "/comments/" + root + "/replies";
        assertThat(reader.send("POST", comments + "?chapterId=" + chapter,
            Map.of("body", "Wrong topic", "parentId", root)).statusCode()).isEqualTo(404);
        assertThat(guest.get(replies).get(0).path("id").asString()).isEqualTo(reply);

        String report = comments + "/" + root + "/report";
        assertThat(reporter.send("PUT", report, Map.of("reason", "Rules violation")).statusCode()).isEqualTo(204);
        assertThat(reporter.send("PUT", report, Map.of("reason", "Rules violation")).statusCode()).isEqualTo(204);
        String adminComment = "/api/v1/admin/feedback/comments/" + root;
        assertThat(reader.send("GET", adminComment + "/reports", null).statusCode()).isEqualTo(403);
        assertThat(admin.get(adminComment + "/reports").size()).isEqualTo(1);
        assertThat(admin.get("/api/v1/admin/feedback/comments").get(0).path("openReportCount").asLong()).isEqualTo(1);
        assertThat(admin.send("PATCH", adminComment, Map.of("hidden", true)).statusCode()).isEqualTo(204);
        assertThat(guest.get(publicFeedback(book)).path("comments").size()).isZero();
        assertThat(guest.send("GET", replies, null).statusCode()).isEqualTo(404);
        assertThat(reporter.send("PUT", comments + "/" + reply + "/report",
            Map.of("reason", "Hidden thread")).statusCode()).isEqualTo(404);
        assertThat(admin.send("PATCH", adminComment, Map.of("hidden", false)).statusCode()).isEqualTo(204);
        assertThat(guest.get(replies).get(0).path("id").asString()).isEqualTo(reply);
        assertThat(admin.send("PUT", adminComment + "/reports/resolve", null).statusCode()).isEqualTo(204);
        assertThat(admin.get(adminComment + "/reports").get(0).path("resolved").asBoolean()).isTrue();
    }

    @Test
    void analyticsUsesDailyViewsAndGroupsWeeksForAdminsOnly() throws Exception {
        UUID book = book("published", "Analytics Fixture A", "Analytics Fixture Author");
        UUID second = book("published", "Analytics Fixture B", "Analytics Fixture Author");
        LocalDate today = LocalDate.now(ZoneId.of("Asia/Ho_Chi_Minh"));
        jdbc.update("INSERT INTO book_daily_views VALUES (?, ?, 200)", book, today);
        jdbc.update("INSERT INTO book_daily_views VALUES (?, ?, 400)", second, today.minusDays(1));
        jdbc.update("INSERT INTO book_daily_views VALUES (?, ?, 999)", book, today.plusDays(1));
        Browser reader = login(UserRole.READER);
        Browser reporter = login(UserRole.READER);
        Browser admin = login(UserRole.ADMIN);
        String comments = accountFeedback(book) + "/comments";
        String comment = reader.created(comments, Map.of("body", "Report analytics source"));
        assertThat(reporter.send("PUT", comments + "/" + comment + "/report",
            Map.of("reason", "Report analytics fixture")).statusCode()).isEqualTo(204);

        String analytics = "/api/v1/admin/dashboard/analytics";
        assertThat(reader.send("GET", analytics, null).statusCode()).isEqualTo(403);
        JsonNode day = admin.get(analytics + "?period=day");
        assertThat(day.path("series").size()).isEqualTo(30);
        JsonNode lastDay = day.path("series").get(29);
        assertThat(lastDay.path("startDate").asString()).isEqualTo(today.toString());
        assertThat(lastDay.path("views").asLong()).isEqualTo(200);
        assertThat(lastDay.path("newReaders").asLong()).isGreaterThanOrEqualTo(2);
        assertThat(lastDay.path("reports").asLong()).isGreaterThanOrEqualTo(1);
        JsonNode week = admin.get(analytics + "?period=week");
        assertThat(week.path("series").size()).isEqualTo(12);
        assertThat(week.path("series").get(11).path("startDate").asString())
            .isEqualTo(today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)).toString());
        assertThat(week.path("series").get(11).path("views").asLong())
            .isEqualTo(today.getDayOfWeek() == DayOfWeek.MONDAY ? 200 : 600);
        assertThat(week.path("topBooks").get(0).path("views").asLong()).isEqualTo(400);
        assertThat(week.path("topAuthors").get(0).path("views").asLong()).isEqualTo(600);
    }

    private UUID book(String status, String title, String author) {
        UUID id = UUID.randomUUID();
        jdbc.update("""
            INSERT INTO books (id, title, slug, author_name, language, description, publish_status, search_text)
            VALUES (?, ?, ?, ?, 'vi', 'Fixture description', ?, ?)
            """, id, title, "feedback-" + id, author, status, title);
        return id;
    }

    private UUID chapter(UUID book, String status) {
        UUID id = UUID.randomUUID();
        jdbc.update("""
            INSERT INTO chapters (id, book_id, chapter_number, chapter_slug, title, content, publish_status, first_published_at)
            VALUES (?, ?, (SELECT COUNT(*) + 1 FROM chapters WHERE book_id = ?), ?, 'Fixture', 'Body', ?, NOW())
            """, id, book, book, "chapter-" + id, status);
        return id;
    }

    private Browser login(UserRole role) throws Exception {
        Browser browser = new Browser();
        String email = "feedback-" + UUID.randomUUID() + "@example.com";
        users.saveAndFlush(new User(null, email, passwords.encode(PASSWORD), "Fixture Reader", role));
        browser.csrf = browser.get("/api/v1/auth/csrf").path("token").asString();
        String path = role == UserRole.ADMIN ? "/api/v1/auth/admin/login" : "/api/v1/auth/login";
        assertThat(browser.send("POST", path, Map.of("email", email, "password", PASSWORD)).statusCode()).isEqualTo(200);
        browser.csrf = browser.get("/api/v1/auth/csrf").path("token").asString();
        return browser;
    }

    private static String publicFeedback(UUID book) {
        return "/api/v1/books/" + book + "/feedback";
    }

    private static String accountFeedback(UUID book) {
        return "/api/v1/account/feedback/" + book;
    }

    private class Browser {
        final HttpClient http = HttpClient.newBuilder().cookieHandler(new CookieManager()).build();
        String csrf;

        JsonNode get(String path) throws Exception {
            HttpResponse<String> response = send("GET", path, null);
            assertThat(response.statusCode()).as(path + " " + response.body()).isEqualTo(200);
            return json.readTree(response.body()).path("data");
        }

        String created(String path, Object body) throws Exception {
            HttpResponse<String> response = send("POST", path, body);
            assertThat(response.statusCode()).as(response.body()).isEqualTo(201);
            return json.readTree(response.body()).path("data").path("id").asString();
        }

        HttpResponse<String> send(String method, String path, Object body) throws Exception {
            HttpRequest.Builder request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
                .header("Origin", "http://localhost:3000").header("Accept", "application/json");
            if (csrf == null && !method.equals("GET")) {
                csrf = get("/api/v1/auth/csrf").path("token").asString();
            }
            if (csrf != null) request.header("X-CSRF-TOKEN", csrf);
            if (body != null) request.header("Content-Type", "application/json");
            return http.send(request.method(method, body == null ? HttpRequest.BodyPublishers.noBody()
                : HttpRequest.BodyPublishers.ofString(json.writeValueAsString(body))).build(), HttpResponse.BodyHandlers.ofString());
        }
    }
}
