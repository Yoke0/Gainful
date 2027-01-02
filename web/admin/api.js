export class ApiError extends Error {
  constructor(status, message, options) {
    super(message);
    this.name = 'ApiError';
    this.status = status;
    this.code = options && options.code ? options.code : null;
    this.requestId = options && options.requestId ? options.requestId : null;
    this.retryAfter = options && options.retryAfter ? options.retryAfter : null;
  }
}

let accessToken = null;
let refreshPromise = null;

async function refreshSession() {
  if (!refreshPromise) {
    refreshPromise = (async () => {
      try {
        const res = await fetch('/api/web/auth/refresh', {
          method: 'POST',
          credentials: 'same-origin',
          headers: { Accept: 'application/json' },
        });
        if (!res.ok) {
          accessToken = null;
          return null;
        }
        const data = await res.json();
        accessToken = data && data.accessToken ? data.accessToken : null;
        return accessToken;
      } catch (error) {
        accessToken = null;
        return null;
      } finally {
        refreshPromise = null;
      }
    })();
  }
  return refreshPromise;
}

async function parseError(res) {
  let payload = null;
  try {
    payload = await res.json();
  } catch (error) {
    payload = null;
  }
  const message = payload && payload.message ? payload.message : '请求失败（HTTP ' + res.status + '）';
  const retryAfter = Number(res.headers.get('Retry-After'));
  return new ApiError(res.status, message, {
    code: payload ? payload.code : null,
    requestId: payload ? payload.requestId : null,
    retryAfter: retryAfter > 0 ? retryAfter : null,
  });
}

export async function request(path, options) {
  const opts = options || {};
  const method = opts.method || 'GET';
  const headers = Object.assign({ Accept: 'application/json' }, opts.headers || {});
  if (accessToken && !headers.Authorization) {
    headers.Authorization = 'Bearer ' + accessToken;
  }
  const init = {
    method: method,
    credentials: 'same-origin',
    headers: headers,
    signal: opts.signal,
  };
  if (opts.body !== undefined) {
    headers['Content-Type'] = 'application/json';
    init.body = JSON.stringify(opts.body);
  }
  let res;
  try {
    res = await fetch(path, init);
  } catch (error) {
    if (error && error.name === 'AbortError') throw error;
    throw new ApiError(0, '网络连接失败，请稍后重试');
  }
  if (res.status === 401 && opts.retryOn401 !== false) {
    const refreshedToken = await refreshSession();
    if (refreshedToken) {
      return request(path, Object.assign({}, opts, { retryOn401: false }));
    }
    window.dispatchEvent(new CustomEvent('admin:unauthorized'));
    throw new ApiError(401, '登录已过期，请重新登录');
  }
  if (res.status === 403) {
    window.dispatchEvent(new CustomEvent('admin:forbidden'));
  }
  if (!res.ok) {
    throw await parseError(res);
  }
  if (res.status === 204) return null;
  const text = await res.text();
  if (!text) return null;
  try {
    return JSON.parse(text);
  } catch (error) {
    throw new ApiError(res.status, '服务端返回了无法解析的数据');
  }
}

export function apiGet(path, params, signal) {
  let url = path;
  if (params) {
    const search = new URLSearchParams();
    Object.keys(params).forEach((key) => {
      const value = params[key];
      if (value !== undefined && value !== null && value !== '') {
        search.set(key, String(value));
      }
    });
    const query = search.toString();
    if (query) url = path + '?' + query;
  }
  return request(url, { signal: signal });
}

export function apiPost(path, body, signal) {
  return request(path, { method: 'POST', body: body, signal: signal });
}

async function rawJson(path, init, fallbackMessage) {
  let res;
  try {
    res = await fetch(path, init);
  } catch (error) {
    throw new ApiError(0, '网络连接失败，请稍后重试');
  }
  if (!res.ok) {
    throw await parseError(res);
  }
  if (res.status === 204) return null;
  const text = await res.text();
  return text ? JSON.parse(text) : null;
}

export async function login(username, password) {
  const auth = await rawJson('/api/web/auth/login', {
    method: 'POST',
    credentials: 'same-origin',
    headers: { 'Content-Type': 'application/json', Accept: 'application/json' },
    body: JSON.stringify({ username: username, password: password, device: describeBrowser() }),
  });
  const token = auth && auth.accessToken;
  if (!token) {
    throw new ApiError(500, '登录响应缺少访问令牌');
  }
  let meRes;
  try {
    meRes = await fetch('/api/admin/me', {
      headers: { Accept: 'application/json', Authorization: 'Bearer ' + token },
    });
  } catch (error) {
    await revokeSessionToken(token);
    throw new ApiError(0, '网络连接失败，请稍后重试');
  }
  if (!meRes.ok) {
    const failure = await parseError(meRes);
    await revokeSessionToken(token);
    if (meRes.status === 403) {
      throw new ApiError(403, '当前账号没有管理员权限');
    }
    throw failure;
  }
  const me = await meRes.json();
  try {
    const commitRes = await fetch('/api/web/auth/commit', {
      method: 'POST',
      credentials: 'same-origin',
      headers: { Accept: 'application/json', Authorization: 'Bearer ' + token },
    });
    if (!commitRes.ok) {
      const failure = await parseError(commitRes);
      await revokeSessionToken(token);
      throw failure;
    }
  } catch (error) {
    if (error && error.name === 'ApiError') throw error;
    await revokeSessionToken(token);
    throw new ApiError(0, '登录提交失败，请稍后重试');
  }
  accessToken = token;
  return me;
}

async function revokeSessionToken(token) {
  try {
    await fetch('/api/web/auth/logout', {
      method: 'POST',
      credentials: 'same-origin',
      headers: { Accept: 'application/json', Authorization: 'Bearer ' + token },
    });
  } catch (error) {
    // Best-effort cleanup: the login failure reported to the user takes precedence.
  }
}

function describeBrowser() {
  const ua = navigator.userAgent || '';
  let model = '浏览器';
  if (ua.includes('Edg/')) model = 'Edge';
  else if (ua.includes('Chrome/')) model = 'Chrome';
  else if (ua.includes('Firefox/')) model = 'Firefox';
  else if (ua.includes('Safari/')) model = 'Safari';
  const platform = navigator.platform || '';
  let osVersion = platform;
  if (platform.includes('Mac')) osVersion = 'macOS';
  else if (platform.includes('Win')) osVersion = 'Windows';
  else if (platform.includes('Linux')) osVersion = 'Linux';
  return { platform: 'web', model: model, osVersion: osVersion || undefined, appVersion: 'admin' };
}

export async function logout() {
  const token = accessToken;
  try {
    const headers = { Accept: 'application/json' };
    if (token) headers.Authorization = 'Bearer ' + token;
    await fetch('/api/web/auth/logout', {
      method: 'POST',
      credentials: 'same-origin',
      headers: headers,
    });
  } catch (error) {
    // The local UI still returns to the login screen if the network is unavailable.
  } finally {
    accessToken = null;
  }
}

export function fetchMe(signal) {
  return apiGet('/api/admin/me', null, signal);
}
