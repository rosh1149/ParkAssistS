import React, { useState } from 'react';
import { useLanguage } from '../../context/LanguageContext';
import { Navbar } from '../../components/common/Navbar';
import { FacilitySettingsTab } from './FacilitySettingsTab';
import { AreasAndSlotsTab } from './AreasAndSlotsTab';
import { FeaturesTab } from './FeaturesTab';
import { PricingRulesTab } from './PricingRulesTab';
import { StaffManagementTab } from './StaffManagementTab';
import { ReportsTab } from './ReportsTab';
import { AuditLogsTab } from './AuditLogsTab';
import {
  Building2,
  Warehouse,
  Sparkles,
  Banknote,
  Users,
  BarChart3,
  ShieldAlert,
} from 'lucide-react';

type AdminTab =
  | 'REPORTS'
  | 'AREAS'
  | 'FEATURES'
  | 'PRICING'
  | 'STAFF'
  | 'FACILITY'
  | 'AUDIT';

export const AdminDashboard: React.FC = () => {
  const { t } = useLanguage();
  const [activeTab, setActiveTab] = useState<AdminTab>('REPORTS');

  const navItems = [
    { id: 'REPORTS', label: t('reportsAnalytics'), icon: <BarChart3 className="w-4 h-4" /> },
    { id: 'AREAS', label: `${t('parkingAreas')} & ${t('slotsAndCapacity')}`, icon: <Warehouse className="w-4 h-4" /> },
    { id: 'FEATURES', label: t('features'), icon: <Sparkles className="w-4 h-4" /> },
    { id: 'PRICING', label: t('pricingRules'), icon: <Banknote className="w-4 h-4" /> },
    { id: 'STAFF', label: t('staffManagement'), icon: <Users className="w-4 h-4" /> },
    { id: 'FACILITY', label: t('facilitySettings'), icon: <Building2 className="w-4 h-4" /> },
    { id: 'AUDIT', label: t('auditLogs'), icon: <ShieldAlert className="w-4 h-4" /> },
  ];

  return (
    <div className="min-h-screen bg-slate-50 flex flex-col">
      <Navbar />

      <main className="max-w-7xl mx-auto px-4 sm:px-6 lg:px-8 py-6 w-full flex-1">
        {/* Navigation Tabs Bar */}
        <div className="mb-6 bg-white p-1.5 rounded-2xl border border-slate-200 shadow-2xs overflow-x-auto flex gap-1">
          {navItems.map((item) => (
            <button
              key={item.id}
              onClick={() => setActiveTab(item.id as AdminTab)}
              className={`flex items-center gap-2 px-4 py-2.5 rounded-xl text-xs font-bold whitespace-nowrap transition-all cursor-pointer ${
                activeTab === item.id
                  ? 'bg-brand-600 text-white shadow-sm'
                  : 'text-slate-600 hover:text-slate-900 hover:bg-slate-100'
              }`}
            >
              {item.icon}
              <span>{item.label}</span>
            </button>
          ))}
        </div>

        {/* Tab Content */}
        <div className="transition-all duration-200">
          {activeTab === 'REPORTS' && <ReportsTab />}
          {activeTab === 'AREAS' && <AreasAndSlotsTab />}
          {activeTab === 'FEATURES' && <FeaturesTab />}
          {activeTab === 'PRICING' && <PricingRulesTab />}
          {activeTab === 'STAFF' && <StaffManagementTab />}
          {activeTab === 'FACILITY' && <FacilitySettingsTab />}
          {activeTab === 'AUDIT' && <AuditLogsTab />}
        </div>
      </main>
    </div>
  );
};
