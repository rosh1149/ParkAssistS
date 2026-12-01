import React, { useCallback, useEffect, useState } from 'react';
import { Link, useSearchParams } from 'react-router-dom';
import { CheckCircle2, ClipboardCheck, XCircle } from 'lucide-react';
import { platformApi } from '../../platform/api';
import type { PageResponse, Registration, RegistrationStatus } from '../../platform/types';
import { FACILITY_TYPE_LABELS, REGISTRATION_STATUS, SOURCE_LABELS } from '../../platform/labels';
import { getErrorMessage } from '../../api/client';
import { Banner, Button, Card, Dialog, EmptyState, Field, KeyValue, PageHeader, Segmented, Skeleton, StatusPill, Textarea } from '../../components/ui';
import { dateTime } from '../../lib/format';

const PAGE_SIZE = 20;

export const RegistrationsPage: React.FC = () => {
  const [params, setParams] = useSearchParams();
  const [status, setStatus] = useState<RegistrationStatus | ''>('PENDING');
  const [page, setPage] = useState(0);
  const [data, setData] = useState<PageResponse<Registration> | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [notice, setNotice] = useState<string | null>(null);
  const [selected, setSelected] = useState<Registration | null>(null);
  const [decision, setDecision] = useState<'approve' | 'reject' | null>(null);
  const [note, setNote] = useState('');
  const [working, setWorking] = useState(false);
  const [dialogError, setDialogError] = useState<string | null>(null);

  const load = useCallback(() => {
    platformApi.registrations(status, page, PAGE_SIZE).then((r) => { setData(r); setError(null); }).catch((err) => setError(getErrorMessage(err)));
  }, [status, page]);
  useEffect(() => { load(); }, [load]);

  // Deep link: /super-admin/registrations?review=<id>
  useEffect(() => {
    const id = params.get('review');
    if (!id) return;
    platformApi.registrations('', 0, 100).then((r) => {
      const found = r.items.find((x) => x.id === id);
      if (found) setSelected(found);
    }).catch(() => undefined);
  }, [params]);

  const close = () => {
    setSelected(null);
    setDecision(null);
    setNote('');
    setDialogError(null);
    if (params.get('review')) setParams({});
  };

  const decide = async () => {
    if (!selected || !decision) return;
    setWorking(true);
    setDialogError(null);
    try {
      const result = decision === 'approve'
        ? await platformApi.approveRegistration(selected.id, note.trim() || undefined)
        : await platformApi.rejectRegistration(selected.id, note.trim());
      setNotice(decision === 'approve'
        ? `${result.facilityName} approved. Facility ${result.facilityCode} and account ${result.adminUsername} are active.`
        : `${result.facilityName} rejected.`);
      close();
      load();
    } catch (err) {
      setDialogError(getErrorMessage(err));
    } finally {
      setWorking(false);
    }
  };

  const pages = data ? Math.max(1, Math.ceil(data.total / PAGE_SIZE)) : 1;

  return (
    <div className="space-y-6">
      <PageHeader title="Registrations" subtitle="Facilities registered with invitation codes wait here. Nothing is created until you approve." />
      {notice && <Banner tone="success" onClose={() => setNotice(null)}>{notice}</Banner>}
      {error && <Banner tone="danger">{error}</Banner>}
      <Segmented<RegistrationStatus | ''> ariaLabel="Status" value={status} onChange={(v) => { setStatus(v); setPage(0); }}
        options={[{ value: 'PENDING', label: 'Pending' }, { value: 'APPROVED', label: 'Approved' }, { value: 'REJECTED', label: 'Rejected' }, { value: '', label: 'All' }]} />
      <Card bodyClassName="p-0">
        {!data ? <div className="space-y-2 p-5"><Skeleton className="h-12" /><Skeleton className="h-12" /></div> : data.items.length === 0 ? (
          <EmptyState icon={<ClipboardCheck className="h-6 w-6" />} title={status === 'PENDING' ? 'No registrations waiting' : 'No registrations'}>
            {status === 'PENDING' ? 'Issue an invitation code to let a facility register itself.' : undefined}
          </EmptyState>
        ) : (
          <div className="overflow-x-auto">
            <table className="w-full text-sm">
              <thead className="bg-slate-50 text-left text-xs text-slate-500">
                <tr><th className="px-5 py-2.5 font-medium">Facility</th><th className="px-5 py-2.5 font-medium">Location</th><th className="px-5 py-2.5 font-medium">Administrator</th><th className="px-5 py-2.5 font-medium">Source</th><th className="px-5 py-2.5 font-medium">Submitted</th><th className="px-5 py-2.5 font-medium">Status</th><th /></tr>
              </thead>
              <tbody className="divide-y divide-slate-100">
                {data.items.map((r) => (
                  <tr key={r.id} className="hover:bg-slate-50">
                    <td className="px-5 py-3"><p className="font-medium text-slate-900">{r.facilityName}</p><p className="text-xs text-slate-500">{FACILITY_TYPE_LABELS[r.facilityType]}{r.invitationIntendedFor ? ` · for ${r.invitationIntendedFor}` : ''}</p></td>
                    <td className="px-5 py-3 text-slate-600">{[r.city, r.state].filter(Boolean).join(', ') || '—'}</td>
                    <td className="px-5 py-3 text-slate-600">{r.adminName}<span className="block text-xs text-slate-500">{r.adminUsername}</span></td>
                    <td className="px-5 py-3 text-slate-600">{SOURCE_LABELS[r.source]}</td>
                    <td className="whitespace-nowrap px-5 py-3 text-slate-600">{dateTime(r.submittedAt)}</td>
                    <td className="px-5 py-3"><StatusPill tone={REGISTRATION_STATUS[r.status].tone}>{REGISTRATION_STATUS[r.status].label}</StatusPill></td>
                    <td className="px-5 py-3 text-right"><Button size="sm" variant={r.status === 'PENDING' ? 'primary' : 'secondary'} onClick={() => setSelected(r)}>{r.status === 'PENDING' ? 'Review' : 'View'}</Button></td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )}
        {data && data.total > PAGE_SIZE && (
          <div className="flex items-center justify-between border-t border-slate-100 px-5 py-3 text-sm text-slate-600">
            <span>Page {page + 1} of {pages}</span>
            <div className="flex gap-2"><Button size="sm" variant="secondary" disabled={page === 0} onClick={() => setPage(page - 1)}>Previous</Button><Button size="sm" variant="secondary" disabled={page + 1 >= pages} onClick={() => setPage(page + 1)}>Next</Button></div>
          </div>
        )}
      </Card>

      <Dialog open={!!selected} wide title={selected?.facilityName ?? ''} description={selected ? `Submitted ${dateTime(selected.submittedAt)} · ${SOURCE_LABELS[selected.source]}` : undefined} onClose={close}
        footer={selected?.status === 'PENDING' ? (decision ? (
          <>
            <Button variant="secondary" onClick={() => { setDecision(null); setDialogError(null); }}>Back</Button>
            <Button variant={decision === 'approve' ? 'success' : 'danger'} loading={working} disabled={decision === 'reject' && note.trim().length < 5} onClick={decide}>
              {decision === 'approve' ? 'Approve and create' : 'Reject registration'}
            </Button>
          </>
        ) : (
          <>
            <Button variant="danger" icon={<XCircle className="h-4 w-4" />} onClick={() => setDecision('reject')}>Reject</Button>
            <Button variant="success" icon={<CheckCircle2 className="h-4 w-4" />} onClick={() => setDecision('approve')}>Approve</Button>
          </>
        )) : <Button variant="secondary" onClick={close}>Close</Button>}>
        {selected && (
          <div className="space-y-4">
            {dialogError && <Banner tone="danger">{dialogError}</Banner>}
            <div className="grid gap-x-8 sm:grid-cols-2">
              <div>
                <KeyValue label="Type" value={FACILITY_TYPE_LABELS[selected.facilityType]} />
                <KeyValue label="Address" value={selected.address} />
                <KeyValue label="City / state" value={[selected.city, selected.state].filter(Boolean).join(', ') || '—'} />
                <KeyValue label="Postal code" value={selected.postalCode ?? '—'} />
                <KeyValue label="Capacity / floors" value={`${selected.declaredCapacity ?? '—'} / ${selected.floorCount ?? '—'}`} />
                <KeyValue label="Hours" value={selected.operatingHours ?? '—'} />
              </div>
              <div>
                <KeyValue label="Administrator" value={selected.adminName} />
                <KeyValue label="Username" value={selected.adminUsername} mono />
                <KeyValue label="Phone" value={selected.contactPhone ?? '—'} />
                <KeyValue label="Email" value={selected.contactEmail ?? '—'} />
                <KeyValue label="Invitation for" value={selected.invitationIntendedFor ?? '—'} />
                <KeyValue label="Status" value={<StatusPill tone={REGISTRATION_STATUS[selected.status].tone}>{REGISTRATION_STATUS[selected.status].label}</StatusPill>} />
              </div>
            </div>
            {selected.description && <p className="rounded-xl bg-slate-50 p-3 text-sm text-slate-600">{selected.description}</p>}
            {selected.status !== 'PENDING' && (
              <Banner tone={selected.status === 'APPROVED' ? 'success' : 'warning'}>
                {selected.status === 'APPROVED' ? 'Approved' : 'Rejected'} {selected.reviewedAt && dateTime(selected.reviewedAt)} by {selected.reviewedBy ?? 'system'}.
                {selected.reviewNote && <> “{selected.reviewNote}”</>}
                {selected.facilityId && <> <Link className="font-medium underline" to={`/super-admin/facilities/${selected.facilityId}`}>Open facility</Link></>}
              </Banner>
            )}
            {decision && (
              <Field label={decision === 'approve' ? 'Note (optional)' : 'Reason for rejection'} required={decision === 'reject'}
                hint={decision === 'approve' ? 'Creates the facility and the administrator account with the password the applicant chose.' : 'At least 5 characters. Recorded in the audit log.'}>
                {(id) => <Textarea id={id} rows={3} maxLength={500} value={note} onChange={(e) => setNote(e.target.value)} autoFocus />}
              </Field>
            )}
          </div>
        )}
      </Dialog>
    </div>
  );
};
