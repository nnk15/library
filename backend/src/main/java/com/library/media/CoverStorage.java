package com.library.media;

import java.util.Optional;

/**
 * Storage abstraction for uploaded book covers (Local filesystem in Dev, Cloudinary in Staging/Prod).
 */
public interface CoverStorage {

    record StoredCover(String storageKey, String publicUrl) {
    }

    record LoadedCover(byte[] bytes, String contentType) {
    }

    StoredCover store(byte[] bytes, String contentType, String extension);

    void deleteQuietly(String storageKey);

    default Optional<LoadedCover> loadLocal(String filename) {
        return Optional.empty();
    }
}
