import React, { useState } from 'react';
import { Link, Navigate, useLocation, useNavigate } from 'react-router-dom';
import { KeyRound, Lock, ShieldCheck, User } from 'lucide-react';
import { PLATFORM_KEYS, platformAuth } from '../../platform/api';
import { usePlatformAuth } from '../../platform/PlatformAuthContext';
import { getErrorMessage } from '../../api/client';
import { Banner, Button, Field, Input } from '../../components/ui';

/** Separate sign-in for platform administrators. Facility accounts are refused by the server. */
export const SuperAdminLoginPage: React.FC = () => {
  const { user, ready, establish } = usePlatformAuth();
  const navigate = useNavigate();
  const location = useLocation();
  const from = (location.state as { from?: string } | null)?.from ?? '/super-admin/dashboard';
  const [username, setUsername] = useState('');
  const [password, setPassword] = useState('');
  const [mfaToken, setMfaToken] = useState<string | null>(null);
  const [code, setCode] = useState('');
  const [captcha, setCaptcha] = useState<{ challengeId: string; question: string } | null>(null);
  const [captchaAnswer, setCaptchaAnswer] = useState('');
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [notice] = useState<string | null>(() => {
    const message = sessionStorage.getItem(PLATFORM_KEYS.notice);
    sessionStorage.removeItem(PLATFORM_KEYS.notice);
    return message;
  });

  if (ready && user) return <Navigate to={from} replace />;

  const submit = async (event: React.FormEvent) => {
    event.preventDefault();
    setError(null);
    setLoading(true);
    try {
      const response = mfaToken
        ? await platformAuth.verifyMfa(mfaToken, code.trim())
        : await platformAuth.login(username.trim(), password, captcha?.challengeId, captcha ? captchaAnswer : undefined);
      if (response.mfaRequired && response.mfaToken) {
        setMfaToken(response.mfaToken);
        return;
      }
      if (response.user?.role !== 'SUPER_ADMIN') {
        setError('This sign-in is for platform administrators only.');
        return;
      }
      establish(response);
      navigate(from, { replace: true });
    } catch (err) {
      const data = (err as { response?: { data?: { challenge?: { challengeId: string; question: string }; details?: unknown } } }).response?.data;
      const challenge = data?.challenge ?? (data?.details as { challengeId?: string; question?: string } | undefined);
      if (challenge && 'challengeId' in challenge && challenge.challengeId) {
        setCaptcha({ challengeId: challenge.challengeId, question: challenge.question ?? '' });
        setCaptchaAnswer('');
      }
      setError(getErrorMessage(err));
    } finally {
      setLoading(false);
    }
  };

  return (
    <div className="flex min-h-screen items-center justify-center bg-slate-950 px-4 py-12">
      <div className="w-full max-w-md">
        <div className="mb-8 text-center">
          <span className="inline-flex h-12 w-12 items-center justify-center rounded-2xl bg-white text-slate-950">
            <ShieldCheck className="h-6 w-6" aria-hidden />
          </span>
          <h1 className="mt-4 text-2xl font-semibold tracking-tight text-white">ParkAssist Platform</h1>
          <p className="mt-1 text-sm text-slate-400">Super Admin sign-in</p>
        </div>
        <form onSubmit={submit} className="space-y-4 rounded-2xl bg-white p-6 shadow-2xl" noValidate>
          {notice && <Banner tone="info">{notice}</Banner>}
          {error && <Banner tone="danger">{error}</Banner>}
          {!mfaToken ? (
            <>
              <Field label="Username" required>
                {(id) => (
                  <div className="relative">
                    <User className="pointer-events-none absolute left-3 top-1/2 h-4 w-4 -translate-y-1/2 text-slate-400" aria-hidden />
                    <Input id={id} autoFocus autoComplete="username" value={username} onChange={(e) => setUsername(e.target.value)} className="pl-9" required />
                  </div>
                )}
              </Field>
              <Field label="Password" required>
                {(id) => (
                  <div className="relative">
                    <Lock className="pointer-events-none absolute left-3 top-1/2 h-4 w-4 -translate-y-1/2 text-slate-400" aria-hidden />
                    <Input id={id} type="password" autoComplete="current-password" value={password} onChange={(e) => setPassword(e.target.value)} className="pl-9" required />
                  </div>
                )}
              </Field>
              {captcha && (
                <Field label={`Security check: ${captcha.question}`} required>
                  {(id) => <Input id={id} inputMode="numeric" value={captchaAnswer} onChange={(e) => setCaptchaAnswer(e.target.value)} />}
                </Field>
              )}
            </>
          ) : (
            <Field label="Authentication code" required hint="Enter the 6-digit code from your authenticator app.">
              {(id) => (
                <div className="relative">
                  <KeyRound className="pointer-events-none absolute left-3 top-1/2 h-4 w-4 -translate-y-1/2 text-slate-400" aria-hidden />
                  <Input id={id} autoFocus inputMode="numeric" maxLength={6} value={code} onChange={(e) => setCode(e.target.value.replace(/\D/g, ''))} className="pl-9 font-mono tracking-widest" />
                </div>
              )}
            </Field>
          )}
          <Button type="submit" block size="lg" loading={loading} disabled={mfaToken ? code.length !== 6 : !username || !password}>
            {mfaToken ? 'Verify' : 'Sign in'}
          </Button>
          <p className="text-center text-xs text-slate-500">
            Facility staff and administrators sign in at the <Link to="/" className="font-medium text-brand-700 hover:underline">facility portal</Link>.
          </p>
        </form>
      </div>
    </div>
  );
};
