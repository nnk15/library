'use client';

import { Download, Highlighter, ImagePlus, Share2, X } from 'lucide-react';
import Image from 'next/image';
import Link from 'next/link';
import { Fragment, useEffect, useMemo, useState, type FormEvent, type RefObject } from 'react';
import { ApiClientError } from '@/lib/api-client';
import type { PublicChapterReadDto } from '@/lib/public-types';
import { renderQuoteCard } from '@/lib/quote-card';
import { chapterParagraphs, highlightSegments, type ChapterParagraph } from '@/lib/reading-prefs';
import {
  chapterHref, createReadingNote, HIGHLIGHT_COLORS, listReadingNotes,
  type ChapterQuote, type HighlightColor, type ReadingNote,
} from '@/lib/reading-pro-client';
import styles from './ChapterReaderClient.module.css';

const MAX_QUOTE_LENGTH = 1000;

function sourceOffset(paragraph: ChapterParagraph, normalizedLength: number) {
  let offset = 0;
  for (let position = 0; position < normalizedLength && offset < paragraph.text.length; position++) {
    offset += paragraph.text.startsWith('\r\n', offset) ? 2 : 1;
  }
  return paragraph.start + offset;
}

function rangeOffset(
  container: Node, offset: number, paragraphs: Map<number, ChapterParagraph>, body: HTMLElement,
): number | null {
  const element = container instanceof Element ? container : container.parentElement;
  const paragraph = element?.closest<HTMLElement>('p[data-offset]');
  if (!paragraph || !body.contains(paragraph)) return null;
  const data = paragraphs.get(Number(paragraph.dataset.offset));
  if (!data) return null;
  const prefix = document.createRange();
  prefix.setStart(paragraph, 0);
  prefix.setEnd(container, offset);
  return sourceOffset(data, prefix.toString().replace(/\r\n?/g, '\n').length);
}

interface Props {
  chapter: PublicChapterReadDto;
  bodyRef: RefObject<HTMLDivElement | null>;
  reader: boolean;
  guest: boolean;
  fontSize: number;
  lineHeight: number;
  font: 'serif' | 'sans';
}

