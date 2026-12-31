import { useEffect, useState } from 'react';
import { api } from './api.js';

export default function App() {
  const [token, setToken] = useState(() => localStorage.getItem('sccs_token') || '');
  const [tab, setTab] = useState('login');
  const [profile, setProfile] = useState(null);
  const [students, setStudents] = useState([]);
  const [accounts, setAccounts] = useState([]);
  const [auditLogs, setAuditLogs] = useState([]);
  const [auditFilter, setAuditFilter] = useState('');
  const [autoPaymentEnabled, setAutoPaymentEnabled] = useState(false);
  const [autoOtpChallenge, setAutoOtpChallenge] = useState(null);
  const [autoOtpCode, setAutoOtpCode] = useState('');
  const [manualOrderRef, setManualOrderRef] = useState('ORD-1001');
  const [manualOtpChallenge, setManualOtpChallenge] = useState(null);
  const [manualOtpCode, setManualOtpCode] = useState('');
  const [opsPerms, setOpsPerms] = useState(null);
  const [exceptionForm, setExceptionForm] = useState({ referenceId: 'EX-101', reason: '' });
  const [inventoryForm, setInventoryForm] = useState({ referenceId: 'SKU-PEPSI', reason: '' });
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
      if (me.role === 'STUDENT') {
        const ap = await api.getAutoPayment(activeToken);
        setAutoPaymentEnabled(ap.autoPaymentEnabled);
      }
      if (me.role === 'OPERATOR' || me.role === 'ADMIN') {
        setOpsPerms(await api.getOperationsPermissions(activeToken));
      }
      if (me.role === 'ADMIN') {
        const [studentList, accountList, logs] = await Promise.all([
          api.listStudents(activeToken),
          api.listAccounts(activeToken),
          api.listAuditLogs('', activeToken)
        ]);
        setStudents(studentList);
        setAccounts(accountList);
        setAuditLogs(logs);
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
      const [studentList, accountList, logs] = await Promise.all([
        api.listStudents(token),
        api.listAccounts(token),
        api.listAuditLogs(auditFilter, token)
      ]);
      setStudents(studentList);
      setAccounts(accountList);
      setAuditLogs(logs);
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
    setAccounts([]);
    setAuditLogs([]);
    setOpsPerms(null);
    setAutoOtpChallenge(null);
    setManualOtpChallenge(null);
    notify('success', 'Đã đăng xuất.');
  };

  const handleRequestAutoPaymentOtp = async () => {
    setLoading(true);
    setMessage({ type: '', text: '' });
    try {
      const targetRef = autoPaymentEnabled ? 'DISABLE' : 'ENABLE';
      const challenge = await api.requestOtp({ purpose: 'AUTO_PAYMENT_TOGGLE', targetRef }, token);
      setAutoOtpChallenge(challenge);
      setAutoOtpCode('');
      notify('success', `Đã gửi OTP tới ${challenge.maskedEmail}.`);
    } catch (err) {
      notify('error', err.message);
    } finally {
      setLoading(false);
    }
  };

  const handleToggleAutoPayment = async (e) => {
    e.preventDefault();
    if (!autoOtpChallenge) return;
    setLoading(true);
    setMessage({ type: '', text: '' });
    try {
      const res = await api.updateAutoPayment(
        {
          enabled: !autoPaymentEnabled,
          challengeId: autoOtpChallenge.challengeId,
          otpCode: autoOtpCode
        },
        token
      );
      setAutoPaymentEnabled(res.autoPaymentEnabled);
      setAutoOtpChallenge(null);
      setAutoOtpCode('');
      notify('success', `Auto Payment đã chuyển sang: ${res.autoPaymentEnabled ? 'BẬT' : 'TẮT'}.`);
    } catch (err) {
      notify('error', err.message);
    } finally {
      setLoading(false);
    }
  };

  const handleRequestManualPaymentOtp = async () => {
    setLoading(true);
    setMessage({ type: '', text: '' });
    try {
      const challenge = await api.requestOtp(
        { purpose: 'MANUAL_PAYMENT', targetRef: manualOrderRef },
        token
      );
      setManualOtpChallenge(challenge);
      setManualOtpCode('');
      notify('success', `Đã gửi OTP thanh toán tới ${challenge.maskedEmail}.`);
    } catch (err) {
      notify('error', err.message);
    } finally {
      setLoading(false);
    }
  };

  const handleVerifyManualPaymentOtp = async (e) => {
    e.preventDefault();
    if (!manualOtpChallenge) return;
    setLoading(true);
    setMessage({ type: '', text: '' });
    try {
      const res = await api.verifyOtp(
        {
          challengeId: manualOtpChallenge.challengeId,
          purpose: 'MANUAL_PAYMENT',
          otpCode: manualOtpCode
        },
        token
      );
      setManualOtpChallenge(null);
      setManualOtpCode('');
      notify('success', `Xác thực OTP thành công cho đơn ${res.targetRef || manualOrderRef}.`);
    } catch (err) {
      notify('error', err.message);
    } finally {
      setLoading(false);
    }
  };

  const handleOpsException = async (e) => {
    e.preventDefault();
    setLoading(true);
    setMessage({ type: '', text: '' });
    try {
      await api.handleException(exceptionForm, token);
      setExceptionForm({ ...exceptionForm, reason: '' });
      if (profile?.role === 'ADMIN') {
        setAuditLogs(await api.listAuditLogs(auditFilter, token));
      }
      notify('success', `Đã ghi nhận xử lý ngoại lệ ${exceptionForm.referenceId} (có audit).`);
    } catch (err) {
      notify('error', err.message);
    } finally {
      setLoading(false);
    }
  };

  const handleOpsInventory = async (e) => {
    e.preventDefault();
    setLoading(true);
    setMessage({ type: '', text: '' });
    try {
      await api.adjustInventory(inventoryForm, token);
      setInventoryForm({ ...inventoryForm, reason: '' });
      if (profile?.role === 'ADMIN') {
        setAuditLogs(await api.listAuditLogs(auditFilter, token));
      }
      notify('success', `Đã ghi nhận điều chỉnh tồn kho ${inventoryForm.referenceId} (có audit).`);
    } catch (err) {
      notify('error', err.message);
    } finally {
      setLoading(false);
    }
  };

  const handleRoleChange = async (accountId, newRole) => {
    setLoading(true);
    setMessage({ type: '', text: '' });
    try {
      await api.updateAccountRole(accountId, newRole, token);
      const [accountList, logs] = await Promise.all([
        api.listAccounts(token),
        api.listAuditLogs(auditFilter, token)
      ]);
      setAccounts(accountList);
      setAuditLogs(logs);
      notify('success', `Đã cập nhật vai trò tài khoản #${accountId} thành ${newRole}.`);
    } catch (err) {
      notify('error', err.message);
    } finally {
      setLoading(false);
    }
  };

  const handleStatusToggle = async (account) => {
    setLoading(true);
    setMessage({ type: '', text: '' });
    try {
      await api.updateAccountStatus(account.id, !account.enabled, token);
      const [accountList, logs] = await Promise.all([
        api.listAccounts(token),
        api.listAuditLogs(auditFilter, token)
      ]);
      setAccounts(accountList);
      setAuditLogs(logs);
      notify('success', `Đã ${!account.enabled ? 'mở khóa' : 'khóa'} tài khoản ${account.email}.`);
    } catch (err) {
      notify('error', err.message);
    } finally {
      setLoading(false);
    }
  };

  const handleReloadAudit = async (action = auditFilter) => {
    setLoading(true);
    try {
      setAuditLogs(await api.listAuditLogs(action, token));
    } catch (err) {
      notify('error', err.message);
    } finally {
      setLoading(false);
    }
  };

  return (
    <div className="container">
      <div className="header">
        <div>
          <h1 style={{ margin: 0 }}>SCCS – Identity, OTP & RBAC</h1>
          <small>ST-01 (SCCS-15), ST-02 (SCCS-16) & ST-03 (SCCS-17)</small>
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

          {profile.role === 'STUDENT' && (
            <>
              <div className="card">
                <h2>Auto Payment & Xác thực OTP (UC-01.04)</h2>
                <p>
                  Trạng thái hiện tại:{' '}
                  <span className={`badge ${autoPaymentEnabled ? 'on' : 'off'}`}>
                    {autoPaymentEnabled ? 'ĐANG BẬT' : 'ĐANG TẮT'}
                  </span>
                </p>
                <div className="row-actions">
                  <button type="button" disabled={loading} onClick={handleRequestAutoPaymentOtp}>
                    Gửi OTP để {autoPaymentEnabled ? 'tắt' : 'bật'} Auto Payment
                  </button>
                </div>

                {autoOtpChallenge && (
                  <form onSubmit={handleToggleAutoPayment} style={{ marginTop: 12 }}>
                    <div className="meta-box">
                      <div><strong>Challenge ID:</strong> {autoOtpChallenge.challengeId}</div>
                      <div><strong>Email nhận:</strong> {autoOtpChallenge.maskedEmail}</div>
                      <div><strong>Hết hạn lúc:</strong> {new Date(autoOtpChallenge.expiresAt).toLocaleString()}</div>
                      <div><strong>Giới hạn sai:</strong> tối đa {autoOtpChallenge.maxAttempts} lần</div>
                    </div>
                    <label>
                      Nhập mã OTP (6 chữ số)
                      <input
                        required
                        pattern="\d{6}"
                        maxLength={6}
                        placeholder="Nhập 6 chữ số"
                        value={autoOtpCode}
                        onChange={(e) => setAutoOtpCode(e.target.value)}
                      />
                    </label>
                    <button disabled={loading}>
                      Xác nhận {autoPaymentEnabled ? 'tắt' : 'bật'} Auto Payment
                    </button>
                  </form>
                )}
              </div>

              <div className="card">
                <h2>Xác thực OTP thanh toán thủ công (UC-01.04)</h2>
                <div className="row-actions" style={{ marginBottom: 10 }}>
                  <input
                    value={manualOrderRef}
                    onChange={(e) => setManualOrderRef(e.target.value)}
                    placeholder="Mã đơn hàng (VD: ORD-1001)"
                  />
                  <button type="button" disabled={loading} onClick={handleRequestManualPaymentOtp}>
                    Gửi OTP thanh toán
                  </button>
                </div>

                {manualOtpChallenge && (
                  <form onSubmit={handleVerifyManualPaymentOtp}>
                    <div className="meta-box">
                      <div><strong>Challenge ID:</strong> {manualOtpChallenge.challengeId}</div>
                      <div><strong>Đơn hàng:</strong> {manualOtpChallenge.targetRef || '-'}</div>
                      <div><strong>Email nhận:</strong> {manualOtpChallenge.maskedEmail}</div>
                    </div>
                    <label>
                      Nhập mã OTP (6 chữ số)
                      <input
                        required
                        pattern="\d{6}"
                        maxLength={6}
                        placeholder="Nhập 6 chữ số"
                        value={manualOtpCode}
                        onChange={(e) => setManualOtpCode(e.target.value)}
                      />
                    </label>
                    <button disabled={loading}>Xác minh OTP</button>
                  </form>
                )}
              </div>
            </>
          )}

          {(profile.role === 'OPERATOR' || profile.role === 'ADMIN') && (
            <div className="card">
              <h2>Vận hành tủ — Ngoại lệ & Tồn kho ({profile.role})</h2>
              {opsPerms && (
                <div className="meta-box">
                  Quyền hiện tại: <strong>{opsPerms.role}</strong> | Xử lý ngoại lệ:{' '}
                  <strong>{opsPerms.canHandleExceptions ? 'Có' : 'Không'}</strong> | Điều chỉnh tồn kho:{' '}
                  <strong>{opsPerms.canAdjustInventory ? 'Có' : 'Không'}</strong>
                </div>
              )}
              <form onSubmit={handleOpsException} style={{ marginBottom: 16 }}>
                <label>
                  Mã ngoại lệ (Exception Ref)
                  <input
                    required
                    value={exceptionForm.referenceId}
                    onChange={(e) => setExceptionForm({ ...exceptionForm, referenceId: e.target.value })}
                  />
                </label>
                <label>
                  Ghi chú xử lý ngoại lệ
                  <input
                    required
                    placeholder="VD: Đã kiểm tra sai lệch cảm biến trọng lượng"
                    value={exceptionForm.reason}
                    onChange={(e) => setExceptionForm({ ...exceptionForm, reason: e.target.value })}
                  />
                </label>
                <button disabled={loading}>Ghi nhận xử lý ngoại lệ</button>
              </form>

              <form onSubmit={handleOpsInventory}>
                <label>
                  Mã SKU / Tồn kho
                  <input
                    required
                    value={inventoryForm.referenceId}
                    onChange={(e) => setInventoryForm({ ...inventoryForm, referenceId: e.target.value })}
                  />
                </label>
                <label>
                  Lý do điều chỉnh tồn kho
                  <input
                    required
                    placeholder="VD: Bổ sung thêm 10 lon Pepsi"
                    value={inventoryForm.reason}
                    onChange={(e) => setInventoryForm({ ...inventoryForm, reason: e.target.value })}
                  />
                </label>
                <button disabled={loading}>Ghi nhận điều chỉnh tồn kho</button>
              </form>
            </div>
          )}

          {profile.role === 'ADMIN' && (
            <>
              <div className="card">
                <h2>Quản lý vai trò & trạng thái tài khoản (UC-01.05)</h2>
                <div className="table-wrap">
                  <table>
                    <thead>
                      <tr>
                        <th>ID</th>
                        <th>Email</th>
                        <th>Vai trò</th>
                        <th>Trạng thái</th>
                        <th>Thao tác</th>
                      </tr>
                    </thead>
                    <tbody>
                      {accounts.map((acc) => {
                        const isSelf = acc.id === profile.id;
                        return (
                          <tr key={acc.id}>
                            <td>{acc.id}</td>
                            <td>{acc.email}</td>
                            <td>
                              <select
                                disabled={loading || isSelf}
                                value={acc.role}
                                onChange={(e) => handleRoleChange(acc.id, e.target.value)}
                              >
                                <option value="STUDENT">STUDENT</option>
                                <option value="OPERATOR">OPERATOR</option>
                                <option value="ADMIN">ADMIN</option>
                              </select>
                            </td>
                            <td>
                              <span className={`badge ${acc.enabled ? 'on' : 'off'}`}>
                                {acc.enabled ? 'Hoạt động' : 'Đã khóa'}
                              </span>
                            </td>
                            <td>
                              <button
                                type="button"
                                className={acc.enabled ? 'danger' : 'secondary'}
                                disabled={loading || isSelf}
                                onClick={() => handleStatusToggle(acc)}
                              >
                                {acc.enabled ? 'Khóa' : 'Mở khóa'}
                              </button>
                            </td>
                          </tr>
                        );
                      })}
                    </tbody>
                  </table>
                </div>
              </div>

              <div className="card">
                <h2>Nhật ký Audit quản trị</h2>
                <div className="row-actions" style={{ marginBottom: 12 }}>
                  <select
                    value={auditFilter}
                    onChange={(e) => {
                      setAuditFilter(e.target.value);
                      handleReloadAudit(e.target.value);
                    }}
                  >
                    <option value="">Tất cả thao tác</option>
                    <option value="ADMIN_UPDATE_ROLE">ADMIN_UPDATE_ROLE</option>
                    <option value="ADMIN_UPDATE_ACCOUNT_STATUS">ADMIN_UPDATE_ACCOUNT_STATUS</option>
                    <option value="ADMIN_CREATE_STUDENT">ADMIN_CREATE_STUDENT</option>
                    <option value="AUTO_PAYMENT_TOGGLED">AUTO_PAYMENT_TOGGLED</option>
                    <option value="OPERATOR_HANDLE_EXCEPTION">OPERATOR_HANDLE_EXCEPTION</option>
                    <option value="OPERATOR_ADJUST_INVENTORY">OPERATOR_ADJUST_INVENTORY</option>
                  </select>
                  <button type="button" className="secondary" disabled={loading} onClick={() => handleReloadAudit()}>
                    Tải lại
                  </button>
                </div>
                <div className="table-wrap">
                  <table>
                    <thead>
                      <tr>
                        <th>Thời gian</th>
                        <th>Người thực hiện</th>
                        <th>Vai trò</th>
                        <th>Thao tác</th>
                        <th>Tài nguyên</th>
                        <th>Chi tiết</th>
                      </tr>
                    </thead>
                    <tbody>
                      {auditLogs.length === 0 ? (
                        <tr>
                          <td colSpan={6}>Chưa có bản ghi audit nào.</td>
                        </tr>
                      ) : (
                        auditLogs.map((log) => (
                          <tr key={log.id}>
                            <td>{new Date(log.createdAt).toLocaleString()}</td>
                            <td>{log.actorEmail}</td>
                            <td>{log.actorRole}</td>
                            <td>{log.action}</td>
                            <td>{log.resourceType}:{log.resourceId || '-'}</td>
                            <td>{log.details || '-'}</td>
                          </tr>
                        ))
                      )}
                    </tbody>
                  </table>
                </div>
              </div>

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
            </>
          )}
        </>
      )}
    </div>
  );
}
