import React from 'react';
import { useAuth } from '../../context/AuthContext';
import { useLanguage } from '../../context/LanguageContext';
import type { Language } from '../../i18n/translations';
import {
  Car,
  LogOut,
  Building2,
  Globe,
  Shield,
  LogIn,
  ArrowRightLeft,
} from 'lucide-react';

interface NavbarProps {
  currentTab?: string;
  onTabChange?: (tab: string) => void;
}

export const Navbar: React.FC<NavbarProps> = () => {
  const { user, facility, logout } = useAuth();
  const { language, setLanguage, t } = useLanguage();

  const getRoleBadge = () => {
    if (!user) return null;
    switch (user.role) {
      case 'ADMIN':
        return (
          <span className="inline-flex items-center gap-1 px-2.5 py-1 rounded-full text-xs font-semibold bg-purple-100 text-purple-800 border border-purple-200">
            <Shield className="w-3.5 h-3.5" />
            {t('ADMIN')}
          </span>
        );
      case 'STAFF_ENTRY':
        return (
          <span className="inline-flex items-center gap-1 px-2.5 py-1 rounded-full text-xs font-semibold bg-emerald-100 text-emerald-800 border border-emerald-200">
            <LogIn className="w-3.5 h-3.5" />
            {t('STAFF_ENTRY')}
          </span>
        );
      case 'STAFF_EXIT':
        return (
          <span className="inline-flex items-center gap-1 px-2.5 py-1 rounded-full text-xs font-semibold bg-blue-100 text-blue-800 border border-blue-200">
            <ArrowRightLeft className="w-3.5 h-3.5" />
            {t('STAFF_EXIT')}
          </span>
        );
    }
  };

  return (
    <header className="bg-white border-b border-slate-200 shadow-sm sticky top-0 z-30">
      <div className="max-w-7xl mx-auto px-4 sm:px-6 lg:px-8">
        <div className="flex justify-between items-center h-16">
          {/* Brand & Facility Info */}
          <div className="flex items-center space-x-3">
            <div className="bg-brand-600 text-white p-2 rounded-xl shadow-sm">
              <Car className="w-6 h-6" />
            </div>
            <div>
              <div className="flex items-center gap-2">
                <span className="font-bold text-lg text-slate-900 tracking-tight">
                  {t('appName')}
                </span>
                {facility && (
                  <span className="text-xs bg-slate-100 text-slate-700 px-2 py-0.5 rounded-md border border-slate-200 font-medium flex items-center gap-1">
                    <Building2 className="w-3 h-3 text-slate-500" />
                    {facility.name}
                  </span>
                )}
              </div>
              <p className="text-xs text-slate-500 hidden sm:block">
                {t('tagline')}
              </p>
            </div>
          </div>

          {/* Right Actions */}
          <div className="flex items-center space-x-3 sm:space-x-4">
            {/* Language Selector */}
            <div className="flex items-center bg-slate-100 rounded-lg p-1 border border-slate-200">
              <Globe className="w-4 h-4 text-slate-500 ml-1 mr-1 hidden sm:inline" />
              {(['en', 'hi', 'mr'] as Language[]).map((lang) => (
                <button
                  key={lang}
                  onClick={() => setLanguage(lang)}
                  className={`px-2 py-1 text-xs font-medium rounded-md transition-all ${
                    language === lang
                      ? 'bg-white text-brand-700 shadow-xs font-bold'
                      : 'text-slate-600 hover:text-slate-900'
                  }`}
                  title={lang === 'en' ? 'English' : lang === 'hi' ? 'हिन्दी' : 'मराठी'}
                >
                  {lang === 'en' ? 'EN' : lang === 'hi' ? 'हिन्दी' : 'मराठी'}
                </button>
              ))}
            </div>

            {/* Role Badge & User Info */}
            {user && (
              <div className="flex items-center gap-3 pl-2 border-l border-slate-200">
                <div className="text-right hidden md:block">
                  <div className="text-xs font-semibold text-slate-900">{user.username}</div>
                  <div className="mt-0.5">{getRoleBadge()}</div>
                </div>

                <button
                  onClick={logout}
                  className="inline-flex items-center gap-1.5 px-3 py-1.5 rounded-lg text-xs font-medium text-red-600 bg-red-50 hover:bg-red-100 border border-red-200 transition-colors"
                  title={t('logout')}
                >
                  <LogOut className="w-4 h-4" />
                  <span className="hidden sm:inline">{t('logout')}</span>
                </button>
              </div>
            )}
          </div>
        </div>
      </div>
    </header>
  );
};
