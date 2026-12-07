CREATE TABLE feedback_ratings (
    user_id UUID NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    book_id UUID NOT NULL REFERENCES books (id) ON DELETE CASCADE,
    chapter_id UUID,
    score SMALLINT NOT NULL CHECK (score BETWEEN 1 AND 5),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_feedback_rating_target UNIQUE NULLS NOT DISTINCT (user_id, book_id, chapter_id),
    FOREIGN KEY (book_id, chapter_id) REFERENCES chapters (book_id, id) ON DELETE CASCADE
);

CREATE INDEX ix_feedback_ratings_target ON feedback_ratings (book_id, chapter_id) INCLUDE (score);

CREATE TABLE feedback_comments (
    id UUID PRIMARY KEY,
    user_id UUID NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    book_id UUID NOT NULL REFERENCES books (id) ON DELETE CASCADE,
    chapter_id UUID,
    parent_id UUID,
    body VARCHAR(2000) NOT NULL CHECK (LENGTH(BTRIM(body)) > 0),
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    hidden BOOLEAN NOT NULL DEFAULT FALSE,
    UNIQUE (book_id, id),
    FOREIGN KEY (book_id, chapter_id) REFERENCES chapters (book_id, id) ON DELETE CASCADE,
    FOREIGN KEY (book_id, parent_id) REFERENCES feedback_comments (book_id, id) ON DELETE CASCADE
);

CREATE INDEX ix_feedback_comments_target ON feedback_comments (book_id, chapter_id, created_at DESC, id DESC)
    WHERE parent_id IS NULL AND NOT hidden;
CREATE INDEX ix_feedback_comments_parent ON feedback_comments (parent_id, created_at, id) WHERE parent_id IS NOT NULL;
CREATE INDEX ix_feedback_comments_recent ON feedback_comments (created_at DESC, id DESC);
CREATE INDEX ix_feedback_comments_user ON feedback_comments (user_id);

CREATE TABLE feedback_reports (
    comment_id UUID NOT NULL REFERENCES feedback_comments (id) ON DELETE CASCADE,
    user_id UUID NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    reason VARCHAR(500) NOT NULL CHECK (LENGTH(BTRIM(reason)) > 0),
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    resolved_at TIMESTAMPTZ,
    PRIMARY KEY (comment_id, user_id)
);

CREATE INDEX ix_feedback_reports_open_comment ON feedback_reports (comment_id) WHERE resolved_at IS NULL;
CREATE INDEX ix_feedback_reports_created ON feedback_reports (created_at);
CREATE INDEX ix_feedback_reports_user ON feedback_reports (user_id);
CREATE INDEX ix_users_reader_created ON users (created_at) WHERE role = 'reader';
