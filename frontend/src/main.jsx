import React, { useEffect, useRef, useState } from 'react'
import { createRoot } from 'react-dom/client'
import './style.css'

const base = '/api/admin/cabinet-demo'
function App() {
  const [token, setToken] = useState('')
  const [email, setEmail] = useState('admin@sccs.test')
  const [password, setPassword] = useState('SccsDemo123!')
  const [state, setState] = useState(null)
  const [ports, setPorts] = useState([])
  const [port, setPort] = useState('')
  const [address, setAddress] = useState('')
  const [load, setLoad] = useState(0)
  const [mass, setMass] = useState(500)
  const [error, setError] = useState('')
  const [busy, setBusy] = useState(false)
  const [events, setEvents] = useState([])
  const lastEvent = useRef('')
  async function request(path, body, auth = token) {
    const res = await fetch(path, { method: body === undefined ? 'GET' : 'POST',
      headers: { ...(body === undefined ? {} : { 'Content-Type': 'application/json' }),
        ...(auth ? { Authorization: 'Bearer ' + auth } : {}) },
      ...(body === undefined ? {} : { body: JSON.stringify(body) }) })
    if (!res.ok) {
      if (res.status === 401) { setToken(''); throw new Error('Phiên đăng nhập hết hạn hoặc thông tin không đúng.') }
      const data = await res.json().catch(() => ({}))
      throw new Error(data.message || data.detail || 'Yêu cầu thất bại (' + res.status + ')')
    }
    return res.status === 204 ? null : res.json()
  }
  function log(message) {
    setEvents(old => [{ time: new Date().toLocaleTimeString('vi-VN'), message }, ...old].slice(0, 8))
  }
  async function login(e) {
    e.preventDefault(); setError(''); setBusy(true)
    try {
      const data = await request('/api/auth/login', { email, password }, '')
      if (data.role !== 'ADMIN') throw new Error('Bảng điều khiển demo cần tài khoản Admin.')
      setToken(data.accessToken); log('Đăng nhập bảng điều khiển')
    } catch (e) { setError(e.message) } finally { setBusy(false) }
  }
  useEffect(() => {
    if (!token) return
    let alive = true
    const tick = async () => {
      try {
        const s = await request(base)
        if (alive) setState(s)
      } catch (e) { if (alive) setError(e.message) }
    }
    tick()
    const timer = setInterval(tick, 1000)
    request(base + '/ports').then(p => { if (alive) setPorts(p) }).catch(() => {})
    return () => { alive = false; clearInterval(timer) }
  }, [token])
  async function act(path, body, label) {
    setBusy(true); setError('')
    try {
      const s = await request(base + path, body)
      setState(s); log(label + ' · ' + s.message)
    } catch (e) { setError(e.message) } finally { setBusy(false) }
  }
  async function refreshPorts() {
    try { const p = await request(base + '/ports'); setPorts(p); setPort(''); setError('') }
    catch (e) { setError(e.message) }
  }
  async function logout() {
    try { await request('/api/auth/logout', {}) } catch {}
    setToken(''); setState(null); setEvents([]); setError('')
  }
  if (!token) return <main className="loginShell"><section className="loginCard">
    <div className="brand"><span className="mark">S</span><span>SCCS <small>CONSOLE</small></span></div>
    <div className="eyebrow">CABINET OPERATIONS</div>
    <h1>Bảng điều khiển tủ</h1><p>Đăng nhập để kiểm tra cân và điều khiển khóa trong môi trường demo.</p>
    <form onSubmit={login}><label>Email<input value={email} onChange={e => setEmail(e.target.value)} /></label>
    <label>Mật khẩu<input type="password" value={password} onChange={e => setPassword(e.target.value)} /></label>
    {error && <div className="error">{error}</div>}
    <button disabled={busy}>Vào bảng điều khiển <span>→</span></button></form>
    <div className="footnote">Tài khoản mẫu chỉ dành cho môi trường phát triển.</div>
  </section></main>
  const sim = state?.mode === 'SIMULATOR'
  return <div className="app">
    <header><div className="brand"><span className="mark">S</span><span>SCCS <small>CONSOLE</small></span></div>
      <div className="headerRight"><span className="adminTag">● &nbsp; Admin</span><button className="ghost" onClick={logout}>Đăng xuất</button></div></header>
    <main>
      <div className="pageTitle"><div><div className="eyebrow">SMART CAMPUS CABINET SYSTEM</div><h1>Trạm kiểm tra phần cứng</h1>
        <p>Theo dõi số cân trực tiếp và kiểm tra xung mở khóa.</p></div>
        <span className={'badge ' + (sim ? 'amber' : state?.deviceOnline ? 'green' : 'muted')}>
          <i />{sim ? 'Mô phỏng' : state?.deviceOnline ? 'ESP32 online' : 'Chờ ESP32'}</span></div>
      {error && <div className="error">{error}</div>}
      <section className="connection card">
        <div><div className="eyebrow">KẾT NỐI</div><h2>Nguồn dữ liệu</h2>
          <p>Chọn cổng USB của ESP32 hoặc dùng bộ mô phỏng.</p></div>
        <div className="controls"><select value={port} onChange={e => setPort(e.target.value)}>
          <option value="">Chọn cổng COM</option>{ports.map(p => <option key={p.name} value={p.name}>{p.name} · {p.description}</option>)}</select>
          <button disabled={!port || busy} onClick={() => act('/connect', { port }, 'Kết nối USB')}>Kết nối</button>
          <button className="ghost" onClick={refreshPorts}>Quét lại</button>
          <button className="ghost" disabled={busy} onClick={() => act('/simulator', {}, 'Chuyển chế độ')}>Mô phỏng</button></div>
      </section>
      <section className="connection card">
        <div><div className="eyebrow">WI-FI</div><h2>Kết nối ESP32 qua mạng</h2>
          <p>Nhập địa chỉ IPv4 của ESP32 trên cùng mạng LAN.</p></div>
        <div className="controls"><input value={address} onChange={e => setAddress(e.target.value.trim())}
          placeholder="192.168.1.100" aria-label="IPv4 ESP32" />
          <button disabled={!address || busy} onClick={() => act('/network', { address }, 'Kết nối Wi-Fi')}>Kết nối Wi-Fi</button></div>
      </section>
      <div className="grid">
        <section className="card metric"><div className="eyebrow">01 · LOAD CELL</div><h2>Khối lượng hiện tại</h2>
          <div className="reading">{state?.grams == null ? '—' : state.grams.toFixed(1)} <span>g</span></div>
          <div className="lineInfo"><span>{state?.scaleOnline ? '● Cân hoạt động' : '○ Chưa có số đo'}</span><span>{state?.calibrated ? 'Đã hiệu chuẩn' : 'Cần hiệu chuẩn'}</span></div>
          <div className="divider" />
          {sim && <div className="simControl"><label>Tải mô phỏng · {load} g<input type="range" min="0" max="5000" step="10" value={load}
            onChange={e => setLoad(Number(e.target.value))} onPointerUp={() => act('/weight', { grams: load }, 'Cập nhật tải')} onKeyUp={() => act('/weight', { grams: load }, 'Cập nhật tải')} /></label>
            <button className="ghost" disabled={busy} onClick={() => act('/weight', { grams: load }, 'Cập nhật tải')}>Áp dụng tải</button></div>}
          <div className="controls"><button className="ghost" disabled={busy || !state?.scaleOnline} onClick={() => act('/command', { action: 'TARE' }, 'Tare')}>Tare về 0</button>
            <input className="mass" type="number" min="1" max="5000" value={mass} onChange={e => setMass(Number(e.target.value))} aria-label="Khối lượng chuẩn gram" />
            <button className="ghost" disabled={busy || !state?.scaleOnline} onClick={() => act('/command', { action: 'CAL', grams: mass }, 'Hiệu chuẩn')}>Hiệu chuẩn (g)</button></div>
          <p className="hint">Tare khi khay trống, đặt vật chuẩn rồi nhập khối lượng để hiệu chuẩn.</p>
        </section>
        <section className="card lock"><div className="eyebrow">02 · RELAY</div><h2>Điều khiển khóa</h2>
          <div className="lockIcon"><svg viewBox="0 0 48 48" fill="none"><rect x="11" y="21" width="26" height="20" rx="5" stroke="currentColor" strokeWidth="3"/><path d="M16 21v-7a8 8 0 0 1 16 0v7" stroke="currentColor" strokeWidth="3"/><circle cx="24" cy="30" r="2.5" fill="currentColor"/></svg></div>
          <div className="lockState">{state?.pulseActive ? 'Đang kích relay' : 'Relay chờ lệnh'}</div>
          <p>Xung kích 3 giây. Trạng thái relay không xác nhận chốt khóa đã mở.</p>
          <button className="open" disabled={busy || !state?.deviceOnline || !state?.relayEnabled}
            onClick={() => act('/command', { action: 'OPEN' }, 'Mở khóa')}>Mở khóa · 3 giây</button>
          {!sim && state?.deviceOnline && !state?.relayEnabled && <p className="hint">Firmware chưa bật relay. Kiểm tra cực kích rồi nạp bản demo-low hoặc demo-high.</p>}
        </section>
      </div>
      <section className="card activity"><div className="eyebrow">NHẬT KÝ PHIÊN</div><h2>Hoạt động gần đây</h2>
        <p>{state?.message || 'Đang kết nối backend'} · {state?.port || (sim ? 'Simulator' : 'USB serial')}</p>
        {events.map((e, i) => <div className="event" key={i}><time>{e.time}</time><span>{e.message}</span></div>)}
      </section>
    </main><footer>SCCS · Local hardware demo</footer>
  </div>
}
createRoot(document.getElementById('root')).render(<App />)
