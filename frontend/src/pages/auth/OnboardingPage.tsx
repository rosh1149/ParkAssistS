import React, { useState } from 'react';
import { useLanguage } from '../../context/LanguageContext';
import { authApi } from '../../api/authApi';
import { getErrorMessage } from '../../api/client';
import { Alert } from '../../components/common/Alert';
import { Building2, User, Lock, MapPin, Clock, ArrowLeft } from 'lucide-react';

interface OnboardingPageProps {
  onNavigateToLogin: () => void;
}

export const OnboardingPage: React.FC<OnboardingPageProps> = ({ onNavigateToLogin }) => {
  const { t } = useLanguage();

  const [formData, setFormData] = useState({
    facilityName: '',
    facilityType: 'COMMERCIAL' as 'MALL' | 'PRIVATE' | 'COMMERCIAL' | 'OTHER',
    address: '',
    holdTimeoutSeconds: 120,
    adminName: '',
    username: '',
    password: '',
  });

  const [error, setError] = useState<string | null>(null);
  const [success, setSuccess] = useState<string | null>(null);
  const [loading, setLoading] = useState(false);

  const handleSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    setError(null);
    setSuccess(null);
    setLoading(true);

    try {
      const response = await authApi.onboard(formData);
      setSuccess(`Facility "${response.facilityName}" and Admin "${response.username}" created successfully! Please sign in.`);
    } catch (err) {
      setError(getErrorMessage(err));
    } finally {
      setLoading(false);
    }
  };

  return (
    <div className="min-h-screen bg-gradient-to-br from-slate-900 via-slate-800 to-brand-950 flex flex-col justify-center py-12 sm:px-6 lg:px-8">
      <div className="sm:mx-auto sm:w-full sm:max-w-xl">
        <div className="flex justify-center">
          <div className="bg-brand-600 text-white p-3.5 rounded-2xl shadow-xl ring-4 ring-brand-500/30">
            <Building2 className="w-9 h-9" />
          </div>
        </div>
        <h2 className="mt-4 text-center text-3xl font-black tracking-tight text-white">
          {t('onboardTitle')}
        </h2>
        <p className="mt-1 text-center text-xs text-slate-300 font-medium">
          {t('onboardSubtitle')}
        </p>
      </div>

      <div className="mt-8 sm:mx-auto sm:w-full sm:max-w-xl px-4 sm:px-0">
        <div className="bg-white py-8 px-6 shadow-2xl rounded-3xl sm:px-10 border border-slate-100">
          {error && <Alert type="error" message={error} className="mb-5" onClose={() => setError(null)} />}
          {success && (
            <div className="mb-5 space-y-3">
              <Alert type="success" message={success} />
              <button
                type="button"
                onClick={onNavigateToLogin}
                className="w-full flex justify-center items-center gap-2 py-2.5 px-4 rounded-xl text-sm font-bold text-white bg-brand-600 hover:bg-brand-700 transition-colors"
              >
                Proceed to Sign In
              </button>
            </div>
          )}

          {!success && (
            <form onSubmit={handleSubmit} className="space-y-4">
              {/* Facility Section */}
              <div className="border-b border-slate-200 pb-3 mb-3">
                <h4 className="text-xs font-black uppercase tracking-wider text-brand-700 mb-3">
                  1. Parking Facility Details
                </h4>
                <div className="grid grid-cols-1 sm:grid-cols-2 gap-4">
                  <div className="sm:col-span-2">
                    <label className="block text-xs font-bold text-slate-700 uppercase tracking-wider mb-1">
                      {t('facilityName')}
                    </label>
                    <input
                      type="text"
                      required
                      maxLength={150}
                      value={formData.facilityName}
                      onChange={(e) => setFormData({ ...formData, facilityName: e.target.value })}
                      placeholder="e.g. Phoenix Mall Parking"
                      className="block w-full px-3 py-2 border border-slate-300 rounded-xl text-sm placeholder-slate-400 focus:outline-none focus:ring-2 focus:ring-brand-500"
                    />
                  </div>

                  <div>
                    <label className="block text-xs font-bold text-slate-700 uppercase tracking-wider mb-1">
                      {t('facilityType')}
                    </label>
                    <select
                      value={formData.facilityType}
                      onChange={(e) =>
                        setFormData({
                          ...formData,
                          facilityType: e.target.value as 'MALL' | 'PRIVATE' | 'COMMERCIAL' | 'OTHER',
                        })
                      }
                      className="block w-full px-3 py-2 border border-slate-300 rounded-xl text-sm focus:outline-none focus:ring-2 focus:ring-brand-500 bg-white"
                    >
                      <option value="MALL">Mall</option>
                      <option value="PRIVATE">Private Pay & Park</option>
                      <option value="COMMERCIAL">Commercial / Office</option>
                      <option value="OTHER">Other Facility</option>
                    </select>
                  </div>

                  <div>
                    <label className="block text-xs font-bold text-slate-700 uppercase tracking-wider mb-1">
                      {t('holdTimeout')}
                    </label>
                    <div className="relative rounded-xl shadow-xs">
                      <div className="absolute inset-y-0 left-0 pl-3 flex items-center pointer-events-none text-slate-400">
                        <Clock className="w-4 h-4" />
                      </div>
                      <input
                        type="number"
                        min="30"
                        max="600"
                        required
                        value={formData.holdTimeoutSeconds}
                        onChange={(e) =>
                          setFormData({
                            ...formData,
                            holdTimeoutSeconds: parseInt(e.target.value) || 120,
                          })
                        }
                        className="block w-full pl-10 pr-3 py-2 border border-slate-300 rounded-xl text-sm focus:outline-none focus:ring-2 focus:ring-brand-500"
                      />
                    </div>
                  </div>

                  <div className="sm:col-span-2">
                    <label className="block text-xs font-bold text-slate-700 uppercase tracking-wider mb-1">
                      {t('facilityAddress')}
                    </label>
                    <div className="relative rounded-xl shadow-xs">
                      <div className="absolute inset-y-0 left-0 pl-3 flex items-center pointer-events-none text-slate-400">
                        <MapPin className="w-4 h-4" />
                      </div>
                      <input
                        type="text"
                        required
                        minLength={3}
                        maxLength={255}
                        value={formData.address}
                        onChange={(e) => setFormData({ ...formData, address: e.target.value })}
                        placeholder="e.g. Pune Station Road, Pune 411001"
                        className="block w-full pl-10 pr-3 py-2 border border-slate-300 rounded-xl text-sm placeholder-slate-400 focus:outline-none focus:ring-2 focus:ring-brand-500"
                      />
                    </div>
                  </div>
                </div>
              </div>

              {/* Admin Section */}
              <div>
                <h4 className="text-xs font-black uppercase tracking-wider text-brand-700 mb-3">
                  2. Administrator Account
                </h4>
                <div className="grid grid-cols-1 sm:grid-cols-2 gap-4">
                  <div className="sm:col-span-2">
                    <label className="block text-xs font-bold text-slate-700 uppercase tracking-wider mb-1">
                      {t('adminFullName')}
                    </label>
                    <input
                      type="text"
                      required
                      maxLength={150}
                      value={formData.adminName}
                      onChange={(e) => setFormData({ ...formData, adminName: e.target.value })}
                      placeholder="e.g. Rahul Sharma"
                      className="block w-full px-3 py-2 border border-slate-300 rounded-xl text-sm placeholder-slate-400 focus:outline-none focus:ring-2 focus:ring-brand-500"
                    />
                  </div>

                  <div>
                    <label className="block text-xs font-bold text-slate-700 uppercase tracking-wider mb-1">
                      {t('adminUsernameLabel')}
                    </label>
                    <div className="relative rounded-xl shadow-xs">
                      <div className="absolute inset-y-0 left-0 pl-3 flex items-center pointer-events-none text-slate-400">
                        <User className="w-4 h-4" />
                      </div>
                      <input
                        type="text"
                        required
                        minLength={3}
                        maxLength={100}
                        pattern="[A-Za-z0-9._-]+"
                        title="Use 3-100 letters, numbers, dots, hyphens, or underscores."
                        value={formData.username}
                        onChange={(e) => setFormData({ ...formData, username: e.target.value })}
                        placeholder="admin_phoenix"
                        className="block w-full pl-10 pr-3 py-2 border border-slate-300 rounded-xl text-sm placeholder-slate-400 focus:outline-none focus:ring-2 focus:ring-brand-500"
                      />
                    </div>
                  </div>

                  <div>
                    <label className="block text-xs font-bold text-slate-700 uppercase tracking-wider mb-1">
                      {t('adminPasswordLabel')}
                    </label>
                    <div className="relative rounded-xl shadow-xs">
                      <div className="absolute inset-y-0 left-0 pl-3 flex items-center pointer-events-none text-slate-400">
                        <Lock className="w-4 h-4" />
                      </div>
                      <input
                        type="password"
                        required
                        minLength={8}
                        maxLength={100}
                        pattern="(?=.*[A-Za-z])(?=.*[0-9]).{8,100}"
                        title="Use 8-100 characters with at least one letter and one number."
                        value={formData.password}
                        onChange={(e) => setFormData({ ...formData, password: e.target.value })}
                        placeholder="Min 8 characters"
                        className="block w-full pl-10 pr-3 py-2 border border-slate-300 rounded-xl text-sm placeholder-slate-400 focus:outline-none focus:ring-2 focus:ring-brand-500"
                      />
                    </div>
                  </div>
                </div>
              </div>

              <button
                type="submit"
                disabled={loading}
                className="w-full flex justify-center items-center gap-2 py-3 px-4 border border-transparent rounded-xl shadow-md text-sm font-bold text-white bg-brand-600 hover:bg-brand-700 focus:outline-none focus:ring-2 focus:ring-offset-2 focus:ring-brand-500 transition-all cursor-pointer disabled:opacity-50 mt-4"
              >
                {loading ? t('loading') : t('completeOnboarding')}
              </button>
            </form>
          )}

          <div className="mt-6 text-center">
            <button
              type="button"
              onClick={onNavigateToLogin}
              className="inline-flex items-center gap-1.5 text-xs font-bold text-slate-600 hover:text-slate-900 transition-colors"
            >
              <ArrowLeft className="w-3.5 h-3.5" />
              <span>{t('alreadyRegistered')}</span>
            </button>
          </div>
        </div>
      </div>
    </div>
  );
};
