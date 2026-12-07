import { createHmac } from 'node:crypto';

const ALLOWED_REQUEST_HEADERS = [
  'accept',
  'accept-language',
  'content-type',
  'cookie',
  'origin',
  'referer',
  'x-csrf-token',
] as const;

const ALLOWED_RESPONSE_HEADERS = [
  'content-type',
  'retry-after',
  'cache-control',
  'allow',
  'x-content-type-options',
] as const;

const MAX_REQUEST_BODY_BYTES = 3 * 1024 * 1024; // 3 MiB (matches Spring multipart max-request-size & Vercel limit)
const INVALID_SEGMENT_RE = /(\.\.|\\|[\u0000-\u001F\u007F])/;
const VALID_IP_RE = /^[0-9a-f:.]{3,45}$/;

export function normalizeClientIp(raw: string | null): string | null {
  if (!raw) return null;
  const first = raw.split(',')[0]?.trim().toLowerCase() ?? '';
  if (!first) return null;
  const normalized = first.startsWith('::ffff:') ? first.slice('::ffff:'.length) : first;
  return VALID_IP_RE.test(normalized) ? normalized : null;
}

export function extractClientIp(request: Request): string | null {
  // Only trust Vercel's edge header when running on Vercel (VERCEL=1) so self-hosted
  // deployments behind Nginx/Caddy cannot have X-Real-IP overridden by a spoofed header.
  if (process.env.VERCEL === '1') {
    const vercelIp = normalizeClientIp(request.headers.get('x-vercel-forwarded-for'));
    if (vercelIp) return vercelIp;
  }
  return (
    normalizeClientIp(request.headers.get('x-real-ip')) ??
    normalizeClientIp(request.headers.get('x-forwarded-for'))
  );
}

export function signProxyClientIp(clientIp: string, secret: string): string {
  return createHmac('sha256', secret).update(clientIp).digest('hex');
}

function buildErrorJson(status: number, code: string, message: string): Response {
  return new Response(
    JSON.stringify({
      error: {
        code,
        message,
        requestId: crypto.randomUUID(),
      },
    }),
    {
      status,
      headers: {
        'content-type': 'application/json',
        'cache-control': 'no-store',
      },
    },
  );
}

async function readBoundedBody(
  request: Request,
  maxBytes: number,
): Promise<{ ok: true; body: ArrayBuffer } | { ok: false }> {
  const contentLengthHeader = request.headers.get('content-length');
  const declaredLength = contentLengthHeader ? Number(contentLengthHeader) : NaN;
  if (Number.isFinite(declaredLength) && declaredLength > maxBytes) {
    await request.body?.cancel().catch(() => {});
    return { ok: false };
  }

  if (!request.body) {
    return { ok: true, body: new ArrayBuffer(0) };
  }

  const reader = request.body.getReader();
  const chunks: Uint8Array[] = [];
  let total = 0;

  try {
    while (true) {
      const { done, value } = await reader.read();
      if (done) break;
      if (!value || value.byteLength === 0) continue;

      total += value.byteLength;
      if (total > maxBytes) {
        await reader.cancel().catch(() => {});
        return { ok: false };
      }
      chunks.push(value);
    }
  } finally {
    reader.releaseLock();
  }

  const merged = new Uint8Array(total);
  let offset = 0;
  for (const chunk of chunks) {
    merged.set(chunk, offset);
    offset += chunk.byteLength;
  }
  return { ok: true, body: merged.buffer };
}

export async function forwardApiRequest(
  request: Request,
  path: string[],
  timeoutMs = 30_000,
): Promise<Response> {
  const backendUrl = process.env.BACKEND_URL?.replace(/\/+$/, '');
  if (!backendUrl) {
    return buildErrorJson(503, 'SERVICE_UNAVAILABLE', 'Backend upstream chưa được cấu hình.');
  }

  if (!path || path.length === 0 || path.some((seg) => !seg || INVALID_SEGMENT_RE.test(seg))) {
    return buildErrorJson(400, 'BAD_REQUEST', 'Đường dẫn API không hợp lệ.');
  }

  const encodedPath = path.map((seg) => encodeURIComponent(seg)).join('/');
  const parsedUrl = new URL(request.url);
  const targetUrl = `${backendUrl}/api/v1/${encodedPath}${parsedUrl.search}`;

  // Allowlist strips any spoofed internal headers (e.g. x-library-client-ip / x-library-proxy-auth)
  const headers = new Headers();
  for (const name of ALLOWED_REQUEST_HEADERS) {
    const val = request.headers.get(name);
    if (val) headers.set(name, val);
  }

  // Forward authenticated client IP signed with PROXY_SHARED_SECRET so Backend rate limits per user IP
  const proxySecret = process.env.PROXY_SHARED_SECRET?.trim();
  const clientIp = extractClientIp(request);
  if (proxySecret && clientIp) {
    headers.set('x-library-client-ip', clientIp);
    headers.set('x-library-proxy-auth', signProxyClientIp(clientIp, proxySecret));
  }

  const hasBody = request.method !== 'GET' && request.method !== 'HEAD';
  let body: ArrayBuffer | undefined;
  if (hasBody) {
    const readResult = await readBoundedBody(request, MAX_REQUEST_BODY_BYTES);
    if (!readResult.ok) {
      return buildErrorJson(
        413,
        'FILE_TOO_LARGE',
        'Dữ liệu gửi lên vượt quá giới hạn tối đa cho phép (3 MB).',
      );
    }
    body = readResult.body.byteLength > 0 ? readResult.body : undefined;
  }

  try {
    const upstream = await fetch(targetUrl, {
      method: request.method,
      headers,
      body,
      redirect: 'manual',
      cache: 'no-store',
      signal: AbortSignal.timeout(timeoutMs),
    });

    const resHeaders = new Headers();
    for (const name of ALLOWED_RESPONSE_HEADERS) {
      const val = upstream.headers.get(name);
      if (val) resHeaders.set(name, val);
    }
    if (!resHeaders.has('cache-control')) {
      resHeaders.set('cache-control', 'no-store');
    }

    if (request.method === 'GET' && encodedPath === 'auth/google/callback' && upstream.status === 303) {
      const location = upstream.headers.get('location');
      if (!location || !location.startsWith('/') || location.startsWith('//') || /[\\\u0000-\u001f\u007f]/.test(location)) {
        return buildErrorJson(502, 'INVALID_REDIRECT', 'Đường dẫn sau khi đăng nhập Google không hợp lệ.');
      }
      resHeaders.set('location', location);
      resHeaders.set('referrer-policy', 'no-referrer');
    }

    const setCookies =
      typeof upstream.headers.getSetCookie === 'function' ? upstream.headers.getSetCookie() : [];
    for (const cookie of setCookies) {
      resHeaders.append('set-cookie', cookie);
    }

    if (upstream.status === 204 || upstream.status === 304) {
      return new Response(null, { status: upstream.status, headers: resHeaders });
    }

    // Đọc body ngay trong khối try để bắt trọn timeout khi đọc stream phản hồi
    const resBody = await upstream.arrayBuffer();
    return new Response(resBody, {
      status: upstream.status,
      headers: resHeaders,
    });
  } catch (err) {
    const isTimeout =
      err instanceof Error && (err.name === 'TimeoutError' || err.name === 'AbortError');
    return buildErrorJson(
      isTimeout ? 504 : 502,
      'SERVICE_UNAVAILABLE',
      isTimeout
        ? 'Máy chủ phản hồi quá thời gian cho phép. Vui lòng thử lại.'
        : 'Không thể kết nối tới máy chủ Backend. Vui lòng thử lại.',
    );
  }
}
