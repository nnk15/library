package com.library.category;

import com.library.category.CategoryDtos.AdminCategoryDto;
import com.library.category.CategoryDtos.CreateCategoryRequest;
import com.library.category.CategoryDtos.PublicCategoryDto;
import com.library.category.CategoryDtos.UpdateCategoryRequest;
import com.library.common.TextNormalizer;
import com.library.common.api.ApiException;
import java.text.Normalizer;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Pattern;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CategoryService {

    private static final int MAX_NAME_LENGTH = 100;
    private static final int MAX_SLUG_LENGTH = 120;
    private static final int MAX_DESCRIPTION_LENGTH = 1000;
    private static final Pattern VALID_SLUG = Pattern.compile("^[a-z0-9]+(?:-[a-z0-9]+)*$");

    private final CategoryRepository categoryRepository;

    public CategoryService(CategoryRepository categoryRepository) {
        this.categoryRepository = categoryRepository;
    }

    @Transactional(readOnly = true)
    public List<PublicCategoryDto> listPublicCategories() {
        return categoryRepository.findAllPublicWithCounts().stream()
            .map(PublicCategoryDto::from)
            .toList();
    }

    @Transactional(readOnly = true)
    public List<AdminCategoryDto> listAdminCategories() {
        return categoryRepository.findAllAdminWithCounts().stream()
            .map(AdminCategoryDto::from)
            .toList();
    }

    @Transactional(readOnly = true)
    public AdminCategoryDto getAdminCategory(UUID id) {
        Category category = categoryRepository.findById(id)
            .orElseThrow(this::notFound);
        long bookCount = categoryRepository.countLinkedBooks(id);
        return AdminCategoryDto.from(category, bookCount);
    }

    @Transactional
    public AdminCategoryDto createCategory(CreateCategoryRequest request) {
        String name = normalizeRequiredName(request.name());
        String description = normalizeOptionalDescription(request.description());
        String rawSlug = request.slug() == null ? "" : request.slug().trim();

        Map<String, List<String>> errors = new LinkedHashMap<>();
        validateNameAndDescription(name, description, errors);

        String resolvedSlug;
        if (rawSlug.isEmpty()) {
            String baseSlug = TextNormalizer.toSlug(name);
            if (baseSlug.isEmpty()) {
                errors.put("slug", List.of("Không thể tự tạo slug từ tên thể loại này. Vui lòng nhập slug hợp lệ."));
                resolvedSlug = "";
            } else {
                resolvedSlug = generateUniqueSlug(baseSlug);
            }
        } else {
            resolvedSlug = rawSlug.toLowerCase(Locale.ROOT);
            validateExplicitSlug(resolvedSlug, errors);
        }

        if (!errors.isEmpty()) {
            throw new ApiException(HttpStatus.UNPROCESSABLE_CONTENT, "VALIDATION_ERROR", "Dữ liệu thể loại không hợp lệ.", errors);
        }

        if (categoryRepository.existsByNameIgnoreCase(name)) {
            throw new ApiException(
                HttpStatus.CONFLICT,
                "CATEGORY_NAME_CONFLICT",
                "Tên thể loại đã tồn tại.",
                Map.of("name", List.of("Tên thể loại đã tồn tại."))
            );
        }

        if (categoryRepository.existsBySlug(resolvedSlug)) {
            throw new ApiException(
                HttpStatus.CONFLICT,
                "CATEGORY_SLUG_CONFLICT",
                "Slug thể loại đã tồn tại.",
                Map.of("slug", List.of("Slug thể loại đã tồn tại."))
            );
        }

        Category category = new Category(null, name, resolvedSlug, description);
        try {
            Category saved = categoryRepository.saveAndFlush(category);
            return AdminCategoryDto.from(saved, 0L);
        } catch (DataIntegrityViolationException ex) {
            throw translateConflict(ex);
        }
    }

    @Transactional
    public AdminCategoryDto updateCategory(UUID id, UpdateCategoryRequest request) {
        Category category = categoryRepository.findByIdForUpdate(id)
            .orElseThrow(this::notFound);

        String name = normalizeRequiredName(request.name());
        String description = normalizeOptionalDescription(request.description());
        String rawSlug = request.slug() == null ? "" : request.slug().trim();

        Map<String, List<String>> errors = new LinkedHashMap<>();
        validateNameAndDescription(name, description, errors);

        // §2.3.1: Keep existing slug stable when updating name unless Admin explicitly supplies a new slug
        String targetSlug = rawSlug.isEmpty() ? category.getSlug() : rawSlug.toLowerCase(Locale.ROOT);
        if (!rawSlug.isEmpty()) {
            validateExplicitSlug(targetSlug, errors);
        }

        if (!errors.isEmpty()) {
            throw new ApiException(HttpStatus.UNPROCESSABLE_CONTENT, "VALIDATION_ERROR", "Dữ liệu thể loại không hợp lệ.", errors);
        }

        if (categoryRepository.existsByNameIgnoreCaseAndIdNot(name, id)) {
            throw new ApiException(
                HttpStatus.CONFLICT,
                "CATEGORY_NAME_CONFLICT",
                "Tên thể loại đã tồn tại.",
                Map.of("name", List.of("Tên thể loại đã tồn tại."))
            );
        }

        if (!targetSlug.equals(category.getSlug()) && categoryRepository.existsBySlugAndIdNot(targetSlug, id)) {
            throw new ApiException(
                HttpStatus.CONFLICT,
                "CATEGORY_SLUG_CONFLICT",
                "Slug thể loại đã tồn tại.",
                Map.of("slug", List.of("Slug thể loại đã tồn tại."))
            );
        }

        category.setName(name);
        category.setSlug(targetSlug);
        category.setDescription(description);

        try {
            Category saved = categoryRepository.saveAndFlush(category);
            long bookCount = categoryRepository.countLinkedBooks(id);
            return AdminCategoryDto.from(saved, bookCount);
        } catch (DataIntegrityViolationException ex) {
            throw translateConflict(ex);
        }
    }

    /**
     * BR-15 / EX-15: Blocks deleting a category that still has linked books (Draft, Published, or Hidden).
     * Acquires a PESSIMISTIC_WRITE lock on the category row and also guards against ON DELETE RESTRICT race.
     */
    @Transactional
    public void deleteCategory(UUID id) {
        Category category = categoryRepository.findByIdForUpdate(id)
            .orElseThrow(this::notFound);

        long linkedBooks = categoryRepository.countLinkedBooks(id);
        if (linkedBooks > 0) {
            throw categoryInUse();
        }

        try {
            categoryRepository.delete(category);
            categoryRepository.flush();
        } catch (DataIntegrityViolationException ex) {
            throw categoryInUse();
        }
    }

    private String generateUniqueSlug(String rawBase) {
        String base = rawBase.length() > MAX_SLUG_LENGTH ? rawBase.substring(0, MAX_SLUG_LENGTH).replaceAll("-+$", "") : rawBase;
        if (!categoryRepository.existsBySlug(base)) {
            return base;
        }
        for (int suffix = 2; suffix < 10_000; suffix++) {
            String suffixStr = "-" + suffix;
            int maxBaseLen = MAX_SLUG_LENGTH - suffixStr.length();
            String truncated = base.length() > maxBaseLen ? base.substring(0, maxBaseLen).replaceAll("-+$", "") : base;
            String candidate = truncated + suffixStr;
            if (!categoryRepository.existsBySlug(candidate)) {
                return candidate;
            }
        }
        throw new ApiException(HttpStatus.CONFLICT, "CATEGORY_SLUG_CONFLICT", "Không thể tạo slug duy nhất cho thể loại này.");
    }

    private void validateNameAndDescription(String name, String description, Map<String, List<String>> errors) {
        if (name.isEmpty() || name.length() > MAX_NAME_LENGTH) {
            errors.put("name", List.of("Tên thể loại phải từ 1 đến 100 ký tự."));
        }
        if (description != null && description.length() > MAX_DESCRIPTION_LENGTH) {
            errors.put("description", List.of("Mô tả tối đa 1000 ký tự."));
        }
    }

    private void validateExplicitSlug(String slug, Map<String, List<String>> errors) {
        if (slug.length() > MAX_SLUG_LENGTH || !VALID_SLUG.matcher(slug).matches()) {
            errors.put("slug", List.of("Slug chỉ gồm chữ thường không dấu, số và dấu gạch ngang (-), tối đa 120 ký tự."));
        }
    }

    private String normalizeRequiredName(String raw) {
        if (raw == null) {
            return "";
        }
        return Normalizer.normalize(raw.trim(), Normalizer.Form.NFC);
    }

    private String normalizeOptionalDescription(String raw) {
        if (raw == null) {
            return null;
        }
        String trimmed = Normalizer.normalize(raw.trim(), Normalizer.Form.NFC);
        return trimmed.isEmpty() ? null : trimmed;
    }

    private ApiException notFound() {
        return new ApiException(HttpStatus.NOT_FOUND, "RESOURCE_NOT_FOUND", "Không tìm thấy thể loại yêu cầu.");
    }

    private ApiException categoryInUse() {
        return new ApiException(
            HttpStatus.CONFLICT,
            "CATEGORY_IN_USE",
            "Không thể xóa thể loại đang có sách liên kết."
        );
    }

    private ApiException translateConflict(DataIntegrityViolationException ex) {
        String msg = ex.getMostSpecificCause() != null ? ex.getMostSpecificCause().getMessage() : "";
        if (msg != null && msg.contains("uq_categories_lower_name")) {
            return new ApiException(
                HttpStatus.CONFLICT,
                "CATEGORY_NAME_CONFLICT",
                "Tên thể loại đã tồn tại.",
                Map.of("name", List.of("Tên thể loại đã tồn tại."))
            );
        }
        return new ApiException(
            HttpStatus.CONFLICT,
            "CATEGORY_SLUG_CONFLICT",
            "Tên hoặc slug thể loại đã tồn tại."
        );
    }
}
