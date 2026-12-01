package com.library.book;

import com.library.category.Category;
import com.library.common.TextNormalizer;
import com.library.common.enums.BookLanguage;
import com.library.common.enums.PublishStatus;
import com.library.common.enums.ReadingStatus;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.JoinTable;
import jakarta.persistence.ManyToMany;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.UUID;

@Entity
@Table(name = "books")
public class Book {

    @Id
    private UUID id;

    @Column(nullable = false, length = 255)
    private String title;

    @Column(nullable = false, unique = true, length = 280)
    private String slug;

    @Column(name = "author_name", nullable = false, length = 150)
    private String authorName = "Khuyết danh";

    @Column(nullable = false, length = 2)
    private BookLanguage language;

    @Column(nullable = false, columnDefinition = "text")
    private String description;

    @Column(name = "cover_image_url", columnDefinition = "text")
    private String coverImageUrl;

    @Column(name = "cover_storage_key", columnDefinition = "text")
    private String coverStorageKey;

    @Column(name = "source_note", columnDefinition = "text")
    private String sourceNote;

    @Column(name = "license_info", columnDefinition = "text")
    private String licenseInfo;

    @Column(name = "reading_status", nullable = false, length = 16)
    private ReadingStatus readingStatus = ReadingStatus.ONGOING;

    @Column(name = "publish_status", nullable = false, length = 16)
    private PublishStatus publishStatus = PublishStatus.DRAFT;

    @Column(name = "is_featured", nullable = false)
    private boolean featured = false;

    @Column(name = "latest_chapter_at")
    private Instant latestChapterAt;

    @Column(name = "search_text", nullable = false, columnDefinition = "text")
    private String searchText;

    @ManyToMany(fetch = FetchType.LAZY)
    @JoinTable(
        name = "book_categories",
        joinColumns = @JoinColumn(name = "book_id"),
        inverseJoinColumns = @JoinColumn(name = "category_id")
    )
    private Set<Category> categories = new LinkedHashSet<>();

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected Book() {
    }

    public Book(UUID id, String title, String slug, String authorName, BookLanguage language, String description) {
        this.id = id != null ? id : UUID.randomUUID();
        this.title = title;
        this.slug = slug;
        this.authorName = (authorName == null || authorName.isBlank()) ? "Khuyết danh" : authorName.trim();
        this.language = language;
        this.description = description;
        refreshSearchText();
    }

    public void refreshSearchText() {
        this.searchText = TextNormalizer.normalizeSearch(
            (this.title != null ? this.title : "") + " " + (this.authorName != null ? this.authorName : "")
        );
    }

    @PrePersist
    void onCreate() {
        if (this.id == null) this.id = UUID.randomUUID();
        if (this.slug == null || this.slug.isBlank()) {
            throw new IllegalStateException("Book slug must not be blank");
        }
        if (this.authorName == null || this.authorName.isBlank()) this.authorName = "Khuyết danh";
        refreshSearchText();
        Instant now = Instant.now();
        if (this.createdAt == null) this.createdAt = now;
        this.updatedAt = now;
    }

    @PreUpdate
    void onUpdate() {
        if (this.slug == null || this.slug.isBlank()) {
            throw new IllegalStateException("Book slug must not be blank");
        }
        if (this.authorName == null || this.authorName.isBlank()) this.authorName = "Khuyết danh";
        refreshSearchText();
        this.updatedAt = Instant.now();
    }

    public UUID getId() { return id; }
    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; refreshSearchText(); }
    public String getSlug() { return slug; }
    public void setSlug(String slug) { this.slug = slug; }
    public String getAuthorName() { return authorName; }
    public void setAuthorName(String authorName) {
        this.authorName = (authorName == null || authorName.isBlank()) ? "Khuyết danh" : authorName.trim();
        refreshSearchText();
    }
    public BookLanguage getLanguage() { return language; }
    public void setLanguage(BookLanguage language) { this.language = language; }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
    public String getCoverImageUrl() { return coverImageUrl; }
    public void setCoverImageUrl(String coverImageUrl) { this.coverImageUrl = coverImageUrl; }
    public String getCoverStorageKey() { return coverStorageKey; }
    public void setCoverStorageKey(String coverStorageKey) { this.coverStorageKey = coverStorageKey; }
    public String getSourceNote() { return sourceNote; }
    public void setSourceNote(String sourceNote) { this.sourceNote = sourceNote; }
    public String getLicenseInfo() { return licenseInfo; }
    public void setLicenseInfo(String licenseInfo) { this.licenseInfo = licenseInfo; }
    public ReadingStatus getReadingStatus() { return readingStatus; }
    public void setReadingStatus(ReadingStatus readingStatus) { this.readingStatus = readingStatus; }
    public PublishStatus getPublishStatus() { return publishStatus; }
    public void setPublishStatus(PublishStatus publishStatus) { this.publishStatus = publishStatus; }
    public boolean isFeatured() { return featured; }
    public void setFeatured(boolean featured) { this.featured = featured; }
    public Instant getLatestChapterAt() { return latestChapterAt; }
    public void setLatestChapterAt(Instant latestChapterAt) { this.latestChapterAt = latestChapterAt; }
    public String getSearchText() { return searchText; }
    public Set<Category> getCategories() { return categories; }
    public void setCategories(Set<Category> categories) { this.categories = categories; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
}
