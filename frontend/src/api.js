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
    request('/api/admin/students', { method: 'POST', body: JSON.stringify(payload) }, token),

  // SCCS-17: OTP & Auto Payment
  requestOtp: (payload, token) =>
    request('/api/otp/request', { method: 'POST', body: JSON.stringify(payload) }, token),
  verifyOtp: (payload, token) =>
    request('/api/otp/verify', { method: 'POST', body: JSON.stringify(payload) }, token),
  getAutoPayment: (token) =>
    request('/api/students/me/auto-payment', { method: 'GET' }, token),
  updateAutoPayment: (payload, token) =>
    request('/api/students/me/auto-payment', { method: 'PUT', body: JSON.stringify(payload) }, token),

  // SCCS-17: Operations (OPERATOR / ADMIN)
  getOperationsPermissions: (token) =>
    request('/api/operations/permissions', { method: 'GET' }, token),
  handleException: (payload, token) =>
    request('/api/operations/exceptions/handle', { method: 'POST', body: JSON.stringify(payload) }, token),
  adjustInventory: (payload, token) =>
    request('/api/operations/inventory/adjust', { method: 'POST', body: JSON.stringify(payload) }, token),

  // SCCS-17: Admin RBAC & Audit Logs
  listAccounts: (token) =>
    request('/api/admin/accounts', { method: 'GET' }, token),
  updateAccountRole: (id, role, token) =>
    request(`/api/admin/accounts/${id}/role`, { method: 'PATCH', body: JSON.stringify({ role }) }, token),
  updateAccountStatus: (id, enabled, token) =>
    request(`/api/admin/accounts/${id}/status`, { method: 'PATCH', body: JSON.stringify({ enabled }) }, token),
  listAuditLogs: (action, token) => {
    const query = action ? `?action=${encodeURIComponent(action)}` : '';
    return request(`/api/admin/audit-logs${query}`, { method: 'GET' }, token);
  }
};
