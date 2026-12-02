import assert from 'node:assert/strict';
import test from 'node:test';
import {
  buildCategoryPatchPayload,
  categoryFormSchema,
  slugifyCategoryName,
} from './category-schemas.ts';

test('slugifyCategoryName normalizes Vietnamese diacritics and symbols consistently', () => {
  assert.equal(slugifyCategoryName('Tiểu thuyết'), 'tieu-thuyet');
  assert.equal(slugifyCategoryName('Chính luận & Tiểu luận'), 'chinh-luan-tieu-luan');
  assert.equal(slugifyCategoryName('Thơ ca đương đại'), 'tho-ca-duong-dai');
  assert.equal(slugifyCategoryName('Đời sống & Văn học'), 'doi-song-van-hoc');
  assert.equal(slugifyCategoryName('   !!!   '), '');
});

test('categoryFormSchema validates name, optional slug, and description boundaries', () => {
  assert.equal(
    categoryFormSchema.safeParse({
      name: 'Tiểu thuyết',
      slug: '',
      description: 'Tác phẩm tự sự cỡ lớn.',
    }).success,
    true,
  );

  assert.equal(
    categoryFormSchema.safeParse({
      name: 'Tiểu thuyết',
      slug: 'tieu-thuyet-2',
      description: '',
    }).success,
    true,
  );

  assert.equal(
    categoryFormSchema.safeParse({
      name: '   ',
      slug: 'valid-slug',
      description: '',
    }).success,
    false,
  );

  assert.equal(
    categoryFormSchema.safeParse({
      name: 'Hợp lệ',
      slug: 'Invalid Slug!',
      description: '',
    }).success,
    false,
  );

  assert.equal(
    categoryFormSchema.safeParse({
      name: 'Hợp lệ',
      slug: '',
      description: 'a'.repeat(1001),
    }).success,
    false,
  );
});

test('categoryFormSchema normalizes Unicode NFC/NFD before enforcing 100-char limit', () => {
  const nfc100 = 'ế'.repeat(100);
  const nfd100 = nfc100.normalize('NFD');
  assert.equal(nfc100.length, 100);
  assert.ok(nfd100.length > 200);

  const parsedNfc = categoryFormSchema.safeParse({ name: nfc100, slug: '', description: '' });
  const parsedNfd = categoryFormSchema.safeParse({ name: nfd100, slug: '', description: '' });

  assert.equal(parsedNfc.success, true);
  assert.equal(parsedNfd.success, true);
  if (parsedNfc.success && parsedNfd.success) {
    assert.equal(parsedNfd.data.name, parsedNfc.data.name);
    assert.equal(parsedNfd.data.name.length, 100);
  }

  const nfd101 = 'ế'.repeat(101).normalize('NFD');
  assert.equal(
    categoryFormSchema.safeParse({ name: nfd101, slug: '', description: '' }).success,
    false,
  );
});

test('buildCategoryPatchPayload emits only changed fields to avoid two-tab overwrite', () => {
  const initial = {
    name: 'Tiểu thuyết',
    slug: 'tieu-thuyet',
    description: 'Mô tả ban đầu',
  };

  // Tab B only changes name -> description & slug are omitted so Tab A description edit is preserved
  const nameOnlyPatch = buildCategoryPatchPayload(initial, {
    name: 'Tiểu thuyết Việt',
    slug: 'tieu-thuyet',
    description: 'Mô tả ban đầu',
  });
  assert.deepEqual(nameOnlyPatch, { name: 'Tiểu thuyết Việt' });

  // Explicitly clearing description sends empty string
  const clearDescPatch = buildCategoryPatchPayload(initial, {
    name: 'Tiểu thuyết',
    slug: 'tieu-thuyet',
    description: '',
  });
  assert.deepEqual(clearDescPatch, { description: '' });

  // Equivalent NFD input produces empty diff
  const noOpPatch = buildCategoryPatchPayload(initial, {
    name: 'Tiểu thuyết'.normalize('NFD'),
    slug: 'tieu-thuyet',
    description: 'Mô tả ban đầu'.normalize('NFD'),
  });
  assert.deepEqual(noOpPatch, {});
});
