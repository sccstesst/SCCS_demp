import { useEffect, useRef, useState } from 'react'
import { makeDetectionFrame, parseDetections, sampleZones } from './aiEvents.js'

export default function AiSessionFlow({ client, session, onStarted, onEnded, onBusyChange }) {
  const [newId, setNewId] = useState(() => `DEMO-${Date.now()}`)
  const [cabinet, setCabinet] = useState('CAB-01')
  const [configText, setConfigText] = useState('')
  const [customConfig, setCustomConfig] = useState(false)
  const [owned, setOwned] = useState('')
  const [sku, setSku] = useState('PEPSI')
  const [zone, setZone] = useState('tray')
  const [rawDetections, setRawDetections] = useState('[{"track_id":1,"sku":"PEPSI","confidence":0.92,"bbox":[0.26,0.5,0.34,0.6]}]')
  const [frameCount, setFrameCount] = useState(0)
  const [busy, setBusy] = useState(false)
  const [confirmEnd, setConfirmEnd] = useState(false)
  const [message, setMessage] = useState('')
  const [error, setError] = useState('')
  const [summary, setSummary] = useState(null)
  const cursor = useRef({ index: 0, timestamp: 0 })

  useEffect(() => { setConfirmEnd(false) }, [session])

  async function run(operation) {
    setBusy(true); onBusyChange(true); setError(''); setMessage('')
    try { await operation() }
    catch (err) { setError(err instanceof TypeError ? 'Không kết nối được dịch vụ AI.' : err.message) }
    finally { setBusy(false); onBusyChange(false) }
  }

  function start(e) {
    e.preventDefault()
    const id = newId.trim(), cabinetId = cabinet.trim()
    if (!id || !cabinetId) return
    if (/[/?#]/.test(id)) { setError('Mã phiên không được chứa /, ? hoặc #.'); return }
    run(async () => {
      let config
      if (configText.trim()) {
        try { config = JSON.parse(configText) } catch { throw new Error('Cấu hình vùng phải là JSON hợp lệ.') }
        if (!config || typeof config !== 'object' || Array.isArray(config)) throw new Error('Cấu hình vùng phải là một đối tượng JSON.')
        config = { ...config, cabinet_id: cabinetId }
      }
      await client.start(id, cabinetId, undefined, config)
      cursor.current = { index: 0, timestamp: 0 }
      setFrameCount(0); setOwned(id); setSummary(null); setCustomConfig(!!config)
      onStarted(id); setMessage('Đã tạo phiên thử nghiệm.')
    })
  }

  async function sendFrame(id, detections) {
    const next = cursor.current
    const timestamp = Math.max(Date.now(), next.timestamp + 100)
    await client.frame(id, { frame_index: next.index, timestamp_ms: timestamp, detections })
    cursor.current = { index: next.index + 1, timestamp }
    setFrameCount(next.index + 1)
  }

  async function sendZone(id, nextZone) {
    const frame = makeDetectionFrame(0, 0, sku.trim(), nextZone)
    await sendFrame(id, frame.detections)
  }

  function sendSample() {
    run(async () => {
      for (const [index, nextZone] of sampleZones().entries()) {
        if (index) await new Promise(resolve => setTimeout(resolve, 100))
        await sendZone(owned, nextZone)
      }
      setMessage('Đã gửi chuỗi lấy và đặt lại. Nhật ký sẽ cập nhật khi làm mới.')
    })
  }

  function end() {
    const id = session
    run(async () => {
      const previous = await client.events(id)
      const result = await client.end(id)
      const byId = new Map([...previous, ...(result.flushed_events || [])].map(event => [event.event_id, event]))
      setSummary({ ...result, events: [...byId.values()] }); setConfirmEnd(false)
      if (owned === id) { setOwned(''); setFrameCount(0); setNewId(`DEMO-${Date.now()}`) }
      onEnded(id); setMessage('Đã kết thúc phiên.')
    })
  }

  return <section className="ai-panel ai-flow" aria-label="Luồng phiên AI">
    <h2>Luồng phiên AI</h2><p>Tạo phiên thử nghiệm, gửi dữ liệu phát hiện và kết thúc phiên.</p>
    {error && <p className="ai-warning" role="alert">{error}</p>}
    {message && <p className="ai-flow-message" role="status">{message}</p>}
    <div className="ai-flow-step"><h3>1. Tạo phiên</h3>
      {owned ? <p>Phiên thử nghiệm đang mở · <strong>{owned}</strong> {session !== owned &&
        <button type="button" className="ai-secondary" disabled={busy} onClick={() => onStarted(owned)}>Theo dõi phiên vừa tạo</button>}</p> :
        <form onSubmit={start}>
          <div className="ai-session">
            <label>Mã phiên mới<input required value={newId} onChange={e => setNewId(e.target.value)} /></label>
            <label>Mã tủ<input required value={cabinet} onChange={e => setCabinet(e.target.value)} /></label>
            <button disabled={busy}>Tạo phiên AI</button>
          </div>
          <details className="ai-raw"><summary>Cấu hình vùng tùy chọn</summary>
            <label>JSON ZoneConfig<textarea value={configText} onChange={e => setConfigText(e.target.value)} rows={5} placeholder={'{"tray_zones":{"TRAY_A":[0.05,0.45,0.95,0.70]}}'} /></label>
            <p>Để trống để dùng cấu hình mặc định. Mã tủ lấy từ ô phía trên.</p>
          </details>
        </form>}
    </div>
    <div className="ai-flow-step"><h3>2. Gửi frame thử nghiệm</h3>
      {owned && session === owned ? <>
        <p>Đã gửi {frameCount} frame. {customConfig ? 'Phiên dùng cấu hình vùng tùy chỉnh.' : 'Các vùng dùng cấu hình mặc định của dịch vụ AI.'}</p>
        {!customConfig && <div className="ai-session">
          <label>SKU<input required value={sku} onChange={e => setSku(e.target.value)} /></label>
          <label>Vùng<select value={zone} onChange={e => setZone(e.target.value)}>
            <option value="tray">Khay</option><option value="interaction">Tương tác</option><option value="outside">Bên ngoài</option>
          </select></label>
          <button type="button" disabled={busy || !sku.trim()} onClick={() => run(async () => {
            await sendZone(owned, zone); setMessage('Đã gửi frame.')
          })}>Gửi một frame</button>
          <button type="button" className="ai-secondary" disabled={busy || !sku.trim()} onClick={sendSample}>Chạy chuỗi lấy / đặt lại</button>
        </div>}
        <details className="ai-raw"><summary>Gửi detections JSON</summary>
          <label>Danh sách detections<textarea value={rawDetections} onChange={e => setRawDetections(e.target.value)} rows={5} /></label>
          <p>Dùng mảng rỗng [] cho frame không có đối tượng. Chỉ số frame và thời gian được tạo tự động.</p>
          <button type="button" disabled={busy} onClick={() => run(async () => {
            await sendFrame(owned, parseDetections(rawDetections)); setMessage('Đã gửi frame JSON.')
          })}>Gửi JSON</button>
        </details>
      </> : <p>Chỉ gửi frame mẫu vào phiên được tạo tại trang này. Phiên camera nhận frame từ tiến trình camera.</p>}
    </div>
    <div className="ai-flow-step"><h3>3. Kết thúc phiên</h3>
      {session ? <>
        <p>Phiên đang chọn · <strong>{session}</strong></p>
        {confirmEnd ? <div className="ai-controls ai-confirm"><span>Kết thúc sẽ xóa phiên khỏi bộ nhớ và có thể dừng luồng camera đang theo dõi.</span>
          <button type="button" disabled={busy} onClick={end}>Xác nhận kết thúc</button>
          <button type="button" className="ai-secondary" disabled={busy} onClick={() => setConfirmEnd(false)}>Hủy</button></div> :
          <button type="button" className="ai-secondary" disabled={busy} onClick={() => setConfirmEnd(true)}>Kết thúc phiên</button>}
      </> : <p>Chọn một phiên để kết thúc.</p>}
      {summary && <div className="ai-flow-result" role="status">Phiên {summary.session_id} đã kết thúc · Tổng {summary.total_events} sự kiện.
        {!!summary.events?.length && <ul>{summary.events.map(event =>
          <li key={event.event_id}>{event.action} · {event.sku} · {event.event_id}</li>)}</ul>}</div>}
    </div>
  </section>
}
