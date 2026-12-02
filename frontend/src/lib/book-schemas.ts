import { z } from 'zod';
import { slugifyCategoryName } from './category-schemas.ts';

export type BookLanguage = 'vi' | 'en';
export type ReadingStatus = 'ongoing' | 'completed' | 'hiatus';
export type PublishStatus = 'draft' | 'published' | 'hidden';
export type CoverSource = 'uploaded' | 'external_url' | 'none';

export const MAX_COVER_FILE_BYTES = 2 * 1024 * 1024; // 2 MiB
export const MAX_COVER_URL_LENGTH = 2048;

export const LANGUAGE_LABELS: Record<BookLanguage, string> = {
  vi: 'Tiếng Việt',
  en: 'Tiếng Anh',
};

export const READING_STATUS_LABELS: Record<ReadingStatus, string> = {
  ongoing: 'Đang ra',
  completed: 'Hoàn thành',
  hiatus: 'Tạm ngừng',
};

export const PUBLISH_STATUS_LABELS: Record<PublishStatus, string> = {
  draft: 'Nháp',
  published: 'Đã công bố',
  hidden: 'Đã ẩn',
};

const VALID_SLUG_RE = /^[a-z0-9]+(?:-[a-z0-9]+)*$/;
const ALLOWED_COVER_MIMES = new Set(['image/jpeg', 'image/png', 'image/webp']);
const ALLOWED_COVER_EXT_RE = /\.(jpe?g|png|webp)$/i;
const CONTROL_OR_WHITESPACE_RE = /[\s\u0000-\u001F\u007F]/;

function normalizeNfcString(value: unknown): string {
  return typeof value === 'string' ? value.trim().normalize('NFC') : '';
}

export function slugifyBookTitle(title: string): string {
  return slugifyCategoryName(title).slice(0, 280).replace(/-+$/g, '');
}

export const bookFormSchema = z.object({
  title: z.preprocess(
    normalizeNfcString,
    z
      .string()
      .min(1, 'Tên sách không được để trống.')
      .max(255, 'Tên sách không được vượt quá 255 ký tự.'),
  ),
  slug: z
    .preprocess(
      (val) => normalizeNfcString(val).toLowerCase(),
      z
        .string()
        .max(280, 'Slug không được vượt quá 280 ký tự.')
        .refine((v) => v === '' || VALID_SLUG_RE.test(v), {
          message: 'Slug chỉ gồm chữ thường không dấu, số và dấu gạch ngang (-).',
        }),
    )
    .default(''),
  authorName: z
    .preprocess(
      normalizeNfcString,
      z.string().max(150, 'Tên tác giả không được vượt quá 150 ký tự.'),
    )
    .default(''),
  language: z.enum(['vi', 'en'], {
    message: 'Ngôn ngữ chỉ hỗ trợ Tiếng Việt (vi) hoặc Tiếng Anh (en).',
  }),
  description: z.preprocess(
    normalizeNfcString,
    z
      .string()
      .min(1, 'Mô tả sách không được để trống.')
      .max(5000, 'Mô tả sách không được vượt quá 5000 ký tự.'),
  ),
  categoryIds: z
    .array(z.string().uuid('Mã thể loại không hợp lệ.'))
    .min(1, 'Vui lòng chọn ít nhất 1 thể loại cho sách.'),
  readingStatus: z.enum(['ongoing', 'completed', 'hiatus'], {
    message: 'Tiến độ nội dung không hợp lệ.',
  }),
  featured: z.boolean().default(false),
  sourceNote: z
    .preprocess(
      normalizeNfcString,
      z.string().max(1000, 'Ghi chú nguồn không được vượt quá 1000 ký tự.'),
    )
    .default(''),
  licenseInfo: z
    .preprocess(
      normalizeNfcString,
      z.string().max(1000, 'Thông tin giấy phép không được vượt quá 1000 ký tự.'),
    )
    .default(''),
});

export type BookFormValues = z.infer<typeof bookFormSchema>;

export interface BookPatchPayload {
  title?: string;
  slug?: string;
  authorName?: string;
  language?: BookLanguage;
  description?: string;
  categoryIds?: string[];
  readingStatus?: ReadingStatus;
  featured?: boolean;
  sourceNote?: string | null;
  licenseInfo?: string | null;
}

export interface BookInitialSnapshot {
  title: string;
  slug: string;
  authorName: string;
  language: BookLanguage;
  description: string;
  categoryIds: string[];
  readingStatus: ReadingStatus;
  featured: boolean;
  sourceNote: string | null;
  licenseInfo: string | null;
}

function sameIdSet(a: string[], b: string[]): boolean {
  const setA = new Set(a);
  const setB = new Set(b);
  if (setA.size !== setB.size) return false;
  for (const id of setA) {
    if (!setB.has(id)) return false;
  }
  return true;
}

/**
 * Emits ONLY fields changed relative to the loaded snapshot so concurrent edits
 * in two browser tabs never clobber untouched book metadata fields.
 */
