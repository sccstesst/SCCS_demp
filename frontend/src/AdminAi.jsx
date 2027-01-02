import { useEffect, useMemo, useState } from 'react'
import Workspace from './Workspace.jsx'
import AiSessionFlow from './AiSessionFlow.jsx'
import AiCameraStream from './AiCameraStream.jsx'
import AiFusionPanel from './AiFusionPanel.jsx'
import { actionLabels, createAiClient, filterEvents, formatEventTime } from './aiEvents.js'
import './ai-events.css'

const client = createAiClient(import.meta.env.VITE_AI_BASE_URL || '/ai')

export default function AdminAi() {
  const [draft, setDraft] = useState('')
  const [session, setSession] = useState('')
  const [action, setAction] = useState('ALL')
  const [cabinet, setCabinet] = useState('ALL')
  const [auto, setAuto] = useState(true)
  const [refresh, setRefresh] = useState(0)
  const [health, setHealth] = useState('checking')
  const [events, setEvents] = useState([])
  const [loading, setLoading] = useState(false)
  const [error, setError] = useState('')
  const [updated, setUpdated] = useState(null)
  const [flowBusy, setFlowBusy] = useState(false)
  const [fusionSession, setFusionSession] = useState(null)

  useEffect(() => {
    const controller = new AbortController()
    let timer
    async function poll() {
      setLoading(true)
      const results = await Promise.allSettled([
        client.health(controller.signal),
        session ? client.events(session, controller.signal) : Promise.resolve(null)
      ])
      if (controller.signal.aborted) return
      const [status, list] = results
      setHealth(status.status === 'fulfilled' && status.value?.status === 'ok' ? 'online' : 'offline')
      if (session && list.status === 'fulfilled' && Array.isArray(list.value)) {
        setEvents(list.value)
        setUpdated(new Date())
        setError('')
      } else if (session) {
        setEvents([])
        setUpdated(null)
        setError(list.status === 'rejected' && list.reason?.status === 404
          ? list.reason.message : 'Không tải được sự kiện. Hãy kiểm tra dịch vụ AI và thử lại.')
      } else {
        setError('')
      }
      setLoading(false)
      if (auto) timer = setTimeout(poll, 5000)
    }
    poll()
    return () => { controller.abort(); clearTimeout(timer) }
  }, [session, auto, refresh])

  const cabinets = useMemo(() => [...new Set(events.map(e => e.cabinet_id).filter(Boolean))].sort(), [events])
  const selectedCabinet = cabinets.includes(cabinet) ? cabinet : 'ALL'
  const visible = useMemo(() => filterEvents(events, action, selectedCabinet), [events, action, selectedCabinet])
  function selectSession(e) {
    e.preventDefault()
    const next = draft.trim()
    if (!next) return
    if (next !== session) {
      setEvents([]); setUpdated(null); setError(''); setCabinet('ALL'); setAction('ALL')
      setSession(next)
    } else setRefresh(n => n + 1)
  }

  function started(id) {
    setDraft(id); setSession(id); setEvents([]); setUpdated(null)
    setError(''); setCabinet('ALL'); setAction('ALL'); setRefresh(n => n + 1)
  }

  function ended(id) {
    if (session !== id) return
    setSession(''); setDraft(''); setEvents([]); setUpdated(null); setError('')
  }

  return <Workspace page="ai">
    <main className="ai-page">
      <div className="ws-heading"><div className="ws-kicker">SCCS · AI Tracking</div>
        <h1>Sự kiện AI</h1><p>Theo dõi hành động lấy và đặt lại sản phẩm theo phiên đang hoạt động.</p></div>
      <AiFusionPanel onLiveSession={setFusionSession} />
      <AiCameraStream client={client} onStarted={started} onEnded={ended} fusionSession={fusionSession} />
      <section className="ai-panel" aria-label="Kết nối và phiên theo dõi">
        <div className="ai-panel-heading"><div><h2>Phiên theo dõi</h2><p>Nhập mã phiên được tạo bởi dịch vụ AI.</p></div>
          <span className={'ai-status ' + health} role="status">{({ checking: 'Đang kiểm tra', online: 'Dịch vụ sẵn sàng', offline: 'Dịch vụ ngoại tuyến' })[health]}</span></div>
        <form className="ai-session" onSubmit={selectSession}>
          <label>Mã phiên<input required value={draft} onChange={e => setDraft(e.target.value)} placeholder="Ví dụ SESS-001" /></label>
          <button type="submit" disabled={flowBusy}>Theo dõi phiên</button>
        </form>
        {health === 'offline' && <p className="ai-warning" role="status">Không kết nối được dịch vụ AI. Kiểm tra dịch vụ tại cổng 8090 hoặc địa chỉ đã cấu hình.</p>}
      </section>
      <AiSessionFlow client={client} session={session} onStarted={started} onEnded={ended} onBusyChange={setFlowBusy} />
      <section className="ai-panel" aria-label="Danh sách sự kiện">
        <div className="ai-panel-heading"><div><h2>Nhật ký hành động</h2><p>{session ? `Phiên ${session}` : 'Chưa chọn phiên theo dõi'}</p></div>
          <div className="ai-controls"><label className="ai-check"><input type="checkbox" checked={auto} onChange={e => setAuto(e.target.checked)} /> Tự cập nhật</label>
            <button type="button" className="ai-secondary" onClick={() => setRefresh(n => n + 1)} disabled={loading}>Làm mới</button></div></div>
        <div className="ai-filters">
          <label>Hành động<select value={action} onChange={e => setAction(e.target.value)}><option value="ALL">Tất cả</option>
            {Object.entries(actionLabels).map(([key, label]) => <option key={key} value={key}>{label}</option>)}</select></label>
          <label>Tủ<select value={selectedCabinet} onChange={e => setCabinet(e.target.value)}><option value="ALL">Tất cả</option>
            {cabinets.map(id => <option key={id} value={id}>{id}</option>)}</select></label>
        </div>
        <div className="ai-summary" aria-live="polite">{visible.length} sự kiện{updated && ` · Cập nhật ${formatEventTime(updated)}`}</div>
        {error && <p className="ai-warning" role="alert">{error}</p>}
        {!error && !visible.length && <p className="ai-empty">{loading ? 'Đang tải…' : !session ? 'Nhập mã phiên để xem sự kiện.' : events.length ? 'Không có sự kiện phù hợp bộ lọc.' : 'Phiên chưa có sự kiện.'}</p>}
        {!!visible.length && <div className="ai-table-wrap"><table className="ai-table"><thead><tr>
          <th>Thời gian</th><th>Hành động</th><th>SKU</th><th>Tủ</th><th>Độ tin cậy</th><th>Chi tiết</th>
        </tr></thead><tbody>{visible.map(event => <tr key={event.event_id}>
          <td>{formatEventTime(event.timestamp)}</td><td><span className={'ai-action ' + (Object.hasOwn(actionLabels, event.action) ? event.action.toLowerCase() : 'unknown')}>{actionLabels[event.action] || event.action}</span></td>
          <td>{event.sku}</td><td>{event.cabinet_id}</td><td>{typeof event.confidence === 'number' ? `${Math.round(event.confidence * 100)}%` : '—'}</td>
          <td><details><summary>Xem</summary><p>Track: {event.track_id ?? '—'}</p><p>ID: {event.event_id}</p><pre>{JSON.stringify(event.evidence || {}, null, 2)}</pre></details></td>
        </tr>)}</tbody></table></div>}
      </section>
    </main>
  </Workspace>
}
