import { useEffect, useRef, useState } from 'react'
import jsQR from 'jsqr'
import Workspace from './Workspace.jsx'
import { api } from './api.js'
import { formatWeight } from './weightFormat.js'
import { appendReading, parseCabinetQr, scaleReading } from './scanScale.js'
import { actionLabels, createAiClient, formatEventTime } from './aiEvents.js'
import './scan-scale.css'

const ai = createAiClient(import.meta.env.VITE_AI_BASE_URL || '/ai')

const readingLabels = {
  waiting: 'Chờ dữ liệu MQTT', mismatch: 'Tủ đã quét khác thiết bị MQTT đang theo dõi',
  offline: 'Broker, thiết bị hoặc cân chưa hoạt động', stale: 'Số cân đã cũ hoặc chưa hợp lệ', fresh: 'Số cân đang cập nhật'
}

function History({ readings }) {
  if (readings.length < 2) return <p>Cần ít nhất hai số đo mới để hiển thị biểu đồ.</p>
  const values = readings.map(r => r.grams)
  const min = Math.min(...values), max = Math.max(...values), range = max - min || 1
  const points = values.map((v, i) => `${8 + i * 284 / (values.length - 1)},${76 - (v - min) * 64 / range}`).join(' ')
  return <><svg className="scan-chart" viewBox="0 0 300 88" role="img" aria-label="Biểu đồ số cân gần đây">
    <polyline points={points} fill="none" stroke="currentColor" strokeWidth="2.5" strokeLinejoin="round" />
  </svg><p>Khoảng đo · {formatWeight(min)} – {formatWeight(max)} g</p></>
}

