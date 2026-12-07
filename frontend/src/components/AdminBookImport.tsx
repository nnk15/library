'use client';

import { useRouter } from 'next/navigation';
import { useEffect, useState, type FormEvent } from 'react';
import { ApiClientError } from '@/lib/api-client';
import { apiMutate } from '@/lib/auth-client';
import { listAdminCategories, type AdminCategoryDto } from '@/lib/category-client';
import { AdminShell } from './AdminShell';
import styles from './AdminShell.module.css';
import importStyles from './AdminBookImport.module.css';

interface PreviewChapter {
  number: number;
  title: string;
  characters: number;
  excerpt: string;
}

function ImportForm() {
  const router = useRouter();
  const [file, setFile] = useState<File | null>(null);
  const [preview, setPreview] = useState<PreviewChapter[]>([]);
  const [categories, setCategories] = useState<AdminCategoryDto[]>([]);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');

  useEffect(() => {
    let active = true;
    listAdminCategories()
      .then(items => { if (active) setCategories(items); })
      .catch(() => { if (active) setError('Không thể tải thể loại.'); });
    return () => { active = false; };
  }, []);

  async function previewFile() {
    if (!file) return;
    setBusy(true);
    setError('');
    setPreview([]);
    const request = new FormData();
    request.set('file', file);
    try {
      setPreview(await apiMutate<PreviewChapter[]>('/api/v1/admin/books/import/preview', { body: request }));
    } catch (err) {
      setError(err instanceof ApiClientError ? err.message : 'Không thể đọc tệp.');
    } finally {
      setBusy(false);
    }
  }

  async function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (!file || preview.length === 0) return;
    const fields = new FormData(event.currentTarget);
    const categoryIds = fields.getAll('category');
    if (!categoryIds.length) {
      setError('Chọn ít nhất một thể loại.');
      return;
    }
    const request = new FormData();
    request.set('file', file);
    request.set('publish', fields.has('publish') ? 'true' : 'false');
    request.set('book', new Blob([JSON.stringify({
      title: fields.get('title'),
      authorName: fields.get('authorName'),
      language: fields.get('language'),
      description: fields.get('description'),
      sourceNote: fields.get('sourceNote'),
      categoryIds,
    })], { type: 'application/json' }));
    setBusy(true);
    setError('');
    try {
      const book = await apiMutate<{ id: string }>('/api/v1/admin/books/import', { body: request });
      router.push(`/admin/books/${encodeURIComponent(book.id)}/edit`);
    } catch (err) {
      setError(err instanceof ApiClientError ? err.message : 'Không thể nhập sách.');
      setBusy(false);
    }
  }

  return (
    <section className={styles.card}>
      <h1>Nhập sách từ tệp</h1>
      <p>Chọn tệp EPUB, DOCX hoặc TXT mã hóa UTF-8, tối đa 2 MiB.</p>
      <form onSubmit={submit} className={importStyles.form}>
        <label>
          Tệp sách
          <input type="file" accept=".epub,.docx,.txt" disabled={busy} onChange={event => {
            const next = event.target.files?.[0] ?? null;
            const tooLarge = next && next.size > 2 * 1024 * 1024;
            setFile(tooLarge ? null : next);
            setPreview([]);
            setError(tooLarge ? 'Tệp vượt quá 2 MiB.' : '');
          }} />
        </label>
        <button type="button" className={styles.btnSecondary} disabled={!file || busy} onClick={() => void previewFile()}>
          Xem trước các chương
        </button>
        {preview.length > 0 && (
          <>
            <details open>
              <summary>{preview.length} chương đã tách</summary>
              <ol className={importStyles.preview}>
                {preview.map(item => (
                  <li key={item.number}>
                    <strong>{item.title}</strong>
                    <p>{item.excerpt}{item.characters > 400 ? '…' : ''}</p>
                  </li>
                ))}
              </ol>
            </details>
            <label>Tên sách<input name="title" required maxLength={255} /></label>
            <label>Tác giả<input name="authorName" maxLength={150} /></label>
            <label>Ngôn ngữ<select name="language"><option value="vi">Tiếng Việt</option><option value="en">Tiếng Anh</option></select></label>
            <label>Mô tả<textarea name="description" required maxLength={4000} rows={4} /></label>
            <label>Ghi chú nguồn<input name="sourceNote" maxLength={1000} /></label>
            <fieldset>
              <legend>Thể loại</legend>
              <div className={importStyles.categories}>
                {categories.map(category => (
                  <label key={category.id}><input type="checkbox" name="category" value={category.id} /> {category.name}</label>
                ))}
              </div>
            </fieldset>
            <label><input type="checkbox" name="publish" /> Công bố sách và toàn bộ chương sau khi nhập</label>
            <button type="submit" className={styles.btnPrimary} disabled={busy}>Nhập sách</button>
          </>
        )}
        {busy && <p role="status">Đang xử lý tệp…</p>}
        {error && <p role="alert">{error}</p>}
      </form>
    </section>
  );
}

export function AdminBookImport() {
  return <AdminShell>{() => <ImportForm />}</AdminShell>;
}
