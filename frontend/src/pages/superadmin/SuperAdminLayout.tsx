import React, { useEffect, useRef, useState } from 'react';
import { NavLink, Outlet, useNavigate } from 'react-router-dom';
import {
  Activity, BarChart3, Building2, ChevronDown, ClipboardCheck, KeyRound, LayoutDashboard, LogOut, Menu, ScrollText, Settings, ShieldCheck, UserCog, X,
} from 'lucide-react';
import { usePlatformAuth } from '../../platform/PlatformAuthContext';
import { cx } from '../../components/ui';

const NAV = [
  { to: '/super-admin/dashboard', label: 'Overview', icon: LayoutDashboard },
  { to: '/super-admin/facilities', label: 'Facilities', icon: Building2 },
  { to: '/super-admin/registrations', label: 'Registrations', icon: ClipboardCheck },
  { to: '/super-admin/invitations', label: 'Invitations', icon: KeyRound },
  { to: '/super-admin/admins', label: 'Facility admins', icon: UserCog },
  { to: '/super-admin/analytics', label: 'Analytics', icon: BarChart3 },
  { to: '/super-admin/audit', label: 'Audit log', icon: ScrollText },
  { to: '/super-admin/settings', label: 'Platform settings', icon: Settings },
];

export const SuperAdminLayout: React.FC = () => {
  const { user, logout } = usePlatformAuth();
  const navigate = useNavigate();
  const [mobileOpen, setMobileOpen] = useState(false);
  const [menuOpen, setMenuOpen] = useState(false);
  const menuRef = useRef<HTMLDivElement>(null);

  useEffect(() => {
    const close = (event: MouseEvent) => {
      if (menuRef.current && !menuRef.current.contains(event.target as Node)) setMenuOpen(false);
    };
    document.addEventListener('mousedown', close);
    return () => document.removeEventListener('mousedown', close);
  }, []);

  const signOut = async () => {
    await logout();
    navigate('/super-admin/login', { replace: true });
  };

  const nav = (
    <nav className="flex flex-col gap-0.5 p-3" aria-label="Platform administration">
      {NAV.map(({ to, label, icon: Icon }) => (
        <NavLink
          key={to}
          to={to}
          onClick={() => setMobileOpen(false)}
          className={({ isActive }) => cx(
            'flex items-center gap-3 rounded-lg px-3 py-2 text-sm font-medium transition-colors',
            isActive ? 'bg-white/10 text-white' : 'text-slate-400 hover:bg-white/5 hover:text-white',
          )}
        >
          <Icon className="h-4 w-4" aria-hidden />
          {label}
        </NavLink>
      ))}
    </nav>
  );

  return (
    <div className="flex min-h-screen bg-slate-50">
      <aside className="sticky top-0 hidden h-screen w-60 shrink-0 flex-col bg-slate-950 lg:flex">
        <div className="flex h-16 items-center gap-2.5 border-b border-white/10 px-5">
          <span className="inline-flex h-8 w-8 items-center justify-center rounded-lg bg-white text-slate-950"><ShieldCheck className="h-4 w-4" aria-hidden /></span>
          <div>
            <p className="text-sm font-semibold text-white">ParkAssist</p>
            <p className="text-[11px] text-slate-400">Platform administration</p>
          </div>
        </div>
        <div className="flex-1 overflow-y-auto">{nav}</div>
        <div className="border-t border-white/10 p-4 text-xs text-slate-500">
          <Activity className="mr-1 inline h-3.5 w-3.5" aria-hidden /> All figures come from live records.
        </div>
      </aside>

      {mobileOpen && (
        <div className="fixed inset-0 z-40 lg:hidden" role="dialog" aria-modal="true">
          <div className="absolute inset-0 bg-slate-950/60" onClick={() => setMobileOpen(false)} />
          <div className="absolute inset-y-0 left-0 w-64 bg-slate-950">
            <div className="flex h-16 items-center justify-between px-4">
              <span className="text-sm font-semibold text-white">ParkAssist Platform</span>
              <button type="button" onClick={() => setMobileOpen(false)} className="rounded p-1 text-slate-400 hover:text-white cursor-pointer" aria-label="Close menu"><X className="h-5 w-5" /></button>
            </div>
            {nav}
          </div>
        </div>
      )}

      <div className="flex min-w-0 flex-1 flex-col">
        <header className="sticky top-0 z-30 flex h-16 items-center justify-between gap-3 border-b border-slate-200 bg-white/95 px-4 backdrop-blur sm:px-6">
          <div className="flex items-center gap-3">
            <button type="button" onClick={() => setMobileOpen(true)} className="rounded-lg p-2 text-slate-600 hover:bg-slate-100 lg:hidden cursor-pointer" aria-label="Open menu">
              <Menu className="h-5 w-5" />
            </button>
            <span className="text-sm font-medium text-slate-500">Super Admin</span>
          </div>
          <div className="relative" ref={menuRef}>
            <button type="button" onClick={() => setMenuOpen(!menuOpen)} className="flex items-center gap-2 rounded-lg px-2 py-1.5 hover:bg-slate-100 cursor-pointer" aria-haspopup="menu" aria-expanded={menuOpen}>
              <span className="inline-flex h-8 w-8 items-center justify-center rounded-full bg-slate-900 text-xs font-semibold text-white">
                {(user?.name ?? user?.username ?? '?').slice(0, 1).toUpperCase()}
              </span>
              <span className="hidden text-left sm:block">
                <span className="block text-sm font-medium text-slate-900">{user?.name}</span>
                <span className="block text-xs text-slate-500">{user?.username}</span>
              </span>
              <ChevronDown className="h-4 w-4 text-slate-400" aria-hidden />
            </button>
            {menuOpen && (
              <div role="menu" className="absolute right-0 mt-2 w-52 overflow-hidden rounded-xl border border-slate-200 bg-white py-1 shadow-lg">
                <button type="button" role="menuitem" onClick={() => { setMenuOpen(false); navigate('/super-admin/account'); }} className="flex w-full items-center gap-2 px-3 py-2 text-left text-sm text-slate-700 hover:bg-slate-50 cursor-pointer">
                  <UserCog className="h-4 w-4" aria-hidden /> Account settings
                </button>
                <button type="button" role="menuitem" onClick={signOut} className="flex w-full items-center gap-2 px-3 py-2 text-left text-sm text-rose-700 hover:bg-rose-50 cursor-pointer">
                  <LogOut className="h-4 w-4" aria-hidden /> Sign out
                </button>
              </div>
            )}
          </div>
        </header>
        <main className="mx-auto w-full max-w-7xl flex-1 px-4 py-6 sm:px-6 lg:px-8">
          <Outlet />
        </main>
      </div>
    </div>
  );
};
