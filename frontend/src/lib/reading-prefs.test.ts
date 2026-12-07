import assert from 'node:assert/strict';
import test from 'node:test';
import * as quoteCard from './quote-card.ts';
import {
  clampFontSize,
  DEFAULT_READING_FONT_SIZE,
  MAX_READING_FONT_SIZE,
  MIN_READING_FONT_SIZE,
  readReadingSettings,
  saveReadingSettings,
  chapterProgress,
  chapterScrollTarget,
  chapterArrowDirection,
  chapterParagraphs,
  highlightSegments,
  speechChunks,
  readStoredFontSize,
  saveStoredFontSize,
} from './reading-prefs.ts';

test('clampFontSize restricts values to 14..30px in 2px increments', () => {
  assert.equal(clampFontSize(10), MIN_READING_FONT_SIZE);
  assert.equal(clampFontSize(40), MAX_READING_FONT_SIZE);
  assert.equal(clampFontSize(22), 22);
  assert.equal(clampFontSize(Number.NaN), DEFAULT_READING_FONT_SIZE);
});

test('reader preferences keep a legacy font size and persist new typography choices', () => {
  const items = new Map([['library_reading_font_size', '24']]);
  const storage = {
    getItem: (key: string) => items.get(key) ?? null,
    setItem: (key: string, value: string) => { items.set(key, value); },
  };
  assert.equal(readReadingSettings(storage).settings.fontSize, 24);
  saveReadingSettings({ fontSize: 22, theme: 'sepia', font: 'sans', lineHeight: 2, width: 'wide', speechRate: 1.25, autoNext: true }, storage);
  assert.deepEqual(readReadingSettings(storage).settings, {
    fontSize: 22, theme: 'sepia', font: 'sans', lineHeight: 2, width: 'wide', speechRate: 1.25, autoNext: true,
  });
});

test('a saved chapter percentage restores across different viewport and chapter heights', () => {
  assert.equal(chapterProgress(850, 250, 1_200), 50);
  assert.equal(chapterScrollTarget(50, 100, 2_400), 1_300);
  assert.equal(chapterProgress(10, 250, 1_200), 0);
  assert.equal(chapterProgress(2_000, 250, 1_200), 100);
});

test('chapter arrows leave focused controls, text selections, and browser shortcuts alone', () => {
  assert.equal(chapterArrowDirection({ key: 'ArrowLeft' }, false, false), 'previousChapter');
  assert.equal(chapterArrowDirection({ key: 'ArrowRight' }, false, false), 'nextChapter');
  assert.equal(chapterArrowDirection({ key: 'ArrowRight' }, true, false), null);
  assert.equal(chapterArrowDirection({ key: 'ArrowLeft' }, false, true), null);
  assert.equal(chapterArrowDirection({ key: 'ArrowLeft', altKey: true }, false, false), null);
});

test('highlight spans retain their exact chapter offsets across CRLF and overlapping notes', () => {
  const paragraphs = chapterParagraphs('  A🌻B\r\n\r\n  CDE  ');
  assert.deepEqual(paragraphs, [{ start: 2, text: 'A🌻B' }, { start: 12, text: 'CDE' }]);
  assert.deepEqual(highlightSegments(paragraphs[1], [
    { id: 'first', startOffset: 4, endOffset: 14 },
    { id: 'second', startOffset: 13, endOffset: 15 },
  ]), [
    { start: 12, text: 'C', ids: ['first'] },
    { start: 13, text: 'D', ids: ['first', 'second'] },
    { start: 14, text: 'E', ids: ['second'] },
  ]);
});

test('speech text stays in order when broken into bounded utterances', () => {
  const source = 'Một câu ngắn. '.repeat(80).trim();
  const chunks = speechChunks(source);
  assert.ok(chunks.length > 1);
  assert.ok(chunks.every((chunk) => chunk.length <= 240));
  assert.equal(chunks.join(' '), source);
});

test('quote cards wrap words, keep paragraph breaks, and fit an unbroken phrase', () => {
  assert.deepEqual(quoteCard.wrapQuoteCardText('Một đoạn văn\n\nabcdef', (line) => Array.from(line).length <= 4), [
    'Một', 'đoạn', 'văn', '', 'abcd', 'ef',
  ]);
});

test('readStoredFontSize and saveStoredFontSize degrade gracefully on localStorage failure (EX-25)', () => {
  const brokenStorage = {
    getItem() {
      throw new Error('SecurityError');
    },
    setItem() {
      throw new Error('QuotaExceededError');
    },
  };
  assert.deepEqual(readStoredFontSize(brokenStorage), {
    fontSize: DEFAULT_READING_FONT_SIZE,
    storageError: true,
  });
  assert.deepEqual(saveStoredFontSize(24, brokenStorage), {
    fontSize: 24,
    storageError: true,
  });
});
