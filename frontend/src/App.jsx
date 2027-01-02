import AccountWorkspace from './AccountWorkspace.jsx';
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
      localStorage.setItem('sccs_role', me.role);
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
      localStorage.removeItem('sccs_role');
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
      localStorage.setItem('sccs_role', res.role);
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
    localStorage.removeItem('sccs_role');
    setToken('');
    setProfile(null);
    setStudents([]);
    notify('success', 'Đã đăng xuất.');
  };

  return <AccountWorkspace {...{
    profile, tab, setTab, loading, message, students,
    loginForm, setLoginForm, regForm, setRegForm, profileForm, setProfileForm,
    pwdForm, setPwdForm, adminCreateForm, setAdminCreateForm,
    handleLogin, handleRegister, handleUpdateProfile, handleChangePassword,
    handleAdminCreate, handleLogout
  }} />;
}
