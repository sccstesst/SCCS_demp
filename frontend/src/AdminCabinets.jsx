import { useEffect, useState } from 'react'
import { api } from './api.js'

const box = { background: 'white', border: '1px solid #dce5e1', borderRadius: 16, padding: 24, marginBottom: 18 }
const input = { display: 'block', width: '100%', padding: 10, margin: '6px 0 12px', border: '1px solid #cbd9d3', borderRadius: 9 }
const locationLabels = { code: 'Mã vị trí', name: 'Tên vị trí', building: 'Tòa nhà', floor: 'Tầng', room: 'Phòng' }

export default function AdminCabinets() {
  const [token, setToken] = useState(() => localStorage.getItem('sccs_token') || '')
  const [email, setEmail] = useState('admin@sccs.test')
  const [password, setPassword] = useState('')
  const [locations, setLocations] = useState([])
  const [cabinets, setCabinets] = useState([])
  const [profile, setProfile] = useState(null)
  const [error, setError] = useState('')
  const [message, setMessage] = useState('')
  const [busy, setBusy] = useState(false)
  const [qr, setQr] = useState(null)
  const [editingLocationId, setEditingLocationId] = useState(null)
  const [editingCabinetId, setEditingCabinetId] = useState(null)
  const [locationEdit, setLocationEdit] = useState(null)
  const [cabinetEdit, setCabinetEdit] = useState(null)
  const [locationForm, setLocationForm] = useState({ code: 'BUILDING-A-01', name: '', building: '', floor: '', room: '' })
  const [cabinetForm, setCabinetForm] = useState({ code: '', name: '', locationId: '' })

  async function loadAdmin(activeToken) {
    const current = await api.getCurrentUser(activeToken)
    if (current.role !== 'ADMIN') throw new Error('Chỉ Admin được quản lý tủ và QR.')
    localStorage.setItem('sccs_role', current.role)
    window.dispatchEvent(new Event('sccs-session'))
    setProfile(current)
    const [nextLocations, nextCabinets] = await Promise.all([api.locations(activeToken), api.cabinets(activeToken)])
    setLocations(nextLocations)
    setCabinets(nextCabinets)
    if (!cabinetForm.locationId && nextLocations.length) setCabinetForm(old => ({ ...old, locationId: String(nextLocations[0].id) }))
  }

  useEffect(() => {
    if (!token) return
    loadAdmin(token).catch(err => {
      localStorage.removeItem('sccs_token'); setToken(''); setProfile(null); setError(err.message)
    })
  }, [token])

  useEffect(() => {
    if (!token || !profile) return
    const timer = setInterval(() => { api.cabinets(token).then(setCabinets).catch(() => {}) }, 5000)
    return () => clearInterval(timer)
  }, [token, profile])

  async function login(e) {
    e.preventDefault(); setBusy(true); setError('')
    try {
      const result = await api.login({ email, password })
      localStorage.setItem('sccs_token', result.accessToken)
      setToken(result.accessToken)
    } catch (err) { setError(err.message) } finally { setBusy(false) }
  }

  async function createLocation(e) {
    e.preventDefault(); setBusy(true); setError(''); setMessage('')
    try {
      const created = await api.createLocation(locationForm, token)
      const next = await api.locations(token)
      setLocations(next)
      setCabinetForm(old => ({ ...old, locationId: String(created.id) }))
      setMessage('Đã tạo vị trí.')
    } catch (err) { setError(err.message) } finally { setBusy(false) }
  }

  async function createCabinet(e) {
    e.preventDefault(); setBusy(true); setError(''); setMessage('')
    try {
      const created = await api.createCabinet({ ...cabinetForm, locationId: Number(cabinetForm.locationId) }, token)
      setCabinets(await api.cabinets(token))
      setCabinetForm(old => ({ ...old, code: '', name: '' }))
      setMessage('Đã tạo tủ và cấp QR cố định.')
      await showQr(created)
    } catch (err) { setError(err.message) } finally { setBusy(false) }
  }

  async function saveLocation(e) {
    e.preventDefault(); setBusy(true); setError(''); setMessage('')
    try {
      await api.updateLocation(editingLocationId, locationEdit, token)
      setLocations(await api.locations(token))
      setCabinets(await api.cabinets(token))
      setEditingLocationId(null); setLocationEdit(null)
      setMessage('Đã cập nhật vị trí.')
    } catch (err) { setError(err.message) } finally { setBusy(false) }
  }

  async function saveCabinet(e) {
    e.preventDefault(); setBusy(true); setError(''); setMessage('')
    try {
      await api.updateCabinet(editingCabinetId, { ...cabinetEdit, locationId: Number(cabinetEdit.locationId) }, token)
      setCabinets(await api.cabinets(token))
      setEditingCabinetId(null); setCabinetEdit(null)
      setMessage('Đã cập nhật tủ. Mã QR cũ vẫn dùng được vì QR gắn với ID tủ.')
    } catch (err) { setError(err.message) } finally { setBusy(false) }
  }

  async function showQr(cabinet) {
    setError('')
    try {
      const blob = await api.cabinetQrSvg(cabinet.id, token)
      if (qr?.src) URL.revokeObjectURL(qr.src)
      setQr({ src: URL.createObjectURL(blob), filename: `cabinet-${cabinet.code}.svg`, url: cabinet.qrUrl })
    } catch (err) { setError(err.message) }
  }

  if (!profile) return <main style={{ maxWidth: 560, margin: '48px auto', padding: 20, fontFamily: 'system-ui' }}>
    <section style={box}><h1>Quản lý tủ và QR</h1><p>Đăng nhập Admin để tạo QR cố định cho tủ.</p>
      <form onSubmit={login}><label>Email<input style={input} type="email" value={email} onChange={e => setEmail(e.target.value)} /></label>
        <label>Mật khẩu<input style={input} type="password" value={password} onChange={e => setPassword(e.target.value)} /></label>
        {error && <p role="alert">{error}</p>}<button disabled={busy}>Đăng nhập</button></form>
    </section></main>

  return <main className="admin-cabinets-page" style={{ maxWidth: 1000, margin: '32px auto', padding: 20, fontFamily: 'system-ui', color: '#172033' }}>
    <header className="admin-page-heading" style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: 20 }}>
      <div><div className="ws-kicker">Quản trị hệ thống</div><h1>Tủ & vị trí</h1><p>Quản lý vị trí và mã QR cố định của từng tủ.</p></div>
      <button onClick={() => window.location.assign('/')}>Về SCCS</button>
    </header>
    {error && <div role="alert" style={{ ...box, color: '#a11' }}>{error}</div>}
    {message && <div role="status" style={{ ...box, color: '#176b43' }}>{message}</div>}
    <section style={box}><details><summary>Thêm vị trí</summary><form onSubmit={createLocation} style={{ display: 'grid', gridTemplateColumns: 'repeat(auto-fit,minmax(150px,1fr))', gap: 10 }}>
      {['code', 'name', 'building', 'floor', 'room'].map(key => <label key={key}>{locationLabels[key]}<input style={input} required={['code', 'name', 'building'].includes(key)} value={locationForm[key]} onChange={e => setLocationForm(old => ({ ...old, [key]: e.target.value }))} /></label>)}
      <button disabled={busy} style={{ alignSelf: 'center' }}>Tạo vị trí</button>
    </form></details></section>
    <section style={box}><details><summary>Thêm tủ và mã QR</summary><p>Mã tủ xác định MQTT ID của ESP32.</p><form onSubmit={createCabinet} style={{ display: 'grid', gridTemplateColumns: 'repeat(auto-fit,minmax(180px,1fr))', gap: 10 }}>
      <label>Mã tủ<input style={input} required value={cabinetForm.code} onChange={e => setCabinetForm(old => ({ ...old, code: e.target.value }))} /></label>
      <label>Tên tủ<input style={input} required value={cabinetForm.name} onChange={e => setCabinetForm(old => ({ ...old, name: e.target.value }))} /></label>
      <label>Vị trí<select style={input} required value={cabinetForm.locationId} onChange={e => setCabinetForm(old => ({ ...old, locationId: e.target.value }))}>
        <option value="">Chọn vị trí</option>{locations.map(loc => <option key={loc.id} value={loc.id}>{loc.code} · {loc.name}</option>)}
      </select></label><button disabled={busy || !locations.length} style={{ alignSelf: 'center' }}>Tạo tủ và QR</button>
    </form></details></section>
    <section style={box}><h2>Vị trí hiện có</h2>{locations.map(location => <article key={location.id} style={{ borderTop: '1px solid #e2e8f0', padding: '12px 0' }}>
      {editingLocationId === location.id ? <form onSubmit={saveLocation} style={{ display: 'grid', gridTemplateColumns: 'repeat(auto-fit,minmax(150px,1fr))', gap: 8 }}>
        {['code', 'name', 'building', 'floor', 'room'].map(key => <label key={key}>{locationLabels[key]}<input style={input} required={['code', 'name', 'building'].includes(key)} value={locationEdit[key] || ''} onChange={e => setLocationEdit(old => ({ ...old, [key]: e.target.value }))} /></label>)}
        <div><button disabled={busy}>Lưu vị trí</button> <button type="button" disabled={busy} onClick={() => { setEditingLocationId(null); setLocationEdit(null) }}>Hủy</button></div>
      </form> : <><strong>{location.code} · {location.name}</strong><div>{location.building} · tầng {location.floor || '—'} · {location.room || '—'}</div>
        <button style={{ marginTop: 8 }} onClick={() => { setEditingLocationId(location.id); setLocationEdit({ ...location }) }}>Sửa vị trí</button></>}
    </article>)}</section>
    <section style={box}><h2>Tủ hiện có</h2>{cabinets.length ? cabinets.map(cabinet => <article key={cabinet.id} style={{ borderTop: '1px solid #e2e8f0', padding: '14px 0' }}>
      {editingCabinetId === cabinet.id ? <form onSubmit={saveCabinet} style={{ display: 'grid', gridTemplateColumns: 'repeat(auto-fit,minmax(180px,1fr))', gap: 8 }}>
        <label>Tên tủ<input style={input} required value={cabinetEdit.name} onChange={e => setCabinetEdit(old => ({ ...old, name: e.target.value }))} /></label>
        <label>Vị trí<select style={input} required value={cabinetEdit.locationId} onChange={e => setCabinetEdit(old => ({ ...old, locationId: e.target.value }))}>{locations.map(loc => <option key={loc.id} value={loc.id}>{loc.code} · {loc.name}</option>)}</select></label>
        <div><button disabled={busy}>Lưu tủ</button> <button type="button" disabled={busy} onClick={() => { setEditingCabinetId(null); setCabinetEdit(null) }}>Hủy</button></div>
      </form> : <>
      <strong>{cabinet.code} · {cabinet.name}</strong><div>{cabinet.location.name} — {cabinet.location.building}</div>
      <div>MQTT ID · <code>{cabinet.deviceId}</code> · <b style={{ color: cabinet.deviceOnline ? '#176b55' : '#995500' }}>{cabinet.deviceOnline ? 'Online' : 'Offline'}</b></div>
      <small>QR cố định · {cabinet.status} · {cabinet.hasActiveSession ? 'Đang có phiên' : 'Chưa có phiên'}</small>
      <div style={{ marginTop: 10 }}><button disabled={busy} onClick={() => showQr(cabinet)}>Xem / tải QR</button> <button onClick={() => { setEditingCabinetId(cabinet.id); setCabinetEdit({ name: cabinet.name, locationId: String(cabinet.location.id) }) }}>Sửa tủ/vị trí</button> <a href={cabinet.qrUrl} target="_blank" rel="noreferrer">Đường dẫn QR</a></div>
      </>}
    </article>) : <p>Chưa có tủ.</p>}</section>
    {qr && <section style={box}><h2>QR cố định</h2><p>{qr.url}</p><img src={qr.src} alt="QR nhận diện tủ" width="260" height="260" />
      <p><a href={qr.src} download={qr.filename}>Tải QR SVG để in</a></p></section>}
  </main>
}
