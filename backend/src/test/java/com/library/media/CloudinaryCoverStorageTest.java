package com.library.media;

import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.ObjectMapper;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Verifies CloudinaryCoverStorage upload & destroy contracts against a local HTTP stub:
 * - Signed destroy requests include `invalidate=true` (both in form payload and SHA-1 signature)
 * - Transient 5xx errors during destroy are retried cleanly until success
 */
class CloudinaryCoverStorageTest {

    @Test
    void destroySendsSignedInvalidateTrueAndRetriesTransient5xxFailures() throws Exception {
        String apiSecret = "test_cloudinary_secret_12345";
        AtomicInteger destroyCalls = new AtomicInteger(0);
        AtomicReference<Map<String, String>> capturedForm = new AtomicReference<>();

        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/v1_1/demo-cloud/image/destroy", exchange -> {
            int attempt = destroyCalls.incrementAndGet();
            String body = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
            capturedForm.set(parseForm(body));

            if (attempt == 1) {
                byte[] err = "{\"error\":{\"message\":\"temporary outage\"}}".getBytes(StandardCharsets.UTF_8);
                exchange.sendResponseHeaders(503, err.length);
                exchange.getResponseBody().write(err);
            } else {
                byte[] ok = "{\"result\":\"ok\"}".getBytes(StandardCharsets.UTF_8);
                exchange.sendResponseHeaders(200, ok.length);
                exchange.getResponseBody().write(ok);
            }
            exchange.close();
        });
        server.createContext("/v1_1/demo-cloud/image/upload", exchange -> {
            exchange.getRequestBody().readAllBytes();
            byte[] ok = "{\"public_id\":\"library/prod/abc\",\"secure_url\":\"https://res.cloudinary.com/demo-cloud/image/upload/library/prod/abc.jpg\"}"
                .getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(200, ok.length);
            exchange.getResponseBody().write(ok);
            exchange.close();
        });
        server.start();

        try {
            String baseUrl = "http://127.0.0.1:" + server.getAddress().getPort();
            CloudinaryCoverStorage storage = new CloudinaryCoverStorage(
                "demo-cloud",
                "test_api_key",
                apiSecret,
                "library/prod",
                baseUrl,
                3,
                5L,
                new ObjectMapper()
            );

            CoverStorage.StoredCover stored = storage.store(new byte[] {1, 2, 3}, "image/jpeg", "jpg");
            assertThat(stored.storageKey()).isEqualTo("library/prod/abc");
            assertThat(stored.publicUrl()).startsWith("https://res.cloudinary.com/");

            storage.deleteQuietly("library/prod/abc");

            assertThat(destroyCalls.get()).isEqualTo(2);
            Map<String, String> form = capturedForm.get();
            assertThat(form).isNotNull();
            assertThat(form.get("public_id")).isEqualTo("library/prod/abc");
            assertThat(form.get("invalidate")).isEqualTo("true");
            assertThat(form.get("api_key")).isEqualTo("test_api_key");

            String expectedToSign = "invalidate=true&public_id=library/prod/abc&timestamp="
                + form.get("timestamp") + apiSecret;
            String expectedSig = HexFormat.of().formatHex(
                MessageDigest.getInstance("SHA-1").digest(expectedToSign.getBytes(StandardCharsets.UTF_8))
            );
            assertThat(form.get("signature")).isEqualTo(expectedSig);
        } finally {
            server.stop(0);
        }
    }

    private Map<String, String> parseForm(String raw) throws IOException {
        Map<String, String> map = new HashMap<>();
        for (String pair : raw.split("&")) {
            int idx = pair.indexOf('=');
            if (idx > 0) {
                String k = URLDecoder.decode(pair.substring(0, idx), StandardCharsets.UTF_8);
                String v = URLDecoder.decode(pair.substring(idx + 1), StandardCharsets.UTF_8);
                map.put(k, v);
            }
        }
        return map;
    }
}
