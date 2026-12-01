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
  'allow',
] as const;

const INVALID_SEGMENT_RE = /(\.\.|\\|[\u0000-\u001F\u007F])/;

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

  const headers = new Headers();
  for (const name of ALLOWED_REQUEST_HEADERS) {
    const val = request.headers.get(name);
    if (val) headers.set(name, val);
  }

  const hasBody = request.method !== 'GET' && request.method !== 'HEAD';
  const body = hasBody ? await request.arrayBuffer() : undefined;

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
