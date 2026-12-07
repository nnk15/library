'use client';

import Link from 'next/link';
import { useEffect, useId, useState } from 'react';
import { type AdminAnalyticsDto, type AnalyticsPeriod, getAdminAnalytics } from '@/lib/admin-client';
import { ApiClientError } from '@/lib/api-client';
import layout from './AdminShell.module.css';
import styles from './AdminAnalytics.module.css';

const METRICS = {
  views: 'Lượt đọc',
  newReaders: 'Đăng ký mới',
  reports: 'Báo cáo bình luận',
} as const;
const METRIC_KEYS = ['views', 'newReaders', 'reports'] as const;
type Metric = (typeof METRIC_KEYS)[number];

const numbers = new Intl.NumberFormat('vi-VN');
const dates = new Intl.DateTimeFormat('vi-VN', { dateStyle: 'medium', timeZone: 'UTC' });
const shortDates = new Intl.DateTimeFormat('vi-VN', { day: 'numeric', month: 'numeric', timeZone: 'UTC' });

export function AdminAnalytics() {
  const [period, setPeriod] = useState<AnalyticsPeriod>('day');
  const [metric, setMetric] = useState<Metric>('views');
  const [result, setResult] = useState<AdminAnalyticsDto | null>(null);
  const [retry, setRetry] = useState(0);
  const [error, setError] = useState('');
  const heading = useId();

  useEffect(() => {
    const request = new AbortController();
    getAdminAnalytics(period, request.signal)
      .then(setResult)
      .catch((err: unknown) => {
        if (!request.signal.aborted) setError(err instanceof ApiClientError ? err.message : 'Không thể tải biểu đồ thống kê.');
      });
    return () => request.abort();
  }, [period, retry]);

  return (
    <section className={styles.analytics} aria-labelledby={heading}>
      <div className={layout.card}>
        <header className={styles.analyticsHeader}>
          <div>
            <h2 id={heading}>Hoạt động thư viện</h2>
            {result && <p className={layout.pageSubtitle}>
              {dates.format(new Date(result.startDate))} – {dates.format(new Date(result.endDate))}
            </p>}
          </div>
          <label className={styles.selectField}>
            Khoảng thời gian
            <select value={period} onChange={(event) => {
              setPeriod(event.target.value as AnalyticsPeriod);
              setResult(null);
              setError('');
            }}>
              <option value="day">30 ngày gần nhất</option>
              <option value="week">12 tuần gần nhất</option>
            </select>
          </label>
        </header>
        {error ? <div role="alert" className={`${layout.alert} ${layout.alertError}`}>
          <span>{error}</span><button type="button" className={layout.btnSecondary} onClick={() => { setError(''); setRetry(retry + 1); }}>Thử lại</button>
        </div> : !result ? <p role="status" className={layout.pageSubtitle}>Đang tải hoạt động thư viện…</p> : (
          <>
            <div className={styles.metricGrid} aria-label="Chỉ số trên biểu đồ">
              {METRIC_KEYS.map((key) => (
                <button className={styles.metric} type="button" key={key} onClick={() => setMetric(key)} aria-pressed={metric === key}>
                  <span>{METRICS[key]}</span>
                  <strong>{numbers.format(result.series.reduce((total, entry) => total + entry[key], 0))}</strong>
                </button>
              ))}
            </div>
            <TrendChart result={result} metric={metric} period={period} />
            <Link className={styles.moderationLink} href="/admin/feedback">
              {numbers.format(result.openReports)} báo cáo chờ xử lý
            </Link>
          </>
        )}
      </div>
      {result && (
        <div className={styles.rankGrid}>
          <section className={layout.card}>
            <h3>Sách có nhiều lượt đọc nhất</h3>
            {result.topBooks.length ? <ol className={styles.ranking}>
              {result.topBooks.map((book) => <li key={book.id}>
                <div>
                  <span><Link href={`/admin/books/${book.id}/edit`}>{book.title}</Link><small>{book.author}</small></span>
                  <strong>{numbers.format(book.views)}</strong>
                </div>
              </li>)}
            </ol> : <p className={layout.pageSubtitle}>Chưa có lượt đọc trong thời gian này.</p>}
          </section>
          <section className={layout.card}>
            <h3>Tác giả có nhiều lượt đọc nhất</h3>
            {result.topAuthors.length ? <ol className={styles.ranking}>
              {result.topAuthors.map((author) => <li key={author.author}>
                <div><span>{author.author}</span><strong>{numbers.format(author.views)}</strong></div>
              </li>)}
            </ol> : <p className={layout.pageSubtitle}>Chưa có lượt đọc trong thời gian này.</p>}
          </section>
        </div>
      )}
    </section>
  );
}

function TrendChart({ result, metric, period }: { result: AdminAnalyticsDto; metric: Metric; period: AnalyticsPeriod }) {
  const max = Math.max(1, ...result.series.map((point) => point[metric]));

  return (
    <figure className={styles.trend}>
      <figcaption>{METRICS[metric]} {period === 'week' ? 'theo tuần' : 'theo ngày'}</figcaption>
      <div className={styles.chartScroll}>
        <div className={styles.chart} aria-hidden="true">
          <div className={styles.plot}>
            {result.series.map((point) => (
              <div key={point.startDate} className={styles.chartColumn}
                title={`${dates.format(new Date(point.startDate))} · ${numbers.format(point[metric])}`}>
                <span className={styles.bar} style={{ height: `${(point[metric] / max) * 100}%` }} />
              </div>
            ))}
          </div>
          <div className={styles.axis}>
            {result.series.map((point, index) => <span key={point.startDate}>
              {(period === 'week' || index % 5 === 0 || index === result.series.length - 1)
                ? shortDates.format(new Date(point.startDate)) : ''}
            </span>)}
          </div>
        </div>
      </div>
      <details className={styles.dataDetails}>
        <summary>Xem số liệu</summary>
        <div className={layout.tableWrap}>
          <table className={layout.table}>
            <thead><tr><th scope="col">{period === 'week' ? 'Tuần bắt đầu' : 'Ngày'}</th>
              {METRIC_KEYS.map((key) => <th key={key} scope="col">{METRICS[key]}</th>)}
            </tr></thead>
            <tbody>{result.series.map((point) => <tr key={point.startDate}>
              <th scope="row"><time dateTime={point.startDate}>{dates.format(new Date(point.startDate))}</time></th>
              {METRIC_KEYS.map((key) => <td key={key}>{numbers.format(point[key])}</td>)}
            </tr>)}</tbody>
          </table>
        </div>
      </details>
    </figure>
  );
}
