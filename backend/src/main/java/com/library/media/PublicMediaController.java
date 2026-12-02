package com.library.media;

import com.library.common.api.ApiException;
import java.util.concurrent.TimeUnit;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Serves sanitized uploaded covers stored on the local filesystem (Dev / Local Docker).
 * Files are immutable UUID-named re-encoded JPEG/PNG bitmaps served with nosniff.
 */
@RestController
@ConditionalOnWebApplication
@RequestMapping("/api/v1/media/covers")
public class PublicMediaController {

    private final CoverStorage coverStorage;

    public PublicMediaController(CoverStorage coverStorage) {
        this.coverStorage = coverStorage;
    }

    @GetMapping("/{filename}")
    public ResponseEntity<byte[]> getLocalCover(@PathVariable("filename") String filename) {
        CoverStorage.LoadedCover loaded = coverStorage.loadLocal(filename)
            .orElseThrow(() -> new ApiException(
                HttpStatus.NOT_FOUND,
                "MEDIA_NOT_FOUND",
                "Không tìm thấy ảnh bìa yêu cầu."
            ));

        return ResponseEntity.ok()
            .contentType(MediaType.parseMediaType(loaded.contentType()))
            .header("X-Content-Type-Options", "nosniff")
            .cacheControl(CacheControl.maxAge(365, TimeUnit.DAYS).cachePublic().immutable())
            .body(loaded.bytes());
    }
}
