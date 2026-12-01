import React, { useEffect, useState } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import { Building2, ChevronRight, Plus, Search } from 'lucide-react';
import { platformApi } from '../../platform/api';
import type { FacilityStatus, FacilitySummary, PageResponse, Registration } from '../../platform/types';
import type { FacilityType } from '../../types';
import { FACILITY_STATUS, FACILITY_TYPE_LABELS, REGISTRATION_STATUS, SOURCE_LABELS } from '../../platform/labels';
import { getErrorMessage } from '../../api/client';
import { Banner, Button, Card, EmptyState, Input, PageHeader, ProgressBar, Select, Skeleton, StatusPill } from '../../components/ui';
import { count, dateOnly } from '../../lib/format';

type StatusFilter = FacilityStatus | 'PENDING' | 'REJECTED' | '';
const PAGE_SIZE = 15;

export const FacilitiesPage: React.FC = () => {
  const navigate = useNavigate();
  const [query, setQuery] = useState('');
  const [debounced, setDebounced] = useState('');
  const [type, setType] = useState<FacilityType | ''>('');
  const [city, setCity] = useState('');
  const [state, setState] = useState('');
  const [status, setStatus] = useState<StatusFilter>('');
  const [sort, setSort] = useState('newest');
  const [page, setPage] = useState(0);
  const [options, setOptions] = useState<{ cities: string[]; states: string[] }>({ cities: [], states: [] });
  const [facilities, setFacilities] = useState<PageResponse<FacilitySummary> | null>(null);
  const [requests, setRequests] = useState<PageResponse<Registration> | null>(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);
  const registrationView = status === 'PENDING' || status === 'REJECTED';

  useEffect(() => {
    platformApi.facilityFilters().then(setOptions).catch(() => undefined);
  }, []);

  useEffect(() => {
    const timer = window.setTimeout(() => setDebounced(query), 300);
    return () => window.clearTimeout(timer);
  }, [query]);

  useEffect(() => setPage(0), [debounced, type, city, state, status, sort]);

  useEffect(() => {
    let cancelled = false;
    setLoading(true);
    const load = registrationView
      ? platformApi.registrations(status as 'PENDING' | 'REJECTED', page, PAGE_SIZE).then((r) => { if (!cancelled) { setRequests(r); setFacilities(null); } })
      : platformApi.facilities({ q: debounced, type, city, state, status: status as FacilityStatus | '', sort, page, size: PAGE_SIZE })
          .then((r) => { if (!cancelled) { setFacilities(r); setRequests(null); } });
    load.then(() => !cancelled && setError(null)).catch((err) => !cancelled && setError(getErrorMessage(err))).finally(() => !cancelled && setLoading(false));
    return () => { cancelled = true; };
  }, [debounced, type, city, state, status, sort, page, registrationView]);

  const total = registrationView ? requests?.total ?? 0 : facilities?.total ?? 0;
  const pages = Math.max(1, Math.ceil(total / PAGE_SIZE));
  const filtersActive = query || type || city || state || status;

  return (
    <div className="space-y-6">
      <PageHeader
        title="Facilities"
        subtitle={`${count(total)} ${registrationView ? 'registration requests' : 'facilities'} match`}
        actions={<Button icon={<Plus className="h-4 w-4" />} onClick={() => navigate('/super-admin/facilities/new')}>Register facility</Button>}
      />

      <Card bodyClassName="p-4">
        <div className="flex flex-wrap items-end gap-3">
          <div className="relative min-w-[220px] flex-1">
            <Search className="pointer-events-none absolute left-3 top-1/2 h-4 w-4 -translate-y-1/2 text-slate-400" aria-hidden />
            <Input aria-label="Search by name or code" value={query} onChange={(e) => setQuery(e.target.value)} placeholder="Search by name or code" className="pl-9" disabled={registrationView} />
          </div>
          <Select aria-label="Status" className="w-40" value={status} onChange={(e) => setStatus(e.target.value as StatusFilter)}>
            <option value="">All statuses</option>
            <option value="ACTIVE">Active</option>
            <option value="SUSPENDED">Suspended</option>
            <option value="DEACTIVATED">Deactivated</option>
            <option value="PENDING">Pending approval</option>
            <option value="REJECTED">Rejected</option>
          </Select>
          <Select aria-label="Facility type" className="w-36" value={type} onChange={(e) => setType(e.target.value as FacilityType | '')} disabled={registrationView}>
            <option value="">All types</option>
            {Object.entries(FACILITY_TYPE_LABELS).map(([key, label]) => <option key={key} value={key}>{label}</option>)}
          </Select>
          <Select aria-label="City" className="w-36" value={city} onChange={(e) => setCity(e.target.value)} disabled={registrationView}>
            <option value="">All cities</option>
            {options.cities.map((c) => <option key={c} value={c}>{c}</option>)}
          </Select>
          <Select aria-label="State" className="w-36" value={state} onChange={(e) => setState(e.target.value)} disabled={registrationView}>
            <option value="">All states</option>
            {options.states.map((s) => <option key={s} value={s}>{s}</option>)}
          </Select>
          <Select aria-label="Sort" className="w-36" value={sort} onChange={(e) => setSort(e.target.value)} disabled={registrationView}>
            <option value="newest">Newest first</option>
            <option value="oldest">Oldest first</option>
            <option value="name">Name A–Z</option>
          </Select>
          {filtersActive && <Button variant="ghost" size="sm" onClick={() => { setQuery(''); setType(''); setCity(''); setState(''); setStatus(''); }}>Clear</Button>}
        </div>
      </Card>

      {error && <Banner tone="danger" title="Facilities could not be loaded">{error}</Banner>}

      <Card bodyClassName="p-0">
        {loading && !facilities && !requests ? (
          <div className="space-y-2 p-5">{[0, 1, 2, 3].map((i) => <Skeleton key={i} className="h-12" />)}</div>
        ) : registrationView ? (
          !requests || requests.items.length === 0 ? (
            <EmptyState icon={<Building2 className="h-6 w-6" />} title={`No ${status === 'PENDING' ? 'pending' : 'rejected'} registrations`} />
          ) : (
            <div className="overflow-x-auto">
              <table className="w-full text-sm">
                <thead className="bg-slate-50 text-left text-xs text-slate-500">
                  <tr><th className="px-5 py-2.5 font-medium">Facility</th><th className="px-5 py-2.5 font-medium">Location</th><th className="px-5 py-2.5 font-medium">Requested admin</th><th className="px-5 py-2.5 font-medium">Submitted</th><th className="px-5 py-2.5 font-medium">Status</th><th /></tr>
                </thead>
                <tbody className={`divide-y divide-slate-100 ${loading ? 'opacity-60' : ''}`}>
                  {requests.items.map((r) => (
                    <tr key={r.id} className="hover:bg-slate-50">
                      <td className="px-5 py-3"><p className="font-medium text-slate-900">{r.facilityName}</p><p className="text-xs text-slate-500">{FACILITY_TYPE_LABELS[r.facilityType]}</p></td>
                      <td className="px-5 py-3 text-slate-600">{[r.city, r.state].filter(Boolean).join(', ') || '—'}</td>
                      <td className="px-5 py-3 text-slate-600">{r.adminName}<span className="block text-xs text-slate-500">{r.adminUsername}</span></td>
                      <td className="px-5 py-3 text-slate-600">{dateOnly(r.submittedAt)}</td>
                      <td className="px-5 py-3"><StatusPill tone={REGISTRATION_STATUS[r.status].tone}>{REGISTRATION_STATUS[r.status].label}</StatusPill></td>
                      <td className="px-5 py-3 text-right"><Link to={`/super-admin/registrations?review=${r.id}`} className="text-sm font-medium text-brand-700 hover:underline">Open</Link></td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          )
        ) : !facilities || facilities.items.length === 0 ? (
          <EmptyState icon={<Building2 className="h-6 w-6" />} title="No facilities found" action={<Button variant="secondary" onClick={() => navigate('/super-admin/facilities/new')}>Register a facility</Button>}>
            {filtersActive ? 'Try clearing a filter.' : 'Register the first facility to get started.'}
          </EmptyState>
        ) : (
          <div className="overflow-x-auto">
            <table className="w-full text-sm">
              <thead className="bg-slate-50 text-left text-xs text-slate-500">
                <tr>
                  <th className="px-5 py-2.5 font-medium">Facility</th>
                  <th className="px-5 py-2.5 font-medium">Location</th>
                  <th className="px-5 py-2.5 font-medium">Administrators</th>
                  <th className="px-5 py-2.5 font-medium">Occupancy</th>
                  <th className="px-5 py-2.5 text-right font-medium">Active sessions</th>
                  <th className="px-5 py-2.5 font-medium">Registered</th>
                  <th className="px-5 py-2.5 font-medium">Status</th>
                  <th />
                </tr>
              </thead>
              <tbody className={`divide-y divide-slate-100 ${loading ? 'opacity-60' : ''}`}>
                {facilities.items.map((f) => (
                  <tr key={f.id} className="cursor-pointer hover:bg-slate-50" onClick={() => navigate(`/super-admin/facilities/${f.id}`)}>
                    <td className="px-5 py-3">
                      <p className="font-medium text-slate-900">{f.name}</p>
                      <p className="text-xs text-slate-500"><span className="font-mono">{f.code ?? '—'}</span> · {FACILITY_TYPE_LABELS[f.facilityType]}</p>
                    </td>
                    <td className="px-5 py-3 text-slate-600">{[f.city, f.state].filter(Boolean).join(', ') || '—'}</td>
                    <td className="px-5 py-3 text-slate-600">
                      {f.admins.length === 0 ? <span className="text-amber-700">None assigned</span> : f.admins.slice(0, 2).map((a) => a.name).join(', ')}
                      {f.admins.length > 2 && <span className="text-xs text-slate-500"> +{f.admins.length - 2}</span>}
                    </td>
                    <td className="w-44 px-5 py-3">
                      {f.capacity === 0 ? <span className="text-xs text-slate-500">No spaces configured</span> : (
                        <>
                          <div className="mb-1 flex justify-between text-xs text-slate-600"><span>{count(f.occupied)} / {count(f.capacity)}</span><span>{f.occupancyPercent}%</span></div>
                          <ProgressBar value={f.occupied} max={f.capacity} tone={f.occupancyPercent >= 95 ? 'danger' : f.occupancyPercent >= 80 ? 'warning' : 'brand'} label={`${f.name} occupancy`} />
                        </>
                      )}
                    </td>
                    <td className="px-5 py-3 text-right tabular-nums">{count(f.activeSessions)}</td>
                    <td className="px-5 py-3 text-slate-600">{dateOnly(f.createdAt)}<span className="block text-xs text-slate-500">{SOURCE_LABELS[f.registrationSource]}</span></td>
                    <td className="px-5 py-3"><StatusPill tone={FACILITY_STATUS[f.status].tone}>{FACILITY_STATUS[f.status].label}</StatusPill></td>
                    <td className="px-3 py-3 text-slate-400"><ChevronRight className="h-4 w-4" aria-hidden /></td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )}
        {total > PAGE_SIZE && (
          <div className="flex items-center justify-between border-t border-slate-100 px-5 py-3 text-sm text-slate-600">
            <span>Page {page + 1} of {pages}</span>
            <div className="flex gap-2">
              <Button size="sm" variant="secondary" disabled={page === 0 || loading} onClick={() => setPage(page - 1)}>Previous</Button>
              <Button size="sm" variant="secondary" disabled={page + 1 >= pages || loading} onClick={() => setPage(page + 1)}>Next</Button>
            </div>
          </div>
        )}
      </Card>
    </div>
  );
};
