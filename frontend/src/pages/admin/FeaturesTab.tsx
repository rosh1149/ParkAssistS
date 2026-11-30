import React, { useState, useEffect } from 'react';
import { useLanguage } from '../../context/LanguageContext';
import { parkingApi } from '../../api/parkingApi';
import { getErrorMessage } from '../../api/client';
import type { ParkingFeature } from '../../types';
import { Alert } from '../../components/common/Alert';
import { LoadingSpinner } from '../../components/common/LoadingSpinner';
import { Sparkles, Plus, Tag } from 'lucide-react';

export const FeaturesTab: React.FC = () => {
  const { t } = useLanguage();
  const [features, setFeatures] = useState<ParkingFeature[]>([]);
  const [featureName, setFeatureName] = useState('');
  const [loading, setLoading] = useState(true);
  const [saving, setSaving] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [success, setSuccess] = useState<string | null>(null);

  const fetchFeatures = async () => {
    try {
      const data = await parkingApi.listFeatures();
      setFeatures(data);
    } catch (err) {
      setError(getErrorMessage(err));
    } finally {
      setLoading(false);
    }
  };

  useEffect(() => {
    fetchFeatures();
  }, []);

  const handleCreate = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!featureName.trim()) return;

    setError(null);
    setSuccess(null);
    setSaving(true);

    try {
      await parkingApi.createFeature(featureName.trim());
      setFeatureName('');
      setSuccess(`Feature "${featureName.trim()}" created successfully!`);
      await fetchFeatures();
    } catch (err) {
      setError(getErrorMessage(err));
    } finally {
      setSaving(false);
    }
  };

  if (loading) return <LoadingSpinner />;

  return (
    <div className="max-w-4xl mx-auto space-y-6">
      {/* Create Feature Box */}
      <div className="bg-white rounded-2xl border border-slate-200 shadow-xs p-5 sm:p-6">
        <h3 className="text-base font-bold text-slate-900 flex items-center gap-2 mb-1">
          <Sparkles className="w-5 h-5 text-brand-600" />
          {t('features')}
        </h3>
        <p className="text-xs text-slate-500 mb-4">
          Define custom parking amenities (e.g., Near Elevator, Covered Parking, Main Gate, Accessible)
        </p>

        {error && <Alert type="error" message={error} className="mb-4" onClose={() => setError(null)} />}
        {success && <Alert type="success" message={success} className="mb-4" onClose={() => setSuccess(null)} />}

        <form onSubmit={handleCreate} className="flex flex-col sm:flex-row gap-3">
          <div className="relative flex-1 rounded-xl shadow-xs">
            <div className="absolute inset-y-0 left-0 pl-3 flex items-center pointer-events-none text-slate-400">
              <Tag className="w-4 h-4" />
            </div>
            <input
              type="text"
              required
              value={featureName}
              onChange={(e) => setFeatureName(e.target.value)}
              placeholder="e.g. Near Elevator, Covered, VIP Access..."
              className="block w-full pl-10 pr-3 py-2.5 border border-slate-300 rounded-xl text-sm focus:outline-none focus:ring-2 focus:ring-brand-500 font-medium"
            />
          </div>
          <button
            type="submit"
            disabled={saving || !featureName.trim()}
            className="inline-flex items-center justify-center gap-2 px-5 py-2.5 rounded-xl bg-brand-600 text-white font-bold text-sm shadow-md hover:bg-brand-700 transition-all disabled:opacity-50 cursor-pointer"
          >
            <Plus className="w-4 h-4" />
            {saving ? t('loading') : t('create')}
          </button>
        </form>
      </div>

      {/* Feature List */}
      <div className="bg-white rounded-2xl border border-slate-200 shadow-xs overflow-hidden">
        <div className="p-4 sm:p-5 border-b border-slate-200 bg-slate-50/70 flex justify-between items-center">
          <h4 className="text-sm font-bold text-slate-900">Configured Parking Features</h4>
          <span className="text-xs font-semibold bg-slate-200 text-slate-700 px-2 py-0.5 rounded-full">
            {features.length} Features
          </span>
        </div>

        <div className="p-5">
          {features.length === 0 ? (
            <div className="text-center py-8 text-slate-400 text-sm">
              No features created yet. Add your first feature above.
            </div>
          ) : (
            <div className="grid grid-cols-1 sm:grid-cols-2 md:grid-cols-3 gap-3">
              {features.map((feat) => (
                <div
                  key={feat.id}
                  className="flex items-center justify-between p-3.5 rounded-xl border border-slate-200 bg-slate-50/50 hover:bg-slate-50 transition-colors"
                >
                  <div className="flex items-center gap-2.5">
                    <div className="p-2 rounded-lg bg-brand-50 text-brand-700">
                      <Sparkles className="w-4 h-4" />
                    </div>
                    <span className="text-sm font-bold text-slate-900">{feat.featureName}</span>
                  </div>
                </div>
              ))}
            </div>
          )}
        </div>
      </div>
    </div>
  );
};
