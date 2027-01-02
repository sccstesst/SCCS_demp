import { useEffect, useState } from 'react'
import { api } from './api.js'
import { sessionPresentation } from './cabinetSessionPresentation.js'
import './cabinet-access.css'

const panel = { background: '#fff', border: '1px solid #dce3ec', borderRadius: 16, padding: 24, boxShadow: '0 12px 35px #10233b12' }
const button = { border: 0, borderRadius: 9, padding: '12px 18px', background: '#176b55', color: '#fff', fontWeight: 700, cursor: 'pointer' }
const field = { display: 'block', width: '100%', padding: 11, marginTop: 5, border: '1px solid #cbd5e1', borderRadius: 8 }

export default function CabinetAccess() {
  const [qrToken] = useState(() => new URLSearchParams(window.location.search).get('qr') || '')
  const [cabinet, setCabinet] = useState(null)
  const [profile, setProfile] = useState(null)
  const [token, setToken] = useState(() => localStorage.getItem('sccs_token') || '')
  const [session, setSession] = useState(null)
  const [completed, setCompleted] = useState(false)
  const [email, setEmail] = useState('student@sccs.test')
  const [password, setPassword] = useState('')
  const [doorClosed, setDoorClosed] = useState(false)
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState('')
  const [message, setMessage] = useState('')

  useEffect(() => {
    if (!qrToken) { setError('Đường dẫn QR thiếu mã tủ.'); return }
    let active = true
    const refresh = () => api.resolveCabinetQr(qrToken).then(value => { if (active) setCabinet(value) })
      .catch(err => { if (active) { setCabinet(null); setError(err.message) } })
    refresh()
    const timer = setInterval(refresh, 5000)
    return () => { active = false; clearInterval(timer) }
  }, [qrToken])

  useEffect(() => {
    if (!token || !cabinet) return
    let active = true
    api.getCurrentUser(token).then(async current => {
      if (!active) return
      setProfile(current)
      try {
        const existing = await api.currentCabinetSession(cabinet.id, token)
        if (active) setSession(existing)
      } catch (err) { if (active) setError(err.message) }
    }).catch(err => {
      if (!active) return
      localStorage.removeItem('sccs_token'); setToken(''); setProfile(null); setSession(null)
      setError(`Phiên đăng nhập hết hạn. Đăng nhập lại để tiếp tục. ${err.message}`)
    })
    return () => { active = false }
  }, [token, cabinet?.id])

  async function login(e) {
    e.preventDefault(); setBusy(true); setError(''); setMessage('')
    try {
      const result = await api.login({ email, password })
      localStorage.setItem('sccs_token', result.accessToken)
      localStorage.setItem('sccs_role', result.role)
      window.dispatchEvent(new Event('sccs-session'))
      setToken(result.accessToken)
    } catch (err) { setError(err.message) } finally { setBusy(false) }
  }

  async function reserveAndOpen() {
    setCompleted(false)
    setBusy(true); setError(''); setMessage('')
    try {
      let activeSession = session
      if (!activeSession) {
        activeSession = await api.reserveCabinet(cabinet.id, token)
        setSession(activeSession)
      }
      if (activeSession.state === 'OPEN_PENDING') {
        const opened = await api.openCabinet(cabinet.id, activeSession.sessionId, token)
        setSession(opened)
        setMessage('Backend nhận ACK mở khóa. Mở cửa tủ bằng tay và giữ phiên này đến khi đóng tủ.')
      } else setMessage('Bạn đang giữ phiên truy cập của tủ này.')
      setCabinet(await api.resolveCabinetQr(qrToken))
    } catch (err) {
      setError(err.message)
      api.resolveCabinetQr(qrToken).then(setCabinet).catch(() => {})
    } finally { setBusy(false) }
  }

  async function endSession() {
    setBusy(true); setError(''); setMessage('')
    try {
      await api.endCabinetSession(cabinet.id, session.sessionId, token)
      setCompleted(true)
      setSession(null); setDoorClosed(false)
      setCabinet(await api.resolveCabinetQr(qrToken))
      setMessage('Đã kết thúc phiên. Tủ có thể nhận phiên tiếp theo.')
    } catch (err) { setError(err.message) } finally { setBusy(false) }
  }

  async function logout() {
    try { await api.logout(token) } catch {}
    localStorage.removeItem('sccs_token'); localStorage.removeItem('sccs_role')
    window.dispatchEvent(new Event('sccs-session')); setToken(''); setProfile(null); setSession(null); setCompleted(false)
  }

  const activeElsewhere = cabinet?.hasActiveSession && !session
  const canOpen = cabinet?.status === 'AVAILABLE' && cabinet?.deviceOnline && profile?.role === 'STUDENT' && !activeElsewhere
  const progress = sessionPresentation(session?.state, completed)

  return <main className="cabinet-access-page">
    <section className="cabinet-access-card">
      <div className="ws-kicker">Truy cập bằng QR</div>
      <h1>Truy cập tủ SCCS</h1>
      {!cabinet && !error && <p>Đang tra cứu QR…</p>}
      {cabinet && <>
        <h2 style={{ marginBottom: 4 }}>{cabinet.name}</h2>
        <p style={{ marginTop: 0, color: '#52636b' }}>{cabinet.code} · {cabinet.location.name} · {cabinet.location.building} · Tầng {cabinet.location.floor || '—'}</p>
        <p>Trạng thái tủ: <strong>{cabinet.status}</strong></p>
        <p role="status" style={{ color: cabinet.deviceOnline ? '#176b55' : '#8b4b00' }}>
          ESP32: <strong>{cabinet.deviceOnline ? 'Online' : 'Offline · Tạm thời không thể mở tủ'}</strong>
        </p>
        {error && <p role="alert" style={{ color: '#a51d2d', background: '#fff0f1', padding: 12, borderRadius: 8 }}>{error}</p>}
        {message && <p role="status" style={{ color: '#176b55', background: '#eaf6f1', padding: 12, borderRadius: 8 }}>{message}</p>}
        {!profile ? <form onSubmit={login}>
          <p>Đăng nhập để yêu cầu mở tủ. Quét QR chỉ nhận diện tủ, không tự cấp quyền.</p>
          <label>Email<input style={field} type="email" autoComplete="username" required value={email} onChange={e => setEmail(e.target.value)} /></label>
          <label style={{ display: 'block', marginTop: 12 }}>Mật khẩu<input style={field} type="password" autoComplete="current-password" required value={password} onChange={e => setPassword(e.target.value)} /></label>
          <button style={{ ...button, marginTop: 16 }} disabled={busy}>Đăng nhập</button>
        </form> : <>
          <p>Đã đăng nhập với vai trò <strong>{profile.role}</strong>.</p>
          {profile.role !== 'STUDENT' && <p>Chỉ tài khoản Student được mở phiên mua hàng.</p>}
          {activeElsewhere && <p role="status" style={{ color: '#8b4b00', background: '#fff5e6', padding: 12, borderRadius: 8 }}>Tủ đang có phiên truy cập khác. Phiên mới chưa được cấp.</p>}
          <div className={'cabinet-session ' + progress.tone} role="status"><strong>{progress.label}</strong>
            <ol>{['Chờ mở', 'Đang mua', 'Hoàn tất'].map((label, i) => <li key={label} aria-current={progress.step === i + 1 ? 'step' : undefined}>{label}</li>)}</ol>
          </div>
          {!session && <button style={button} disabled={busy || !canOpen} onClick={reserveAndOpen}>Yêu cầu mở tủ</button>}
          {session?.state === 'OPEN_PENDING' && <button style={button} disabled={busy} onClick={reserveAndOpen}>Gửi lại lệnh mở</button>}
          {session && <div style={{ marginTop: 20, borderTop: '1px solid #e0e6eb', paddingTop: 16 }}>
            <label style={{ display: 'flex', alignItems: 'flex-start', gap: 9 }}><input type="checkbox" checked={doorClosed} onChange={e => setDoorClosed(e.target.checked)} />Tôi đã đóng cửa tủ và muốn kết thúc phiên.</label>
            <button style={{ ...button, marginTop: 12, background: '#475569' }} disabled={busy || !doorClosed} onClick={endSession}>Kết thúc phiên</button>
          </div>}
          <button type="button" style={{ ...button, display: 'block', marginTop: 16, background: '#64748b' }} onClick={logout}>Đăng xuất</button>
        </>}
      </>}
      {!cabinet && error && <p role="alert" style={{ color: '#a51d2d' }}>{error}</p>}
      <p style={{ marginTop: 24, fontSize: 13, color: '#667780' }}>Phiên truy cập được giữ độc quyền cho một Student trên mỗi tủ. Khi kết thúc, hãy đóng cửa tủ trước; phần cứng hiện chưa có cảm biến cửa xác nhận.</p>
    </section>
  </main>
}
