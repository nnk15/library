'use client';

import { BookOpen, Search } from 'lucide-react';
import Link from 'next/link';
import { useMemo, useState } from 'react';
import type { AuthorDirectoryItem } from '@/lib/authors';
import { AuthorPortrait } from './AuthorPortrait';
import styles from './AuthorsDirectory.module.css';

interface AuthorsDirectoryClientProps {
  authors: AuthorDirectoryItem[];
}

type LangFilter = 'all' | 'vi' | 'en';

function normalizeForSearch(value: string): string {
  return value
    .normalize('NFKD')
    .replace(/[\u0300-\u036f]/g, '')
    .replace(/đ/g, 'd')
    .replace(/Đ/g, 'd')
    .toLowerCase();
}

export function AuthorsDirectoryClient({ authors }: AuthorsDirectoryClientProps) {
  const [filter, setFilter] = useState<LangFilter>('all');
  const [query, setQuery] = useState('');

  const counts = useMemo(() => {
    const vi = authors.filter((a) => a.language === 'vi').length;
    const en = authors.filter((a) => a.language === 'en').length;
    return { all: authors.length, vi, en };
  }, [authors]);

  const filteredAuthors = useMemo(() => {
    const q = normalizeForSearch(query.trim());
    return authors.filter((author) => {
      if (filter !== 'all' && author.language !== filter) return false;
      if (!q) return true;
      const haystack = normalizeForSearch(
        `${author.name} ${author.nationality} ${author.eraOrStyle} ${author.notableWorks.join(' ')}`,
      );
      return haystack.includes(q);
    });
  }, [authors, filter, query]);

  return (
    <div className={styles.container}>
      <div className={styles.toolbar}>
        <div className={styles.filterGroup} role="tablist" aria-label="Lọc tác giả theo khu vực">
          <button
            type="button"
            role="tab"
            aria-selected={filter === 'all'}
            onClick={() => setFilter('all')}
            className={`${styles.filterBtn} ${filter === 'all' ? styles.filterBtnActive : ''}`}
          >
            Tất cả ({counts.all})
          </button>
          <button
            type="button"
            role="tab"
            aria-selected={filter === 'vi'}
            onClick={() => setFilter('vi')}
            className={`${styles.filterBtn} ${filter === 'vi' ? styles.filterBtnActive : ''}`}
          >
            Việt Nam ({counts.vi})
          </button>
          <button
            type="button"
            role="tab"
            aria-selected={filter === 'en'}
            onClick={() => setFilter('en')}
            className={`${styles.filterBtn} ${filter === 'en' ? styles.filterBtnActive : ''}`}
          >
            Quốc tế ({counts.en})
          </button>
        </div>

        <div className={styles.searchWrap}>
          <Search size={16} aria-hidden="true" className={styles.searchIcon} />
          <input
            type="search"
            value={query}
            onChange={(e) => setQuery(e.target.value)}
            placeholder="Tìm theo tên tác giả, trường phái hoặc tác phẩm…"
            aria-label="Tìm tác giả"
            className={styles.searchInput}
          />
        </div>
      </div>

      {filteredAuthors.length === 0 ? (
        <div className={styles.emptyState}>
          <p style={{ margin: 0, fontWeight: 600 }}>Không tìm thấy tác giả nào khớp với từ khóa.</p>
          <p style={{ margin: '6px 0 0', color: 'var(--color-muted)', fontSize: 'var(--text-small)' }}>
            Hãy thử xóa bộ lọc hoặc nhập tên tác giả khác.
          </p>
        </div>
      ) : (
        <div className={styles.grid}>
          {filteredAuthors.map((author) => (
            <Link
              key={author.slug}
              href={`/authors/${encodeURIComponent(author.slug)}`}
              className={styles.card}
            >
              <AuthorPortrait
                name={author.name}
                portraitUrl={author.portraitUrl}
                variant="card"
              />
              <div className={styles.cardBody}>
                <div className={styles.cardTop}>
                  <h2 className={styles.authorName}>{author.name}</h2>
                  <span className={styles.lifespan}>
                    {author.nationality} · {author.lifespan}
                  </span>
                </div>
                <p className={styles.bioSnippet}>{author.bio}</p>
                <div className={styles.cardMeta}>
                  <span className={styles.bookBadge}>
                    <BookOpen size={13} aria-hidden="true" />
                    <span>{author.bookCount} tác phẩm</span>
                  </span>
                  <span className={styles.eraTag}>{author.eraOrStyle}</span>
                </div>
              </div>
            </Link>
          ))}
        </div>
      )}
    </div>
  );
}
