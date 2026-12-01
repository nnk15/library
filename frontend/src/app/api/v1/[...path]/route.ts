import { NextRequest, NextResponse } from 'next/server';

export const runtime = 'nodejs';
export const dynamic = 'force-dynamic';

const ALLOWED_REQUEST_HEADERS = [
  'accept',
  'accept-language',
  'content-type',
  'cookie',
  'origin',
  'x-csrf-token',
] as const;

const ALLOWED_RESPONSE_HEADERS = [
  'content-type',
  'retry-after',
  'cache-control',
] as const;

const INVALID_SEGMENT_RE = /(\.\.|\\|[\u0000-\u001F\u007F])/;

function buildErrorJson(status: number, code: string, message: string) {
  return NextResponse.json(
    {
      error: {
        code,
        message,
        requestId: crypto.randomUUID(),
      },
    },
    {
      status,
      headers: { 'cache-control': 'no-store' },
    },
  );
}

async function proxyRequest(
  request: NextRequest,
  context: { params: Promise<{ path: string[] }> },
) {
  const backendUrl = process.env.BACKEND_URL?.replace(/\/+$/, '');
  if (!backendUrl) {
    return buildErrorJson(503, 'SERVICE_UNAVAILABLE', 'Backend upstream chưa được cấu hình.');
  }

  const { path } = await context.params;
  if (!path || path.length === 0 || path.some((seg) => !seg || INVALID_SEGMENT_RE.test(seg))) {
    return buildErrorJson(400, 'BAD_REQUEST', 'Đường dẫn API không hợp lệ.');
  }

  const encodedPath = path.map((seg) => encodeURIComponent(seg)).join('/');
  const query = request.nextUrl.search || '';
  const targetUrl = `${backendUrl}/api/v1/${encodedPath}${query}`;

  const headers = new Headers();
  for (const name of ALLOWED_REQUEST_HEADERS) {
    const val = request.headers.get(name);
    if (val) headers.set(name, val);
  }

  const hasBody = request.method !== 'GET' && request.method !== 'HEAD';
  const body = hasBody ? await request.arrayBuffer() : undefined;

  let upstream: Response;
  try {
    upstream = await fetch(targetUrl, {
      method: request.method,
      headers,
      body,
      redirect: 'manual',
      cache: 'no-store',
      signal: AbortSignal.timeout(30_000),
    });
  } catch (err) {
    const isTimeout = err instanceof Error && err.name === 'TimeoutError';
    return buildErrorJson(
      isTimeout ? 504 : 502,
      'SERVICE_UNAVAILABLE',
      isTimeout
        ? 'Máy chủ phản hồi quá thời gian cho phép. Vui lòng thử lại.'
        : 'Không thể kết nối tới máy chủ Backend. Vui lòng thử lại.',
    );
  }

  const resHeaders = new Headers();
  for (const name of ALLOWED_RESPONSE_HEADERS) {
    const val = upstream.headers.get(name);
    if (val) resHeaders.set(name, val);
  }
  if (!resHeaders.has('cache-control')) {
    resHeaders.set('cache-control', 'no-store');
  }

  const setCookies =
    typeof upstream.headers.getSetCookie === 'function' ? upstream.headers.getSetCookie() : [];
  for (const cookie of setCookies) {
    resHeaders.append('set-cookie', cookie);
  }

  if (upstream.status === 204 || upstream.status === 304) {
    return new NextResponse(null, { status: upstream.status, headers: resHeaders });
  }

  const resBody = await upstream.arrayBuffer();
  return new NextResponse(resBody, {
    status: upstream.status,
    headers: resHeaders,
  });
}

export const GET = proxyRequest;
export const POST = proxyRequest;
export const PUT = proxyRequest;
export const PATCH = proxyRequest;
export const DELETE = proxyRequest;
