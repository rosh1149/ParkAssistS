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

  // Administrators can look at the operator consoles without signing in again.
  if (user.role === 'ADMIN') {
    const views: { id: 'ADMIN' | 'ENTRY' | 'EXIT'; label: string }[] = [
      { id: 'ADMIN', label: 'Admin dashboard' },
      { id: 'ENTRY', label: 'Entry console' },
      { id: 'EXIT', label: 'Exit console' },
    ];
    return (
      <div className="relative">
        <div className="flex items-center justify-between gap-3 bg-slate-900 px-4 py-1.5 text-xs text-slate-300 no-print">
          <span className="hidden sm:inline">Viewing as administrator</span>
          <div className="flex gap-1" role="tablist" aria-label="Switch view">
            {views.map((view) => (
              <button
                key={view.id}
                type="button"
                role="tab"
                aria-selected={adminViewOverride === view.id}
                onClick={() => setAdminViewOverride(view.id)}
                className={`rounded-md px-2.5 py-1 font-medium transition-colors cursor-pointer ${
                  adminViewOverride === view.id ? 'bg-white text-slate-900' : 'hover:bg-slate-800 hover:text-white'
                }`}
              >
                {view.label}
              </button>
            ))}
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
