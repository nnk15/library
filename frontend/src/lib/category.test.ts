import assert from 'node:assert/strict';
import test from 'node:test';
import { categoryFormSchema, slugifyCategoryName } from './category-schemas.ts';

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
