import { useEffect, useState } from 'react'
import { fusionRequest } from './fusionApi.js'

const statusLabels = { WAITING_AI: 'Chờ AI', WAITING_WEIGHT: 'Chờ cân ổn định', NO_SCALE_DATA: 'Thiếu dữ liệu cân', MATCHED: 'Khối lượng phù hợp', NEEDS_REVIEW: 'Cần kiểm tra' }
const grams = value => value == null ? '—' : `${Number(value).toLocaleString('vi-VN', { maximumFractionDigits: 1 })} g`

function WeightChart({ samples, band, demo, open }) {
  if (!samples.length) return <p>Chưa có mẫu cân.</p>
  const values = samples.map(s => s.grams), min = Math.min(...values), max = Math.max(...values)
  const start = samples[0].time, end = samples.at(-1).time
  const points = samples.map(s => `${8 + 284 * (s.time - start) / Math.max(1, end - start)},${84 - 72 * (s.grams - min) / Math.max(1, max - min)}`).join(' ')
  const tail = values.slice(-3), stable = tail.length === 3 && Math.max(...tail) - Math.min(...tail) <= band
  const stale = !demo && open && Date.now() - end > 15000
  return <div className="fusion-chart"><p>{stale ? 'Dữ liệu cân đã cũ' : stable ? 'Cân ổn định' : 'Cân đang dao động hoặc thiếu mẫu'} · {grams(values.at(-1))}</p>
    <svg viewBox="0 0 300 96" role="img" aria-label="Biểu đồ khối lượng theo thời gian"><polyline points={points} fill="none" stroke="currentColor" strokeWidth="2.5" /></svg>
    <small>{grams(min)} – {grams(max)} · Mẫu cuối {new Date(end).toLocaleTimeString('vi-VN')}</small></div>
}

