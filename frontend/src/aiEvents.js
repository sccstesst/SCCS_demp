export const actionLabels = { TAKE: 'Lấy hàng', RETURN: 'Đặt lại', UNKNOWN: 'Chưa xác định' }

export function createAiClient(baseUrl = '/ai', fetcher = globalThis.fetch) {
  const base = baseUrl.replace(/\/+$/, '')
  async function request(path, signal, body) {
    const options = body === undefined ? { signal } : {
      method: 'POST', signal, headers: { 'Content-Type': 'application/json' }, body: JSON.stringify(body)
    }
    const response = await fetcher(`${base}${path}`, options)
    if (!response.ok) {
      const error = new Error(response.status === 404 ? 'Không tìm thấy phiên theo dõi đang hoạt động.' :
        response.status === 409 ? 'Mã phiên đã tồn tại. Hãy chọn mã khác.' :
          response.status === 422 ? 'Dữ liệu hoặc cấu hình chưa đúng định dạng API.' : `Dịch vụ AI trả về HTTP ${response.status}.`)
      error.status = response.status
      throw error
    }
    return response.json()
  }
  return {
    health: signal => request('/health', signal),
    events: (session, signal) => request(`/sessions/${encodeURIComponent(session)}/events`, signal),
    start: (session, cabinet, signal, config) => request('/sessions/start', signal, {
      session_id: session, cabinet_id: cabinet, ...(config ? { config } : {})
    }),
    frame: (session, frame, signal) => request(`/sessions/${encodeURIComponent(session)}/frames`, signal, frame),
    end: (session, signal) => request(`/sessions/${encodeURIComponent(session)}/end`, signal, {})
  }
}

export function makeDetectionFrame(index, timestamp, sku, zone) {
  const y = { tray: 0.55, interaction: 0.25, outside: 0.05 }[zone]
  if (y === undefined) throw new Error('Vùng không hợp lệ.')
  return { frame_index: index, timestamp_ms: timestamp, detections: [{
    track_id: 1, sku, confidence: 0.92, bbox: [0.26, y - 0.05, 0.34, y + 0.05]
  }] }
}

export function sampleZones() {
  return ['tray', 'tray', 'interaction', 'outside', 'outside', 'interaction', 'tray', 'tray']
}

export function parseDetections(text) {
  let detections
  try { detections = JSON.parse(text) } catch { throw new Error('JSON detections không hợp lệ.') }
  if (!Array.isArray(detections) || detections.some(d => !d || !Number.isInteger(d.track_id) ||
    typeof d.sku !== 'string' || !d.sku.trim() || typeof d.confidence !== 'number' ||
    d.confidence < 0 || d.confidence > 1 || !Array.isArray(d.bbox) || d.bbox.length !== 4 ||
    d.bbox.some(n => typeof n !== 'number' || !Number.isFinite(n) || n < 0 || n > 1) ||
    d.bbox[0] >= d.bbox[2] || d.bbox[1] >= d.bbox[3])) {
    throw new Error('Mỗi detection cần track_id, sku, confidence từ 0 đến 1 và bbox hợp lệ.')
  }
  return detections
}

export function filterEvents(events, action, cabinet) {
  return events.filter(event => (action === 'ALL' || event.action === action) &&
    (cabinet === 'ALL' || event.cabinet_id === cabinet))
    .sort((a, b) => (Date.parse(b.timestamp) || 0) - (Date.parse(a.timestamp) || 0))
}

export function formatEventTime(value) {
  const date = new Date(value)
  return value && !Number.isNaN(date.getTime()) ? date.toLocaleString('vi-VN') : '—'
}
