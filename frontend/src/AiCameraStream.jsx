import { useEffect, useRef, useState } from 'react'
import { actionLabels } from './aiEvents.js'
import { fusionRequest } from './fusionApi.js'

const base = (import.meta.env.VITE_AI_BASE_URL || '/ai').replace(/\/+$/, '')

function drawOverlay(canvas, result) {
  if (!canvas) return
  const ctx = canvas.getContext('2d')
  const { width: w, height: h } = canvas
  ctx.clearRect(0, 0, w, h)
  if (!result) return
  const box = (bounds, color, label) => {
    const [x1, y1, x2, y2] = bounds
    ctx.strokeStyle = color; ctx.lineWidth = 2
    ctx.strokeRect(x1 * w, y1 * h, (x2 - x1) * w, (y2 - y1) * h)
    ctx.font = '15px system-ui'; ctx.fillStyle = color
    ctx.fillText(label, x1 * w + 4, Math.max(17, y1 * h - 5))
  }
  for (const [name, bounds] of Object.entries(result.config?.tray_zones || {})) box(bounds, '#62ef9b', name)
  if (result.config?.interaction_zone) box(result.config.interaction_zone, '#ffd166', 'INTERACTION')
  for (const det of result.detections || []) box(det.bbox, '#64d9ff', `#${det.track_id} ${det.sku} ${Math.round(det.confidence * 100)}%`)
}