export default function ScanScale() {
  const video = useRef(null), stream = useRef(null), animation = useRef(0), generation = useRef(0), lookup = useRef(0)
  const [cameraOn, setCameraOn] = useState(false)
  const [cameraBusy, setCameraBusy] = useState(false)
  const [input, setInput] = useState('')
  const [qr, setQr] = useState('')
  const [cabinet, setCabinet] = useState(null)
  const [monitor, setMonitor] = useState(null)
  const [history, setHistory] = useState([])
  const [error, setError] = useState('')
  const [mqttError, setMqttError] = useState('')
  const [loading, setLoading] = useState(false)
  const [auto, setAuto] = useState(true)
  const [refresh, setRefresh] = useState(0)
  const [checks, setChecks] = useState({ qr: null, mqtt: null, ai: null })
  const [now, setNow] = useState(Date.now)
  const [aiDraft, setAiDraft] = useState('')
  const [aiSession, setAiSession] = useState('')
  const [aiEvents, setAiEvents] = useState([])
  const [aiError, setAiError] = useState('')
  const token = localStorage.getItem('sccs_token') || ''
  const role = localStorage.getItem('sccs_role') || ''

  function stopCamera() {
    generation.current += 1
    cancelAnimationFrame(animation.current)
    stream.current?.getTracks().forEach(track => track.stop())
    stream.current = null
    if (video.current) video.current.srcObject = null
    setCameraOn(false); setCameraBusy(false)
  }

  useEffect(() => () => {
    generation.current += 1; lookup.current += 1
    cancelAnimationFrame(animation.current)
    stream.current?.getTracks().forEach(track => track.stop())
  }, [])

  async function resolveQr(value) {
    stopCamera()
    const sequence = ++lookup.current
    setError(''); setCabinet(null); setMonitor(null); setHistory([]); setMqttError(''); setLoading(true)
    setAiSession(''); setAiDraft(''); setAiEvents([]); setAiError('')
    setChecks({ qr: null, mqtt: null, ai: null })
    try {
      const next = parseCabinetQr(value)
      setInput(value); setQr(next)
      const started = performance.now()
      setChecks({ qr: { status: 'Đang gọi' }, mqtt: null, ai: null })
      const result = await api.resolveCabinetQr(next)
      if (!result?.id || !result?.code) throw new Error('API trả về thông tin tủ không hợp lệ.')
      if (sequence === lookup.current) {
        setCabinet(result)
        setChecks(old => ({ ...old, qr: { status: 'OK', ms: Math.round(performance.now() - started) } }))
      }
    } catch (err) {
      if (sequence === lookup.current) {
        setError(err.message || 'Không tra cứu được QR.')
        setChecks({ qr: { status: err.status ? `HTTP ${err.status}` : 'Lỗi' }, mqtt: null, ai: null })
      }
    } finally { if (sequence === lookup.current) setLoading(false) }
  }

  async function startCamera() {
    setError(''); setCameraBusy(true)
    const current = ++generation.current
    try {
      if (!navigator.mediaDevices?.getUserMedia) throw new Error('Trình duyệt không hỗ trợ camera tại địa chỉ này. Bạn có thể tải ảnh QR.')
      const media = await navigator.mediaDevices.getUserMedia({ video: { facingMode: { ideal: 'environment' } }, audio: false })
      if (current !== generation.current) { media.getTracks().forEach(track => track.stop()); return }
      stream.current = media
      video.current.srcObject = media
      await video.current.play()
      if (current !== generation.current) return
      setCameraOn(true); setCameraBusy(false)
      const canvas = document.createElement('canvas'), ctx = canvas.getContext('2d', { willReadFrequently: true })
      let last = 0
      function scan(time) {
        if (current !== generation.current) return
        const v = video.current
        if (v && v.readyState >= 2 && v.videoWidth && time - last >= 160) {
          last = time
          const scale = Math.min(1, 1280 / Math.max(v.videoWidth, v.videoHeight))
          const width = Math.round(v.videoWidth * scale), height = Math.round(v.videoHeight * scale)
          if (canvas.width !== width || canvas.height !== height) { canvas.width = width; canvas.height = height }
          ctx.drawImage(v, 0, 0, canvas.width, canvas.height)
          const image = ctx.getImageData(0, 0, canvas.width, canvas.height)
          const found = jsQR(image.data, image.width, image.height, { inversionAttempts: 'dontInvert' })
          if (found) { resolveQr(found.data); return }
        }
        animation.current = requestAnimationFrame(scan)
      }
      animation.current = requestAnimationFrame(scan)
    } catch (err) {
      if (current === generation.current) {
        stopCamera(); setError(err.name === 'NotAllowedError' ? 'Camera chưa được cấp quyền. Bạn có thể tải ảnh QR.' : err.message)
      }
    }
  }

  async function readImage(file) {
    if (!file) return
    stopCamera(); setError('')
    let bitmap
    try {
      bitmap = await createImageBitmap(file)
      const scale = Math.min(1, 1600 / Math.max(bitmap.width, bitmap.height))
      const canvas = document.createElement('canvas')
      canvas.width = Math.max(1, Math.round(bitmap.width * scale)); canvas.height = Math.max(1, Math.round(bitmap.height * scale))
      const ctx = canvas.getContext('2d', { willReadFrequently: true })
      ctx.drawImage(bitmap, 0, 0, canvas.width, canvas.height)
      const image = ctx.getImageData(0, 0, canvas.width, canvas.height)
      const found = jsQR(image.data, image.width, image.height)
      if (!found) throw new Error('Không tìm thấy QR trong ảnh.')
      await resolveQr(found.data)
    } catch (err) { setError(err.message || 'Không đọc được ảnh.') }
    finally { bitmap?.close() }
  }

  useEffect(() => {
    if (!cabinet || !token || role !== 'ADMIN') return
    let active = true, timer
    async function poll() {
      const started = performance.now()
      try {
        const data = await api.mqttMonitor(token)
        if (!active) return
        if (!data?.state || !data?.cabinetId) throw new Error('API trả về dữ liệu MQTT không hợp lệ.')
        setMonitor(data); setMqttError(''); setNow(Date.now())
        setChecks(old => ({ ...old, mqtt: { status: 'OK', ms: Math.round(performance.now() - started) } }))
        const reading = scaleReading(cabinet, data)
        setHistory(old => appendReading(old, reading))
      } catch (err) {
        if (active) {
          setMonitor(null); setMqttError('Không tải được MQTT. ' + err.message)
          setChecks(old => ({ ...old, mqtt: { status: err.status ? `HTTP ${err.status}` : 'Lỗi' } }))
        }
      } finally { if (active && auto) timer = setTimeout(poll, 2000) }
    }
    poll()
    return () => { active = false; clearTimeout(timer) }
  }, [cabinet, token, role, auto, refresh])

  const hasMonitor = !!monitor
  useEffect(() => {
    if (!hasMonitor) return
    const timer = setInterval(() => setNow(Date.now()), 1000)
    return () => clearInterval(timer)
  }, [hasMonitor])

  useEffect(() => {
    if (!cabinet || !aiSession) return
    let active = true, timer
    const controller = new AbortController()
    async function poll() {
      const started = performance.now()
      try {
        const events = await ai.events(aiSession, controller.signal)
        if (!active) return
        if (!Array.isArray(events)) throw new Error('API trả về danh sách không hợp lệ.')
        const matching = events.filter(e => String(e.cabinet_id).toLowerCase() === String(cabinet.code).toLowerCase())
        setAiEvents(matching)
        setAiError(events.length && !matching.length ? 'Sự kiện AI thuộc tủ khác.' : '')
        setChecks(old => ({ ...old, ai: { status: 'OK', ms: Math.round(performance.now() - started) } }))
      } catch (err) {
        if (!active) return
        setAiEvents([]); setAiError(err.message || 'Không tải được sự kiện AI.')
        setChecks(old => ({ ...old, ai: { status: err.status ? `HTTP ${err.status}` : 'Lỗi' } }))
      } finally { if (active && auto) timer = setTimeout(poll, 3000) }
    }
    poll()
    return () => { active = false; controller.abort(); clearTimeout(timer) }
  }, [cabinet, aiSession, auto, refresh])

  const reading = scaleReading(cabinet, monitor, now)
  return <Workspace page="scan"><main className="scan-page">
    <div className="ws-heading"><div className="ws-kicker">Trạm kiểm tra</div><h1>Quét QR & cân MQTT</h1>
      <p>Quét mã tủ, đối chiếu thiết bị và theo dõi số cân nhận từ MQTT.</p></div>
    <section className="scan-panel"><h2>1. Đọc QR tủ</h2>
      <div className="scan-camera" hidden={!cameraOn}><video ref={video} muted playsInline /></div>
      <div className="scan-actions"><button type="button" disabled={cameraBusy} onClick={cameraOn ? stopCamera : startCamera}>
        {cameraOn ? 'Dừng camera' : cameraBusy ? 'Đang mở camera…' : 'Bật camera'}</button>
        <label className="scan-file">Chọn ảnh QR<input type="file" accept="image/*" onChange={e => { readImage(e.target.files?.[0]); e.target.value = '' }} /></label></div>
      <form className="scan-form" onSubmit={e => { e.preventDefault(); resolveQr(input) }}>
        <label>Hoặc nhập URL / mã QR<input value={input} required onChange={e => setInput(e.target.value)} placeholder="/cabinet.html?qr=... hoặc mã QR" /></label>
        <button disabled={loading}>Tra cứu tủ</button>
      </form>
      {error && <p className="scan-error" role="alert">{error}</p>}
      {loading && <p role="status">Đang tra cứu tủ…</p>}
    </section>
    <section className="scan-panel"><h2>2. Thông tin tủ</h2>
      {cabinet ? <><p><strong>{cabinet.name}</strong> · {cabinet.code}</p>
        <p>{cabinet.location?.name} · {cabinet.location?.building}</p>
        <p>Trạng thái · {cabinet.status} · Thiết bị {cabinet.deviceOnline ? 'online' : 'offline'}</p>
        <a href={'/cabinet.html?qr=' + encodeURIComponent(qr)}>Mở trang truy cập tủ</a></> : <p>Quét hoặc nhập QR để xem thông tin tủ.</p>}
    </section>
    <section className="scan-panel"><h2>3. Số cân MQTT</h2>
      {!token || role !== 'ADMIN' ? <p>Đăng nhập tài khoản quản trị để xem số cân. <a href="/">Về trang đăng nhập</a></p> : <>
        <div className="scan-actions"><label><input type="checkbox" checked={auto} onChange={e => setAuto(e.target.checked)} /> Tự cập nhật</label>
          <button type="button" disabled={!cabinet} onClick={() => setRefresh(n => n + 1)}>Làm mới</button></div>
        {mqttError && <p className="scan-error" role="alert">{mqttError}</p>}
        <div className="scan-reading" role="status">{reading.kind === 'fresh' ? `${formatWeight(reading.grams)} g` : '—'}</div>
        <p>{cabinet ? readingLabels[reading.kind] : 'Chờ quét tủ'}</p>
        {monitor && <p>Thiết bị MQTT · {monitor.cabinetId} · Nhận số cân · {monitor.lastWeightReceivedAt ? new Date(monitor.lastWeightReceivedAt).toLocaleString('vi-VN') : 'Chưa nhận'}</p>}
        {reading.kind === 'fresh' && <History readings={history} />}
      </>}
    </section>
    <section className="scan-panel"><h2>4. Sự kiện camera AI</h2>
      <p>Chạy tiến trình camera AI với mã tủ tương ứng, sau đó nhập mã phiên để xem sự kiện.</p>
      <form className="scan-form" onSubmit={e => {
        e.preventDefault(); setAiEvents([]); setAiError(''); setAiSession(aiDraft.trim()); setRefresh(n => n + 1)
      }}>
        <label>Mã phiên AI<input required disabled={!cabinet} value={aiDraft} onChange={e => setAiDraft(e.target.value)} /></label>
        <button disabled={!cabinet}>Theo dõi AI</button>
      </form>
      {aiError && <p className="scan-error" role="alert">{aiError}</p>}
      {aiSession && !aiError && !aiEvents.length && <p>Chưa có sự kiện cho tủ này.</p>}
      {!!aiEvents.length && <ul className="scan-events">{[...aiEvents].reverse().map(event => <li key={event.event_id}>
        <strong>{actionLabels[event.action] || event.action}</strong> · {event.sku} · {formatEventTime(event.timestamp)}
      </li>)}</ul>}
    </section>
    <section className="scan-panel"><h2>5. Kết quả gọi API</h2>
      <dl className="scan-checks">{[
        ['qr', 'GET /api/cabinets/qr/{qrToken}'], ['mqtt', 'GET /api/admin/mqtt-monitor'], ['ai', 'GET /ai/sessions/{session_id}/events']
      ].map(([key, path]) => <div key={key}><dt><code>{path}</code></dt>
        <dd>{checks[key] ? `${checks[key].status}${checks[key].ms != null ? ` · ${checks[key].ms} ms` : ''}` : 'Chưa gọi'}</dd></div>)}</dl>
    </section>
  </main></Workspace>
}
