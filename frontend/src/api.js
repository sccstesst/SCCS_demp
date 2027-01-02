// Same-origin requests work behind the Docker Nginx proxy and Vite's local /api proxy.
const API_BASE = import.meta.env.VITE_API_BASE || '';

async function request(path, options = {}, token) {
  const headers = {
    'Content-Type': 'application/json',
    ...(token ? { Authorization: `Bearer ${token}` } : {}),
    ...(options.headers || {})
  };
  const res = await fetch(`${API_BASE}${path}`, { ...options, headers });
  if (res.status === 204) return null;
  const text = await res.text();
  let data = null;
  if (text) {
    try { data = JSON.parse(text); }
    catch {
      if (res.ok) throw new Error('API trả về dữ liệu không đúng định dạng JSON.');
      data = { message: text.slice(0, 240) };
    }
  }
  if (!res.ok) {
    const detail = data?.message || data?.detail || data?.error;
    const error = new Error(typeof detail === 'string' ? detail : `HTTP ${res.status}`);
    error.status = res.status;
    throw error;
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
  getCurrentUser: (token) =>
    request('/api/auth/me', { method: 'GET' }, token),
  getMyProfile: (token) =>
    request('/api/students/me', { method: 'GET' }, token),
  updateMyProfile: (payload, token) =>
    request('/api/students/me', { method: 'PUT', body: JSON.stringify(payload) }, token),
  changeMyPassword: (payload, token) =>
    request('/api/students/me/password', { method: 'PUT', body: JSON.stringify(payload) }, token),
  listStudents: (token) =>
    request('/api/admin/students', { method: 'GET' }, token),
  mqttMonitor: (token) =>
    request('/api/admin/mqtt-monitor', { method: 'GET' }, token),
  createStudent: (payload, token) =>
    request('/api/admin/students', { method: 'POST', body: JSON.stringify(payload) }, token),
  resolveCabinetQr: (qrToken) =>
    request(`/api/cabinets/qr/${encodeURIComponent(qrToken)}`),
  currentCabinetSession: (cabinetId, token) =>
    request(`/api/cabinets/${cabinetId}/access-session/current`, { method: 'GET' }, token),
  reserveCabinet: (cabinetId, token) =>
    request(`/api/cabinets/${cabinetId}/access-session`, { method: 'POST' }, token),
  openCabinet: (cabinetId, sessionId, token) =>
    request(`/api/cabinets/${cabinetId}/access-session/${encodeURIComponent(sessionId)}/open`, { method: 'POST' }, token),
  endCabinetSession: (cabinetId, sessionId, token) =>
    request(`/api/cabinets/${cabinetId}/access-session/${encodeURIComponent(sessionId)}/end`, {
      method: 'POST', body: JSON.stringify({ doorClosed: true })
    }, token),
  locations: (token) => request('/api/admin/locations', { method: 'GET' }, token),
  createLocation: (payload, token) =>
    request('/api/admin/locations', { method: 'POST', body: JSON.stringify(payload) }, token),
  updateLocation: (locationId, payload, token) =>
    request(`/api/admin/locations/${locationId}`, { method: 'PUT', body: JSON.stringify(payload) }, token),
  cabinets: (token) => request('/api/admin/cabinets', { method: 'GET' }, token),
  createCabinet: (payload, token) =>
    request('/api/admin/cabinets', { method: 'POST', body: JSON.stringify(payload) }, token),
  updateCabinet: (cabinetId, payload, token) =>
    request(`/api/admin/cabinets/${cabinetId}`, { method: 'PUT', body: JSON.stringify(payload) }, token),
  cabinetQrSvg: async (cabinetId, token) => {
    const res = await fetch(`${API_BASE}/api/admin/cabinets/${cabinetId}/qr.svg`, {
      headers: { Authorization: `Bearer ${token}` }
    });
    if (!res.ok) throw new Error(`Không tải được QR (HTTP ${res.status})`);
    return res.blob();
  }
};
