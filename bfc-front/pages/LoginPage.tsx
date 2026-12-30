import React, { useState } from 'react';
import { useNavigate, Link } from 'react-router-dom';
import { LogIn, Eye, EyeOff, ShieldCheck, ArrowLeft } from 'lucide-react';
import { API_URL } from '../utils/constants';
import './LoginPage.css';

type Step = 'form' | 'setup' | 'code';

const LoginPage: React.FC = () => {

  const [step, setStep] = useState<Step>('form');
  const [email, setEmail] = useState('');
  const [password, setPassword] = useState('');
  const [totpCode, setTotpCode] = useState('');
  const [error, setError] = useState('');
  const [loading, setLoading] = useState(false);
  const [showPassword, setShowPassword] = useState(false);
  // 2FA setup state (first login)
  const [qrCode, setQrCode] = useState('');
  const [setupCode, setSetupCode] = useState('');
  const [backupCodes, setBackupCodes] = useState<string[]>([]);
  const [recovery, setRecovery] = useState(false);
  const [codeError, setCodeError] = useState('');
  const [setupError, setSetupError] = useState('');
  const navigate = useNavigate();

  const backToForm = () => {
    setStep('form');
    setTotpCode('');
    setSetupCode('');
    setCodeError('');
    setSetupError('');
    setError('');
    setRecovery(false);
    setBackupCodes([]);
    setQrCode('');
  };

  const handleSubmit = async (e: React.FormEvent) => {

    e.preventDefault();
    setError('');
    setLoading(true);

    try {

      const response = await fetch(`${API_URL}/api/auth/login`, {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        credentials: 'include',
        body: JSON.stringify({ email, password }),
      });

      if (!response.ok) {
        const data = await response.json().catch(() => ({} as any));
        if (response.status === 429) {
          throw new Error('Too many attempts. Please wait 60 seconds and try again.');
        }
        if (response.status === 403) {
          throw new Error('Access denied. Please try again.');
        }
        throw new Error(data.message || 'Invalid email or password');
      }

      const data = await response.json();
      if (data.totpRequired) {
        // First login: 2FA setup needed. Show the QR code on its own step.
        setQrCode(data.qrCode || '');
        setRecovery(!!data.recovery);
        setSetupError('');
        setBackupCodes([]);
        setSetupCode('');
        setStep('setup');
        return;
      }
      if (data.totpCodeRequired) {
        // 2FA enabled: ask for the 6-digit code on its own step.
        setTotpCode('');
        setCodeError('');
        setStep('code');
        return;
      }

      navigate('/admin');
    } catch (err: any) {
      setError(err.message || 'Login failed. Please try again.');
    } finally {
      setLoading(false);
    }
  };

  const handleVerifyCode = async (e: React.FormEvent) => {
    e.preventDefault();
    setCodeError('');
    setLoading(true);
    try {
      const response = await fetch(`${API_URL}/api/auth/login`, {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        credentials: 'include',
        body: JSON.stringify({ email, password, totpCode: totpCode.trim() }),
      });
      if (!response.ok) {
        const data = await response.json().catch(() => ({} as any));
        if (response.status === 429) {
          throw new Error('Too many attempts. Please wait 60 seconds and try again.');
        }
        throw new Error(data.message || 'Invalid 2FA code');
      }
      const data = await response.json();
      if (data.totpRequired) {
        // Backup code accepted: show a new QR to connect the authenticator again.
        setQrCode(data.qrCode || '');
        setRecovery(true);
        setSetupError('');
        setBackupCodes([]);
        setSetupCode('');
        setStep('setup');
        return;
      }
      navigate('/admin');
    } catch (err: any) {
      setCodeError(err.message || 'Verification failed. Please try again.');
    } finally {
      setLoading(false);
    }
  };

  const handleSetup = async (e: React.FormEvent) => {
    e.preventDefault();
    setSetupError('');
    setLoading(true);
    try {
      const response = await fetch(`${API_URL}/api/auth/totp/setup`, {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ email, code: setupCode }),
      });
      if (!response.ok) {
        const data = await response.json().catch(() => ({} as any));
        throw new Error(data.message || 'Invalid code');
      }
      const data = await response.json();
      setBackupCodes(data.backupCodes || []);
      setSetupCode('');
    } catch (err: any) {
      const msg = err.message || 'Setup failed.';
      setSetupError(msg);
      // Expired or missing setup: show the login form again to start over.
      if (msg.toLowerCase().includes('expired') || msg.toLowerCase().includes('not found')) {
        setQrCode('');
        backToForm();
      }
    } finally {
      setLoading(false);
    }
  };

  return (
    <div className="login-page">
      {/* Background photo */}
      <img
        className="login-background"
        src="https://images.unsplash.com/photo-1497366216548-37526070297c?q=80&w=2070&auto=format&fit=crop"
        alt="Modern office workspace"
      />

      {/* Dark overlay */}
      <div className="login-overlay" />

      {/* Login form card */}
      <div className="login-card">
        <div className="login-brand">
          <h1>BFC<span>.</span></h1>
        </div>

        {step === 'form' && (
          <>
            <p className="login-subtitle">Admin Dashboard — Sign in</p>

            {error && <div className="login-error">{error}</div>}

            <form className="login-form" onSubmit={handleSubmit}>
              <div className="login-input-group">
                <label htmlFor="login-email">Email</label>
                <input
                  id="login-email"
                  type="email"
                  placeholder="admin@bfc.com"
                  value={email}
                  onChange={(e) => setEmail(e.target.value)}
                  required
                  autoFocus
                />
              </div>

              <div className="login-input-group">
                <label htmlFor="login-password">Password</label>
                <div className="login-password-wrap">
                  <input
                    id="login-password"
                    type={showPassword ? 'text' : 'password'}
                    placeholder="••••••••"
                    value={password}
                    onChange={(e) => setPassword(e.target.value)}
                    required
                  />
                  <button
                    type="button"
                    className="login-password-toggle"
                    onClick={() => setShowPassword(v => !v)}
                    aria-label={showPassword ? 'Hide password' : 'Show password'}
                    title={showPassword ? 'Hide password' : 'Show password'}
                  >
                    {showPassword ? <EyeOff size={18} /> : <Eye size={18} />}
                  </button>
                </div>
              </div>

              <button
                type="submit"
                className="login-submit-btn"
                disabled={loading}
              >
                {loading ? (
                  <><span className="spinner" /> Signing in…</>
                ) : (
                  <><LogIn size={18} /> Continue</>
                )}
              </button>
            </form>

            <div className="login-back-link">
              <Link to="/">&larr; Back to website</Link>
              <div style={{ marginTop: 4 }}>
                <Link to="/forgot-password">Forgot password?</Link>
              </div>
            </div>
          </>
        )}

        {step === 'code' && (
          <div className="login-step">
            <div className="login-step-icon">
              <ShieldCheck size={26} />
            </div>
            <h2 className="login-step-title">Two-factor verification</h2>
            <p className="login-step-text">
              Enter the 6-digit code from your authenticator app for
              <strong className="login-step-email"> {email}</strong>.
            </p>

            {codeError && <div className="login-error">{codeError}</div>}

            <form className="login-form" onSubmit={handleVerifyCode}>
              <input
                className={`login-code-input${totpCode.length > 6 ? ' login-code-input-long' : ''}`}
                type="text"
                inputMode="text"
                autoComplete="one-time-code"
                autoCapitalize="characters"
                maxLength={8}
                placeholder="••••••"
                aria-label="6-digit app code or 8-character backup code"
                value={totpCode}
                onChange={(e) => setTotpCode(e.target.value.toUpperCase().replace(/[^A-Z0-9]/g, '').slice(0, 8))}
                required
                autoFocus
              />
              <button
                type="submit"
                className="login-submit-btn"
                disabled={loading || !(totpCode.length === 6 || totpCode.length === 8)}
              >
                {loading ? (
                  <><span className="spinner" /> Verifying…</>
                ) : (
                  <><ShieldCheck size={18} /> Verify and sign in</>
                )}
              </button>
            </form>

            <p className="login-step-hint">
              Open Google Authenticator or Microsoft Authenticator to see the 6-digit code.
              The code changes every 30 seconds. Lost your phone? Enter one of your backup codes instead.
            </p>

            <button type="button" className="login-back-btn" onClick={backToForm}>
              <ArrowLeft size={15} /> Back to sign in
            </button>
          </div>
        )}

        {step === 'setup' && (
          <div className="login-step">
            <p className="login-subtitle">
              {recovery ? 'Connect your authenticator again' : 'Set up two-factor authentication'}
            </p>

            {setupError && <div className="login-error">{setupError}</div>}

            <p className="login-step-text" style={{ textAlign: 'left' }}>
              {recovery
                ? 'Your backup code was accepted. Scan this new QR code with Google Authenticator or Microsoft Authenticator, then enter the 6-digit code from the app to sign in.'
                : 'Scan this QR code with Google Authenticator or Microsoft Authenticator, then enter the 6-digit code from the app.'}
            </p>
            <img
              className="login-qr"
              src={qrCode}
              alt="TOTP setup QR code"
            />
            {backupCodes.length === 0 ? (
              <form className="login-form" onSubmit={handleSetup} style={{ marginTop: 12 }}>
                <input
                  className="login-code-input"
                  type="text"
                  inputMode="numeric"
                  autoComplete="one-time-code"
                  maxLength={6}
                  placeholder="••••••"
                  aria-label="6-digit code from the app"
                  value={setupCode}
                  onChange={(e) => setSetupCode(e.target.value.replace(/[^0-9]/g, ''))}
                  required
                  autoFocus
                />
                <button type="submit" className="login-submit-btn" disabled={setupCode.length !== 6 || loading}>
                  {loading ? (
                    <><span className="spinner" /> Verifying…</>
                  ) : (
                    <><ShieldCheck size={18} /> {recovery ? 'Connect and sign in' : 'Enable 2FA'}</>
                  )}
                </button>
              </form>
            ) : (
              <>
                <div className="login-backup-codes">
                  <p><ShieldCheck size={14} /> One-time backup codes (shown once). Save them in a safe place:</p>
                  <ul>{backupCodes.map((c) => <li key={c}>{c}</li>)}</ul>
                </div>
                <button
                  type="button"
                  className="login-submit-btn"
                  style={{ marginTop: 12 }}
                  onClick={() => navigate('/admin')}
                >
                  <LogIn size={18} /> Continue to dashboard
                </button>
              </>
            )}
            {backupCodes.length === 0 && (
              <button type="button" className="login-back-btn" onClick={backToForm}>
                <ArrowLeft size={15} /> Back to sign in
              </button>
            )}
          </div>
        )}
      </div>
    </div>
  );
};

export default LoginPage;
