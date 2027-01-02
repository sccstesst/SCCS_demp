export async function fusionRequest(path, body) {
  const token = localStorage.getItem('sccs_token') || ''
  const response = await fetch('/api/admin/ai-fusion' + path, {
    method: body === undefined ? 'GET' : 'POST',
    headers: { 'Content-Type': 'application/json', ...(token ? { Authorization: `Bearer ${token}` } : {}) },
    ...(body === undefined ? {} : { body: JSON.stringify(body) })
  })
  const data = await response.json().catch(() => null)
  if (!response.ok) throw new Error(data?.message || data?.detail || `HTTP ${response.status}`)
  return data
}
