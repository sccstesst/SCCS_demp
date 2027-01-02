export function parseCabinetQr(value) {
  const text = String(value || '').trim()
  let token = text
  if (/^https?:\/\//i.test(text) || text.startsWith('/')) {
    let url
    try { url = new URL(text, 'http://localhost') } catch { throw new Error('Đường dẫn QR không hợp lệ.') }
    if (!url.pathname.endsWith('/cabinet.html')) throw new Error('QR không phải đường dẫn tủ SCCS.')
    token = url.searchParams.get('qr') || ''
  }
  if (!/^[A-Za-z0-9_-]+$/.test(token)) throw new Error('Không tìm thấy mã tủ hợp lệ trong QR.')
  return token
}

export function scaleReading(cabinet, monitor, now = Date.now()) {
  if (!cabinet || !monitor) return { kind: 'waiting' }
  // Cabinet device IDs use the lowercase cabinet code in the backend.
  if (String(cabinet.code).toLowerCase() !== String(monitor.cabinetId).toLowerCase()) return { kind: 'mismatch' }
  const state = monitor.state
  if (!state?.brokerConnected || !state.deviceOnline || !state.scaleOnline) return { kind: 'offline' }
  const timestamp = Date.parse(monitor.lastWeightReceivedAt)
  const limit = Number(monitor.staleAfterSeconds) * 1000
  if (!Number.isFinite(timestamp) || !Number.isFinite(limit) || limit <= 0 || now - timestamp > limit || timestamp > now + 5000 ||
      typeof state.grams !== 'number' || !Number.isFinite(state.grams)) return { kind: 'stale' }
  return { kind: 'fresh', grams: state.grams, timestamp }
}

export function appendReading(history, reading) {
  if (reading.kind !== 'fresh' || history.at(-1)?.timestamp === reading.timestamp) return history
  return [...history, { timestamp: reading.timestamp, grams: reading.grams }].slice(-60)
}
