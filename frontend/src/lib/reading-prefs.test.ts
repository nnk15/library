import assert from 'node:assert/strict';
import test from 'node:test';
import {
  clampFontSize,
  DEFAULT_READING_FONT_SIZE,
  MAX_READING_FONT_SIZE,
  MIN_READING_FONT_SIZE,
  readStoredFontSize,
  saveStoredFontSize,
} from './reading-prefs.ts';

test('clampFontSize restricts values to 14..30px in 2px increments', () => {
  assert.equal(clampFontSize(10), MIN_READING_FONT_SIZE);
  assert.equal(clampFontSize(40), MAX_READING_FONT_SIZE);
  assert.equal(clampFontSize(22), 22);
  assert.equal(clampFontSize(Number.NaN), DEFAULT_READING_FONT_SIZE);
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
