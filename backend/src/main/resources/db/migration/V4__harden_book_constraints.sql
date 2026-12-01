-- V4__harden_book_constraints.sql
-- Bổ sung ràng buộc chống slug rỗng trên bảng books (không sửa migration V1 đã áp dụng)

ALTER TABLE books
    ADD CONSTRAINT ck_books_slug_not_blank CHECK (LENGTH(BTRIM(slug)) > 0);
