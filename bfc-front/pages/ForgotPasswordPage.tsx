import React, { useState } from 'react';
import { Link } from 'react-router-dom';
import { Mail } from 'lucide-react';
import { API_URL } from '../utils/constants';
import './LoginPage.css';

const ForgotPasswordPage: React.FC = () => {

  const [email, setEmail] = useState('');
  const [message, setMessage] = useState('');
  const [error, setError] = useState('');
  const [loading, setLoading] = useState(false);

  const handleSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    setError('');
    setMessage('');
    setLoading(true);
    try {
      const response = await fetch(`${API_URL}/api/auth/forgot-password`, {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ email }),
      });
      if (!response.ok) {
        throw new Error('Request failed');
      }
      setMessage('If the email exists, a reset link has been sent.');
    } catch (err: any) {
      setError(err.message || 'Failed.');
    } finally {
      setLoading(false);
    }
  };

  return (
    <div className="login-page">
      <div className="login-overlay" />
      <div className="login-card">
        <div className="login-brand"><h1>BFC<span>.</span></h1></div>
        <p className="login-subtitle">Reset password</p>
        {error && <div className="login-error">{error}</div>}
        {message && <div className="login-error" style={{ color: '#4ade80' }}>{message}</div>}
        <form className="login-form" onSubmit={handleSubmit}>
          <div className="login-input-group">
            <label htmlFor="forgot-email">Email</label>
            <input
              id="forgot-email"
              type="email"
              placeholder="you@bfc.com"
              value={email}
              onChange={(e) => setEmail(e.target.value)}
              required
            />
          </div>
          <button type="submit" className="login-submit-btn" disabled={loading}>
            {loading ? 'Sending…' : 'Send reset link'}
          </button>
        </form>
        <div className="login-back-link">
          <Link to="/login">&larr; Back to login</Link>
        </div>
      </div>
    </div>
  );
};

export default ForgotPasswordPage;
