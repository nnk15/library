package com.library.category;

import com.library.category.CategoryDtos.PublicCategoryDto;
import com.library.book.PublicCatalogCache;
import com.library.common.api.ApiResponse;
import java.util.List;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@ConditionalOnWebApplication
@RequestMapping("/api/v1/categories")
public class PublicCategoryController {

    private final CategoryService categoryService;
    private final PublicCatalogCache cache;

    public PublicCategoryController(CategoryService categoryService, PublicCatalogCache cache) {
        this.categoryService = categoryService;
        this.cache = cache;
    }

    @GetMapping
    public ResponseEntity<ApiResponse<List<PublicCategoryDto>>> listCategories() {
        return ResponseEntity.ok()
            .cacheControl(CacheControl.noStore())
            .body(ApiResponse.of(cache.categories(categoryService::listPublicCategories)));
    }
}
