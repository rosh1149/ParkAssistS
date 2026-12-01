import React, { useCallback, useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import { Plus, Search, UserCog } from 'lucide-react';
import { platformApi } from '../../platform/api';
import type { FacilityAdmin, FacilityAdminDetail, FacilitySummary, NewAdminAccount, PageResponse } from '../../platform/types';
import { FACILITY_STATUS, actionLabel } from '../../platform/labels';
import { getErrorMessage } from '../../api/client';
import { Banner, Button, Card, Dialog, EmptyState, Field, Input, PageHeader, Select, Skeleton, StatusPill, Textarea } from '../../components/ui';
import { dateTime } from '../../lib/format';
import { validateAccount } from './RegisterFacilityPage';

const PAGE_SIZE = 20;

const FacilityPicker: React.FC<{ facilities: FacilitySummary[]; selected: string[]; onChange: (ids: string[]) => void }> = ({ facilities, selected, onChange }) => {
  const [filter, setFilter] = useState('');
  const shown = facilities.filter((f) => `${f.name} ${f.code ?? ''} ${f.city ?? ''}`.toLowerCase().includes(filter.toLowerCase()));
  return (
    <div className="rounded-xl border border-slate-200">
      <div className="border-b border-slate-100 p-2"><Input aria-label="Filter facilities" placeholder="Filter facilities" value={filter} onChange={(e) => setFilter(e.target.value)} /></div>
      <ul className="max-h-56 divide-y divide-slate-100 overflow-y-auto">
        {shown.length === 0 && <li className="p-3 text-sm text-slate-500">No facilities match.</li>}
        {shown.map((f) => (
          <li key={f.id}>
            <label className="flex cursor-pointer items-center gap-3 px-3 py-2 text-sm hover:bg-slate-50">
              <input type="checkbox" className="h-4 w-4 rounded border-slate-300 text-brand-600" checked={selected.includes(f.id)}
                onChange={(e) => onChange(e.target.checked ? [...selected, f.id] : selected.filter((id) => id !== f.id))} />
              <span className="min-w-0 flex-1"><span className="font-medium text-slate-900">{f.name}</span> <span className="text-xs text-slate-500">{f.code} {f.city ? `· ${f.city}` : ''}</span></span>
              {f.status !== 'ACTIVE' && <StatusPill tone={FACILITY_STATUS[f.status].tone}>{FACILITY_STATUS[f.status].label}</StatusPill>}
            </label>
          </li>
        ))}
      </ul>
    </div>
  );
};

export const AdminsPage: React.FC = () => {
  const [q, setQ] = useState('');
  const [query, setQuery] = useState('');
  const [facilityId, setFacilityId] = useState('');
  const [active, setActive] = useState<'' | 'true' | 'false'>('');
  const [page, setPage] = useState(0);
  const [data, setData] = useState<PageResponse<FacilityAdmin> | null>(null);
  const [facilities, setFacilities] = useState<FacilitySummary[]>([]);
  const [error, setError] = useState<string | null>(null);
  const [notice, setNotice] = useState<string | null>(null);

  const [creating, setCreating] = useState(false);
  const [account, setAccount] = useState<NewAdminAccount>({ name: '', username: '', password: '' });
  const [confirm, setConfirm] = useState('');
  const [newFacilities, setNewFacilities] = useState<string[]>([]);
  const [touched, setTouched] = useState(false);

  const [detail, setDetail] = useState<FacilityAdminDetail | null>(null);
  const [editIds, setEditIds] = useState<string[]>([]);
  const [homeId, setHomeId] = useState('');
  const [statusReason, setStatusReason] = useState('');
  const [confirmStatus, setConfirmStatus] = useState(false);

  const [working, setWorking] = useState(false);
  const [dialogError, setDialogError] = useState<string | null>(null);

  useEffect(() => { const t = window.setTimeout(() => { setQuery(q.trim()); setPage(0); }, 300); return () => window.clearTimeout(t); }, [q]);

  const load = useCallback(() => {
    platformApi.admins({ q: query || undefined, facilityId: facilityId || undefined, active: active === '' ? '' : active === 'true', page, size: PAGE_SIZE })
      .then((r) => { setData(r); setError(null); }).catch((err) => setError(getErrorMessage(err)));
  }, [query, facilityId, active, page]);
  useEffect(() => { load(); }, [load]);
  useEffect(() => { platformApi.allFacilities().then(setFacilities).catch(() => undefined); }, []);

  const createErrors = { ...validateAccount(account, confirm), ...(newFacilities.length === 0 ? { facilities: 'Assign at least one facility' } : {}) } as Record<string, string>;

  const create = async () => {
    setTouched(true);
    if (Object.keys(createErrors).length) return;
    setWorking(true); setDialogError(null);
    try {
      const result = await platformApi.createAdmin({ ...account, name: account.name.trim(), username: account.username.trim() }, newFacilities);
      setNotice(`Account ${result.admin.username} created for ${result.admin.facilities.map((f) => f.name).join(', ')}.`);
      setCreating(false);
      setAccount({ name: '', username: '', password: '' }); setConfirm(''); setNewFacilities([]); setTouched(false);
      load();
    } catch (err) { setDialogError(getErrorMessage(err)); } finally { setWorking(false); }
  };

  const open = async (id: string) => {
    setDialogError(null); setConfirmStatus(false); setStatusReason('');
    try {
      const d = await platformApi.admin(id);
      setDetail(d);
      setEditIds(d.admin.facilities.map((f) => f.id));
      setHomeId(d.admin.facilities.find((f) => f.home)?.id ?? d.admin.facilities[0]?.id ?? '');
    } catch (err) { setError(getErrorMessage(err)); }
  };

  const saveAssignments = async () => {
    if (!detail || editIds.length === 0) return;
    setWorking(true); setDialogError(null);
    try {
      const d = await platformApi.updateAssignments(detail.admin.id, editIds, editIds.includes(homeId) ? homeId : undefined);
      setDetail(d); setNotice(`Assignments for ${d.admin.username} saved.`); load();
    } catch (err) { setDialogError(getErrorMessage(err)); } finally { setWorking(false); }
  };

  const toggleActive = async () => {
    if (!detail) return;
    setWorking(true); setDialogError(null);
    try {
      const d = await platformApi.setAdminActive(detail.admin.id, !detail.admin.active, statusReason.trim() || undefined);
      setDetail(d); setConfirmStatus(false); setStatusReason('');
      setNotice(`${d.admin.username} ${d.admin.active ? 'reactivated' : 'deactivated — signed out everywhere'}.`); load();
    } catch (err) { setDialogError(getErrorMessage(err)); } finally { setWorking(false); }
  };

  const assignmentsChanged = detail && (
    [...editIds].sort().join() !== detail.admin.facilities.map((f) => f.id).sort().join()
    || homeId !== (detail.admin.facilities.find((f) => f.home)?.id ?? ''));
  const pages = data ? Math.max(1, Math.ceil(data.total / PAGE_SIZE)) : 1;

  return (
    <div className="space-y-6">
      <PageHeader title="Facility administrators" subtitle="Accounts that manage one or more facilities."
        actions={<Button icon={<Plus className="h-4 w-4" />} onClick={() => { setCreating(true); setDialogError(null); }}>New administrator</Button>} />
      {notice && <Banner tone="success" onClose={() => setNotice(null)}>{notice}</Banner>}
      {error && <Banner tone="danger">{error}</Banner>}

      <div className="flex flex-col gap-3 md:flex-row">
        <div className="relative flex-1">
          <Search className="pointer-events-none absolute left-3 top-1/2 h-4 w-4 -translate-y-1/2 text-slate-400" />
          <Input aria-label="Search administrators" className="pl-9" placeholder="Search by name or username" value={q} onChange={(e) => setQ(e.target.value)} />
        </div>
        <Select aria-label="Facility" className="md:w-64" value={facilityId} onChange={(e) => { setFacilityId(e.target.value); setPage(0); }}>
          <option value="">All facilities</option>
          {facilities.map((f) => <option key={f.id} value={f.id}>{f.name}</option>)}
        </Select>
        <Select aria-label="Status" className="md:w-40" value={active} onChange={(e) => { setActive(e.target.value as '' | 'true' | 'false'); setPage(0); }}>
          <option value="">Any status</option><option value="true">Active</option><option value="false">Deactivated</option>
        </Select>
      </div>

      <Card bodyClassName="p-0">
        {!data ? <div className="space-y-2 p-5"><Skeleton className="h-12" /><Skeleton className="h-12" /></div> : data.items.length === 0 ? (
          <EmptyState icon={<UserCog className="h-6 w-6" />} title="No administrators match" />
        ) : (
          <div className="overflow-x-auto">
            <table className="w-full text-sm">
              <thead className="bg-slate-50 text-left text-xs text-slate-500">
                <tr><th className="px-5 py-2.5 font-medium">Administrator</th><th className="px-5 py-2.5 font-medium">Facilities</th><th className="px-5 py-2.5 font-medium">Last sign-in</th><th className="px-5 py-2.5 font-medium">MFA</th><th className="px-5 py-2.5 font-medium">Status</th><th /></tr>
              </thead>
              <tbody className="divide-y divide-slate-100">
                {data.items.map((a) => (
                  <tr key={a.id} className="hover:bg-slate-50">
                    <td className="px-5 py-3"><p className="font-medium text-slate-900">{a.name}</p><p className="font-mono text-xs text-slate-500">{a.username}</p></td>
                    <td className="px-5 py-3 text-slate-600">{a.facilities.length === 0 ? '—' : a.facilities.map((f) => f.name + (f.home ? ' (home)' : '')).join(', ')}</td>
                    <td className="whitespace-nowrap px-5 py-3 text-slate-600">{a.lastLoginAt ? dateTime(a.lastLoginAt) : 'Never'}</td>
                    <td className="px-5 py-3 text-slate-600">{a.mfaEnabled ? 'On' : 'Off'}</td>
                    <td className="px-5 py-3"><StatusPill tone={a.active ? 'success' : 'neutral'}>{a.active ? 'Active' : 'Deactivated'}</StatusPill></td>
                    <td className="px-5 py-3 text-right"><Button size="sm" variant="secondary" onClick={() => open(a.id)}>Manage</Button></td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )}
        {data && data.total > PAGE_SIZE && (
          <div className="flex items-center justify-between border-t border-slate-100 px-5 py-3 text-sm text-slate-600">
            <span>Page {page + 1} of {pages} · {data.total} administrators</span>
            <div className="flex gap-2"><Button size="sm" variant="secondary" disabled={page === 0} onClick={() => setPage(page - 1)}>Previous</Button><Button size="sm" variant="secondary" disabled={page + 1 >= pages} onClick={() => setPage(page + 1)}>Next</Button></div>
          </div>
        )}
      </Card>

      <Dialog open={creating} wide title="New facility administrator" onClose={() => setCreating(false)}
        footer={<><Button variant="secondary" onClick={() => setCreating(false)}>Cancel</Button><Button loading={working} onClick={create}>Create account</Button></>}>
        <div className="space-y-4">
          {dialogError && <Banner tone="danger">{dialogError}</Banner>}
          <div className="grid gap-4 sm:grid-cols-2">
            <Field label="Full name" required error={touched ? createErrors.adminName : null}>{(id) => <Input id={id} maxLength={150} value={account.name} onChange={(e) => setAccount({ ...account, name: e.target.value })} />}</Field>
            <Field label="Username" required error={touched ? createErrors.username : null}>{(id) => <Input id={id} maxLength={100} autoComplete="off" value={account.username} onChange={(e) => setAccount({ ...account, username: e.target.value })} />}</Field>
            <Field label="Temporary password" required error={touched ? createErrors.password : null} hint="8+ characters with a letter and a number. Share it privately.">{(id) => <Input id={id} type="password" autoComplete="new-password" value={account.password} onChange={(e) => setAccount({ ...account, password: e.target.value })} />}</Field>
            <Field label="Confirm password" required error={touched ? createErrors.confirm : null}>{(id) => <Input id={id} type="password" autoComplete="new-password" value={confirm} onChange={(e) => setConfirm(e.target.value)} />}</Field>
          </div>
          <Field label="Facilities" required error={touched ? createErrors.facilities : null} hint="The first selected facility becomes the home facility.">
            {() => <FacilityPicker facilities={facilities} selected={newFacilities} onChange={setNewFacilities} />}
          </Field>
        </div>
      </Dialog>

      <Dialog open={!!detail} wide title={detail?.admin.name ?? ''} description={detail ? `${detail.admin.username} · created ${dateTime(detail.admin.createdAt)}` : undefined} onClose={() => setDetail(null)}
        footer={<Button variant="secondary" onClick={() => setDetail(null)}>Close</Button>}>
        {detail && (
          <div className="space-y-6">
            {dialogError && <Banner tone="danger">{dialogError}</Banner>}
            <section className="space-y-3">
              <div className="flex items-center justify-between">
                <h3 className="text-sm font-semibold text-slate-900">Facility access</h3>
                <Button size="sm" disabled={!assignmentsChanged || editIds.length === 0} loading={working} onClick={saveAssignments}>Save access</Button>
              </div>
              <FacilityPicker facilities={facilities} selected={editIds} onChange={setEditIds} />
              {editIds.length === 0 && <p className="text-xs text-rose-700">Keep at least one facility. To remove all access, deactivate the account.</p>}
              {editIds.length > 1 && (
                <Field label="Home facility" hint="Opened first when this administrator signs in.">
                  {(id) => (
                    <Select id={id} value={homeId} onChange={(e) => setHomeId(e.target.value)}>
                      {facilities.filter((f) => editIds.includes(f.id)).map((f) => <option key={f.id} value={f.id}>{f.name}</option>)}
                    </Select>
                  )}
                </Field>
              )}
              <p className="text-xs text-slate-500">Removing a facility signs the administrator out of it on their next request.</p>
            </section>

            <section className="space-y-3 rounded-xl border border-slate-200 p-4">
              <div className="flex flex-wrap items-center justify-between gap-2">
                <div>
                  <h3 className="text-sm font-semibold text-slate-900">Account status</h3>
                  <p className="text-xs text-slate-500">Last sign-in {detail.admin.lastLoginAt ? dateTime(detail.admin.lastLoginAt) : 'never'} · MFA {detail.admin.mfaEnabled ? 'on' : 'off'}</p>
                </div>
                <StatusPill tone={detail.admin.active ? 'success' : 'neutral'}>{detail.admin.active ? 'Active' : 'Deactivated'}</StatusPill>
              </div>
              {confirmStatus ? (
                <div className="space-y-3">
                  <Field label="Reason" hint="Recorded in the audit log.">{(id) => <Textarea id={id} rows={2} maxLength={500} value={statusReason} onChange={(e) => setStatusReason(e.target.value)} />}</Field>
                  <div className="flex justify-end gap-2">
                    <Button size="sm" variant="secondary" onClick={() => setConfirmStatus(false)}>Cancel</Button>
                    <Button size="sm" variant={detail.admin.active ? 'danger' : 'success'} loading={working} onClick={toggleActive}>{detail.admin.active ? 'Deactivate account' : 'Reactivate account'}</Button>
                  </div>
                </div>
              ) : (
                <Button size="sm" variant={detail.admin.active ? 'secondary' : 'success'} onClick={() => setConfirmStatus(true)}>{detail.admin.active ? 'Deactivate…' : 'Reactivate…'}</Button>
              )}
            </section>

            <section>
              <h3 className="mb-2 text-sm font-semibold text-slate-900">Recent activity</h3>
              {detail.activity.length === 0 ? <p className="text-sm text-slate-500">No recorded activity.</p> : (
                <ul className="divide-y divide-slate-100 text-sm">
                  {detail.activity.map((item, i) => (
                    <li key={i} className="flex items-start justify-between gap-4 py-2">
                      <div className="min-w-0"><p className="font-medium text-slate-800">{actionLabel(item.action)}</p>{item.details && <p className="truncate text-xs text-slate-500">{item.details}</p>}</div>
                      <span className="shrink-0 text-xs text-slate-500">{dateTime(item.at)}</span>
                    </li>
                  ))}
                </ul>
              )}
              {detail.admin.facilities.length > 0 && (
                <p className="mt-3 text-xs text-slate-500">Facilities: {detail.admin.facilities.map((f, i) => <React.Fragment key={f.id}>{i > 0 && ', '}<Link className="text-brand-700 hover:underline" to={`/super-admin/facilities/${f.id}`}>{f.name}</Link></React.Fragment>)}</p>
              )}
            </section>
          </div>
        )}
      </Dialog>
    </div>
  );
};
