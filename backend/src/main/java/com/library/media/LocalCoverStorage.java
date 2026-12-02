package com.library.media;

import com.library.common.api.ApiException;
import java.io.IOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Optional;
import java.util.UUID;
import java.util.regex.Pattern;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

/**
 * Local filesystem cover storage adapter for development and integration testing.
 * Serves files via /api/v1/media/covers/{uuid}.{jpg|png} through Next.js Thin Proxy.
 */
@Component
@ConditionalOnProperty(name = "app.storage.driver", havingValue = "local", matchIfMissing = true)
public class LocalCoverStorage implements CoverStorage {

    private static final Logger log = LoggerFactory.getLogger(LocalCoverStorage.class);
    public static final Pattern SAFE_FILENAME = Pattern.compile(
        "^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}\\.(jpg|png)$"
    );

    private final Path coversRoot;

    public LocalCoverStorage(@Value("${app.storage.local-dir:../storage/uploads}") String localDir) {
        this.coversRoot = Path.of(localDir).toAbsolutePath().normalize().resolve("covers").normalize();
    }

    @Override
    public StoredCover store(byte[] bytes, String contentType, String extension) {
        String normalizedExt = "png".equals(extension) ? "png" : "jpg";
        String filename = UUID.randomUUID() + "." + normalizedExt;
        Path target = resolveSafePath(filename);

        try {
            Files.createDirectories(coversRoot);
            Path temp = Files.createTempFile(coversRoot, "upload-", ".tmp");
            try {
                Files.write(temp, bytes);
                try {
                    Files.move(temp, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
                } catch (AtomicMoveNotSupportedException ignored) {
                    Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING);
                }
            } catch (IOException ex) {
                Files.deleteIfExists(temp);
                throw ex;
            }
            return new StoredCover(filename, "/api/v1/media/covers/" + filename);
        } catch (IOException ex) {
            log.error("Failed to persist cover file {}", filename, ex);
            throw new ApiException(
                HttpStatus.INTERNAL_SERVER_ERROR,
                "STORAGE_ERROR",
                "Không thể lưu ảnh bìa lúc này. Vui lòng thử lại sau."
            );
        }
    }

    @Override
    public void deleteQuietly(String storageKey) {
        if (storageKey == null || storageKey.isBlank() || !SAFE_FILENAME.matcher(storageKey).matches()) {
            return;
        }
        try {
            Path target = resolveSafePath(storageKey);
            Files.deleteIfExists(target);
        } catch (IOException ex) {
            log.warn("Could not delete old local cover {}: {}", storageKey, ex.getMessage());
        }
    }

    @Override
    public Optional<LoadedCover> loadLocal(String filename) {
        if (filename == null || !SAFE_FILENAME.matcher(filename).matches()) {
            return Optional.empty();
        }
        Path target = resolveSafePath(filename);
        if (!Files.isRegularFile(target)) {
            return Optional.empty();
        }
        try {
            byte[] bytes = Files.readAllBytes(target);
            String contentType = filename.endsWith(".png") ? "image/png" : "image/jpeg";
            return Optional.of(new LoadedCover(bytes, contentType));
        } catch (IOException ex) {
            log.warn("Failed reading local cover {}: {}", filename, ex.getMessage());
            return Optional.empty();
        }
    }

    private Path resolveSafePath(String filename) {
        Path resolved = coversRoot.resolve(filename).normalize();
        if (!resolved.startsWith(coversRoot)) {
            throw new IllegalArgumentException("Invalid cover storage path");
        }
        return resolved;
    }
}
