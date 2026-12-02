import { z } from 'zod';

const VALID_SLUG_RE = /^[a-z0-9]+(?:-[a-z0-9]+)*$/;

export function normalizeNfcTrim(input: string): string {
  return input.normalize('NFC').trim();
}

/**
 * Mirrors backend TextNormalizer.toSlug for instant Vietnamese ASCII slug preview.
 */
export function slugifyCategoryName(input: string): string {
  return input
    .normalize('NFD')
    .replace(/[\u0300-\u036f]/g, '')
    .replace(/đ/g, 'd')
    .replace(/Đ/g, 'd')
    .toLowerCase()
    .replace(/[^a-z0-9]+/g, '-')
    .replace(/^-+|-+$/g, '');
}

const nfcString = z.preprocess(
  (val) => (typeof val === 'string' ? normalizeNfcTrim(val) : val),
  z.string(),
);

export const categoryFormSchema = z.object({
  name: nfcString.pipe(
    z
      .string()
      .min(1, 'Tên thể loại không được để trống.')
      .max(100, 'Tên thể loại tối đa 100 ký tự.'),
  ),
  slug: nfcString.pipe(
    z
      .string()
      .max(120, 'Slug tối đa 120 ký tự.')
      .refine(
        (val) => val.length === 0 || VALID_SLUG_RE.test(val),
        'Slug chỉ gồm chữ thường không dấu, số và dấu gạch ngang (-).',
      ),
  ),
  description: nfcString.pipe(
    z.string().max(1000, 'Mô tả tối đa 1000 ký tự.'),
  ),
});

export type CategoryFormValues = z.infer<typeof categoryFormSchema>;

export interface CategoryPatchPayload {
  name?: string;
  slug?: string;
  description?: string;
}

/**
 * Builds a minimal partial PATCH payload containing only fields modified from initial values,
 * preventing concurrent edits in another tab from being overwritten.
 */
export function buildCategoryPatchPayload(
  initial: CategoryFormValues,
  next: CategoryFormValues,
): CategoryPatchPayload {
  const payload: CategoryPatchPayload = {};
  const initName = normalizeNfcTrim(initial.name);
  const nextName = normalizeNfcTrim(next.name);
  if (nextName !== initName) {
    payload.name = nextName;
  }

  const initSlug = normalizeNfcTrim(initial.slug);
  const nextSlug = normalizeNfcTrim(next.slug);
  if (nextSlug.length > 0 && nextSlug !== initSlug) {
    payload.slug = nextSlug;
  }

  const initDesc = normalizeNfcTrim(initial.description);
  const nextDesc = normalizeNfcTrim(next.description);
  if (nextDesc !== initDesc) {
    payload.description = nextDesc;
  }

  return payload;
}
