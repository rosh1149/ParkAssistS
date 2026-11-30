import React, { useState, useEffect } from 'react';
import { useLanguage } from '../../context/LanguageContext';
import { reportApi } from '../../api/reportApi';
import { getErrorMessage } from '../../api/client';
import type { FacilitySummaryResponse, ParkingHistoryResponse } from '../../types';
import { Alert } from '../../components/common/Alert';
import { Badge } from '../../components/common/Badge';
import { LoadingSpinner } from '../../components/common/LoadingSpinner';
import {
  BarChart3,
  Car,
  LogIn,
  LogOut,
  IndianRupee,
  Lock,
  Clock,
  CheckCircle,
  Search,
  RefreshCw,
} from 'lucide-react';

export const ReportsTab: React.FC = () => {
  const { t } = useLanguage();
  const [summary, setSummary] = useState<FacilitySummaryResponse | null>(null);
  const [history, setHistory] = useState<ParkingHistoryResponse[]>([]);
  const [searchTerm, setSearchTerm] = useState('');
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);

  const fetchData = async () => {
    try {
      const [summaryData, historyData] = await Promise.all([
        reportApi.getSummary(),
        reportApi.getHistory(),
      ]);
      setSummary(summaryData);
      setHistory(historyData);
    } catch (err) {
      setError(getErrorMessage(err));
    } finally {
      setLoading(false);
    }
  };

  useEffect(() => {
    fetchData();
  }, []);

  if (loading) return <LoadingSpinner />;

  const filteredHistory = history.filter((item) => {
    const q = searchTerm.toLowerCase();
    return (
      item.ticketNumber.toLowerCase().includes(q) ||
      (item.licensePlate && item.licensePlate.toLowerCase().includes(q)) ||
      item.areaName.toLowerCase().includes(q) ||
      (item.slotNumber && item.slotNumber.toLowerCase().includes(q))
    );
  });

  return (
    <div className="space-y-6">
      {/* Top Header */}
      <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-4 bg-white p-5 rounded-2xl border border-slate-200 shadow-xs">
        <div>
          <h3 className="text-base font-bold text-slate-900 flex items-center gap-2">
            <BarChart3 className="w-5 h-5 text-brand-600" />
            {t('reportsAnalytics')}
          </h3>
          <p className="text-xs text-slate-500 mt-0.5">
            Real-time facility occupancy, transaction metrics, and full parking session history
          </p>
        </div>

        <button
          onClick={fetchData}
          className="inline-flex items-center gap-1.5 px-3.5 py-2 rounded-xl bg-slate-100 text-slate-700 text-xs font-bold hover:bg-slate-200 transition-colors cursor-pointer"
        >
          <RefreshCw className="w-4 h-4" />
          {t('refresh')}
        </button>
      </div>

      {error && <Alert type="error" message={error} onClose={() => setError(null)} />}

      {/* KPI Cards Grid - Capacity & Utilization Metrics */}
      {summary && (
        <div className="space-y-4">
          <div className="flex items-center justify-between">
            <h4 className="text-xs font-bold text-slate-700 uppercase tracking-wider">
              Parking Capacity & Utilization Status
            </h4>
            <span className="text-xs font-medium text-slate-500">
              Live facility capacity breakdown
            </span>
          </div>

          <div className="grid grid-cols-2 sm:grid-cols-3 lg:grid-cols-6 gap-3.5">
            {/* 1. Total Capacity */}
            <div className="bg-white p-4 rounded-2xl border border-slate-200 shadow-xs flex flex-col justify-between">
              <div>
                <div className="flex items-center justify-between text-slate-500 mb-2">
                  <span className="text-[11px] font-bold uppercase tracking-wider">Total Capacity</span>
                  <Car className="w-4 h-4 text-slate-400" />
                </div>
                <div className="text-2xl font-black text-slate-900">{summary.configuredCapacity}</div>
              </div>
              <div className="text-[11px] text-slate-500 mt-2">All parking spaces</div>
            </div>

            {/* 2. Available */}
            <div className="bg-white p-4 rounded-2xl border border-emerald-100 shadow-xs bg-emerald-50/20 flex flex-col justify-between">
              <div>
                <div className="flex items-center justify-between text-emerald-700 mb-2">
                  <span className="text-[11px] font-bold uppercase tracking-wider">Available</span>
                  <CheckCircle className="w-4 h-4 text-emerald-500" />
                </div>
                <div className="text-2xl font-black text-emerald-600">{summary.availableCapacity}</div>
              </div>
              <div className="text-[11px] text-slate-500 mt-2">Ready for allocation</div>
            </div>

            {/* 3. Held */}
            <div className="bg-white p-4 rounded-2xl border border-amber-100 shadow-xs bg-amber-50/20 flex flex-col justify-between">
              <div>
                <div className="flex items-center justify-between text-amber-700 mb-2">
                  <span className="text-[11px] font-bold uppercase tracking-wider">Held</span>
                  <Clock className="w-4 h-4 text-amber-500" />
                </div>
                <div className="text-2xl font-black text-amber-600">{summary.heldSlots}</div>
              </div>
              <div className="text-[11px] text-slate-500 mt-2">Temporarily reserved</div>
            </div>

            {/* 4. Occupied */}
            <div className="bg-white p-4 rounded-2xl border border-red-100 shadow-xs bg-red-50/20 flex flex-col justify-between">
              <div>
                <div className="flex items-center justify-between text-red-600 mb-2">
                  <span className="text-[11px] font-bold uppercase tracking-wider">Occupied</span>
                  <div className="w-2.5 h-2.5 rounded-full bg-red-500 animate-pulse" />
                </div>
                <div className="text-2xl font-black text-red-600">{summary.occupiedCapacity}</div>
              </div>
              <div className="text-[11px] text-slate-500 mt-2">Currently in use</div>
            </div>

            {/* 5. Blocked */}
            <div className="bg-white p-4 rounded-2xl border border-slate-200 shadow-xs flex flex-col justify-between">
              <div>
                <div className="flex items-center justify-between text-slate-600 mb-2">
                  <span className="text-[11px] font-bold uppercase tracking-wider">Blocked</span>
                  <Lock className="w-4 h-4 text-slate-400" />
                </div>
                <div className="text-2xl font-black text-slate-800">{summary.blockedSlots}</div>
              </div>
              <div className="text-[11px] text-slate-500 mt-2">Unavailable for parking</div>
            </div>

            {/* 6. Utilization */}
            {(() => {
              const utilPct = summary.configuredCapacity > 0
                ? Math.round(((summary.occupiedCapacity + summary.heldSlots) / summary.configuredCapacity) * 1000) / 10
                : 0;
              const isHigh = utilPct >= 80;
              const isMed = utilPct >= 40 && utilPct < 80;
              const badgeColor = isHigh ? 'bg-red-100 text-red-800' : isMed ? 'bg-amber-100 text-amber-800' : 'bg-emerald-100 text-emerald-800';
              const barColor = isHigh ? 'bg-red-500' : isMed ? 'bg-amber-500' : 'bg-emerald-500';

              return (
                <div className="bg-white p-4 rounded-2xl border border-slate-200 shadow-xs flex flex-col justify-between">
                  <div>
                    <div className="flex items-center justify-between text-slate-700 mb-2">
                      <span className="text-[11px] font-bold uppercase tracking-wider">Utilization</span>
                      <span className={`text-[10px] font-bold px-1.5 py-0.5 rounded-sm ${badgeColor}`}>
                        {isHigh ? 'High' : isMed ? 'Medium' : 'Low'}
                      </span>
                    </div>
                    <div className="text-2xl font-black text-slate-900">{utilPct}%</div>
                  </div>
                  <div className="mt-2">
                    <div className="w-full bg-slate-100 rounded-full h-1.5 overflow-hidden">
                      <div className={`h-full rounded-full transition-all duration-300 ${barColor}`} style={{ width: `${Math.min(100, utilPct)}%` }} />
                    </div>
                    <div className="text-[10px] text-slate-500 mt-1">% capacity occupied</div>
                  </div>
                </div>
              );
            })()}
          </div>

          {/* Operational Metrics Sub-Grid */}
          <div className="grid grid-cols-1 sm:grid-cols-3 gap-3.5 pt-1">
            {/* Revenue Today */}
            <div className="bg-white p-4 rounded-2xl border border-slate-200 shadow-xs flex items-center justify-between">
              <div>
                <span className="text-xs font-bold text-slate-500 uppercase tracking-wider">{t('revenueToday')}</span>
                <div className="text-xl font-black text-brand-600 mt-0.5">₹{summary.revenueToday}</div>
                <div className="text-[11px] text-slate-400 mt-0.5">Collected revenue today</div>
              </div>
              <div className="p-3 bg-brand-50 rounded-xl">
                <IndianRupee className="w-5 h-5 text-brand-600" />
              </div>
            </div>

            {/* Entries Today */}
            <div className="bg-white p-4 rounded-2xl border border-slate-200 shadow-xs flex items-center justify-between">
              <div>
                <span className="text-xs font-bold text-slate-500 uppercase tracking-wider">{t('entriesToday')}</span>
                <div className="text-xl font-black text-emerald-600 mt-0.5">{summary.entriesToday}</div>
                <div className="text-[11px] text-slate-400 mt-0.5">Total vehicle check-ins</div>
              </div>
              <div className="p-3 bg-emerald-50 rounded-xl">
                <LogIn className="w-5 h-5 text-emerald-600" />
              </div>
            </div>

            {/* Exits Today */}
            <div className="bg-white p-4 rounded-2xl border border-slate-200 shadow-xs flex items-center justify-between">
              <div>
                <span className="text-xs font-bold text-slate-500 uppercase tracking-wider">{t('exitsToday')}</span>
                <div className="text-xl font-black text-blue-600 mt-0.5">{summary.exitsToday}</div>
                <div className="text-[11px] text-slate-400 mt-0.5">Total vehicle check-outs</div>
              </div>
              <div className="p-3 bg-blue-50 rounded-xl">
                <LogOut className="w-5 h-5 text-blue-600" />
              </div>
            </div>
          </div>
        </div>
      )}

      {/* Parking Session History Table */}
      <div className="bg-white rounded-2xl border border-slate-200 shadow-xs overflow-hidden">
        <div className="p-4 sm:p-5 border-b border-slate-200 bg-slate-50/70 flex flex-col sm:flex-row sm:items-center justify-between gap-3">
          <div>
            <h4 className="text-sm font-bold text-slate-900">{t('parkingHistoryTitle')}</h4>
            <p className="text-xs text-slate-500">Record of all active and completed parking visits</p>
          </div>

          {/* Search Box */}
          <div className="relative rounded-xl shadow-xs w-full sm:w-64">
            <div className="absolute inset-y-0 left-0 pl-3 flex items-center pointer-events-none text-slate-400">
              <Search className="w-3.5 h-3.5" />
            </div>
            <input
              type="text"
              value={searchTerm}
              onChange={(e) => setSearchTerm(e.target.value)}
              placeholder="Filter ticket or plate..."
              className="block w-full pl-9 pr-3 py-1.5 border border-slate-300 rounded-xl text-xs focus:outline-none focus:ring-2 focus:ring-brand-500 bg-white"
            />
          </div>
        </div>

        <div className="overflow-x-auto">
          <table className="w-full text-left text-xs text-slate-600">
            <thead className="bg-slate-100 text-slate-700 uppercase font-bold tracking-wider border-b border-slate-200">
              <tr>
                <th className="px-4 py-3">Ticket #</th>
                <th className="px-4 py-3">License Plate</th>
                <th className="px-4 py-3">Parking Area & Slot</th>
                <th className="px-4 py-3">Entry Time</th>
                <th className="px-4 py-3">Exit Time</th>
                <th className="px-4 py-3 text-right">Status</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-slate-100">
              {filteredHistory.length === 0 ? (
                <tr>
                  <td colSpan={6} className="text-center py-8 text-slate-400">
                    No parking sessions found.
                  </td>
                </tr>
              ) : (
                filteredHistory.map((item) => (
                  <tr key={item.sessionId} className="hover:bg-slate-50/80 transition-colors">
                    <td className="px-4 py-3 font-mono font-bold text-brand-700">
                      {item.ticketNumber}
                    </td>
                    <td className="px-4 py-3 font-mono font-semibold text-slate-900">
                      {item.licensePlate || 'N/A'}
                    </td>
                    <td className="px-4 py-3 font-medium text-slate-800">
                      {item.slotNumber ? `${item.areaName} - ${item.slotNumber}` : item.areaName}
                    </td>
                    <td className="px-4 py-3 font-mono text-slate-600">
                      {new Date(item.entryTime).toLocaleString()}
                    </td>
                    <td className="px-4 py-3 font-mono text-slate-600">
                      {item.exitTime ? new Date(item.exitTime).toLocaleString() : '-'}
                    </td>
                    <td className="px-4 py-3 text-right">
                      <Badge status={item.status} size="sm" />
                    </td>
                  </tr>
                ))
              )}
            </tbody>
          </table>
        </div>
      </div>
    </div>
  );
};
