const API_BASE = import.meta.env.VITE_API_BASE || 'http://localhost:8080';

async function request(path, options = {}, token) {
  const headers = {
    'Content-Type': 'application/json',
    ...(token ? { Authorization: `Bearer ${token}` } : {}),
    ...(options.headers || {})
  };
  const res = await fetch(`${API_BASE}${path}`, { ...options, headers });
  if (res.status === 204) return null;
  const text = await res.text();
  const data = text ? JSON.parse(text) : null;
  if (!res.ok) {
    const message = data?.message || data?.error || `HTTP ${res.status}`;
    throw new Error(message);
  }
  return data;
}

export const api = {
  login: (payload) =>
    request('/api/auth/login', { method: 'POST', body: JSON.stringify(payload) }),
  register: (payload) =>
    request('/api/auth/register', { method: 'POST', body: JSON.stringify(payload) }),
  logout: (token) =>
    request('/api/auth/logout', { method: 'POST' }, token),
  getMyProfile: (token) =>
    request('/api/students/me', { method: 'GET' }, token),
  updateMyProfile: (payload, token) =>
    request('/api/students/me', { method: 'PUT', body: JSON.stringify(payload) }, token),
  changeMyPassword: (payload, token) =>
    request('/api/students/me/password', { method: 'PUT', body: JSON.stringify(payload) }, token),
  listStudents: (token) =>
    request('/api/admin/students', { method: 'GET' }, token),
  createStudent: (payload, token) =>
    request('/api/admin/students', { method: 'POST', body: JSON.stringify(payload) }, token)
};
