import React, { useEffect, useState } from 'react';
import { Plus, Edit2, Trash2, X, ShieldCheck, User as UserIcon, Eye, EyeOff, RotateCcw } from 'lucide-react';
import { API_URL } from '../utils/constants';
import './AdminUsersTab.css';

interface UserItem {
  id: number;
  name: string;
  email: string;
  role: 'ADMIN' | 'USER';
}

interface Props {
  currentUserEmail?: string;
  onChanged?: () => void;
}

const emptyForm = { name: '', email: '', password: '', role: 'USER' as 'ADMIN' | 'USER' };

export const AdminUsersTab: React.FC<Props> = ({ currentUserEmail, onChanged }) => {
  const [users, setUsers] = useState<UserItem[]>([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [notice, setNotice] = useState('');
  const [isModalOpen, setIsModalOpen] = useState(false);
  const [editingId, setEditingId] = useState<number | null>(null);
  const [form, setForm] = useState(emptyForm);
  const [formError, setFormError] = useState('');
  const [saving, setSaving] = useState(false);
  const [resettingId, setResettingId] = useState<number | null>(null);
  const [resetTarget, setResetTarget] = useState<UserItem | null>(null);
  const [showPassword, setShowPassword] = useState(false);

  const fetchUsers = async () => {
    setLoading(true);
    setError('');
    setNotice('');
    try {
      const res = await fetch(`${API_URL}/api/users`, { credentials: 'include' });
      if (!res.ok) {
        const data = await res.json().catch(() => ({} as any));
        setError(data.message || (res.status === 403 ? 'Only admins can manage users' : 'Could not load users'));
        return;
      }
      setUsers(await res.json());
    } catch {
      setError('Network error — please try again');
    } finally {
      setLoading(false);
    }
  };

  useEffect(() => {
    fetchUsers();
  }, []);

  const openCreate = () => {
    setEditingId(null);
    setForm(emptyForm);
    setFormError('');
    setShowPassword(false);
    setIsModalOpen(true);
  };

  const openEdit = (u: UserItem) => {
    setEditingId(u.id);
    setForm({ name: u.name, email: u.email, password: '', role: u.role || 'USER' });
    setFormError('');
    setShowPassword(false);
    setIsModalOpen(true);
  };

  const handleSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    setFormError('');
    if (form.password && form.password.length < 15) {
      setFormError('Password must be at least 15 characters');
      return;
    }
    setSaving(true);
    try {
      const url = editingId ? `${API_URL}/api/users/${editingId}` : `${API_URL}/api/users`;
      const body: any = { name: form.name, email: form.email, role: form.role };
      if (form.password) body.password = form.password;
      const res = await fetch(url, {
        method: editingId ? 'PUT' : 'POST',
        headers: { 'Content-Type': 'application/json' },
        credentials: 'include',
        body: JSON.stringify(body),
      });
      const data = await res.json().catch(() => ({} as any));
      if (!res.ok) {
        setFormError(data.message || 'Could not save user');
        return;
      }
      setIsModalOpen(false);
      await fetchUsers();
      onChanged?.();
    } catch {
      setFormError('Network error — please try again');
    } finally {
      setSaving(false);
    }
  };

  const handleReset2fa = async (u: UserItem) => {
    setResetTarget(null);
    setResettingId(u.id);
    setError('');
    setNotice('');
    try {
      const res = await fetch(`${API_URL}/api/users/${u.id}/reset-2fa`, { method: 'POST', credentials: 'include' });
      const data = await res.json().catch(() => ({} as any));
      if (!res.ok) {
        setError(data.message || 'Could not reset 2FA');
        return;
      }
      await fetchUsers();
      setNotice(`2FA was reset for ${u.name} (${u.email}). The user will get a new QR code at the next login.`);
      onChanged?.();
    } catch {
      setError('Network error — please try again');
    } finally {
      setResettingId(null);
    }
  };

  const handleDelete = async (u: UserItem) => {
    if (!window.confirm(`Delete user ${u.name} (${u.email})?`)) return;
    try {
      const res = await fetch(`${API_URL}/api/users/${u.id}`, { method: 'DELETE', credentials: 'include' });
      const data = await res.json().catch(() => ({} as any));
      if (!res.ok) {
        setError(data.message || 'Could not delete user');
        return;
      }
      await fetchUsers();
      onChanged?.();
    } catch {
      setError('Network error — please try again');
    }
  };

  return (
    <div className="bfc-users-tab">
      <div className="bfc-users-toolbar">
        <p className="bfc-users-hint">Only admins can add or change users.</p>
        <button className="bfc-btn-mint" onClick={openCreate}><Plus size={16} /> Add user</button>
      </div>

      {notice && <div className="bfc-creds-alert bfc-creds-alert--success">{notice}</div>}
      {error && <div className="bfc-creds-alert bfc-creds-alert--error">{error}</div>}

      {loading ? (
        <div className="bfc-users-empty">Loading users…</div>
      ) : users.length === 0 ? (
        <div className="bfc-users-empty">No users yet.</div>
      ) : (
        <div className="bfc-users-table-wrap">
          <table className="bfc-users-table">
            <thead>
              <tr>
                <th>User</th>
                <th>Email</th>
                <th>Role</th>
                <th className="bfc-users-actions-col">Actions</th>
              </tr>
            </thead>
            <tbody>
              {users.map(u => {
                const isSelf = !!currentUserEmail && u.email.toLowerCase() === currentUserEmail.toLowerCase();
                const isAdmin = u.role === 'ADMIN';
                return (
                  <tr key={u.id}>
                    <td>
                      <div className="bfc-user-cell">
                        <div className="bfc-user-avatar">{isAdmin ? <ShieldCheck size={18} /> : <UserIcon size={18} />}</div>
                        <span className="bfc-user-name">{u.name}{isSelf ? ' (you)' : ''}</span>
                      </div>
                    </td>
                    <td className="bfc-user-email">{u.email}</td>
                    <td>
                      <span className={`bfc-user-role ${isAdmin ? 'is-admin' : ''}`}>{isAdmin ? 'Admin' : 'User'}</span>
                    </td>
                    <td className="bfc-users-actions-col">
                      <div className="bfc-user-row-actions">
                        <button
                          className="btn-icon"
                          title={isSelf ? 'Reset your own 2FA (ends your session)' : 'Reset 2FA (new QR code at next login)'}
                          disabled={resettingId === u.id}
                          onClick={() => setResetTarget(u)}
                        >
                          <RotateCcw size={14} />
                        </button>
                        <button className="btn-icon" title="Edit user" onClick={() => openEdit(u)}><Edit2 size={14} /></button>
                        <button
                          className="btn-icon delete"
                          title={isSelf ? 'You cannot delete your own account' : 'Delete user'}
                          disabled={isSelf}
                          onClick={() => handleDelete(u)}
                        >
                          <Trash2 size={14} />
                        </button>
                      </div>
                    </td>
                  </tr>
                );
              })}
            </tbody>
          </table>
        </div>
      )}

      {resetTarget && (
        <div className="bfc-modal-overlay" onClick={() => { if (resettingId === null) setResetTarget(null); }}>
          <div className="bfc-modal-card" style={{ maxWidth: '440px', padding: '2rem' }} onClick={e => e.stopPropagation()}>
            <div style={{ display: 'flex', alignItems: 'center', gap: '0.6rem', marginBottom: '0.6rem' }}>
              <div className="bfc-user-avatar"><RotateCcw size={18} /></div>
              <h3 style={{ margin: 0, color: '#204383', fontSize: '1.15rem', fontWeight: 800 }}>Reset 2FA</h3>
            </div>
            <p style={{ margin: '0 0 0.6rem 0', color: '#0f172a', fontSize: '0.9rem', fontWeight: 600 }}>
              Reset 2FA for {resetTarget.name} ({resetTarget.email})?
            </p>
            <p style={{ margin: '0 0 1.5rem 0', color: '#6b7280', fontSize: '0.85rem' }}>
              The user will get a new QR code at the next login and must sign in again. Old backup codes will stop working.
            </p>
            <div className="bfc-id-footer">
              <button
                type="button"
                className="bfc-btn-outline"
                disabled={resettingId !== null}
                onClick={() => setResetTarget(null)}
              >
                Cancel
              </button>
              <button
                type="button"
                className="bfc-btn-navy"
                disabled={resettingId !== null}
                onClick={() => handleReset2fa(resetTarget)}
              >
                {resettingId === resetTarget.id ? 'Resetting…' : 'Reset 2FA'}
              </button>
            </div>
          </div>
        </div>
      )}

      {isModalOpen && (
        <div className="bfc-modal-overlay" onClick={() => { if (!saving) setIsModalOpen(false); }}>
          <div className="bfc-modal-card" style={{ maxWidth: '520px', padding: '2rem' }} onClick={e => e.stopPropagation()}>
            <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: '0.35rem' }}>
              <h3 style={{ margin: 0, color: '#204383', fontSize: '1.2rem', fontWeight: 800 }}>
                {editingId ? 'Edit user' : 'Add user'}
              </h3>
              <button className="btn-icon" onClick={() => !saving && setIsModalOpen(false)}><X size={16} /></button>
            </div>
            <p style={{ margin: '0 0 1.5rem 0', color: '#6b7280', fontSize: '0.85rem' }}>
              {editingId
                ? 'Update this user. Leave password blank to keep the current one.'
                : 'Create an account. The password must have at least 15 characters.'}
            </p>

            {formError && <div className="bfc-creds-alert bfc-creds-alert--error">{formError}</div>}

            <form onSubmit={handleSubmit}>
              <div className="bfc-field">
                <label>Name *</label>
                <input required value={form.name} onChange={e => setForm({ ...form, name: e.target.value })} />
              </div>
              <div className="bfc-field">
                <label>Email *</label>
                <input required type="email" value={form.email} onChange={e => setForm({ ...form, email: e.target.value })} />
              </div>
              <div className="bfc-field">
                <label>{editingId ? 'New password' : 'Password *'}</label>
                <div className="bfc-password-wrap">
                  <input
                    type={showPassword ? 'text' : 'password'}
                    required={!editingId}
                    autoComplete="new-password"
                    placeholder={editingId ? 'Leave blank to keep current' : 'At least 15 characters'}
                    value={form.password}
                    onChange={e => setForm({ ...form, password: e.target.value })}
                  />
                  <button
                    type="button"
                    className="bfc-password-toggle"
                    onClick={() => setShowPassword(v => !v)}
                    aria-label={showPassword ? 'Hide password' : 'Show password'}
                    title={showPassword ? 'Hide password' : 'Show password'}
                  >
                    {showPassword ? <EyeOff size={16} /> : <Eye size={16} />}
                  </button>
                </div>
              </div>
              <div className="bfc-field">
                <label>Role</label>
                <select value={form.role} onChange={e => setForm({ ...form, role: e.target.value as 'ADMIN' | 'USER' })}>
                  <option value="USER">User — can change content, cannot manage users</option>
                  <option value="ADMIN">Admin — can change content and manage users</option>
                </select>
              </div>
              <div className="bfc-id-footer" style={{ marginTop: '1.5rem' }}>
                <button type="button" className="bfc-btn-outline" disabled={saving} onClick={() => setIsModalOpen(false)}>Cancel</button>
                <button type="submit" className="bfc-btn-navy" disabled={saving}>
                  {saving ? 'Saving…' : editingId ? 'Save changes' : 'Add user'}
                </button>
              </div>
            </form>
          </div>
        </div>
      )}
    </div>
  );
};

export default AdminUsersTab;
