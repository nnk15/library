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
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

@Service
public class CategoryService {

    private static final int MAX_NAME_LENGTH = 100;
    private static final int MAX_SLUG_LENGTH = 120;
    private static final int MAX_DESCRIPTION_LENGTH = 1000;
    private static final int MAX_AUTO_SLUG_RETRIES = 15;
    private static final Pattern VALID_SLUG = Pattern.compile("^[a-z0-9]+(?:-[a-z0-9]+)*$");

    private final CategoryRepository categoryRepository;
    private final TransactionTemplate requiresNewTx;

    public CategoryService(
        CategoryRepository categoryRepository,
        PlatformTransactionManager transactionManager
    ) {
        this.categoryRepository = categoryRepository;
        this.requiresNewTx = new TransactionTemplate(transactionManager);
        this.requiresNewTx.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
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

    /**
     * Intentionally non-transactional at outer boundary so concurrent auto-slug collisions
     * can safely retry with the next suffix in a clean REQUIRES_NEW PostgreSQL transaction.
     */
    public AdminCategoryDto createCategory(CreateCategoryRequest request) {
        String name = normalizeRequiredName(request.name());
        String description = normalizeOptionalDescription(request.description());
        String rawSlug = request.slug() == null ? "" : Normalizer.normalize(request.slug().trim(), Normalizer.Form.NFC);

        Map<String, List<String>> errors = new LinkedHashMap<>();
        validateName(name, errors);
        validateDescription(description, errors);

        boolean autoSlug = rawSlug.isEmpty();
        String baseOrExplicitSlug;
        if (autoSlug) {
            baseOrExplicitSlug = TextNormalizer.toSlug(name);
            if (baseOrExplicitSlug.isEmpty()) {
                errors.put("slug", List.of("Không thể tự tạo slug từ tên thể loại này. Vui lòng nhập slug hợp lệ."));
            }
        } else {
            baseOrExplicitSlug = rawSlug.toLowerCase(Locale.ROOT);
            validateExplicitSlug(baseOrExplicitSlug, errors);
        }

        if (!errors.isEmpty()) {
            throw new ApiException(HttpStatus.UNPROCESSABLE_CONTENT, "VALIDATION_ERROR", "Dữ liệu thể loại không hợp lệ.", errors);
        }

        if (!autoSlug) {
            return createSingleAttempt(name, baseOrExplicitSlug, description, false);
        }

        for (int attempt = 0; attempt < MAX_AUTO_SLUG_RETRIES; attempt++) {
            try {
                return createSingleAttempt(name, baseOrExplicitSlug, description, true);
            } catch (AutoSlugCollisionException ignored) {
                // Another concurrent request claimed this slug suffix; retry in a fresh transaction
            }
        }
        throw new ApiException(
            HttpStatus.CONFLICT,
            "CATEGORY_SLUG_CONFLICT",
            "Không thể tạo slug duy nhất cho thể loại này. Vui lòng thử lại."
        );
    }

    @Transactional
    public AdminCategoryDto updateCategory(UUID id, UpdateCategoryRequest request) {
        Category category = categoryRepository.findByIdForUpdate(id)
            .orElseThrow(this::notFound);

        Map<String, List<String>> errors = new LinkedHashMap<>();

        String targetName = category.getName();
        if (request.isNamePresent()) {
            targetName = normalizeRequiredName(request.getName());
            validateName(targetName, errors);
        }

        // §2.3.1: Keep existing slug stable unless Admin explicitly supplies a non-blank slug
        String targetSlug = category.getSlug();
        if (request.isSlugPresent()) {
            String rawSlug = request.getSlug() == null
                ? ""
                : Normalizer.normalize(request.getSlug().trim(), Normalizer.Form.NFC);
            if (!rawSlug.isEmpty()) {
                targetSlug = rawSlug.toLowerCase(Locale.ROOT);
                validateExplicitSlug(targetSlug, errors);
            }
        }

        String targetDescription = category.getDescription();
        if (request.isDescriptionPresent()) {
            targetDescription = normalizeOptionalDescription(request.getDescription());
            validateDescription(targetDescription, errors);
        }

        if (!errors.isEmpty()) {
            throw new ApiException(HttpStatus.UNPROCESSABLE_CONTENT, "VALIDATION_ERROR", "Dữ liệu thể loại không hợp lệ.", errors);
        }

        if (request.isNamePresent() && categoryRepository.existsByNameIgnoreCaseAndIdNot(targetName, id)) {
            throw nameConflict();
        }

        if (!targetSlug.equals(category.getSlug()) && categoryRepository.existsBySlugAndIdNot(targetSlug, id)) {
            throw slugConflict();
        }

        category.setName(targetName);
        category.setSlug(targetSlug);
        category.setDescription(targetDescription);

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

    private AdminCategoryDto createSingleAttempt(
        String name,
        String baseOrExplicitSlug,
        String description,
        boolean autoSlug
    ) {
        try {
            AdminCategoryDto created = requiresNewTx.execute(status -> {
                if (categoryRepository.existsByNameIgnoreCase(name)) {
                    throw nameConflict();
                }

                String resolvedSlug = autoSlug
                    ? generateUniqueSlug(baseOrExplicitSlug)
                    : baseOrExplicitSlug;

                if (!autoSlug && categoryRepository.existsBySlug(resolvedSlug)) {
                    throw slugConflict();
                }

                Category category = new Category(null, name, resolvedSlug, description);
                Category saved = categoryRepository.saveAndFlush(category);
                return AdminCategoryDto.from(saved, 0L);
            });
            if (created == null) {
                throw new IllegalStateException("Category creation transaction returned null");
            }
            return created;
        } catch (DataIntegrityViolationException ex) {
            if (isNameConflict(ex)) {
                throw nameConflict();
            }
            if (autoSlug && isSlugConflict(ex)) {
                throw new AutoSlugCollisionException();
            }
            throw translateConflict(ex);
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

    private void validateName(String name, Map<String, List<String>> errors) {
        if (name.isEmpty() || name.length() > MAX_NAME_LENGTH) {
            errors.put("name", List.of("Tên thể loại phải từ 1 đến 100 ký tự."));
        }
    }

    private void validateDescription(String description, Map<String, List<String>> errors) {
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

    private ApiException nameConflict() {
        return new ApiException(
            HttpStatus.CONFLICT,
            "CATEGORY_NAME_CONFLICT",
            "Tên thể loại đã tồn tại.",
            Map.of("name", List.of("Tên thể loại đã tồn tại."))
        );
    }

    private ApiException slugConflict() {
        return new ApiException(
            HttpStatus.CONFLICT,
            "CATEGORY_SLUG_CONFLICT",
            "Slug thể loại đã tồn tại.",
            Map.of("slug", List.of("Slug thể loại đã tồn tại."))
        );
    }

    private ApiException categoryInUse() {
        return new ApiException(
            HttpStatus.CONFLICT,
            "CATEGORY_IN_USE",
            "Không thể xóa thể loại đang có sách liên kết."
        );
    }

    private boolean isNameConflict(DataIntegrityViolationException ex) {
        String msg = ex.getMostSpecificCause() != null ? ex.getMostSpecificCause().getMessage() : "";
        return msg != null && msg.contains("uq_categories_lower_name");
    }

    private boolean isSlugConflict(DataIntegrityViolationException ex) {
        String msg = ex.getMostSpecificCause() != null ? ex.getMostSpecificCause().getMessage() : "";
        return msg != null && (msg.contains("categories_slug_key") || msg.contains("(slug)"));
    }

    private ApiException translateConflict(DataIntegrityViolationException ex) {
        if (isNameConflict(ex)) {
            return nameConflict();
        }
        if (isSlugConflict(ex)) {
            return slugConflict();
        }
        return new ApiException(
            HttpStatus.CONFLICT,
            "CATEGORY_SLUG_CONFLICT",
            "Tên hoặc slug thể loại đã tồn tại."
        );
    }

    private static final class AutoSlugCollisionException extends RuntimeException {
    }
}
