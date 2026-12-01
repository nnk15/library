package com.library.history;

import jakarta.persistence.Column;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "reading_histories")
public class ReadingHistory {

    @EmbeddedId
    private ReadingHistoryId id;

    @Column(name = "last_chapter_id")
    private UUID lastChapterId;

    @Column(name = "last_read_at", nullable = false)
    private Instant lastReadAt;

    protected ReadingHistory() {
    }

    public ReadingHistory(UUID userId, UUID bookId, UUID lastChapterId) {
        this.id = new ReadingHistoryId(userId, bookId);
        this.lastChapterId = lastChapterId;
        this.lastReadAt = Instant.now();
    }

    @PrePersist
    void onCreate() {
        if (this.lastReadAt == null) this.lastReadAt = Instant.now();
    }

    @PreUpdate
    void onUpdate() {
        this.lastReadAt = Instant.now();
    }

    public void markRead(UUID chapterId, Instant readAt) {
        this.lastChapterId = chapterId;
        this.lastReadAt = readAt != null ? readAt : Instant.now();
    }

    public ReadingHistoryId getId() { return id; }
    public UUID getLastChapterId() { return lastChapterId; }
    public void setLastChapterId(UUID lastChapterId) {
        this.lastChapterId = lastChapterId;
        this.lastReadAt = Instant.now();
    }
    public Instant getLastReadAt() { return lastReadAt; }
    public void setLastReadAt(Instant lastReadAt) { this.lastReadAt = lastReadAt; }
}
