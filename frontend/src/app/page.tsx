import Link from 'next/link';
import copy from '@/content/pages-and-copy.json';
import { HeaderAuthBar } from '@/components/HeaderAuthBar';
import { ThemeToggle } from '@/components/ThemeToggle';

export default function HomePage() {
  return (
    <main className="container" style={{ paddingBlock: 'var(--space-6)' }}>
      <header
        style={{
          display: 'flex',
          alignItems: 'center',
          justifyContent: 'space-between',
          gap: 'var(--space-3)',
          flexWrap: 'wrap',
          paddingBottom: 'var(--space-4)',
          marginBottom: 'var(--space-6)',
          borderBottom: '1px solid var(--color-border-subtle)',
        }}
      >
        <Link
          href="/"
          style={{
            fontFamily: 'var(--font-lora), var(--font-reading)',
            fontSize: '22px',
            fontWeight: 700,
            letterSpacing: '0.06em',
          }}
        >
          LIBRARY
        </Link>

        <div style={{ display: 'flex', alignItems: 'center', gap: 'var(--space-2)', flexWrap: 'wrap' }}>
          <HeaderAuthBar />
          <ThemeToggle />
        </div>
      </header>

      <section
        style={{
          background: 'var(--color-surface)',
          border: '1px solid var(--color-border-subtle)',
          borderLeft: '4px solid var(--color-primary)',
          borderRadius: 'var(--radius-lg)',
          padding: 'var(--space-6)',
          boxShadow: 'var(--shadow-sm)',
        }}
      >
        <h1>{copy.seo_templates.home.title}</h1>
        <p style={{ color: 'var(--color-muted)', maxWidth: '640px', marginBottom: 'var(--space-4)' }}>
          {copy.seo_templates.home.description}
        </p>
        <p style={{ fontSize: 'var(--text-small)', color: 'var(--color-muted)', margin: 0 }}>
          Slice 02 — Auth &amp; RBAC hoàn thiện (Spring Session JDBC, CSRF, Rate Limit, Đăng nhập / Đăng ký / Cổng Quản trị).
        </p>
      </section>
    </main>
  );
}