export function ChapterAnnotations({ chapter, bodyRef, reader, guest, fontSize, lineHeight, font }: Props) {
  const paragraphs = useMemo(() => chapterParagraphs(chapter.content), [chapter.content]);
  const byOffset = useMemo(() => new Map(paragraphs.map((item) => [item.start, item])), [paragraphs]);
  const [notes, setNotes] = useState<ReadingNote[]>([]);
  const [selection, setSelection] = useState<ChapterQuote | null>(null);
  const [mode, setMode] = useState<'select' | 'note' | 'card'>('select');
  const [note, setNote] = useState('');
  const [color, setColor] = useState<HighlightColor>('yellow');
  const [card, setCard] = useState<{ file: File; url: string; width: number; height: number } | null>(null);
  const [busy, setBusy] = useState(false);
  const [message, setMessage] = useState('');
  const [notesError, setNotesError] = useState(false);

  useEffect(() => {
    if (!reader) return;
    let active = true;
    async function loadNotes() {
      let page = 1;
      const items: ReadingNote[] = [];
      while (active) {
        const response = await listReadingNotes(page, chapter.id);
        items.push(...response.data);
        if (!response.pagination?.hasNextPage) break;
        page++;
      }
      if (active) setNotes((current) => {
        const incoming = new Set(items.map((item) => item.id));
        return [...current.filter((item) => !incoming.has(item.id)), ...items];
      });
    }
    void loadNotes().catch(() => { if (active) setNotesError(true); });
    return () => { active = false; };
  }, [chapter.id, reader]);

  useEffect(() => {
    const id = location.hash.slice(1);
    if (!id.startsWith('note-') || !notes.some((item) => `note-${item.id}` === id)) return;
    const element = document.getElementById(id);
    if (element) element.scrollIntoView({ block: 'center', behavior: 'instant' });
    else setMessage('Đoạn đã tô màu không còn khớp với văn bản hiện tại. Bạn có thể xem trích dẫn trong Ghi chú.');
  }, [notes]);

  useEffect(() => {
    function trackSelection() {
      if (!bodyRef.current || mode !== 'select') return;
      const current = window.getSelection();
      if (!current || current.isCollapsed || !current.rangeCount) return;
      const range = current.getRangeAt(0);
      const start = rangeOffset(range.startContainer, range.startOffset, byOffset, bodyRef.current);
      const end = rangeOffset(range.endContainer, range.endOffset, byOffset, bodyRef.current);
      if (start === null || end === null || start >= end) return;
      const raw = chapter.content.slice(start, end);
      const quote = raw.trim();
      if (!quote) return;
      const startOffset = start + raw.length - raw.trimStart().length;
      setSelection({ quote, startOffset, endOffset: startOffset + quote.length });
      setMessage('');
    }
    document.addEventListener('selectionchange', trackSelection);
    return () => document.removeEventListener('selectionchange', trackSelection);
  }, [bodyRef, byOffset, chapter.content, mode]);

  useEffect(() => () => { if (card) URL.revokeObjectURL(card.url); }, [card]);

  function close() {
    window.getSelection()?.removeAllRanges();
    setSelection(null);
    setMode('select');
    setNote('');
    setCard(null);
    setMessage('');
  }

  async function saveNote(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (!selection || busy) return;
    setBusy(true);
    try {
      const created = await createReadingNote(chapter.id, selection, note, color);
      setNotes((previous) => [created, ...previous]);
      close();
      setMessage('Đã lưu trích dẫn vào Ghi chú.');
    } catch (error) {
      setMessage(error instanceof ApiClientError ? error.message : 'Chưa lưu được ghi chú. Vui lòng thử lại.');
    } finally {
      setBusy(false);
    }
  }

  async function makeCard() {
    if (!selection || busy) return;
    setBusy(true);
    try {
      const { blob, width, height } = await renderQuoteCard(selection.quote, chapter.bookTitle, chapter.authorName);
      setCard({ file: new File([blob], `${chapter.bookSlug}-trich-dan.png`, { type: 'image/png' }), url: URL.createObjectURL(blob), width, height });
      setMode('card');
    } catch {
      setMessage('Không thể tạo thẻ trích dẫn trên trình duyệt này.');
    } finally {
      setBusy(false);
    }
  }

  async function shareCard() {
    if (!card) return;
    try {
      await navigator.share({ files: [card.file], title: chapter.bookTitle });
    } catch (error) {
      if (!(error instanceof DOMException && error.name === 'AbortError')) {
        setMessage('Không thể chia sẻ ảnh tại đây. Bạn có thể tải ảnh PNG.');
      }
    }
  }

  const exactNotes = notes.filter((item) => chapter.content.slice(item.startOffset, item.endOffset) === item.quote);
  const notesById = new Map(exactNotes.map((item) => [item.id, item]));
  const seen = new Set<string>();
  const usableSelection = selection !== null && selection.quote.length <= MAX_QUOTE_LENGTH;
  const shareAvailable = Boolean(card && typeof navigator !== 'undefined' && navigator.canShare?.({ files: [card.file] }));

  return (
    <>
      {notesError && <p role="status" className={styles.notice}>Chưa tải được phần tô màu trong chương này.</p>}
      <div ref={bodyRef} className={styles.chapterBody} data-font={font} style={{ fontSize, lineHeight }}>
        {paragraphs.map((paragraph) => (
          <p key={paragraph.start} data-offset={paragraph.start} className={styles.paragraph}>
            {highlightSegments(paragraph, exactNotes).map((segment) => {
              if (!segment.ids.length) return <Fragment key={segment.start}>{segment.text}</Fragment>;
              const anchors = segment.ids.filter((id) => !seen.has(id));
              for (const id of anchors) seen.add(id);
              const active = notesById.get(segment.ids[0])!;
              return (
                <Fragment key={segment.start}>
                  {anchors.map((id) => <span className={styles.noteAnchor} id={`note-${id}`} key={id} />)}
                  <mark data-color={active.color} title={active.note || undefined}>{segment.text}</mark>
                </Fragment>
              );
            })}
          </p>
        ))}
      </div>
      {!selection && message && <p role="status" className={styles.notice}>{message}</p>}
      {selection && (
        <section className={styles.selectionPanel} aria-label="Thao tác với văn bản đã chọn" onKeyDown={(event) => {
          if (event.key === 'Escape' && !busy) close();
        }}>
          <div className={styles.selectionHeading}>
            <strong>{mode === 'card' ? 'Thẻ trích dẫn' : mode === 'note' ? 'Tô màu và ghi chú' : 'Đoạn văn đã chọn'}</strong>
            <button type="button" className={styles.toolBtn} onClick={close} disabled={busy} aria-label="Đóng thao tác trích dẫn"><X size={16} aria-hidden="true" /></button>
          </div>
          {mode !== 'card' && <blockquote className={styles.selectionQuote}>{selection.quote}</blockquote>}
          {!usableSelection && <p role="status">Chọn đoạn văn tối đa {MAX_QUOTE_LENGTH} ký tự.</p>}
          {mode === 'select' && (
            <div className={styles.selectionActions}>
              {reader && <button type="button" className={styles.toolBtn} disabled={!usableSelection || busy} onClick={() => setMode('note')}><Highlighter size={16} aria-hidden="true" /> Tô màu</button>}
              {guest && <Link className={styles.toolBtn} href={`/login?next=${encodeURIComponent(chapterHref(chapter.bookSlug, chapter.chapterSlug))}`}>Đăng nhập để ghi chú</Link>}
              <button type="button" className={styles.toolBtn} disabled={!usableSelection || busy} onClick={makeCard}><ImagePlus size={16} aria-hidden="true" /> Tạo thẻ trích dẫn</button>
            </div>
          )}
          {mode === 'note' && (
            <form className={styles.noteForm} onSubmit={saveNote}>
              <label className={styles.inlineField}>Màu tô
                <select value={color} onChange={(event) => setColor(event.target.value as HighlightColor)}>
                  {HIGHLIGHT_COLORS.map((item) => <option key={item.value} value={item.value}>{item.label}</option>)}
                </select>
              </label>
              <label>Ghi chú cá nhân
                <textarea value={note} maxLength={2000} rows={3} onChange={(event) => setNote(event.target.value)} />
              </label>
              <button type="submit" className={styles.toolBtn} disabled={busy}>Lưu trích dẫn</button>
            </form>
          )}
          {mode === 'card' && card && (
            <>
              <Image unoptimized className={styles.cardPreview} src={card.url} width={card.width} height={card.height} alt={`Thẻ trích dẫn từ ${chapter.bookTitle} của ${chapter.authorName}`} />
              <div className={styles.selectionActions}>
                <a className={styles.toolBtn} href={card.url} download={card.file.name}><Download size={16} aria-hidden="true" /> Tải ảnh PNG</a>
                {shareAvailable && <button type="button" className={styles.toolBtn} onClick={shareCard}><Share2 size={16} aria-hidden="true" /> Chia sẻ</button>}
              </div>
            </>
          )}
          {message && <p role="status">{message}</p>}
        </section>
      )}
    </>
  );
}