export default function AiCameraStream({ client, onStarted, onEnded, fusionSession }) {
  const video = useRef(null), overlay = useRef(null), media = useRef(null), owned = useRef(''), generation = useRef(0)
  const fusionId = useRef(null), pending = useRef(new Map())
  const [fusionPending, setFusionPending] = useState(0), [fusionError, setFusionError] = useState('')
  const [camera, setCamera] = useState(false)
  const [ready, setReady] = useState(null)
  const [busy, setBusy] = useState(false)
  const [liveId, setLiveId] = useState('')
  const [processing, setProcessing] = useState(false)
  const [session, setSession] = useState(() => `CAM-${Date.now()}`)
  const [cabinet, setCabinet] = useState('CAB-01')
  useEffect(() => {
    fusionId.current = fusionSession?.sessionId || null
    if (fusionSession && !liveId) { setSession(fusionSession.sessionId); setCabinet(fusionSession.cabinetId) }
  }, [fusionSession, liveId])

  useEffect(() => {
    let active = true, sending = false
    async function flush() {
      if (sending || !pending.current.size) return
      sending = true
      try {
        for (const [id, event] of pending.current) {
          await fusionRequest('/events', event)
          pending.current.delete(id)
          if (!active) return
          setFusionPending(pending.current.size)
        }
        if (active) setFusionError('')
      } catch (err) { if (active) setFusionError(err.message || 'Không gửi được sự kiện AI.') }
      finally { sending = false }
    }
    const timer = setInterval(flush, 2000)
    return () => { active = false; clearInterval(timer) }
  }, [])
  const [detections, setDetections] = useState([])
  const [recent, setRecent] = useState([])
  const [fps, setFps] = useState(0)
  const [error, setError] = useState('')

  async function check() {
    try {
      const res = await fetch(`${base}/vision/status`)
      if (!res.ok) throw new Error()
      setReady(await res.json())
    } catch { setReady({ ready: false }); setError('Không kết nối được dịch vụ nhận diện.') }
  }

  useEffect(() => {
    check()
    return () => {
      generation.current += 1
      media.current?.getTracks().forEach(track => track.stop())
      if (owned.current) fetch(`${base}/sessions/${encodeURIComponent(owned.current)}/end`, {
        method: 'POST', keepalive: true
      }).catch(() => {})
      owned.current = ''
    }
  }, [])

  async function openCamera() {
    setError(''); setBusy(true)
    const current = ++generation.current
    try {
      if (!navigator.mediaDevices?.getUserMedia) throw new Error('Camera cần trình duyệt hỗ trợ và localhost hoặc HTTPS.')
      const stream = await navigator.mediaDevices.getUserMedia({ video: { width: { ideal: 960 }, height: { ideal: 540 } }, audio: false })
      if (current !== generation.current) { stream.getTracks().forEach(t => t.stop()); return }
      media.current = stream; video.current.srcObject = stream
      await video.current.play()
      if (current === generation.current) setCamera(true)
    } catch (err) {
      media.current?.getTracks().forEach(t => t.stop()); media.current = null
      setError(err.name === 'NotAllowedError' ? 'Bạn chưa cấp quyền camera.' : err.message)
    } finally { if (current === generation.current) setBusy(false) }
  }

  async function startRecognition() {
    const id = session.trim(), cab = cabinet.trim()
    if (!id || !cab || /[/?#]/.test(id)) { setError('Nhập mã phiên và mã tủ hợp lệ.'); return }
    setBusy(true); setError('')
    try {
      await client.start(id, cab)
      owned.current = id; setLiveId(id); setProcessing(true); setRecent([]); setDetections([])
      onStarted(id)
    } catch (err) { setError(err.message || 'Không tạo được phiên AI.') }
    finally { setBusy(false) }
  }

  async function stopCamera() {
    generation.current += 1; setProcessing(false); setCamera(false); setBusy(true)
    media.current?.getTracks().forEach(t => t.stop()); media.current = null
    if (video.current) video.current.srcObject = null
    drawOverlay(overlay.current, null); setDetections([]); setFps(0)
    const id = owned.current
    if (id) {
      try { await client.end(id); onEnded(id) }
      catch (err) { setError('Không kết thúc được phiên AI. ' + err.message) }
      owned.current = ''; setLiveId(''); setSession(`CAM-${Date.now()}`)
    }
    setBusy(false)
  }

  useEffect(() => {
    if (!camera || !processing || !liveId) return
    const controller = new AbortController()
    const capture = document.createElement('canvas')
    const ctx = capture.getContext('2d')
    let timer, index = 0
    async function tick() {
      const v = video.current
      if (!v?.videoWidth || v.readyState < 2) { timer = setTimeout(tick, 100); return }
      const started = performance.now()
      try {
        capture.width = Math.min(960, v.videoWidth)
        capture.height = Math.round(capture.width * v.videoHeight / v.videoWidth)
        ctx.drawImage(v, 0, 0, capture.width, capture.height)
        const blob = await new Promise(resolve => capture.toBlob(resolve, 'image/jpeg', 0.8))
        if (!blob) throw new Error('Không đọc được frame camera.')
        const query = new URLSearchParams({ frame_index: String(index++), timestamp_ms: String(Date.now()) })
        const res = await fetch(`${base}/vision/sessions/${encodeURIComponent(liveId)}/frame?${query}`, {
          method: 'POST', headers: { 'Content-Type': 'image/jpeg' }, body: blob, signal: controller.signal
        })
        if (!res.ok) throw new Error(`Nhận diện trả HTTP ${res.status}. Kiểm tra model và dịch vụ AI.`)
        const result = await res.json()
        if (controller.signal.aborted) return
        if (overlay.current) {
          overlay.current.width = capture.width; overlay.current.height = capture.height
          drawOverlay(overlay.current, result)
        }
        setDetections(result.detections || [])
        if (result.events?.length) setRecent(old => [...result.events, ...old].slice(0, 10))
        for (const event of result.events || []) {
          if (event.session_id === fusionId.current) pending.current.set(event.event_id, event)
        }
        setFusionPending(pending.current.size)
        setFps(Math.round(1000 / Math.max(1, performance.now() - started + 250) * 10) / 10)
        timer = setTimeout(tick, 250)
      } catch (err) {
        if (!controller.signal.aborted) { setError(err.message); setProcessing(false) }
      }
    }
    tick()
    return () => { controller.abort(); clearTimeout(timer) }
  }, [camera, processing, liveId])

  return <section className="ai-panel ai-camera-panel" aria-label="Camera AI trực tiếp">
    <div className="ai-panel-heading"><div><h2>Camera AI trực tiếp</h2><p>Nhận diện sản phẩm, theo dõi vùng và sự kiện lấy / đặt lại.</p></div>
      <span className={'ai-status ' + (ready?.ready ? 'online' : 'offline')}>{ready?.ready ? 'Model sẵn sàng' : 'Model chưa sẵn sàng'}</span></div>
    {!ready?.ready && <p className="ai-warning">Có thể mở xem trước camera. Để nhận diện, cần model best.pt và runtime YOLO. Xem <strong>docs/AI_CAMERA_STREAM.md</strong>. <button type="button" className="ai-secondary" onClick={check}>Kiểm tra lại</button></p>}
    {fusionSession && <p className="ai-warning">Đang ghép đối chiếu cho phiên {fusionSession.sessionId}. Giữ trang mở để gửi sự kiện AI.</p>}
    {fusionSession && liveId && liveId !== fusionSession.sessionId && <p className="ai-warning" role="alert">Camera đang chạy phiên khác. Dừng camera rồi bắt đầu lại với mã phiên đối chiếu.</p>}
    {(fusionPending > 0 || fusionError) && <p className="ai-warning" role="status">Sự kiện chờ gửi · {fusionPending} {fusionError && `· ${fusionError}`}</p>}
    <div className="ai-camera-view">
      <video ref={video} muted playsInline hidden={!camera} />
      <canvas ref={overlay} hidden={!camera || !processing} />
      {!camera && <p>Camera đang tắt</p>}
    </div>
    <div className="ai-session ai-camera-controls">
      <label>Mã phiên camera<input value={session} disabled={!!liveId} onChange={e => setSession(e.target.value)} /></label>
      <label>Mã tủ<input value={cabinet} disabled={!!liveId} onChange={e => setCabinet(e.target.value)} /></label>
      {!camera ? <button type="button" disabled={busy} onClick={openCamera}>Bật camera</button> : <>
        {!liveId && <button type="button" disabled={busy || !ready?.ready} onClick={startRecognition}>Bắt đầu nhận diện</button>}
        {liveId && !processing && <span>Nhận diện đã dừng do lỗi. Hãy tắt camera để kết thúc phiên.</span>}
        <button type="button" className="ai-secondary" disabled={busy} onClick={stopCamera}>Tắt camera</button>
      </>}
    </div>
    {error && <p className="ai-warning" role="alert">{error}</p>}
    {processing && <div className="ai-camera-stats" role="status">Đang nhận diện · {fps} frame/s · {detections.length} đối tượng</div>}
    {!!detections.length && <ul>{detections.map(d => <li key={d.track_id}>#{d.track_id} · {d.sku} · {Math.round(d.confidence * 100)}%</li>)}</ul>}
    {!!recent.length && <div><h3>Sự kiện vừa phát hiện</h3><ul>{recent.map(e => <li key={e.event_id}>{actionLabels[e.action] || e.action} · {e.sku}</li>)}</ul></div>}
  </section>
}
