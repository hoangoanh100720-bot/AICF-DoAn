export class ApiError extends Error {
  constructor(status, message, details = []) {
    super(message);
    this.name = 'ApiError';
    this.status = status;
    this.details = details;
  }
}

export class HttpClient {
  constructor({ baseUrl, getToken, onUnauthorized, timeoutMs = 30_000 }) {
    this.baseUrl = baseUrl;
    this.getToken = getToken;
    this.onUnauthorized = onUnauthorized;
    this.timeoutMs = timeoutMs;
  }

  async request(method, path, body, query) {
    const url = new URL(this.baseUrl() + path, window.location.href);
    for (const [k, v] of Object.entries(query || {})) {
      if (v !== undefined && v !== null && v !== '') url.searchParams.set(k, v);
    }
    const headers = { Accept: 'application/json' };
    if (body !== undefined) headers['Content-Type'] = 'application/json';
    const token = this.getToken();
    if (token) headers.Authorization = 'Bearer ' + token;

    const controller = new AbortController();
    const timer = setTimeout(() => controller.abort(), this.timeoutMs);
    let res;
    try {
      res = await fetch(url, {
        method,
        headers,
        body: body === undefined ? undefined : JSON.stringify(body),
        signal: controller.signal,
      });
    } catch (e) {
      throw new ApiError(0, e.name === 'AbortError'
        ? 'Máy chủ phản hồi quá lâu, vui lòng thử lại'
        : 'Không kết nối được máy chủ. Kiểm tra mạng hoặc địa chỉ máy chủ.');
    } finally {
      clearTimeout(timer);
    }

    if (res.status === 204) return null;
    const data = await res.json().catch(() => null);
    if (!res.ok) {
      if (res.status === 401 && token && this.onUnauthorized) this.onUnauthorized();
      throw new ApiError(res.status, (data && data.message) || `Lỗi ${res.status}`, (data && data.details) || []);
    }
    return data;
  }

  get(path, query) { return this.request('GET', path, undefined, query); }
  post(path, body) { return this.request('POST', path, body ?? {}); }
  put(path, body) { return this.request('PUT', path, body ?? {}); }
  patch(path, body) { return this.request('PATCH', path, body ?? {}); }
  delete(path, query) { return this.request('DELETE', path, undefined, query); }
}
