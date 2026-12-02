import Link from 'next/link';
import { PublicShell } from './PublicShell';

interface SystemStaticPageProps {
  title: string;
  body: string;
}

export function SystemStaticPage({ title, body }: SystemStaticPageProps) {
  const paragraphs = body
    .split(/\n\n+/)
    .map((p) => p.trim())
    .filter(Boolean);

  return (
    <PublicShell>
      <article
        style={{
          maxWidth: '720px',
          marginInline: 'auto',
          background: 'var(--color-surface)',
          border: '1px solid var(--color-border-subtle)',
          borderRadius: 'var(--radius-lg)',
          padding: 'var(--space-6)',
          boxShadow: 'var(--shadow-sm)',
        }}
      >
        <nav aria-label="Breadcrumb" style={{ fontSize: 'var(--text-small)', color: 'var(--color-muted)', marginBottom: 'var(--space-4)' }}>
          <Link href="/">Trang chủ</Link>
          <span aria-hidden="true"> / </span>
          <span>{title}</span>
        </nav>

        <h1 style={{ marginBottom: 'var(--space-4)' }}>{title}</h1>

        <div style={{ display: 'flex', flexDirection: 'column', gap: 'var(--space-4)', lineHeight: 1.75 }}>
          {paragraphs.map((para, idx) => (
            <p key={idx} style={{ margin: 0 }}>
              {para}
            </p>
          ))}
        </div>

        <div style={{ marginTop: 'var(--space-6)', paddingTop: 'var(--space-4)', borderTop: '1px solid var(--color-border-subtle)' }}>
          <Link href="/books" style={{ fontWeight: 600 }}>
            ← Khám phá kho sách trực tuyến
          </Link>
        </div>
      </article>
    </PublicShell>
  );
}