export default function AiFusionPanel({ onLiveSession }) {
  const [sessions, setSessions] = useState([]), [selected, setSelected] = useState(null)
  const [sessionId, setSessionId] = useState(() => `FUSION-${Date.now()}`)
  const [cabinetId, setCabinetId] = useState('cabinet-001')
  const [references, setReferences] = useState('{"COCA":350,"STING":340}')
  const [tolerance, setTolerance] = useState(50), [band, setBand] = useState(15)
  const [busy, setBusy] = useState(false), [error, setError] = useState('')
  const selectedId = selected?.sessionId, live = selected && !selected.demo && selected.open

  useEffect(() => {
    let active = true
    fusionRequest('/sessions').then(list => { if (active) setSessions(list) })
      .catch(e => { if (active) setError(e.message) })
    return () => { active = false }
  }, [])

  useEffect(() => {
    if (!selectedId || !live) return
    let active = true, timer
    async function poll() {
      try {
        const next = await fusionRequest('/sessions/' + encodeURIComponent(selectedId))
        if (active) { setSelected(next); setError('') }
      } catch (e) { if (active) setError(e.message) }
      finally { if (active) timer = setTimeout(poll, 1500) }
    }
    timer = setTimeout(poll, 1500)
    return () => { active = false; clearTimeout(timer) }
  }, [selectedId, live])

  function choose(view) {
    setSelected(view)
    onLiveSession(view && !view.demo && view.open ? { sessionId: view.sessionId, cabinetId: view.cabinetId } : null)
  }
  async function run(path, body, fresh = false) {
    setBusy(true); setError('')
    try {
      const view = await fusionRequest(path, body)
      choose(view)
      if (fresh) setSessions(old => [view, ...old.filter(s => s.sessionId !== view.sessionId)].slice(0, 30))
      else setSessions(old => old.map(s => s.sessionId === view.sessionId ? view : s))
      if (fresh && !view.demo) setSessionId(`FUSION-${Date.now()}`)
    } catch (e) { setError(e.message) } finally { setBusy(false) }
  }
  function start(e) {
    e.preventDefault()
    try {
      const refs = JSON.parse(references)
      if (!refs || Array.isArray(refs) || typeof refs !== 'object') throw new Error('Nhập JSON dạng {"COCA":350}.')
      run('/sessions', { sessionId: sessionId.trim(), cabinetId: cabinetId.trim(), references: refs, tolerance: Number(tolerance), stableBand: Number(band) }, true)
    } catch (err) { setError(err.message) }
  }
  const r = selected?.result
  return <section className="ai-panel fusion-panel" aria-label="Đối chiếu AI và cân">
    <div className="ai-panel-heading"><div><h2>Đối chiếu AI + cân</h2><p>Lưu sự kiện, mẫu cân và giỏ dự kiến theo phiên. Chưa thanh toán hay trừ tồn.</p></div></div>
    {error && <p className="ai-warning" role="alert">{error}</p>}
    <div className="fusion-actions">
      {[['match','Demo khớp'], ['mismatch','Demo lệch'], ['return','Demo lấy rồi trả']].map(([key,label]) =>
        <button type="button" key={key} disabled={busy} onClick={() => run('/demo?scenario=' + key, {}, true)}>{label}</button>)}
    </div>
    <details className="fusion-setup"><summary>Tạo phiên đối chiếu trực tiếp</summary>
      <form onSubmit={start} className="fusion-form">
        <label>Mã phiên AI<input required maxLength={64} value={sessionId} onChange={e => setSessionId(e.target.value)} /></label>
        <label>Mã tủ MQTT<input required maxLength={64} value={cabinetId} onChange={e => setCabinetId(e.target.value)} /></label>
        <label>SKU và gram mỗi đơn vị (JSON)<textarea required value={references} onChange={e => setReferences(e.target.value)} /></label>
        <label>Ngưỡng lệch (g)<input type="number" min="0.1" max="100000" step="any" required value={tolerance} onChange={e => setTolerance(e.target.value)} /></label>
        <label>Dải ổn định (g)<input type="number" min="0.1" max="100000" step="any" required value={band} onChange={e => setBand(e.target.value)} /></label>
        <button disabled={busy}>Bắt đầu đối chiếu</button>
      </form><p>Camera sẽ dùng cùng mã phiên và mã tủ. Cần ba mẫu cân ổn định trước và sau hành động.</p>
    </details>
    {sessions.length > 0 && <label className="fusion-select">Phiên đã lưu<select value={selectedId || ''} onChange={async e => {
      if (!e.target.value) { choose(null); return }
      try { setError(''); choose(await fusionRequest('/sessions/' + encodeURIComponent(e.target.value))) } catch (err) { setError(err.message) }
    }}><option value="">Chọn phiên</option>{sessions.map(s => <option key={s.sessionId} value={s.sessionId}>{s.demo ? 'Demo' : 'Live'} · {s.sessionId}</option>)}</select></label>}
    {selected && <div className="fusion-result">
      <h3>{statusLabels[r.status] || r.status}</h3><p>{selected.demo ? 'Dữ liệu mô phỏng' : 'Dữ liệu trực tiếp'} · {selected.sessionId} · {selected.cabinetId}</p>
      <p>{r.reason}</p>
      <div className="fusion-metrics">{[['Cân trước',r.before],['Cân sau',r.after],['Dự kiến thay đổi',r.expectedDelta],['Thực đo thay đổi',r.measuredDelta],['Sai lệch',r.deviation]].map(([label,value]) =>
        <div key={label}><small>{label}</small><strong>{grams(value)}</strong></div>)}</div>
      <p>Giỏ dự kiến · {Object.entries(r.basket).filter(([,n]) => n > 0).map(([sku,n]) => `${sku} × ${n}`).join(' · ') || 'Trống'}</p>
      <h3>Biểu đồ cân</h3><WeightChart samples={selected.samples} band={selected.stableBand} demo={selected.demo} open={selected.open} />
      <h3>Đối chiếu từng nhóm hành động</h3>
      {r.groups?.length ? <div className="fusion-groups">{r.groups.map((g, i) => <article key={`${g.start}-${i}`}>
        <strong>{i + 1}. {statusLabels[g.status] || g.status}</strong>
        <p>{new Date(g.start).toLocaleTimeString('vi-VN')} · {Object.entries(g.actions).map(([sku,n]) => n === 0 ? `${sku} lấy rồi trả` : `${sku} ${n > 0 ? 'lấy' : 'trả'} ${Math.abs(n)}`).join(' · ') || 'Chưa xác định'}</p>
        <p>Trước {grams(g.before)} · Sau {grams(g.after)} · Dự kiến {grams(g.expectedDelta)} · Đo {grams(g.measuredDelta)} · Lệch {grams(g.deviation)}</p>
        <small>{g.reason}</small>
      </article>)}</div> : <p>Chưa có nhóm hành động.</p>}
      <details><summary>Sự kiện AI ({selected.events.length})</summary><ul>{selected.events.map(ev => <li key={ev.eventId}>{ev.action} · {ev.sku} · {Math.round(ev.confidence * 100)}%</li>)}</ul></details>
      <details><summary>Mẫu cân gần nhất ({selected.samples.length})</summary><ul>{selected.samples.slice(-10).map(s => <li key={s.time}>{new Date(s.time).toLocaleTimeString('vi-VN')} · {grams(s.grams)}</li>)}</ul></details>
      {!selected.demo && selected.open && <button type="button" disabled={busy} onClick={() => run('/sessions/' + encodeURIComponent(selectedId) + '/close', {})}>Dừng ghi đối chiếu</button>}
    </div>}
  </section>
}
