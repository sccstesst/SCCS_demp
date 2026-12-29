import { useEffect, useState } from 'react';
import { api } from './api.js';

export default function App() {
  const [token, setToken] = useState(() => localStorage.getItem('sccs_token') || '');
  const [tab, setTab] = useState('login');
  const [profile, setProfile] = useState(null);
  const [students, setStudents] = useState([]);
  const [message, setMessage] = useState({ type: '', text: '' });
  const [loading, setLoading] = useState(false);

  const [loginForm, setLoginForm] = useState({ email: '', password: '' });
  const [regForm, setRegForm] = useState({
    studentCode: '',
    fullName: '',
    email: '',
    phone: '',
    password: ''
  });
  const [profileForm, setProfileForm] = useState({
    studentCode: '',
    fullName: '',
    phone: ''
  });
  const [pwdForm, setPwdForm] = useState({ currentPassword: '', newPassword: '' });
  const [adminCreateForm, setAdminCreateForm] = useState({
    studentCode: '',
    fullName: '',
    email: '',
    phone: '',
    password: ''
  });

  const notify = (type, text) => setMessage({ type, text });

  const loadSession = async (activeToken) => {
    if (!activeToken) return;
    setLoading(true);
    try {
      const me = await api.getMyProfile(activeToken);
      setProfile(me);
      setProfileForm({
        studentCode: me.studentCode || '',
        fullName: me.fullName || '',
        phone: me.phone || ''
      });
      if (me.role === 'ADMIN') {
        const list = await api.listStudents(activeToken);
        setStudents(list);
      }
    } catch (err) {
      localStorage.removeItem('sccs_token');
      setToken('');
      setProfile(null);
      notify('error', `Phiên đăng nhập không hợp lệ: ${err.message}`);
    } finally {
      setLoading(false);
    }
  };

  useEffect(() => {
    if (token) loadSession(token);
  }, [token]);

  const handleLogin = async (e) => {
    e.preventDefault();
    setLoading(true);
    setMessage({ type: '', text: '' });
    try {
      const res = await api.login(loginForm);
      localStorage.setItem('sccs_token', res.accessToken);
      setToken(res.accessToken);
      notify('success', `Đăng nhập thành công (${res.role})`);
    } catch (err) {
      notify('error', err.message);
    } finally {
      setLoading(false);
    }
  };

  const handleRegister = async (e) => {
    e.preventDefault();
    setLoading(true);
    setMessage({ type: '', text: '' });
    try {
      await api.register(regForm);
      notify('success', 'Đăng ký thành công! Bạn có thể đăng nhập ngay.');
      setLoginForm({ email: regForm.email, password: regForm.password });
      setRegForm({ studentCode: '', fullName: '', email: '', phone: '', password: '' });
      setTab('login');
    } catch (err) {
      notify('error', err.message);
    } finally {
      setLoading(false);
    }
  };

  const handleUpdateProfile = async (e) => {
    e.preventDefault();
    setLoading(true);
    setMessage({ type: '', text: '' });
    try {
      const updated = await api.updateMyProfile(profileForm, token);
      setProfile(updated);
      notify('success', 'Cập nhật hồ sơ thành công.');
    } catch (err) {
      notify('error', err.message);
    } finally {
      setLoading(false);
    }
  };

  const handleChangePassword = async (e) => {
    e.preventDefault();
    setLoading(true);
    setMessage({ type: '', text: '' });
    try {
      await api.changeMyPassword(pwdForm, token);
      setPwdForm({ currentPassword: '', newPassword: '' });
      notify('success', 'Đổi mật khẩu thành công.');
    } catch (err) {
      notify('error', err.message);
    } finally {
      setLoading(false);
    }
  };

  const handleAdminCreate = async (e) => {
    e.preventDefault();
    setLoading(true);
    setMessage({ type: '', text: '' });
    try {
      await api.createStudent(adminCreateForm, token);
      setAdminCreateForm({ studentCode: '', fullName: '', email: '', phone: '', password: '' });
      setStudents(await api.listStudents(token));
      notify('success', 'Đã tạo tài khoản sinh viên mới.');
    } catch (err) {
      notify('error', err.message);
    } finally {
      setLoading(false);
    }
  };

  const handleLogout = async () => {
    try {
      await api.logout(token);
    } catch {
      // ignore logout errors when clearing local session
    }
    localStorage.removeItem('sccs_token');
    setToken('');
    setProfile(null);
    setStudents([]);
    notify('success', 'Đã đăng xuất.');
  };

  return (
    <div className="container">
      <div className="header">
        <div>
          <h1 style={{ margin: 0 }}>SCCS – Identity & Profile</h1>
          <small>ST-01 (SCCS-15) & ST-02 (SCCS-16)</small>
        </div>
        {profile && (
          <button className="danger" onClick={handleLogout}>
            Đăng xuất
          </button>
        )}
      </div>

      {message.text && <div className={`alert ${message.type}`}>{message.text}</div>}

      {!profile ? (
        <div className="card">
          <div className="tabs">
            <button
              type="button"
              className={tab === 'login' ? '' : 'secondary'}
              onClick={() => setTab('login')}
            >
              Đăng nhập
            </button>
            <button
              type="button"
              className={tab === 'register' ? '' : 'secondary'}
              onClick={() => setTab('register')}
            >
              Đăng ký sinh viên
            </button>
          </div>

          {tab === 'login' ? (
            <form onSubmit={handleLogin}>
              <label>
                Email
                <input
                  type="email"
                  required
                  value={loginForm.email}
                  onChange={(e) => setLoginForm({ ...loginForm, email: e.target.value })}
                />
              </label>
              <label>
                Mật khẩu
                <input
                  type="password"
                  required
                  value={loginForm.password}
                  onChange={(e) => setLoginForm({ ...loginForm, password: e.target.value })}
                />
              </label>
              <button disabled={loading}>Đăng nhập</button>
            </form>
          ) : (
            <form onSubmit={handleRegister}>
              <label>
                MSSV
                <input
                  required
                  value={regForm.studentCode}
                  onChange={(e) => setRegForm({ ...regForm, studentCode: e.target.value })}
                />
              </label>
              <label>
                Họ tên
                <input
                  required
                  value={regForm.fullName}
                  onChange={(e) => setRegForm({ ...regForm, fullName: e.target.value })}
                />
              </label>
              <label>
                Email
                <input
                  type="email"
                  required
                  value={regForm.email}
                  onChange={(e) => setRegForm({ ...regForm, email: e.target.value })}
                />
              </label>
              <label>
                Số điện thoại
                <input
                  required
                  value={regForm.phone}
                  onChange={(e) => setRegForm({ ...regForm, phone: e.target.value })}
                />
              </label>
              <label>
                Mật khẩu (tối thiểu 6 ký tự)
                <input
                  type="password"
                  minLength={6}
                  required
                  value={regForm.password}
                  onChange={(e) => setRegForm({ ...regForm, password: e.target.value })}
                />
              </label>
              <button disabled={loading}>Tạo tài khoản</button>
            </form>
          )}
        </div>
      ) : (
        <>
          <div className="card">
            <h2>Hồ sơ cá nhân ({profile.role})</h2>
            <p>
              <strong>Email:</strong> {profile.email}
            </p>
            <form onSubmit={handleUpdateProfile}>
              <label>
                MSSV
                <input
                  required
                  value={profileForm.studentCode}
                  onChange={(e) =>
                    setProfileForm({ ...profileForm, studentCode: e.target.value })
                  }
                />
              </label>
              <label>
                Họ tên
                <input
                  required
                  value={profileForm.fullName}
                  onChange={(e) => setProfileForm({ ...profileForm, fullName: e.target.value })}
                />
              </label>
              <label>
                Số điện thoại
                <input
                  required
                  value={profileForm.phone}
                  onChange={(e) => setProfileForm({ ...profileForm, phone: e.target.value })}
                />
              </label>
              <button disabled={loading}>Lưu hồ sơ</button>
            </form>
          </div>

          <div className="card">
            <h2>Đổi mật khẩu</h2>
            <form onSubmit={handleChangePassword}>
              <label>
                Mật khẩu hiện tại
                <input
                  type="password"
                  required
                  value={pwdForm.currentPassword}
                  onChange={(e) =>
                    setPwdForm({ ...pwdForm, currentPassword: e.target.value })
                  }
                />
              </label>
              <label>
                Mật khẩu mới (tối thiểu 6 ký tự)
                <input
                  type="password"
                  minLength={6}
                  required
                  value={pwdForm.newPassword}
                  onChange={(e) => setPwdForm({ ...pwdForm, newPassword: e.target.value })}
                />
              </label>
              <button disabled={loading}>Cập nhật mật khẩu</button>
            </form>
          </div>

          {profile.role === 'ADMIN' && (
            <div className="card">
              <h2>Quản lý sinh viên (Admin)</h2>
              <form onSubmit={handleAdminCreate} style={{ marginBottom: 16 }}>
                <label>
                  MSSV
                  <input
                    required
                    value={adminCreateForm.studentCode}
                    onChange={(e) =>
                      setAdminCreateForm({ ...adminCreateForm, studentCode: e.target.value })
                    }
                  />
                </label>
                <label>
                  Họ tên
                  <input
                    required
                    value={adminCreateForm.fullName}
                    onChange={(e) =>
                      setAdminCreateForm({ ...adminCreateForm, fullName: e.target.value })
                    }
                  />
                </label>
                <label>
                  Email
                  <input
                    type="email"
                    required
                    value={adminCreateForm.email}
                    onChange={(e) =>
                      setAdminCreateForm({ ...adminCreateForm, email: e.target.value })
                    }
                  />
                </label>
                <label>
                  Số điện thoại
                  <input
                    required
                    value={adminCreateForm.phone}
                    onChange={(e) =>
                      setAdminCreateForm({ ...adminCreateForm, phone: e.target.value })
                    }
                  />
                </label>
                <label>
                  Mật khẩu
                  <input
                    type="password"
                    minLength={6}
                    required
                    value={adminCreateForm.password}
                    onChange={(e) =>
                      setAdminCreateForm({ ...adminCreateForm, password: e.target.value })
                    }
                  />
                </label>
                <button disabled={loading}>Tạo tài khoản sinh viên</button>
              </form>

              <table>
                <thead>
                  <tr>
                    <th>MSSV</th>
                    <th>Họ tên</th>
                    <th>Email</th>
                    <th>SĐT</th>
                  </tr>
                </thead>
                <tbody>
                  {students.map((s) => (
                    <tr key={s.id}>
                      <td>{s.studentCode || '-'}</td>
                      <td>{s.fullName || '-'}</td>
                      <td>{s.email}</td>
                      <td>{s.phone || '-'}</td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          )}
        </>
      )}
    </div>
  );
}
