package com.library.book;

import com.library.book.BookDtos.AdminBookDetailDto;
import com.library.book.BookDtos.CreateBookRequest;
import com.library.book.BookDtos.UpdateBookStatusRequest;
import com.library.chapter.ChapterDtos.CreateChapterRequest;
import com.library.chapter.ChapterDtos.UpdateChapterStatusRequest;
import com.library.chapter.ChapterService;
import com.library.common.api.ApiException;
import com.library.common.api.ApiResponse;
import jakarta.validation.Valid;
import java.io.IOException;
import java.util.List;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@ConditionalOnWebApplication
@RequestMapping("/api/v1/admin/books/import")
@PreAuthorize("hasRole('ADMIN')")
public class AdminBookImportController {
    private final BookService books;
    private final ChapterService chapters;

    public AdminBookImportController(BookService books, ChapterService chapters) {
        this.books = books;
        this.chapters = chapters;
    }

    @PostMapping(value = "/preview", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<ApiResponse<List<PreviewChapter>>> preview(@RequestPart("file") MultipartFile file) {
        List<PreviewChapter> items = parse(file).stream().map(chapter -> {
            String content = chapter.content();
            int length = content.codePointCount(0, content.length());
            int end = content.offsetByCodePoints(0, Math.min(400, length));
            return new PreviewChapter(chapter.number(), chapter.title(), length, content.substring(0, end));
        }).toList();
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(ApiResponse.of(items));
    }

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<ApiResponse<AdminBookDetailDto>> create(
        @RequestPart("file") MultipartFile file,
        @Valid @RequestPart("book") CreateBookRequest request,
        @RequestParam(name = "publish", defaultValue = "false") boolean publish
    ) {
        List<DocumentImportParser.Chapter> parsed = parse(file);
        AdminBookDetailDto result = books.createBook(request, bookId -> {
            for (DocumentImportParser.Chapter chapter : parsed) {
                var saved = chapters.createChapter(bookId, new CreateChapterRequest(
                    chapter.number(), chapter.title(), null, chapter.content()
                ));
                if (publish) chapters.updateChapterStatus(bookId, saved.id(), new UpdateChapterStatusRequest("published"));
            }
            if (publish) books.updatePublishStatus(bookId, new UpdateBookStatusRequest("published"));
        });
        return ResponseEntity.status(HttpStatus.CREATED).cacheControl(CacheControl.noStore()).body(ApiResponse.of(result));
    }

    private List<DocumentImportParser.Chapter> parse(MultipartFile file) {
        try {
            return DocumentImportParser.parse(file.getOriginalFilename(), file.getBytes());
        } catch (IOException error) {
            throw new ApiException(HttpStatus.UNPROCESSABLE_CONTENT, "IMPORT_INVALID", "Không đọc được tài liệu tải lên.");
        }
    }

    public record PreviewChapter(int number, String title, int characters, String excerpt) {}
}
