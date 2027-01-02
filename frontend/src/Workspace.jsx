import { useEffect, useState } from 'react'
import './workspace.css'

const paths = {
  home: '/', cabinets: '/admin-cabinets.html', mqtt: '/admin-mqtt.html',
  hardware: '/cabinet-demo.html', access: '/?view=scan',
  ai: '/admin-ai.html', scan: '/scan-scale.html'
}
const items = [
  ['home', 'Tổng quan', '◫'], ['cabinets', 'Tủ & vị trí', '▤'],
  ['mqtt', 'Giám sát thiết bị', '◉'], ['scan', 'Quét QR & cân', '▣'], ['ai', 'Sự kiện AI', '◎'], ['hardware', 'Trạm phần cứng', '⚙'],
  ['access', 'Quét QR tủ', '▦']
]

export default function Workspace({ page, role: suppliedRole, children }) {
  const [menu, setMenu] = useState(false)
  const [storedRole, setStoredRole] = useState(() => localStorage.getItem('sccs_role') || '')
  useEffect(() => {
    const update = () => setStoredRole(localStorage.getItem('sccs_role') || '')
    window.addEventListener('storage', update)
    window.addEventListener('sccs-session', update)
    return () => { window.removeEventListener('storage', update); window.removeEventListener('sccs-session', update) }
  }, [])
  const role = suppliedRole ?? storedRole
  const visible = items.filter(([id]) => id === 'home' || id === 'access' ||
    (id === 'hardware' && ['ADMIN', 'RESTOCKER'].includes(role)) || (role === 'ADMIN' && ['cabinets', 'mqtt', 'ai', 'scan'].includes(id)))
  const title = items.find(([id]) => id === page)?.[1] || 'SCCS'
  return <div className="workspace">
    <aside className={'ws-side' + (menu ? ' is-open' : '')}>
      <button className="ws-close" type="button" aria-label="Đóng điều hướng" onClick={() => setMenu(false)}>×</button>
      <a className="ws-brand" href="/"><span className="ws-logo" aria-hidden="true">S</span><span>SCCS<small>Smart Campus</small></span></a>
      <div className="ws-nav-label">Không gian làm việc</div>
      <nav aria-label="Điều hướng chính">{visible.map(([id, label, icon]) =>
        <a key={id} href={paths[id]} aria-current={id === page ? 'page' : undefined} onClick={() => setMenu(false)}>
          <span className="ws-icon" aria-hidden="true">{icon}</span>{label}
        </a>)}</nav>
      <div className="ws-side-note"><span className="ws-mark-line" />Hệ thống tủ thông minh<br/><small>Smart Campus Cabinet System</small></div>
    </aside>
    <div className="ws-body">
      <div className="ws-top"><button className="ws-menu" type="button" aria-label="Mở điều hướng" aria-expanded={menu} onClick={() => setMenu(!menu)}>☰</button>
        <div className="ws-crumb">Không gian làm việc <span>/</span> <strong>{title}</strong></div>
        <div className="ws-account"><span className="ws-avatar">{role ? role[0] : 'S'}</span><span>{({ADMIN:'Quản trị viên', STUDENT:'Sinh viên', RESTOCKER:'Nhân viên nạp hàng'})[role] || 'Khách'}</span></div>
      </div>
      <div className="ws-content">{children}</div>
    </div>
  </div>
}