export function buildBookPatchPayload(
  initial: BookInitialSnapshot,
  current: BookFormValues,
): BookPatchPayload {
  const patch: BookPatchPayload = {};

  const normInitTitle = initial.title.trim().normalize('NFC');
  if (current.title !== normInitTitle) {
    patch.title = current.title;
  }

  const normInitSlug = initial.slug.trim().normalize('NFC').toLowerCase();
  if (current.slug && current.slug !== normInitSlug) {
    patch.slug = current.slug;
  }

  const normInitAuthor = initial.authorName.trim().normalize('NFC');
  const effectiveCurrentAuthor = current.authorName || 'Khuyết danh';
  if (effectiveCurrentAuthor !== normInitAuthor) {
    patch.authorName = current.authorName;
  }

  if (current.language !== initial.language) {
    patch.language = current.language;
  }

  const normInitDesc = initial.description.trim().normalize('NFC');
  if (current.description !== normInitDesc) {
    patch.description = current.description;
  }

  if (!sameIdSet(initial.categoryIds, current.categoryIds)) {
    patch.categoryIds = Array.from(new Set(current.categoryIds));
  }

  if (current.readingStatus !== initial.readingStatus) {
    patch.readingStatus = current.readingStatus;
  }

  if (current.featured !== initial.featured) {
    patch.featured = current.featured;
  }

  const normInitSource = (initial.sourceNote ?? '').trim().normalize('NFC');
  if (current.sourceNote !== normInitSource) {
    patch.sourceNote = current.sourceNote || null;
  }

  const normInitLicense = (initial.licenseInfo ?? '').trim().normalize('NFC');
  if (current.licenseInfo !== normInitLicense) {
    patch.licenseInfo = current.licenseInfo || null;
  }

  return patch;
}

export function validateCoverUrl(
  raw: string,
): { ok: true; url: string } | { ok: false; error: string } {
  const trimmed = raw.trim().normalize('NFC');
  if (!trimmed) {
    return { ok: false, error: 'URL ảnh bìa không được để trống.' };
  }
  if (trimmed.length > MAX_COVER_URL_LENGTH) {
    return { ok: false, error: 'URL ảnh bìa không được vượt quá 2048 ký tự.' };
  }
  if (CONTROL_OR_WHITESPACE_RE.test(trimmed)) {
    return { ok: false, error: 'URL ảnh bìa không được chứa khoảng trắng hoặc ký tự điều khiển.' };
  }
  if (!/^https:\/\//i.test(trimmed)) {
    return { ok: false, error: 'URL ảnh bìa bắt buộc sử dụng giao thức https:// (EX-19).' };
  }
  try {
    const parsed = new URL(trimmed);
    if (parsed.protocol !== 'https:') {
      return { ok: false, error: 'URL ảnh bìa bắt buộc sử dụng giao thức https:// (EX-19).' };
    }
    if (parsed.username || parsed.password) {
      return { ok: false, error: 'URL ảnh bìa không được chứa thông tin đăng nhập.' };
    }
    if (!parsed.hostname || !parsed.hostname.includes('.')) {
      return { ok: false, error: 'URL ảnh bìa phải có tên miền công khai hợp lệ.' };
    }
    const normalized = trimmed.startsWith('https://')
      ? trimmed
      : `https://${trimmed.slice('https://'.length)}`;
    return { ok: true, url: normalized };
  } catch {
    return { ok: false, error: 'URL ảnh bìa không đúng định dạng đường dẫn HTTPS hợp lệ.' };
  }
}

export function validateCoverFileMeta(file: {
  name: string;
  size: number;
  type: string;
}): { ok: true } | { ok: false; error: string } {
  if (file.size <= 0) {
    return { ok: false, error: 'Tệp ảnh bìa không được rỗng.' };
  }
  if (file.size > MAX_COVER_FILE_BYTES) {
    return { ok: false, error: 'Tệp ảnh bìa vượt quá dung lượng tối đa 2 MB (EX-17).' };
  }
  const mime = (file.type || '').toLowerCase();
  const mimeAllowed = mime ? ALLOWED_COVER_MIMES.has(mime) : false;
  const extAllowed = ALLOWED_COVER_EXT_RE.test(file.name || '');
  if (!mimeAllowed && !extAllowed) {
    return {
      ok: false,
      error: 'Chỉ chấp nhận ảnh bìa định dạng JPEG, PNG hoặc WebP (EX-17).',
    };
  }
  return { ok: true };
}

export function resolvePostStatusChangeAction(
  activePublishFilter: PublishStatus | '',
  updatedPublishStatus: PublishStatus,
  currentPageItemCount: number,
  currentPage: number,
): 'prev-page' | 'reload' {
  const droppedFromFilter =
    activePublishFilter !== '' && updatedPublishStatus !== activePublishFilter;
  if (droppedFromFilter && currentPageItemCount <= 1 && currentPage > 1) {
    return 'prev-page';
  }
  return 'reload';
}
