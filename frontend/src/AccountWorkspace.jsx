import { useState } from 'react'
import Workspace from './Workspace.jsx'

const fields = {
  studentCode: ['Mã sinh viên', 'text'], fullName: ['Họ và tên', 'text'],
  email: ['Email', 'email'], phone: ['Số điện thoại', 'tel'],
  password: ['Mật khẩu', 'password'], currentPassword: ['Mật khẩu hiện tại', 'password'],
  newPassword: ['Mật khẩu mới', 'password']
}
function Fields({ value, setValue, keys = Object.keys(value) }) {
  return keys.map(key => <label className="ws-field" key={key}>{fields[key][0]}
    <input type={fields[key][1]} required minLength={['password','newPassword'].includes(key) ? 6 : undefined}
      value={value[key]} onChange={e => setValue(old => ({ ...old, [key]: e.target.value }))} />
  </label>)
}
function CabinetArt() {
  return <div className="ws-locker-art" aria-hidden="true">{Array.from({length: 12}, (_, i) =>
    <span key={i}><i /></span>)}</div>
}
export default function AccountWorkspace(p) {
  const [view, setView] = useState('overview')
  const { profile, tab, setTab, loading, message } = p
  const links = [
    ['▦','Truy cập tủ','Mở trang truy cập bằng QR tủ demo.','/cabinet.html?qr=sccs-demo-cabinet-001-fixed-qr'],
    ...(profile?.role === 'ADMIN' ? [
      ['▤','Tủ & vị trí','Quản lý vị trí, tủ và mã QR cố định.','/admin-cabinets.html'],
      ['◉','Giám sát thiết bị','Theo dõi trạng thái và sự kiện MQTT.','/admin-mqtt.html']
    ] : []),
    ...(['ADMIN','RESTOCKER'].includes(profile?.role) ? [
      ['⚙','Trạm phần cứng','Kiểm tra cân, khóa và nguồn dữ liệu.','/cabinet-demo.html']
    ] : [])
  ]
  return <Workspace page="home" role={profile?.role || ''}>
    {message.text && <div className={'alert ' + message.type} role={message.type === 'error' ? 'alert' : 'status'}>{message.text}</div>}
    {!profile ? <section className="ws-login">
      <div className="ws-login-intro"><div><div className="ws-kicker">Smart Campus</div>
        <h1>Hệ thống tủ thông minh</h1><p>Truy cập tủ trong khuôn viên và theo dõi hoạt động từ một không gian làm việc.</p></div>
        <CabinetArt />
      </div>
      <div className="ws-login-form"><h2>{tab === 'login' ? 'Đăng nhập' : 'Tạo tài khoản sinh viên'}</h2>
        <p>Chọn tài khoản để tiếp tục vào SCCS.</p>
        <div className="ws-tabs" role="tablist">{[['login','Đăng nhập'],['register','Đăng ký']].map(([id,label]) =>
          <button type="button" role="tab" aria-selected={tab === id} key={id} onClick={() => setTab(id)}>{label}</button>)}</div>
        <form onSubmit={tab === 'login' ? p.handleLogin : p.handleRegister}>
          <Fields value={tab === 'login' ? p.loginForm : p.regForm} setValue={tab === 'login' ? p.setLoginForm : p.setRegForm} />
          <button disabled={loading}>{loading ? 'Đang xử lý…' : tab === 'login' ? 'Đăng nhập →' : 'Tạo tài khoản →'}</button>
        </form>
      </div>
    </section> : <>
      <div className="ws-heading"><div className="ws-kicker">SCCS Workspace</div>
        <h1>{view === 'overview' ? 'Tổng quan' : view === 'profile' ? 'Hồ sơ cá nhân' : view === 'password' ? 'Đổi mật khẩu' : 'Quản lý sinh viên'}</h1>
        <p>{view === 'overview' ? 'Xin chào ' + (profile.fullName || profile.email) + '.' : 'Quản lý thông tin trong không gian SCCS.'}</p>
      </div>
      <div className="ws-tabs" role="tablist">{[['overview','Tổng quan'],['profile','Hồ sơ'],['password','Mật khẩu'],
        ...(profile.role === 'ADMIN' ? [['students','Sinh viên']] : [])].map(([id,label]) =>
        <button key={id} type="button" role="tab" aria-selected={view === id} onClick={() => setView(id)}>{label}</button>)}</div>
      {view === 'overview' && <>
        <section className="ws-section"><h2>Chức năng</h2><div className="ws-grid">{links.map(([icon,title,desc,href]) =>
          <a className="ws-tile" href={href} key={href}><span className="ws-tile-icon" aria-hidden="true">{icon}</span>
            <strong>{title}</strong><small>{desc}</small></a>)}</div></section>
        <section className="ws-panel ws-section"><h2>Tài khoản</h2><p>{profile.email}</p>
          <div className="ws-actions"><button type="button" onClick={() => setView('profile')}>Xem hồ sơ</button>
          <button className="secondary" type="button" onClick={p.handleLogout}>Đăng xuất</button></div></section>
      </>}
      {view === 'profile' && <section className="ws-panel"><h2>Thông tin cá nhân</h2><p>{profile.email}</p>
        <form onSubmit={p.handleUpdateProfile}><div className="ws-form-grid"><Fields value={p.profileForm} setValue={p.setProfileForm} /></div>
          <div><button disabled={loading}>Lưu hồ sơ</button></div></form></section>}
      {view === 'password' && <section className="ws-panel"><h2>Thay đổi mật khẩu</h2>
        <form onSubmit={p.handleChangePassword}><Fields value={p.pwdForm} setValue={p.setPwdForm} />
          <div><button disabled={loading}>Cập nhật mật khẩu</button></div></form></section>}
      {view === 'students' && profile.role === 'ADMIN' && <section className="ws-panel"><h2>Tạo tài khoản sinh viên</h2>
        <form onSubmit={p.handleAdminCreate}><div className="ws-form-grid"><Fields value={p.adminCreateForm} setValue={p.setAdminCreateForm} /></div>
          <div><button disabled={loading}>Tạo tài khoản</button></div></form>
        <div className="ws-section"><h2>Danh sách sinh viên</h2><table><thead><tr><th>Mã sinh viên</th><th>Họ tên</th><th>Email</th><th>SĐT</th></tr></thead>
          <tbody>{p.students.map(s => <tr key={s.id}><td>{s.studentCode || '—'}</td><td>{s.fullName || '—'}</td><td>{s.email}</td><td>{s.phone || '—'}</td></tr>)}</tbody></table>
          {!p.students.length && <p>Chưa có sinh viên.</p>}</div></section>}
      {view !== 'overview' && <div className="ws-section"><button className="secondary" onClick={p.handleLogout}>Đăng xuất</button></div>}
    </>}
  </Workspace>
}
