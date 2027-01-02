import { useCallback, useEffect, useState } from 'react'
import { api } from './api.js'
import { formatWeight } from './weightFormat.js'
import './admin-mqtt.css'

const labels = { BROKER: 'Broker', DEVICE: 'Thiết bị', COMMAND: 'Lệnh', ACK: 'Phản hồi', MESSAGE: 'Dữ liệu' }
const formatTime = value => value ? new Date(value).toLocaleString('vi-VN') : 'Chưa nhận'

function Metric({ title, value, tone = 'neutral', children }) {
  return <article className="mqtt-metric">
    <span className="mqtt-label">{title}</span>
    <strong className={'mqtt-value ' + tone}>{value}</strong>
    <small>{children}</small>
  </article>
}

export default function AdminMqtt() {
  const [token, setToken] = useState(() => localStorage.getItem('sccs_token') || '')
  const [profile, setProfile] = useState(null)
  const [data, setData] = useState(null)
  const [error, setError] = useState('')
  const [busy, setBusy] = useState(false)
  const [auto, setAuto] = useState(true)
  const [filter, setFilter] = useState('ALL')
  const [email, setEmail] = useState('')
  const [password, setPassword] = useState('')

  useEffect(() => {
    let current = true
    if (!token) { setProfile(null); setData(null); return () => { current = false } }
    api.getCurrentUser(token).then(p => { if (current) setProfile(p) })
      .catch(e => { if (current) setError('Không đọc được phiên đăng nhập. ' + e.message) })
    return () => { current = false }
  }, [token])

  const refresh = useCallback(async () => {
    if (!token) return
    try { setData(await api.mqttMonitor(token)); setError('') }
    catch (e) { setError('Không tải được trạng thái MQTT. ' + e.message) }
  }, [token])

  useEffect(() => {
    if (profile?.role !== 'ADMIN') return
    refresh()
    if (!auto) return
    const timer = setInterval(refresh, 3000)
    return () => clearInterval(timer)
  }, [profile, auto, refresh])

  async function login(e) {
    e.preventDefault(); setBusy(true); setError('')
    try {
      const result = await api.login({ email, password })
      if (result.role !== 'ADMIN') throw new Error('Trang giám sát dành cho Admin.')
      localStorage.setItem('sccs_token', result.accessToken)
      localStorage.setItem('sccs_role', result.role)
      window.dispatchEvent(new Event('sccs-session'))
      setToken(result.accessToken)
    } catch (e) { setError(e.message) } finally { setBusy(false) }
  }

  async function logout() {
    try { await api.logout(token) } catch { /* Clear the local session even if it expired. */ }
    localStorage.removeItem('sccs_token'); localStorage.removeItem('sccs_role')
    window.dispatchEvent(new Event('sccs-session'))
    setToken(''); setProfile(null); setData(null); setError('')
  }

  const state = data?.state
  const weightFresh = !!data?.lastWeightReceivedAt &&
    Date.now() - new Date(data.lastWeightReceivedAt).getTime() < data.staleAfterSeconds * 1000
  const events = (data?.events || []).filter(e => filter === 'ALL' || e.type === filter)
  return <div className="mqtt-shell">
    <header className="mqtt-header">
      <a href="/" className="mqtt-brand"><b>S</b> SCCS <span>Operations</span></a>
      <div className="mqtt-actions"><a href="/">Về SCCS</a>{token && <button onClick={logout}>Đăng xuất</button>}</div>
    </header>
    <main className="mqtt-main">
      <div className="mqtt-heading"><div><span className="mqtt-kicker">ADMIN · IOT</span>
        <h1>Giám sát MQTT</h1><p>Theo dõi giao tiếp giữa backend và tủ đang cấu hình.</p></div></div>
      {error && <div className="mqtt-error" role="alert">{error}</div>}
      {!token ? <form className="mqtt-login" onSubmit={login}>
        <h2>Đăng nhập Admin</h2>
        <label>Email<input type="email" required value={email} onChange={e => setEmail(e.target.value)} /></label>
        <label>Mật khẩu<input type="password" required value={password} onChange={e => setPassword(e.target.value)} /></label>
        <button disabled={busy}>Đăng nhập</button>
      </form> : !profile ? <p>Đang xác nhận phiên đăng nhập.</p> : profile.role !== 'ADMIN' ?
        <div className="mqtt-panel">Tài khoản hiện tại không có quyền xem trang Admin. Hãy đăng xuất để đổi tài khoản.</div> : <>
        <div className="mqtt-toolbar">
          <div><strong>{data?.cabinetId || 'Tủ MQTT'}</strong><small> · {auto ? 'Cập nhật mỗi 3 giây' : 'Đã tạm dừng'}</small></div>
          <div className="mqtt-actions"><button onClick={() => setAuto(v => !v)}>{auto ? 'Tạm dừng' : 'Tự cập nhật'}</button>
            <button onClick={refresh}>Làm mới</button></div>
        </div>
        {!data ? <p>Đang tải dữ liệu MQTT.</p> : <>
          <section className="mqtt-metrics" aria-label="Trạng thái kết nối">
            <Metric title="Broker" value={state.brokerConnected ? 'Đã kết nối' : 'Mất kết nối'} tone={state.brokerConnected ? 'good' : 'warn'}>Kết nối backend tới Mosquitto</Metric>
            <Metric title="Thiết bị" value={state.deviceOnline ? 'Online' : 'Offline'} tone={state.deviceOnline ? 'good' : 'warn'}>Dữ liệu mới trong {data.staleAfterSeconds} giây</Metric>
            <Metric title="Khối lượng gần nhất" value={!weightFresh || !state.deviceOnline || state.grams == null ? '—' : `${formatWeight(state.grams)} g`} tone={weightFresh ? 'good' : 'neutral'}>{weightFresh ? 'Số đo còn mới' : 'Chưa có số đo mới'}</Metric>
            <Metric title="Relay" value={!state.deviceOnline ? 'Chưa rõ' : state.pulseActive ? 'Đang kích' : 'Chờ lệnh'} tone={state.deviceOnline && state.pulseActive ? 'good' : 'neutral'}>Trạng thái do thiết bị báo</Metric>
          </section>
          <section className="mqtt-panel"><h2>Chi tiết kết nối</h2>
            <dl className="mqtt-details">
              <div><dt>Nhận trạng thái lúc</dt><dd>{formatTime(data.lastStatusReceivedAt)}</dd></div>
              <div><dt>Nhận số cân lúc</dt><dd>{formatTime(data.lastWeightReceivedAt)}</dd></div>
              <div><dt>Hiệu chuẩn</dt><dd>{!state.deviceOnline ? 'Chưa rõ' : state.calibrated ? 'Đã hiệu chuẩn' : 'Chưa hiệu chuẩn'}</dd></div>
              <div><dt>Cửa</dt><dd>{state.deviceOnline ? data.door : 'UNKNOWN'}</dd></div>
              <div><dt>Phản hồi lệnh cuối</dt><dd>{state.lastAck || 'Chưa có'}</dd></div>
              <div><dt>Thông báo backend</dt><dd>{state.message}</dd></div>
            </dl>
            <a className="mqtt-link" href="/cabinet-demo.html?mode=mqtt">Mở trạm kiểm tra lệnh MQTT</a>
          </section>
          <section className="mqtt-panel"><div className="mqtt-toolbar"><div><h2>Sự kiện gần đây</h2>
            <small>Giữ tối đa 100 sự kiện trong bộ nhớ khi backend đang chạy.</small></div>
            <select aria-label="Lọc loại sự kiện" value={filter} onChange={e => setFilter(e.target.value)}>
              <option value="ALL">Tất cả</option>{Object.entries(labels).map(([key, label]) => <option key={key} value={key}>{label}</option>)}
            </select></div>
            {events.length ? <div className="mqtt-events">{events.map((e, i) => <div key={`${e.time}-${i}`}>
              <time>{formatTime(e.time)}</time><b>{labels[e.type] || e.type}</b><span>{e.message}</span>
            </div>)}</div> : <p>Chưa có sự kiện phù hợp.</p>}
          </section>
        </>}
      </>}
    </main>
  </div>
}
