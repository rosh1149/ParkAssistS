import React, { useCallback, useEffect, useMemo, useState } from 'react';
import { Link } from 'react-router-dom';
import { Bar, BarChart, CartesianGrid, ResponsiveContainer, Tooltip, XAxis, YAxis } from 'recharts';
import {
  Activity, Building2, CircleParking, ClipboardCheck, IndianRupee, PauseCircle, RefreshCw, UserCog, Car, ParkingSquare,
} from 'lucide-react';
import { platformApi } from '../../platform/api';
import type { Overview } from '../../platform/types';
import { actionLabel } from '../../platform/labels';
import { getErrorMessage } from '../../api/client';
import { Banner, Button, Card, EmptyState, PageHeader, Skeleton, StatCard, StatusPill } from '../../components/ui';
import { AXIS_TICK, ChartTooltip, GRID, SERIES } from '../../components/charts/theme';
import { browserTimeZone, count, dateTime, money, moneyCompact, moneyShort } from '../../lib/format';

export const OverviewPage: React.FC = () => {
  const tz = useMemo(browserTimeZone, []);
  const [data, setData] = useState<Overview | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [loading, setLoading] = useState(true);

  const load = useCallback(() => {
    setLoading(true);
    platformApi.overview(tz)
      .then((result) => { setData(result); setError(null); })
      .catch((err) => setError(getErrorMessage(err)))
      .finally(() => setLoading(false));
  }, [tz]);

  useEffect(() => { load(); }, [load]);

  const k = data?.kpis;
  const busy = loading && !data;

  return (
    <div className="space-y-6">
      <PageHeader
        title="Platform overview"
        subtitle={data ? `Live figures across all facilities · updated ${dateTime(data.generatedAt)}` : 'Live figures across all facilities'}
        actions={<Button variant="secondary" size="sm" icon={<RefreshCw className={`h-4 w-4 ${loading ? 'animate-spin' : ''}`} />} onClick={load}>Refresh</Button>}
      />
      {error && <Banner tone="danger" title="Overview could not be loaded" action={<Button size="sm" variant="secondary" onClick={load}>Retry</Button>}>{error}</Banner>}

      <div className="grid grid-cols-2 gap-4 md:grid-cols-3 xl:grid-cols-5">
        <StatCard label="Registered facilities" icon={<Building2 className="h-4 w-4" />} loading={busy} value={count(k?.totalFacilities)} hint={k ? `${count(k.activeFacilities)} active` : undefined} />
        <StatCard label="Pending approvals" icon={<ClipboardCheck className="h-4 w-4" />} tone={k && k.pendingApprovals > 0 ? 'warning' : 'neutral'} loading={busy} value={count(k?.pendingApprovals)} hint={<Link to="/super-admin/registrations" className="text-brand-700 hover:underline">Review</Link>} />
        <StatCard label="Suspended facilities" icon={<PauseCircle className="h-4 w-4" />} tone={k && k.suspendedFacilities > 0 ? 'danger' : 'neutral'} loading={busy} value={count(k?.suspendedFacilities)} hint={k ? `${count(k.deactivatedFacilities)} deactivated` : undefined} />
        <StatCard label="Facility admins" icon={<UserCog className="h-4 w-4" />} loading={busy} value={count(k?.facilityAdmins)} hint={k ? `${count(k.activeFacilityAdmins)} active` : undefined} />
        <StatCard label="Verified revenue" icon={<IndianRupee className="h-4 w-4" />} tone="success" loading={busy} value={moneyShort(k?.totalRevenue)} hint={k ? `${moneyShort(k.revenueLast30Days)} in the last 30 days` : undefined} />
        <StatCard label="Parking slots" icon={<ParkingSquare className="h-4 w-4" />} loading={busy} value={count(k?.parkingSlots)} hint={k ? `${count(k.totalCapacity)} spaces incl. open bays` : undefined} />
        <StatCard label="Occupied now" icon={<Car className="h-4 w-4" />} tone="info" loading={busy} value={count(k?.occupied)} hint={k && k.totalCapacity ? `${Math.round((k.occupied / k.totalCapacity) * 100)}% of capacity` : undefined} />
        <StatCard label="Available now" icon={<CircleParking className="h-4 w-4" />} tone="success" loading={busy} value={count(k?.available)} />
        <StatCard label="Active sessions" icon={<Activity className="h-4 w-4" />} loading={busy} value={count(k?.activeSessions)} hint="Vehicles currently parked" />
        <StatCard label="Active facilities" icon={<Building2 className="h-4 w-4" />} tone="success" loading={busy} value={count(k?.activeFacilities)} hint={k ? `of ${count(k.totalFacilities)}` : undefined} />
      </div>

      <div className="grid gap-6 xl:grid-cols-3">
        <Card title="Facility registrations" subtitle="New facilities per month, last 12 months" className="xl:col-span-2">
          {busy ? <Skeleton className="h-56" /> : !data || data.registrationsByMonth.every((p) => p.count === 0) ? (
            <EmptyState title="No registrations in the last 12 months" />
          ) : (
            <div className="h-56">
              <ResponsiveContainer>
                <BarChart data={data.registrationsByMonth} margin={{ top: 16, right: 4, bottom: 0, left: 0 }}>
                  <CartesianGrid vertical={false} stroke={GRID} />
                  <XAxis dataKey="label" tick={AXIS_TICK} tickLine={false} axisLine={false} interval="preserveStartEnd" />
                  <YAxis tick={AXIS_TICK} tickLine={false} axisLine={false} width={32} allowDecimals={false} />
                  <Tooltip cursor={{ fill: 'rgba(148,163,184,0.12)' }} content={<ChartTooltip format={(v) => `${count(v)} facilities`} />} />
                  <Bar dataKey="count" name="Registrations" fill={SERIES[0]} radius={[4, 4, 0, 0]} maxBarSize={32} label={{ position: 'top', fill: '#475569', fontSize: 11 }} />
                </BarChart>
              </ResponsiveContainer>
            </div>
          )}
        </Card>

        <Card title="Top facilities" subtitle="Verified revenue, last 30 days">
          {busy ? <Skeleton className="h-56" /> : !data || data.topFacilitiesByRevenue.length === 0 ? (
            <EmptyState title="No revenue in the last 30 days" />
          ) : (
            <ul className="space-y-3">
              {data.topFacilitiesByRevenue.map((item) => {
                const max = data.topFacilitiesByRevenue[0].value || 1;
                return (
                  <li key={item.name}>
                    <div className="mb-1 flex justify-between gap-2 text-sm">
                      <span className="truncate font-medium text-slate-800">{item.name}</span>
                      <span className="font-semibold tabular-nums">{moneyCompact(item.value)}</span>
                    </div>
                    <div className="h-2 rounded-full bg-slate-100"><div className="h-2 rounded-full" style={{ width: `${(item.value / max) * 100}%`, background: SERIES[0] }} /></div>
                  </li>
                );
              })}
            </ul>
          )}
        </Card>
      </div>

      <div className="grid gap-6 xl:grid-cols-2">
        <Card title="Waiting for approval" actions={<Link to="/super-admin/registrations" className="text-sm font-medium text-brand-700 hover:underline">All registrations</Link>} bodyClassName="p-0">
          {busy ? <div className="p-5"><Skeleton className="h-32" /></div> : !data || data.pendingRegistrations.length === 0 ? (
            <EmptyState icon={<ClipboardCheck className="h-6 w-6" />} title="Nothing to review" />
          ) : (
            <ul className="divide-y divide-slate-100">
              {data.pendingRegistrations.map((r) => (
                <li key={r.id} className="flex items-center justify-between gap-3 px-5 py-3">
                  <div className="min-w-0">
                    <p className="truncate text-sm font-medium text-slate-900">{r.facilityName}</p>
                    <p className="text-xs text-slate-500">{[r.city, r.state].filter(Boolean).join(', ') || 'No city'} · by {r.adminName} · {dateTime(r.submittedAt)}</p>
                  </div>
                  <Link to={`/super-admin/registrations?review=${r.id}`}><Button size="sm" variant="secondary">Review</Button></Link>
                </li>
              ))}
            </ul>
          )}
        </Card>

        <Card title="Recent platform activity" actions={<Link to="/super-admin/audit" className="text-sm font-medium text-brand-700 hover:underline">Audit log</Link>} bodyClassName="p-0">
          {busy ? <div className="p-5"><Skeleton className="h-32" /></div> : !data || data.recentActivity.length === 0 ? (
            <EmptyState title="No activity recorded yet" />
          ) : (
            <ul className="divide-y divide-slate-100">
              {data.recentActivity.map((item, index) => (
                <li key={index} className="px-5 py-2.5 text-sm">
                  <div className="flex items-center justify-between gap-2">
                    <span className="font-medium text-slate-900">{actionLabel(item.action)}</span>
                    <StatusPill tone={item.source === 'SUCCESS' ? 'success' : item.source === 'FAILURE' ? 'danger' : 'warning'}>{item.source.toLowerCase()}</StatusPill>
                  </div>
                  <p className="truncate text-xs text-slate-500">{item.actor ?? 'system'} · {dateTime(item.at)}{item.details ? ` · ${item.details}` : ''}</p>
                </li>
              ))}
            </ul>
          )}
        </Card>
      </div>
      {data && <p className="text-xs text-slate-400">Revenue counts completed payments minus refunds. Unverified bank transfers and failed payments are excluded. Totals: {money(data.kpis.totalRevenue)}.</p>}
    </div>
  );
};
