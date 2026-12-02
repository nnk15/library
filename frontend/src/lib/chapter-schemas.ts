import { z } from 'zod';
import { slugifyCategoryName } from './category-schemas.ts';

export const MAX_CHAPTER_CONTENT_BYTES = 512 * 1024; // 512 KiB
const VALID_SLUG_RE = /^[a-z0-9]+(?:-[a-z0-9]+)*$/;

function normalizeNfcTrim(value: unknown): string {
  return typeof value === 'string' ? value.trim().normalize('NFC') : '';
}

export function normalizePlainText(value: unknown): string {
  if (typeof value !== 'string') return '';
  return value.replace(/\r\n/g, '\n').replace(/\r/g, '\n').normalize('NFC');
}

export function utf8ByteLength(text: string): number {
  return new TextEncoder().encode(text).byteLength;
}

export function slugifyChapterTitle(title: string): string {
  return slugifyCategoryName(title).slice(0, 280).replace(/-+$/g, '');
}

export const chapterFormSchema = z.object({
  chapterNumber: z.coerce
    .number({ invalid_type_error: 'Số thứ tự chương phải là số nguyên dương.' })
    .int('Số thứ tự chương phải là số nguyên.')
    .min(1, 'Số thứ tự chương phải lớn hơn hoặc bằng 1.')
    .max(2_147_483_646, 'Số thứ tự chương vượt quá giới hạn cho phép.'),
  title: z.preprocess(
    normalizeNfcTrim,
    z
      .string()
      .min(1, 'Tiêu đề chương không được để trống.')
      .max(255, 'Tiêu đề chương không được vượt quá 255 ký tự.'),
  ),
  chapterSlug: z
    .preprocess(
      (val) => normalizeNfcTrim(val).toLowerCase(),
      z
        .string()
        .max(280, 'Slug chương không được vượt quá 280 ký tự.')
        .refine((v) => v === '' || VALID_SLUG_RE.test(v), {
          message: 'Slug chương chỉ gồm chữ thường không dấu, số và dấu gạch ngang (-).',
        }),
    )
    .default(''),
  content: z.preprocess(
    normalizePlainText,
    z
      .string()
      .refine((v) => utf8ByteLength(v) <= MAX_CHAPTER_CONTENT_BYTES, {
        message: 'Nội dung chương vượt quá giới hạn tối đa 512 KiB.',
      }),
  ),
});

export type ChapterFormValues = z.infer<typeof chapterFormSchema>;

export interface ChapterInitialSnapshot {
  chapterNumber: number;
  title: string;
  content: string;
}

export interface ChapterPatchPayload {
  chapterNumber?: number;
  title?: string;
  content?: string;
}

export function buildChapterPatchPayload(
  initial: ChapterInitialSnapshot,
  current: ChapterFormValues,
): ChapterPatchPayload {
  const patch: ChapterPatchPayload = {};
  if (current.chapterNumber !== initial.chapterNumber) {
    patch.chapterNumber = current.chapterNumber;
  }
  if (current.title !== initial.title.trim().normalize('NFC')) {
    patch.title = current.title;
  }
  if (current.content !== normalizePlainText(initial.content)) {
    patch.content = current.content;
  }
  return patch;
}
