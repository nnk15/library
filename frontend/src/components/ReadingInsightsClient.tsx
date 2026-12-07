'use client';

import { useEffect, useState, type FormEvent } from 'react';
import { getReadingInsights, setReadingGoal, type ReadingInsights } from '@/lib/account-client';
import { ApiClientError } from '@/lib/api-client';
import { AccountShell } from './AccountShell';
import styles from './AdminShell.module.css';

function InsightsPanel() {
  const [insights, setInsights] = useState<ReadingInsights | null>(null);
  const [target, setTarget] = useState('');
  const [error, setError] = useState('');
  const [busy, setBusy] = useState(false);
  const [saved, setSaved] = useState(false);

  useEffect(() => {
    let active = true;
    getReadingInsights()
      .then(result => {
        if (!active) return;
        setInsights(result);
        setTarget(result.target?.toString() ?? '');
      })
      .catch(() => {
        if (active) setError('Không thể tải thống kê đọc.');
      });
    return () => { active = false; };
  }, []);

  async function save(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    setBusy(true);
    setError('');
    setSaved(false);
    try {
      setInsights(await setReadingGoal(Number(target)));
      setSaved(true);
    } catch (err) {
      setError(err instanceof ApiClientError ? err.message : 'Không thể lưu mục tiêu.');
    } finally {
      setBusy(false);
    }
  }

  return (
    <section className={styles.card}>
      <h1>Thống kê đọc</h1>
      {error && <p role="alert">{error}</p>}
      {!insights && !error && <p role="status">Đang tải thống kê…</p>}
      {insights && (
        <>
          <dl>
            <dt>Chuỗi ngày đọc</dt><dd>{insights.streak} ngày</dd>
            <dt>Chương đã mở tuần này</dt><dd>{insights.chaptersThisWeek}</dd>
            <dt>Chương đã mở tháng này</dt><dd>{insights.chaptersThisMonth}</dd>
          </dl>
          <h2>Mục tiêu năm {insights.year}</h2>
          <p>{insights.completedBooks}{insights.target ? ` / ${insights.target}` : ''} sách đã đọc xong</p>
          {insights.target && (
            <progress
              aria-label="Tiến độ mục tiêu đọc sách"
              value={Math.min(insights.completedBooks, insights.target)}
              max={insights.target}
            />
          )}
          <form onSubmit={save}>
            <label htmlFor="books-per-year">Số sách muốn đọc trong năm</label>{' '}
            <input
              id="books-per-year"
              type="number"
              inputMode="numeric"
              min={1}
              max={10000}
              required
              value={target}
              onChange={event => { setTarget(event.target.value); setSaved(false); }}
            />{' '}
            <button type="submit" className={styles.btnPrimary} disabled={busy}>Lưu mục tiêu</button>
          </form>
          {saved && <p role="status">Đã lưu mục tiêu.</p>}
        </>
      )}
    </section>
  );
}

export function ReadingInsightsClient() {
  return <AccountShell>{() => <InsightsPanel />}</AccountShell>;
}
