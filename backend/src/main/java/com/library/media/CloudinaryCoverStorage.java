package com.library.media;

import com.library.common.api.ApiException;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.time.Instant;
import java.util.HexFormat;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * Cloudinary cover storage adapter for Staging and Production (Architecture v1.3 §5.2 & §6).
 * Uses Java 21 HttpClient directly with signed Cloudinary REST API requests.
 * Destroy requests pass `invalidate=true` (signed) to purge CDN cache and retry transient failures.
 */
@Component
@ConditionalOnProperty(name = "app.storage.driver", havingValue = "cloudinary")
public class CloudinaryCoverStorage implements CoverStorage {

    private static final Logger log = LoggerFactory.getLogger(CloudinaryCoverStorage.class);
    private static final String DEFAULT_API_BASE = "https://api.cloudinary.com";
    private static final Duration TIMEOUT = Duration.ofSeconds(20);
    private static final int DEFAULT_DELETE_MAX_ATTEMPTS = 3;
    private static final long DEFAULT_RETRY_BACKOFF_MS = 200L;

    private final String cloudName;
    private final String apiKey;
    private final String apiSecret;
    private final String folder;
    private final String apiBaseUrl;
    private final int deleteMaxAttempts;
    private final long retryBackoffMs;
    private final ObjectMapper objectMapper;
    private final HttpClient httpClient;

    @Autowired
    public CloudinaryCoverStorage(
        @Value("${app.storage.cloudinary.cloud-name:}") String cloudName,
        @Value("${app.storage.cloudinary.api-key:}") String apiKey,
        @Value("${app.storage.cloudinary.api-secret:}") String apiSecret,
        @Value("${app.storage.cloudinary.folder:library/covers}") String folder,
        ObjectMapper objectMapper
    ) {
        this(
            cloudName,
            apiKey,
            apiSecret,
            folder,
            DEFAULT_API_BASE,
            DEFAULT_DELETE_MAX_ATTEMPTS,
            DEFAULT_RETRY_BACKOFF_MS,
            objectMapper
        );
    }

    CloudinaryCoverStorage(
        String cloudName,
        String apiKey,
        String apiSecret,
        String folder,
        String apiBaseUrl,
        int deleteMaxAttempts,
        long retryBackoffMs,
        ObjectMapper objectMapper
    ) {
        if (cloudName == null || cloudName.isBlank()
            || apiKey == null || apiKey.isBlank()
            || apiSecret == null || apiSecret.isBlank()) {
            throw new IllegalStateException(
                "STORAGE_DRIVER=cloudinary requires CLOUDINARY_CLOUD_NAME, CLOUDINARY_API_KEY, and CLOUDINARY_API_SECRET"
            );
        }
        this.cloudName = cloudName.trim();
        this.apiKey = apiKey.trim();
        this.apiSecret = apiSecret.trim();
        this.folder = folder == null ? "" : folder.trim().replaceAll("^/+|/+$", "");
        this.apiBaseUrl = apiBaseUrl.replaceAll("/+$", "");
        this.deleteMaxAttempts = Math.max(1, deleteMaxAttempts);
        this.retryBackoffMs = Math.max(0L, retryBackoffMs);
        this.objectMapper = objectMapper;
        this.httpClient = HttpClient.newBuilder().connectTimeout(TIMEOUT).build();
    }

