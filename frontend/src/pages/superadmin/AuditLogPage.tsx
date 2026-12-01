import React, { useCallback, useEffect, useMemo, useState } from 'react';
import { Download, ScrollText, Search } from 'lucide-react';
import { platformApi } from '../../platform/api';
import type { AuditEntry, AuditOutcome, FacilitySummary, PageResponse, PlatformAuditAction } from '../../platform/types';
import { ACTION_LABELS, OUTCOME_TONE, actionLabel } from '../../platform/labels';
import { getErrorMessage } from '../../api/client';
import { Banner, Button, Card, EmptyState, Field, Input, PageHeader, Select, Skeleton, StatusPill } from '../../components/ui';
import { browserTimeZone, dateTime, downloadCsv, localIsoDate } from '../../lib/format';

const PAGE_SIZE = 50;

export const AuditLogPage: React.FC = () => {
  const tz = useMemo(browserTimeZone, []);
  const [from, setFrom] = useState(() => { const d = new Date(); d.setDate(d.getDate() - 29); return localIsoDate(d); });
  const [to, setTo] = useState(localIsoDate(new Date()));
  const [action, setAction] = useState<PlatformAuditAction | ''>('');
  const [outcome, setOutcome] = useState<AuditOutcome | ''>('');
  const [facilityId, setFacilityId] = useState('');
  const [actorInput, setActorInput] = useState('');
  const [actor, setActor] = useState('');
  const [page, setPage] = useState(0);
  const [data, setData] = useState<PageResponse<AuditEntry> | null>(null);
  const [facilities, setFacilities] = useState<FacilitySummary[]>([]);
  const [error, setError] = useState<string | null>(null);
  const [exporting, setExporting] = useState(false);
  const [expanded, setExpanded] = useState<string | null>(null);

  useEffect(() => { platformApi.allFacilities().then(setFacilities).catch(() => undefined); }, []);
  useEffect(() => { const t = window.setTimeout(() => { setActor(actorInput.trim()); setPage(0); }, 300); return () => window.clearTimeout(t); }, [actorInput]);

  const rangeError = from && to && from > to ? 'Start date must be on or before the end date' : null;
  const filters = useMemo(() => ({ from: from || undefined, to: to || undefined, tz, action, outcome, facilityId: facilityId || undefined, actor: actor || undefined }),
    [from, to, tz, action, outcome, facilityId, actor]);

  const load = useCallback(() => {
    if (rangeError) return;
    platformApi.audit({ ...filters, page, size: PAGE_SIZE })
      .then((r) => { setData(r); setError(null); }).catch((err) => setError(getErrorMessage(err)));
  }, [filters, page, rangeError]);
  useEffect(() => { load(); }, [load]);

  const exportCsv = async () => {
    setExporting(true);
    try {
      const all: AuditEntry[] = [];
      for (let p = 0; p < 10; p++) {
        const r = await platformApi.audit({ ...filters, page: p, size: 1000 });
        all.push(...r.items);
        if ((p + 1) * 1000 >= r.total) break;
      }
      downloadCsv(`parkassist-audit-${from || 'start'}-to-${to || 'now'}.csv`, [
        ['Time', 'Actor', 'Role', 'Action', 'Outcome', 'Facility', 'Entity', 'Entity ID', 'Details', 'IP address'],
        ...all.map((e) => [e.createdAt, e.actorUsername, e.actorRole, actionLabel(e.action), e.outcome, e.facilityName, e.entityType, e.entityId, e.details, e.ipAddress]),
      ]);
    } catch (err) { setError(getErrorMessage(err)); } finally { setExporting(false); }
  };

  const reset = (fn: () => void) => { fn(); setPage(0); };
  const pages = data ? Math.max(1, Math.ceil(data.total / PAGE_SIZE)) : 1;

  return (
    <div className="space-y-6">
      <PageHeader title="Audit log" subtitle="Every platform-level action. Entries cannot be edited or deleted."
        actions={<Button size="sm" icon={<Download className="h-4 w-4" />} loading={exporting} disabled={!data || data.total === 0} onClick={exportCsv}>Export CSV</Button>} />
      {error && <Banner tone="danger">{error}</Banner>}

      <Card bodyClassName="grid gap-4 sm:grid-cols-2 lg:grid-cols-6">
        <Field label="From" error={rangeError}>{(id) => <Input id={id} type="date" value={from} max={to || undefined} onChange={(e) => reset(() => setFrom(e.target.value))} />}</Field>
        <Field label="To">{(id) => <Input id={id} type="date" value={to} min={from || undefined} onChange={(e) => reset(() => setTo(e.target.value))} />}</Field>
        <Field label="Action">{(id) => (
          <Select id={id} value={action} onChange={(e) => reset(() => setAction(e.target.value as PlatformAuditAction | ''))}>
            <option value="">All actions</option>
            {(Object.keys(ACTION_LABELS) as PlatformAuditAction[]).map((a) => <option key={a} value={a}>{ACTION_LABELS[a]}</option>)}
          </Select>
        )}</Field>
        <Field label="Outcome">{(id) => (
          <Select id={id} value={outcome} onChange={(e) => reset(() => setOutcome(e.target.value as AuditOutcome | ''))}>
            <option value="">Any outcome</option><option value="SUCCESS">Success</option><option value="FAILURE">Failure</option><option value="DENIED">Denied</option>
          </Select>
        )}</Field>
        <Field label="Facility">{(id) => (
          <Select id={id} value={facilityId} onChange={(e) => reset(() => setFacilityId(e.target.value))}>
            <option value="">All facilities</option>
            {facilities.map((f) => <option key={f.id} value={f.id}>{f.name}</option>)}
          </Select>
        )}</Field>
        <Field label="Actor">{(id) => (
          <div className="relative">
            <Search className="pointer-events-none absolute left-3 top-1/2 h-4 w-4 -translate-y-1/2 text-slate-400" />
            <Input id={id} className="pl-9" placeholder="Username" value={actorInput} onChange={(e) => setActorInput(e.target.value)} />
          </div>
        )}</Field>
      </Card>

      <Card bodyClassName="p-0">
        {!data ? <div className="space-y-2 p-5"><Skeleton className="h-10" /><Skeleton className="h-10" /><Skeleton className="h-10" /></div> : data.items.length === 0 ? (
          <EmptyState icon={<ScrollText className="h-6 w-6" />} title="No audit entries match these filters" />
        ) : (
          <div className="overflow-x-auto">
            <table className="w-full text-sm">
              <thead className="bg-slate-50 text-left text-xs text-slate-500">
                <tr><th className="px-5 py-2.5 font-medium">Time</th><th className="px-5 py-2.5 font-medium">Actor</th><th className="px-5 py-2.5 font-medium">Action</th><th className="px-5 py-2.5 font-medium">Facility</th><th className="px-5 py-2.5 font-medium">Outcome</th><th className="px-5 py-2.5 font-medium">Details</th></tr>
              </thead>
              <tbody className="divide-y divide-slate-100">
                {data.items.map((e) => (
                  <tr key={e.id} className="align-top">
                    <td className="whitespace-nowrap px-5 py-2.5 text-slate-600">{dateTime(e.createdAt)}</td>
                    <td className="px-5 py-2.5"><span className="font-medium text-slate-900">{e.actorUsername ?? 'system'}</span>{e.actorRole && <span className="block text-xs text-slate-500">{e.actorRole.replace(/_/g, ' ').toLowerCase()}</span>}</td>
                    <td className="px-5 py-2.5 text-slate-800">{actionLabel(e.action)}</td>
                    <td className="px-5 py-2.5 text-slate-600">{e.facilityName ?? '—'}</td>
                    <td className="px-5 py-2.5"><StatusPill tone={OUTCOME_TONE[e.outcome]}>{e.outcome.charAt(0) + e.outcome.slice(1).toLowerCase()}</StatusPill></td>
                    <td className="max-w-md px-5 py-2.5 text-slate-600">
                      {e.details ? (
                        <button type="button" className={`text-left cursor-pointer hover:text-slate-900 ${expanded === e.id ? 'whitespace-pre-wrap break-words' : 'line-clamp-1'}`} onClick={() => setExpanded(expanded === e.id ? null : e.id)} title="Show full details">{e.details}</button>
                      ) : '—'}
                      {expanded === e.id && e.ipAddress && <span className="mt-1 block text-xs text-slate-500">IP {e.ipAddress}</span>}
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )}
        {data && data.total > 0 && (
          <div className="flex items-center justify-between border-t border-slate-100 px-5 py-3 text-sm text-slate-600">
            <span>{data.total} entries · page {page + 1} of {pages}</span>
            <div className="flex gap-2"><Button size="sm" variant="secondary" disabled={page === 0} onClick={() => setPage(page - 1)}>Previous</Button><Button size="sm" variant="secondary" disabled={page + 1 >= pages} onClick={() => setPage(page + 1)}>Next</Button></div>
          </div>
        )}
      </Card>
    </div>
  );
};
