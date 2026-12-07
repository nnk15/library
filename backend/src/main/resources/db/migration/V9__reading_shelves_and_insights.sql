ALTER TABLE bookmarks ADD COLUMN shelf VARCHAR(20) NOT NULL DEFAULT 'want_to_read';
ALTER TABLE bookmarks ADD CONSTRAINT ck_bookmarks_shelf
    CHECK (shelf IN ('reading', 'want_to_read', 'completed', 'favorite'));
CREATE INDEX ix_bookmarks_shelf ON bookmarks (user_id, shelf, created_at DESC, book_id);

CREATE TABLE reader_chapter_days (
    user_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    read_date DATE NOT NULL,
    chapter_id UUID NOT NULL,
    PRIMARY KEY (user_id, read_date, chapter_id)
);

CREATE TABLE reader_completed_books (
    user_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    goal_year INTEGER NOT NULL,
    book_id UUID NOT NULL,
    PRIMARY KEY (user_id, goal_year, book_id)
);

CREATE TABLE reader_goals (
    user_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    goal_year INTEGER NOT NULL,
    target INTEGER NOT NULL CHECK (target BETWEEN 1 AND 10000),
    PRIMARY KEY (user_id, goal_year)
);
