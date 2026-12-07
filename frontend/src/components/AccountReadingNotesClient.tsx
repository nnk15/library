'use client';

import Link from 'next/link';
import { useEffect, useState, type FormEvent } from 'react';
import { ApiClientError, type PaginationMeta } from '@/lib/api-client';
import {
  chapterHref, deleteReadingNote, HIGHLIGHT_COLORS, listReadingNotes, updateReadingNote,
  type HighlightColor, type ReadingNote,
} from '@/lib/reading-pro-client';
import { AccountShell } from './AccountShell';
import shell from './AdminShell.module.css';
import styles from './AccountReadingNotesClient.module.css';

const timeFormat = new Intl.DateTimeFormat('vi-VN', { dateStyle: 'medium', timeZone: 'Asia/Ho_Chi_Minh' });

export function AccountReadingNotesClient() {
  return <AccountShell>{() => <ReadingNotesList />}</AccountShell>;
}

function ReadingNotesList() {
  const [notes, setNotes] = useState<ReadingNote[]>([]);
  const [page, setPage] = useState(1);
  const [pagination, setPagination] = useState<PaginationMeta | null>(null);
  const [revision, setRevision] = useState(0);
  const [loading, setLoading] = useState(true);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');
  const [notice, setNotice] = useState('');
  const [editor, setEditor] = useState<{ id: string; note: string; color: HighlightColor } | null>(null);

  useEffect(() => {
    let active = true;
    setLoading(true);
    setError('');
    void listReadingNotes(page).then((response) => {
      if (!active) return;
      setNotes(response.data);
      setPagination(response.pagination ?? null);
    }).catch((error: unknown) => {
      if (active) setError(error instanceof ApiClientError ? error.message : 'Không thể tải ghi chú. Vui lòng thử lại.');
    }).finally(() => { if (active) setLoading(false); });
    return () => { active = false; };
  }, [page, revision]);

  async function save(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (!editor || busy) return;
    setBusy(true);
    setError('');
    setNotice('');
    try {
      const updated = await updateReadingNote(editor.id, editor.note, editor.color);
      setNotes((current) => current.map((item) => item.id === updated.id ? updated : item));
      setEditor(null);
      setNotice('Đã cập nhật ghi chú.');
    } catch (error) {
      setError(error instanceof ApiClientError ? error.message : 'Không thể lưu ghi chú.');
    } finally {
      setBusy(false);
    }
  }

  async function remove(id: string) {
    setBusy(true);
    setError('');
    setNotice('');
    try {
      await deleteReadingNote(id);
      if (notes.length === 1 && page > 1) setPage(page - 1);
      else setRevision((current) => current + 1);
      if (editor?.id === id) setEditor(null);
      setNotice('Đã xóa trích dẫn.');
    } catch (error) {
      setError(error instanceof ApiClientError ? error.message : 'Không thể xóa trích dẫn.');
    } finally {
      setBusy(false);
    }
  }

  function turnPage(next: number) {
    setEditor(null);
    setNotice('');
    setPage(next);
  }

  return (
    <section className={shell.card}>
      <h1>Ghi chú đọc sách</h1>
      {notice && <p role="status" className={`${shell.alert} ${shell.alertSuccess}`}>{notice}</p>}
      {error && <div role="alert" className={`${shell.alert} ${shell.alertError}`}>
        {error}<button type="button" className={shell.btnDangerOutline} onClick={() => setRevision((current) => current + 1)}>Tải lại</button>
      </div>}
      {loading && <p role="status">Đang tải ghi chú…</p>}
      {!loading && !notes.length && !error && <p>Chưa có trích dẫn nào. <Link href="/books">Mở một cuốn sách</Link> và bôi đen đoạn văn để lưu.</p>}
      {!loading && notes.length > 0 && (
        <ul className={styles.list}>
          {notes.map((item) => (
            <li key={item.id} className={styles.item}>
              <p className={styles.source}>
                <strong>{item.bookTitle}</strong> · Chương {item.chapterNumber}: {item.chapterTitle}
                {' · '}<time dateTime={item.createdAt}>{timeFormat.format(new Date(item.createdAt))}</time>
              </p>
              <blockquote className={styles.quote} data-color={item.color}>{item.quote}</blockquote>
              {editor?.id === item.id ? (
                <form className={styles.editor} onSubmit={save}>
                  <label>Ghi chú cá nhân<textarea rows={3} value={editor.note} maxLength={2000} onChange={(event) => setEditor({ ...editor, note: event.target.value })} /></label>
                  <label>Màu tô<select value={editor.color} onChange={(event) => setEditor({ ...editor, color: event.target.value as HighlightColor })}>
                    {HIGHLIGHT_COLORS.map((color) => <option key={color.value} value={color.value}>{color.label}</option>)}
                  </select></label>
                  <div className={styles.actions}>
                    <button type="submit" className={shell.btnPrimary} disabled={busy}>Lưu</button>
                    <button type="button" className={shell.btnSecondary} disabled={busy} onClick={() => setEditor(null)}>Hủy</button>
                  </div>
                </form>
              ) : (
                <>
                  {item.note && <p className={styles.annotation}>{item.note}</p>}
                  <div className={styles.actions}>
                    {item.chapterAvailable ? <Link href={`${chapterHref(item.bookSlug, item.chapterSlug)}#note-${item.id}`}>Mở đoạn văn</Link> : <span>Chương hiện không khả dụng</span>}
                    <button type="button" className={shell.btnSecondary} disabled={busy} onClick={() => setEditor({ id: item.id, note: item.note, color: item.color })}>Sửa</button>
                    <button type="button" className={shell.btnDangerOutline} disabled={busy} onClick={() => remove(item.id)}>Xóa</button>
                  </div>
                </>
              )}
            </li>
          ))}
        </ul>
      )}
      {!loading && pagination && pagination.totalPages > 1 && (
        <nav className={styles.pagination} aria-label="Trang ghi chú">
          <button type="button" className={shell.btnSecondary} disabled={busy || !pagination.hasPreviousPage} onClick={() => turnPage(page - 1)}>Trang trước</button>
          <span>Trang {page}/{pagination.totalPages}</span>
          <button type="button" className={shell.btnSecondary} disabled={busy || !pagination.hasNextPage} onClick={() => turnPage(page + 1)}>Trang sau</button>
        </nav>
      )}
    </section>
  );
}
