const TOKEN_STORAGE_KEY = 'whatshub_auth_token';

export function getStoredToken() {
  try {
    return localStorage.getItem(TOKEN_STORAGE_KEY) || '';
  } catch {
    return '';
  }
}

export function setStoredToken(token) {
  try {
    if (token) {
      localStorage.setItem(TOKEN_STORAGE_KEY, token);
    } else {
      localStorage.removeItem(TOKEN_STORAGE_KEY);
    }
  } catch {
    // ignore storage errors
  }
}

async function request(path, options = {}) {
  const token = getStoredToken();
  const headers = {
    'Content-Type': 'application/json',
    ...(token ? { 'X-WhatsHub-Token': token } : {}),
    ...(options.headers || {}),
  };

  const res = await fetch(path, {
    ...options,
    headers,
  });

  const data = await res.json().catch(() => ({}));
  if (!res.ok) {
    const err = new Error(data.error || `Request failed (${res.status})`);
    err.status = res.status;
    err.authRequired = Boolean(data.authRequired);
    throw err;
  }
  return data;
}

export const api = {
  health: () => request('/api/health'),
  verifyPin: (pin) =>
    request('/api/auth/verify', {
      method: 'POST',
      body: JSON.stringify({ pin }),
    }),
  listAccounts: () => request('/api/accounts'),
  createAccount: (label = '') =>
    request('/api/accounts', {
      method: 'POST',
      body: JSON.stringify({ label }),
    }),
  updateLabel: (id, label) =>
    request(`/api/accounts/${encodeURIComponent(id)}`, {
      method: 'PATCH',
      body: JSON.stringify({ label }),
    }),
  getQr: (id) => request(`/api/accounts/${encodeURIComponent(id)}/qr`),
  reconnectAccount: (id) =>
    request(`/api/accounts/${encodeURIComponent(id)}/reconnect`, {
      method: 'POST',
    }),
  deleteAccount: (id, logoutRemote = true) =>
    request(
      `/api/accounts/${encodeURIComponent(id)}?logout=${logoutRemote ? 'true' : 'false'}`,
      { method: 'DELETE' }
    ),
  getChats: (id, q = '') =>
    request(
      `/api/accounts/${encodeURIComponent(id)}/chats${q ? `?q=${encodeURIComponent(q)}` : ''}`
    ),
  getMessages: (id, jid, limit = 100) =>
    request(
      `/api/accounts/${encodeURIComponent(id)}/chats/${encodeURIComponent(jid)}/messages?limit=${limit}`
    ),
  markChatRead: (id, jid) =>
    request(
      `/api/accounts/${encodeURIComponent(id)}/chats/${encodeURIComponent(jid)}/read`,
      { method: 'POST' }
    ),
  sendMessage: (id, to, text) =>
    request(`/api/accounts/${encodeURIComponent(id)}/messages`, {
      method: 'POST',
      body: JSON.stringify({ to, text }),
    }),
};
