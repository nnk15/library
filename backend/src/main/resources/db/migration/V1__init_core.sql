-- V1__init_core.sql
-- 7 core domain tables with full PostgreSQL 16 integrity constraints (SRS v1.2, Architecture v1.3)

CREATE TABLE users (
    id UUID PRIMARY KEY,
    email VARCHAR(254) NOT NULL UNIQUE,
    password_hash TEXT NOT NULL,
    display_name VARCHAR(100) NOT NULL,
    role VARCHAR(16) NOT NULL DEFAULT 'reader',
    status VARCHAR(16) NOT NULL DEFAULT 'active',
    auth_revision BIGINT NOT NULL DEFAULT 0,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT ck_users_email_normalized CHECK (email = LOWER(BTRIM(email)) AND POSITION('@' IN email) > 1),
    CONSTRAINT ck_users_role CHECK (role IN ('reader', 'admin')),
    CONSTRAINT ck_users_status CHECK (status IN ('active', 'locked')),
    CONSTRAINT ck_users_auth_revision_non_negative CHECK (auth_revision >= 0)
);

CREATE TABLE categories (
    id UUID PRIMARY KEY,
    name VARCHAR(100) NOT NULL,
    slug VARCHAR(120) NOT NULL UNIQUE,
    description TEXT,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT ck_categories_name_not_blank CHECK (LENGTH(BTRIM(name)) > 0),
    CONSTRAINT ck_categories_slug_not_blank CHECK (LENGTH(BTRIM(slug)) > 0)
);

CREATE TABLE books (
    id UUID PRIMARY KEY,
    title VARCHAR(255) NOT NULL,
    slug VARCHAR(280) NOT NULL UNIQUE,
    author_name VARCHAR(150) NOT NULL DEFAULT 'Khuyết danh',
    language VARCHAR(2) NOT NULL,
    description TEXT NOT NULL,
    cover_image_url TEXT,
    cover_storage_key TEXT,
    source_note TEXT,
    license_info TEXT,
    reading_status VARCHAR(16) NOT NULL DEFAULT 'ongoing',
    publish_status VARCHAR(16) NOT NULL DEFAULT 'draft',
    is_featured BOOLEAN NOT NULL DEFAULT FALSE,
    latest_chapter_at TIMESTAMPTZ,
    search_text TEXT NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT ck_books_title_not_blank CHECK (LENGTH(BTRIM(title)) > 0),
    CONSTRAINT ck_books_language CHECK (language IN ('vi', 'en')),
    CONSTRAINT ck_books_reading_status CHECK (reading_status IN ('ongoing', 'completed', 'hiatus')),
    CONSTRAINT ck_books_publish_status CHECK (publish_status IN ('draft', 'published', 'hidden'))
);

CREATE TABLE book_categories (
    book_id UUID NOT NULL REFERENCES books (id) ON DELETE CASCADE,
    category_id UUID NOT NULL REFERENCES categories (id) ON DELETE RESTRICT,
    PRIMARY KEY (book_id, category_id)
);

CREATE TABLE chapters (
    id UUID PRIMARY KEY,
    book_id UUID NOT NULL REFERENCES books (id) ON DELETE CASCADE,
    chapter_number INTEGER NOT NULL,
    chapter_slug VARCHAR(280) NOT NULL,
    title VARCHAR(255) NOT NULL,
    content TEXT NOT NULL,
    publish_status VARCHAR(16) NOT NULL DEFAULT 'draft',
    first_published_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT ck_chapters_number_positive CHECK (chapter_number > 0),
    CONSTRAINT ck_chapters_publish_status CHECK (publish_status IN ('draft', 'published', 'hidden')),
    CONSTRAINT ck_chapters_published_valid CHECK (
        publish_status <> 'published'
        OR (LENGTH(BTRIM(content)) > 0 AND first_published_at IS NOT NULL)
    ),
    CONSTRAINT uq_chapter_book_id UNIQUE (book_id, id),
    CONSTRAINT uq_chapter_book_number UNIQUE (book_id, chapter_number),
    CONSTRAINT uq_chapter_book_slug UNIQUE (book_id, chapter_slug)
);

CREATE TABLE bookmarks (
    user_id UUID NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    book_id UUID NOT NULL REFERENCES books (id) ON DELETE CASCADE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    PRIMARY KEY (user_id, book_id)
);

CREATE TABLE reading_histories (
    user_id UUID NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    book_id UUID NOT NULL REFERENCES books (id) ON DELETE CASCADE,
    last_chapter_id UUID,
    last_read_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    PRIMARY KEY (user_id, book_id),
    CONSTRAINT fk_history_chapter
        FOREIGN KEY (book_id, last_chapter_id)
        REFERENCES chapters (book_id, id)
        ON DELETE SET NULL (last_chapter_id)
);