    @Override
    public StoredCover store(byte[] bytes, String contentType, String extension) {
        String publicId = UUID.randomUUID().toString();
        String timestamp = String.valueOf(Instant.now().getEpochSecond());

        TreeMap<String, String> toSign = new TreeMap<>();
        if (!folder.isEmpty()) {
            toSign.put("folder", folder);
        }
        toSign.put("public_id", publicId);
        toSign.put("timestamp", timestamp);
        String signature = sign(toSign);

        String boundary = "----LibraryBoundary" + UUID.randomUUID().toString().replace("-", "");
        byte[] multipart = buildMultipartBody(boundary, toSign, signature, bytes, contentType, publicId + "." + extension);

        HttpRequest request = HttpRequest.newBuilder()
            .uri(URI.create(apiBaseUrl + "/v1_1/" + cloudName + "/image/upload"))
            .timeout(TIMEOUT)
            .header("Content-Type", "multipart/form-data; boundary=" + boundary)
            .POST(HttpRequest.BodyPublishers.ofByteArray(multipart))
            .build();

        try {
            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() < 200 || response.statusCode() >= 300) {
                log.error("Cloudinary upload failed with HTTP {}", response.statusCode());
                throw storageError();
            }
            JsonNode body = objectMapper.readTree(response.body());
            String secureUrl = body.path("secure_url").asString("");
            String storedPublicId = body.path("public_id").asString("");
            if (secureUrl.isBlank() || storedPublicId.isBlank()) {
                log.error("Cloudinary upload response missing secure_url/public_id");
                throw storageError();
            }
            return new StoredCover(storedPublicId, secureUrl);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw storageError();
        } catch (IOException ex) {
            log.error("Cloudinary upload error: {}", ex.getMessage());
            throw storageError();
        }
    }

    @Override
    public void deleteQuietly(String storageKey) {
        if (storageKey == null || storageKey.isBlank()) {
            return;
        }
        for (int attempt = 1; attempt <= deleteMaxAttempts; attempt++) {
            String timestamp = String.valueOf(Instant.now().getEpochSecond());
            TreeMap<String, String> toSign = new TreeMap<>();
            toSign.put("invalidate", "true");
            toSign.put("public_id", storageKey);
            toSign.put("timestamp", timestamp);
            String signature = sign(toSign);

            String form = "public_id=" + urlEncode(storageKey)
                + "&invalidate=true"
                + "&timestamp=" + urlEncode(timestamp)
                + "&api_key=" + urlEncode(apiKey)
                + "&signature=" + urlEncode(signature);

            HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(apiBaseUrl + "/v1_1/" + cloudName + "/image/destroy"))
                .timeout(TIMEOUT)
                .header("Content-Type", "application/x-www-form-urlencoded")
                .POST(HttpRequest.BodyPublishers.ofString(form))
                .build();

            try {
                HttpResponse<String> res = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
                int status = res.statusCode();
                if (status >= 200 && status < 300) {
                    String result = parseDestroyResult(res.body());
                    if ("ok".equalsIgnoreCase(result) || "not found".equalsIgnoreCase(result)) {
                        return;
                    }
                    log.warn("Cloudinary destroy for {} returned unexpected result='{}' (attempt {}/{})",
                        storageKey, result, attempt, deleteMaxAttempts);
                } else {
                    log.warn("Cloudinary destroy for {} returned HTTP {} (attempt {}/{})",
                        storageKey, status, attempt, deleteMaxAttempts);
                    if (status >= 400 && status < 500 && status != 429) {
                        // Client/auth errors are not transient; stop retrying
                        return;
                    }
                }
            } catch (InterruptedException ex) {
                Thread.currentThread().interrupt();
                log.warn("Interrupted while deleting Cloudinary cover {}", storageKey);
                return;
            } catch (IOException ex) {
                log.warn("Failed deleting Cloudinary cover {} (attempt {}/{}): {}",
                    storageKey, attempt, deleteMaxAttempts, ex.getMessage());
            }

            if (attempt < deleteMaxAttempts && retryBackoffMs > 0) {
                try {
                    Thread.sleep(retryBackoffMs * attempt);
                } catch (InterruptedException ex) {
                    Thread.currentThread().interrupt();
                    return;
                }
            }
        }
    }

    private String parseDestroyResult(String responseBody) {
        if (responseBody == null || responseBody.isBlank()) {
            return "";
        }
        try {
            return objectMapper.readTree(responseBody).path("result").asString("");
        } catch (RuntimeException ex) {
            return "";
        }
    }

    private String sign(TreeMap<String, String> params) {
        StringBuilder sb = new StringBuilder();
        boolean first = true;
        for (Map.Entry<String, String> entry : params.entrySet()) {
            if (!first) sb.append('&');
            first = false;
            sb.append(entry.getKey()).append('=').append(entry.getValue());
        }
        sb.append(apiSecret);
        try {
            MessageDigest sha1 = MessageDigest.getInstance("SHA-1");
            return HexFormat.of().formatHex(sha1.digest(sb.toString().getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-1 unavailable", ex);
        }
    }

    private byte[] buildMultipartBody(
        String boundary,
        Map<String, String> signedFields,
        String signature,
        byte[] fileBytes,
        String contentType,
        String filename
    ) {
        try (ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            for (Map.Entry<String, String> entry : signedFields.entrySet()) {
                writeTextPart(out, boundary, entry.getKey(), entry.getValue());
            }
            writeTextPart(out, boundary, "api_key", apiKey);
            writeTextPart(out, boundary, "signature", signature);

            out.write(("--" + boundary + "\r\n").getBytes(StandardCharsets.UTF_8));
            out.write(("Content-Disposition: form-data; name=\"file\"; filename=\"" + filename + "\"\r\n")
                .getBytes(StandardCharsets.UTF_8));
            out.write(("Content-Type: " + contentType + "\r\n\r\n").getBytes(StandardCharsets.UTF_8));
            out.write(fileBytes);
            out.write(("\r\n--" + boundary + "--\r\n").getBytes(StandardCharsets.UTF_8));
            return out.toByteArray();
        } catch (IOException ex) {
            throw new IllegalStateException("Failed to build multipart body", ex);
        }
    }

    private void writeTextPart(ByteArrayOutputStream out, String boundary, String name, String value) throws IOException {
        out.write(("--" + boundary + "\r\n").getBytes(StandardCharsets.UTF_8));
        out.write(("Content-Disposition: form-data; name=\"" + name + "\"\r\n\r\n").getBytes(StandardCharsets.UTF_8));
        out.write((value + "\r\n").getBytes(StandardCharsets.UTF_8));
    }

    private String urlEncode(String val) {
        return URLEncoder.encode(val, StandardCharsets.UTF_8);
    }

    private ApiException storageError() {
        return new ApiException(
            HttpStatus.BAD_GATEWAY,
            "STORAGE_ERROR",
            "Không thể lưu ảnh bìa lên kho lưu trữ lúc này. Vui lòng thử lại sau."
        );
    }
}
