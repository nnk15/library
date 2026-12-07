'use client';

import { Search } from 'lucide-react';
import Link from 'next/link';
import { useEffect, useRef, useState } from 'react';
import { apiFetch } from '@/lib/api-client';
import { searchSuggestions } from '@/lib/catalog-search';
import type { PublicBookSummaryDto } from '@/lib/public-types';
import styles from './PublicShell.module.css';
import suggestionStyles from './CatalogSearch.module.css';

export function CatalogSearch({ mobile = false }: { mobile?: boolean }) {
  const inputId = mobile ? 'mobile-book-search' : 'header-book-search';
  const listId = inputId + '-suggestions';
  const listRef = useRef<HTMLUListElement>(null);
  const [query, setQuery] = useState('');
  const [focused, setFocused] = useState(false);
  const [results, setResults] = useState<PublicBookSummaryDto[]>([]);
  const suggestions = focused ? searchSuggestions(query, results) : [];

  useEffect(() => {
    const term = query.trim();
    if (!focused || term.length < 2) return;
    const request = new AbortController();
    const timer = setTimeout(() => {
      const params = new URLSearchParams({ q: term, pageSize: '6' });
      apiFetch<PublicBookSummaryDto[]>('/api/v1/books?' + params, { signal: request.signal })
        .then(response => {
          if (!request.signal.aborted) setResults(response.data);
        })
        .catch(() => {
          if (!request.signal.aborted) setResults([]);
        });
    }, 200);
    return () => {
      clearTimeout(timer);
      request.abort();
    };
  }, [focused, query]);

  return (
    <form
      action="/books"
      method="GET"
      role="search"
      className={`${styles.searchForm} ${mobile ? styles.mobileSearch : styles.desktopSearch} ${suggestionStyles.form}`}
      onFocus={() => setFocused(true)}
      onBlur={event => {
        if (!event.currentTarget.contains(event.relatedTarget)) setFocused(false);
      }}
      onKeyDown={event => {
        if (event.key === 'Escape' && suggestions.length) {
          event.preventDefault();
          event.currentTarget.querySelector('input')?.focus();
          setFocused(false);
        }
        if (event.key === 'ArrowDown' && event.target instanceof HTMLInputElement && suggestions.length) {
          event.preventDefault();
          listRef.current?.querySelector('a')?.focus();
        }
      }}
    >
      <label htmlFor={inputId} className="sr-only">Tìm kiếm sách hoặc tác giả</label>
      <input
        id={inputId}
        name="q"
        type="search"
        value={query}
        maxLength={150}
        autoComplete="off"
        aria-controls={suggestions.length ? listId : undefined}
        placeholder={mobile ? 'Tìm tên sách, tác giả…' : 'Tìm kiếm…'}
        className={styles.searchInput}
        onChange={event => {
          setQuery(event.target.value);
          setResults([]);
          setFocused(true);
        }}
      />
      <button type="submit" aria-label="Tìm kiếm" className={styles.searchSubmit}>
        <Search size={14} aria-hidden="true" />
      </button>
      {suggestions.length > 0 && (
        <ul ref={listRef} id={listId} aria-label="Gợi ý tìm kiếm" className={suggestionStyles.suggestions}>
          {suggestions.map(({ href, label, detail }) => (
            <li key={href}>
              <Link href={href} prefetch={false} onClick={() => setFocused(false)}>
                <strong>{label}</strong>
                <span>{detail}</span>
              </Link>
            </li>
          ))}
        </ul>
      )}
    </form>
  );
}
