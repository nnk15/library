CREATE TABLE book_daily_views (
    book_id UUID NOT NULL REFERENCES books (id) ON DELETE CASCADE,
    view_date DATE NOT NULL,
    view_count BIGINT NOT NULL CHECK (view_count > 0),
    PRIMARY KEY (book_id, view_date)
);

CREATE INDEX ix_book_daily_views_date_book ON book_daily_views (view_date, book_id);
