-- V3__search_and_indexes.sql
-- Extension tìm kiếm tiếng Việt không dấu (pg_trgm) + toàn bộ chỉ mục truy vấn (không trùng PK/UNIQUE)

CREATE EXTENSION IF NOT EXISTS pg_trgm;

-- Users
CREATE INDEX ix_users_role_status ON users (role, status);

-- Categories (unique case-insensitive name)
CREATE UNIQUE INDEX uq_categories_lower_name ON categories (LOWER(name));

-- Books (public latest, featured, search)
CREATE INDEX ix_books_public_latest
    ON books (publish_status, latest_chapter_at DESC NULLS LAST, id ASC);

CREATE INDEX ix_books_public_featured
    ON books (publish_status, is_featured, latest_chapter_at DESC NULLS LAST, id ASC);

CREATE INDEX ix_books_search_trgm
    ON books USING GIN (search_text gin_trgm_ops);

-- Book Categories reverse lookup
CREATE INDEX ix_book_categories_category
    ON book_categories (category_id, book_id);

-- Chapters (public TOC & latest first_published_at)
CREATE INDEX ix_chapters_book_pub_num
    ON chapters (book_id, publish_status, chapter_number ASC);

CREATE INDEX ix_chapters_book_pub_first_pub
    ON chapters (book_id, publish_status, first_published_at DESC);

-- Bookmarks
CREATE INDEX ix_bookmarks_user_created
    ON bookmarks (user_id, created_at DESC, book_id);

CREATE INDEX ix_bookmarks_book
    ON bookmarks (book_id);

-- Reading Histories
CREATE INDEX ix_reading_histories_user_read
    ON reading_histories (user_id, last_read_at DESC, book_id);

CREATE INDEX ix_reading_histories_book_chapter
    ON reading_histories (book_id, last_chapter_id);

-- Rate Limits cleanup index
CREATE INDEX ix_rate_limits_reset_at
    ON rate_limits (reset_at);
