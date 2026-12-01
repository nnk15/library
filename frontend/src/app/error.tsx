'use client';

import copy from '@/content/pages-and-copy.json';

export default function GlobalError({ reset }: { error: Error; reset: () => void }) {
  return (
    <main className="container" style={{ paddingBlock: 'var(--space-8)', textAlign: 'center' }}>
      <h1>500</h1>
      <p style={{ color: 'var(--color-muted)', marginBottom: 'var(--space-5)' }}>
        {copy.ui_copy.exceptions['EX-22']}
      </p>
      <button type="button" onClick={reset}>
        {copy.ui_copy.cta.retry}
      </button>
    </main>
  );
}
