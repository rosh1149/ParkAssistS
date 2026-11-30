import React, { useState } from 'react';
import { AuthProvider, useAuth } from './context/AuthContext';
import { LanguageProvider } from './context/LanguageContext';
import { LoginPage } from './pages/auth/LoginPage';
import { OnboardingPage } from './pages/auth/OnboardingPage';
import { AdminDashboard } from './pages/admin/AdminDashboard';
import { EntryStaffDashboard } from './pages/staff/EntryStaffDashboard';
import { ExitStaffDashboard } from './pages/staff/ExitStaffDashboard';
import { LoadingSpinner } from './components/common/LoadingSpinner';

const AppContent: React.FC = () => {
  const { user, isAuthenticated, isLoading } = useAuth();
  const [isOnboarding, setIsOnboarding] = useState(false);

  // Admin preview mode to allow testing entry and exit consoles directly
  const [adminViewOverride, setAdminViewOverride] = useState<'ADMIN' | 'ENTRY' | 'EXIT'>('ADMIN');

  if (isLoading) {
    return (
      <div className="min-h-screen bg-slate-900 flex items-center justify-center">
        <LoadingSpinner message="Starting ParkAssist..." />
      </div>
    );
  }

  if (!isAuthenticated || !user) {
    if (isOnboarding) {
      return <OnboardingPage onNavigateToLogin={() => setIsOnboarding(false)} />;
    }
    return <LoginPage onNavigateToOnboarding={() => setIsOnboarding(true)} />;
  }

  // Admin view switcher bar (lets Admin inspect Entry and Exit consoles without relogging)
  if (user.role === 'ADMIN') {
    return (
      <div className="relative">
        <div className="bg-slate-900 text-white px-4 py-1.5 text-xs font-semibold flex items-center justify-between border-b border-slate-800 no-print">
          <div className="flex items-center gap-2">
            <span className="w-2 h-2 rounded-full bg-emerald-400" />
            <span>Admin Operational Mode:</span>
          </div>
          <div className="flex items-center gap-1.5">
            <button
              onClick={() => setAdminViewOverride('ADMIN')}
              className={`px-2.5 py-0.5 rounded-md text-xs font-bold transition-colors cursor-pointer ${
                adminViewOverride === 'ADMIN'
                  ? 'bg-purple-600 text-white'
                  : 'text-slate-300 hover:text-white hover:bg-slate-800'
              }`}
            >
              Admin Dashboard
            </button>
            <button
              onClick={() => setAdminViewOverride('ENTRY')}
              className={`px-2.5 py-0.5 rounded-md text-xs font-bold transition-colors cursor-pointer ${
                adminViewOverride === 'ENTRY'
                  ? 'bg-emerald-600 text-white'
                  : 'text-slate-300 hover:text-white hover:bg-slate-800'
              }`}
            >
              Entry Console
            </button>
            <button
              onClick={() => setAdminViewOverride('EXIT')}
              className={`px-2.5 py-0.5 rounded-md text-xs font-bold transition-colors cursor-pointer ${
                adminViewOverride === 'EXIT'
                  ? 'bg-blue-600 text-white'
                  : 'text-slate-300 hover:text-white hover:bg-slate-800'
              }`}
            >
              Exit Console
            </button>
          </div>
        </div>

        {adminViewOverride === 'ADMIN' && <AdminDashboard />}
        {adminViewOverride === 'ENTRY' && <EntryStaffDashboard />}
        {adminViewOverride === 'EXIT' && <ExitStaffDashboard />}
      </div>
    );
  }

  // Staff Entry Role
  if (user.role === 'STAFF_ENTRY') {
    return <EntryStaffDashboard />;
  }

  // Staff Exit Role
  if (user.role === 'STAFF_EXIT') {
    return <ExitStaffDashboard />;
  }

  return <AdminDashboard />;
};

export const App: React.FC = () => {
  return (
    <LanguageProvider>
      <AuthProvider>
        <AppContent />
      </AuthProvider>
    </LanguageProvider>
  );
};

export default App;
