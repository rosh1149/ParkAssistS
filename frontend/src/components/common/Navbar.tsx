import React, { useEffect, useState } from 'react';
import { useAuth } from '../../context/AuthContext';
import { useLanguage } from '../../context/LanguageContext';
import type { Language } from '../../i18n/translations';
import { Car, LogOut, Shield, LogIn, ArrowRightLeft, Building2 } from 'lucide-react';

const ROLE_STYLE = {
  ADMIN: { icon: <Shield className="h-3.5 w-3.5" aria-hidden />, className: 'bg-violet-50 text-violet-800 ring-violet-200' },
  STAFF_ENTRY: { icon: <LogIn className="h-3.5 w-3.5" aria-hidden />, className: 'bg-emerald-50 text-emerald-800 ring-emerald-200' },
  STAFF_EXIT: { icon: <ArrowRightLeft className="h-3.5 w-3.5" aria-hidden />, className: 'bg-sky-50 text-sky-800 ring-sky-200' },
} as const;

const Clock: React.FC = () => {
  const [now, setNow] = useState(() => new Date());
  useEffect(() => {
    const timer = window.setInterval(() => setNow(new Date()), 15000);
    return () => window.clearInterval(timer);
  }, []);
  return (
    <div className="hidden text-right leading-tight lg:block" aria-label="Current time">
      <p className="text-sm font-semibold tabular-nums text-slate-900">{now.toLocaleTimeString('en-IN', { hour: '2-digit', minute: '2-digit' })}</p>
      <p className="text-[11px] text-slate-500">{now.toLocaleDateString('en-IN', { weekday: 'short', day: '2-digit', month: 'short' })}</p>
    </div>
  );
};

/** Lets an administrator assigned to several facilities move between them without signing in again. */
const FacilitySwitcher: React.FC = () => {
  const { facilities, user, switchFacility } = useAuth();
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);
  if (!user || facilities.length < 2) return null;
  const onChange = async (id: string) => {
    if (!id || id === user.facilityId) return;
    setBusy(true);
    setError(null);
    try {
      await switchFacility(id);
    } catch {
      setError('Could not switch facility');
    } finally {
      setBusy(false);
    }
  };
  return (
    <label className="flex items-center gap-1.5 text-xs text-slate-500" title={error ?? 'Switch facility'}>
      <Building2 className="h-4 w-4 shrink-0" aria-hidden />
      <select
        aria-label="Switch facility"
        value={user.facilityId}
        disabled={busy}
        onChange={(e) => onChange(e.target.value)}
        className={`h-8 max-w-[11rem] rounded-lg border bg-white pl-2 pr-7 text-xs font-medium text-slate-800 focus:outline-none focus:ring-2 focus:ring-brand-500 ${error ? 'border-rose-400' : 'border-slate-300'}`}
      >
        {facilities.map((f) => (
          <option key={f.id} value={f.id} disabled={f.status !== 'ACTIVE'}>
            {f.name}{f.status !== 'ACTIVE' ? ` (${f.status.toLowerCase()})` : ''}
          </option>
        ))}
      </select>
    </label>
  );
};

export const Navbar: React.FC = () => {
  const { user, facility, logout } = useAuth();
  const { language, setLanguage, t } = useLanguage();
  const role = user && user.role !== 'SUPER_ADMIN' ? ROLE_STYLE[user.role] : null;

  return (
    <header className="sticky top-0 z-30 border-b border-slate-200 bg-white/95 backdrop-blur no-print">
      <div className="mx-auto flex h-16 max-w-7xl items-center justify-between gap-4 px-4 sm:px-6 lg:px-8">
        <div className="flex min-w-0 items-center gap-3">
          <span className="inline-flex h-9 w-9 shrink-0 items-center justify-center rounded-xl bg-slate-900 text-white">
            <Car className="h-5 w-5" aria-hidden />
          </span>
          <div className="min-w-0">
            <p className="text-base font-semibold tracking-tight text-slate-900">{t('appName')}</p>
            {facility && <p className="truncate text-xs text-slate-500">{facility.name}</p>}
          </div>
        </div>

        <div className="flex items-center gap-3 sm:gap-4">
          <Clock />
          <FacilitySwitcher />
          <div className="flex items-center rounded-lg bg-slate-100 p-0.5" role="group" aria-label="Language">
            {(['en', 'hi', 'mr'] as Language[]).map((lang) => (
              <button
                key={lang}
                type="button"
                onClick={() => setLanguage(lang)}
                aria-pressed={language === lang}
                className={`rounded-md px-2 py-1 text-xs font-medium transition-colors cursor-pointer ${
                  language === lang ? 'bg-white text-slate-900 shadow-sm' : 'text-slate-500 hover:text-slate-900'
                }`}
              >
                {lang === 'en' ? 'EN' : lang === 'hi' ? 'हि' : 'म'}
              </button>
            ))}
          </div>
          {user && role && (
            <div className="flex items-center gap-3 border-l border-slate-200 pl-3 sm:pl-4">
              <div className="hidden text-right md:block">
                <p className="text-sm font-medium text-slate-900">{user.username}</p>
                <span className={`mt-0.5 inline-flex items-center gap-1 rounded-full px-2 py-0.5 text-[11px] font-medium ring-1 ring-inset ${role.className}`}>
                  {role.icon}
                  {user.role === 'SUPER_ADMIN' ? 'Super Admin' : t(user.role)}
                </span>
              </div>
              <button
                type="button"
                onClick={logout}
                className="inline-flex h-9 items-center gap-1.5 rounded-lg px-3 text-sm font-medium text-slate-600 hover:bg-slate-100 hover:text-slate-900 cursor-pointer"
                title={t('logout')}
              >
                <LogOut className="h-4 w-4" aria-hidden />
                <span className="hidden sm:inline">{t('logout')}</span>
              </button>
            </div>
          )}
        </div>
      </div>
    </header>
  );
};
