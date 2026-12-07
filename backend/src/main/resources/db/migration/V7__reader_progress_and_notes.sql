CREATE TABLE chapter_reading_positions (
    user_id UUID NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    chapter_id UUID NOT NULL REFERENCES chapters (id) ON DELETE CASCADE,
    percentage NUMERIC(4, 1) NOT NULL CHECK (percentage BETWEEN 0 AND 100),
    PRIMARY KEY (user_id, chapter_id)
);

CREATE INDEX idx_chapter_reading_positions_chapter ON chapter_reading_positions (chapter_id);

CREATE TABLE reading_notes (
    id UUID PRIMARY KEY,
    user_id UUID NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    chapter_id UUID NOT NULL REFERENCES chapters (id) ON DELETE CASCADE,
    start_offset INTEGER NOT NULL CHECK (start_offset >= 0),
    end_offset INTEGER NOT NULL CHECK (end_offset > start_offset),
    quote TEXT NOT NULL CHECK (length(quote) BETWEEN 1 AND 1000),
    note TEXT NOT NULL CHECK (length(note) <= 2000),
    color VARCHAR(6) NOT NULL CHECK (color IN ('yellow', 'green', 'pink')),
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_reading_notes_user_recent ON reading_notes (user_id, created_at DESC, id DESC);
CREATE INDEX idx_reading_notes_chapter ON reading_notes (chapter_id, user_id);
