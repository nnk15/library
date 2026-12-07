package com.library.readingpro;

import com.library.common.api.ApiResponse;
import com.library.readingpro.ReadingProDtos.CreateNoteRequest;
import com.library.readingpro.ReadingProDtos.Note;
import com.library.readingpro.ReadingProDtos.Position;
import com.library.readingpro.ReadingProDtos.UpdateNoteRequest;
import com.library.readingpro.ReadingProDtos.UpdatePositionRequest;
import com.library.security.LibraryUserPrincipal;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@ConditionalOnWebApplication
@RequestMapping("/api/v1/account/reading")
@PreAuthorize("hasRole('READER')")
public class ReadingProController {

    private final ReadingProService service;

    public ReadingProController(ReadingProService service) {
        this.service = service;
    }

    @GetMapping("/progress/{chapterId}")
    public ResponseEntity<ApiResponse<Position>> getPosition(
        @AuthenticationPrincipal LibraryUserPrincipal reader,
        @PathVariable UUID chapterId
    ) {
        return privateResponse(HttpStatus.OK, ApiResponse.of(service.getPosition(reader.getId(), chapterId)));
    }

    @PutMapping("/progress/{chapterId}")
    public ResponseEntity<ApiResponse<Position>> savePosition(
        @AuthenticationPrincipal LibraryUserPrincipal reader,
        @PathVariable UUID chapterId,
        @Valid @RequestBody UpdatePositionRequest request
    ) {
        return privateResponse(HttpStatus.OK, ApiResponse.of(service.savePosition(reader.getId(), chapterId, request)));
    }

    @GetMapping("/notes")
    public ResponseEntity<ApiResponse<List<Note>>> listNotes(
        @AuthenticationPrincipal LibraryUserPrincipal reader,
        @RequestParam(required = false) UUID chapterId,
        @RequestParam(defaultValue = "1") int page,
        @RequestParam(defaultValue = "12") int pageSize
    ) {
        return privateResponse(HttpStatus.OK, service.listNotes(reader.getId(), chapterId, page, pageSize));
    }

    @PostMapping("/notes")
    public ResponseEntity<ApiResponse<Note>> addNote(
        @AuthenticationPrincipal LibraryUserPrincipal reader,
        @Valid @RequestBody CreateNoteRequest request
    ) {
        return privateResponse(HttpStatus.CREATED, ApiResponse.of(service.addNote(reader.getId(), request)));
    }

    @PatchMapping("/notes/{noteId}")
    public ResponseEntity<ApiResponse<Note>> updateNote(
        @AuthenticationPrincipal LibraryUserPrincipal reader,
        @PathVariable UUID noteId,
        @Valid @RequestBody UpdateNoteRequest request
    ) {
        return privateResponse(HttpStatus.OK, ApiResponse.of(service.updateNote(reader.getId(), noteId, request)));
    }

    @DeleteMapping("/notes/{noteId}")
    public ResponseEntity<Void> deleteNote(
        @AuthenticationPrincipal LibraryUserPrincipal reader,
        @PathVariable UUID noteId
    ) {
        service.deleteNote(reader.getId(), noteId);
        return ResponseEntity.noContent().cacheControl(CacheControl.noStore()).build();
    }

    private static <T> ResponseEntity<ApiResponse<T>> privateResponse(HttpStatus status, ApiResponse<T> response) {
        return ResponseEntity.status(status).cacheControl(CacheControl.noStore()).body(response);
    }
}
