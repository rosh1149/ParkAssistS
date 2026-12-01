import React, { useCallback, useEffect, useMemo, useState } from 'react';
import { Link, useLocation, useParams } from 'react-router-dom';
import { ArrowLeft, Ban, Building2, Car, CheckCircle2, IndianRupee, Mail, MapPin, Pencil, PauseCircle, Phone, Clock, Users } from 'lucide-react';
import { platformApi } from '../../platform/api';
import type { FacilityDetail, FacilityDetailsInput, FacilityStatus } from '../../platform/types';
import { FACILITY_STATUS, FACILITY_TYPE_LABELS, REGISTRATION_STATUS, SOURCE_LABELS, actionLabel } from '../../platform/labels';
import { getErrorMessage } from '../../api/client';
import { Banner, Button, Card, Dialog, EmptyState, Field, KeyValue, PageHeader, ProgressBar, Segmented, Skeleton, StatCard, StatusPill, Textarea } from '../../components/ui';
import { METHOD_LABELS, VEHICLE_LABELS, count, dateOnly, dateTime, money, moneyShort } from '../../lib/format';
import { FacilityDetailsForm, normaliseFacility, validateFacility } from './FacilityDetailsForm';

type Tab = 'overview' | 'parking' | 'people' | 'pricing' | 'activity';

const STATUS_ACTIONS: { status: FacilityStatus; label: string; variant: 'success' | 'warning' | 'danger'; icon: React.ReactNode; description: string }[] = [
  { status: 'ACTIVE', label: 'Activate', variant: 'success', icon: <CheckCircle2 className="h-4 w-4" />, description: 'Staff and administrators can sign in and operate the facility again.' },
  { status: 'SUSPENDED', label: 'Suspend', variant: 'warning', icon: <PauseCircle className="h-4 w-4" />, description: 'All signed-in users of this facility lose access immediately and cannot sign in. Records are kept.' },
  { status: 'DEACTIVATED', label: 'Deactivate', variant: 'danger', icon: <Ban className="h-4 w-4" />, description: 'Use when the facility has closed. Access stops immediately; all records are kept and it can be reactivated.' },
];

export const FacilityDetailPage: React.FC = () => {
  const { id = '' } = useParams();
  const location = useLocation();
  const [data, setData] = useState<FacilityDetail | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [notice, setNotice] = useState<string | null>((location.state as { notice?: string } | null)?.notice ?? null);
  const [tab, setTab] = useState<Tab>('overview');
  const [editing, setEditing] = useState<FacilityDetailsInput | null>(null);
  const [editTouched, setEditTouched] = useState(false);
  const [statusAction, setStatusAction] = useState<(typeof STATUS_ACTIONS)[number] | null>(null);
  const [reason, setReason] = useState('');
  const [working, setWorking] = useState(false);
  const [dialogError, setDialogError] = useState<string | null>(null);

  const load = useCallback(() => {
    platformApi.facility(id).then((d) => { setData(d); setError(null); }).catch((err) => setError(getErrorMessage(err)));
  }, [id]);
  useEffect(() => { load(); }, [load]);

  const editErrors = useMemo(() => (editing ? validateFacility(editing) : {}), [editing]);

  const openEdit = () => {
    if (!data) return;
    const s = data.summary;
    setEditing({
      name: s.name, facilityType: s.facilityType, address: data.address ?? '', holdTimeoutSeconds: data.holdTimeoutSeconds, city: s.city ?? '', state: s.state ?? '',
      postalCode: data.postalCode ?? '', contactPhone: data.contactPhone ?? '', contactEmail: data.contactEmail ?? '', totalCapacity: data.declaredCapacity,
      floors: data.floorCount, operatingHours: data.operatingHours ?? '', description: data.description ?? '',
    });
    setEditTouched(false);
    setDialogError(null);
  };

  const saveEdit = async () => {
    if (!editing) return;
    setEditTouched(true);
    if (Object.keys(editErrors).length) return;
    setWorking(true);
    try {
      setData(await platformApi.updateFacility(id, normaliseFacility(editing)));
      setEditing(null);
      setNotice('Facility details saved.');
    } catch (err) {
      setDialogError(getErrorMessage(err));
    } finally {
      setWorking(false);
    }
  };

  const applyStatus = async () => {
    if (!statusAction) return;
    setWorking(true);
    try {
      await platformApi.changeFacilityStatus(id, statusAction.status, reason.trim() || undefined);
      setStatusAction(null);
      setReason('');
      setNotice(`Facility ${FACILITY_STATUS[statusAction.status].label.toLowerCase()}.`);
      load();
    } catch (err) {
      setDialogError(getErrorMessage(err));
    } finally {
      setWorking(false);
    }
  };

  if (error) return <Banner tone="danger" title="Facility could not be loaded">{error}</Banner>;
  if (!data) return <div className="space-y-4"><Skeleton className="h-16" /><Skeleton className="h-40" /><Skeleton className="h-64" /></div>;
  const s = data.summary;
  const reasonRequired = statusAction && statusAction.status !== 'ACTIVE';

  return (
    <div className="space-y-6">
      <Link to="/super-admin/facilities" className="inline-flex items-center gap-1 text-sm text-slate-500 hover:text-slate-900"><ArrowLeft className="h-4 w-4" aria-hidden /> Facilities</Link>
      <PageHeader
        icon={<Building2 className="h-5 w-5" />}
        title={s.name}
        subtitle={`${s.code ?? 'No code'} · ${FACILITY_TYPE_LABELS[s.facilityType]} · registered ${dateOnly(s.createdAt)} (${SOURCE_LABELS[s.registrationSource]})`}
        actions={
          <>
            <StatusPill tone={FACILITY_STATUS[s.status].tone}>{FACILITY_STATUS[s.status].label}</StatusPill>
            <Button variant="secondary" size="sm" icon={<Pencil className="h-4 w-4" />} onClick={openEdit}>Edit details</Button>
            {STATUS_ACTIONS.filter((a) => a.status !== s.status).map((action) => (
              <Button key={action.status} size="sm" variant={action.variant} icon={action.icon} onClick={() => { setStatusAction(action); setReason(''); setDialogError(null); }}>{action.label}</Button>
            ))}
          </>
        }
      />
      {notice && <Banner tone="success" onClose={() => setNotice(null)}>{notice}</Banner>}
      {s.status !== 'ACTIVE' && <Banner tone="warning" title={`This facility is ${s.status.toLowerCase()}`}>{data.statusReason ?? 'No reason recorded.'}{data.statusChangedAt && ` · since ${dateTime(data.statusChangedAt)}`}</Banner>}

      <div className="grid grid-cols-2 gap-4 md:grid-cols-4">
        <StatCard label="Occupied now" icon={<Car className="h-4 w-4" />} value={`${count(s.occupied)} / ${count(s.capacity)}`} hint={`${s.occupancyPercent}% · ${count(s.available)} free`} />
        <StatCard label="Active sessions" icon={<Clock className="h-4 w-4" />} value={count(s.activeSessions)} />
        <StatCard label="Revenue, 30 days" icon={<IndianRupee className="h-4 w-4" />} tone="success" value={moneyShort(data.payments.netRevenue30d)} hint={`${moneyShort(data.payments.netRevenueAllTime)} all time`} />
        <StatCard label="People" icon={<Users className="h-4 w-4" />} value={count(data.admins.length + data.staff.length)} hint={`${data.admins.length} admin${data.admins.length === 1 ? '' : 's'} · ${data.staff.length} staff`} />
      </div>

      <Segmented<Tab> ariaLabel="Facility sections" value={tab} onChange={setTab} options={[
        { value: 'overview', label: 'Overview' }, { value: 'parking', label: 'Parking' }, { value: 'people', label: 'People' },
        { value: 'pricing', label: 'Pricing & payments' }, { value: 'activity', label: 'Activity' },
      ]} />

      {tab === 'overview' && (
        <div className="grid gap-6 lg:grid-cols-2">
          <Card title="General details">
            <KeyValue label="Facility code" value={s.code ?? '—'} mono />
            <KeyValue label="Type" value={FACILITY_TYPE_LABELS[s.facilityType]} />
            <KeyValue label="Floors" value={data.floorCount ?? '—'} />
            <KeyValue label="Declared capacity" value={data.declaredCapacity ?? '—'} />
            <KeyValue label="Configured capacity" value={count(s.capacity)} />
            <KeyValue label="Operating hours" value={data.operatingHours ?? '—'} />
            <KeyValue label="Hold timeout" value={`${data.holdTimeoutSeconds} s`} />
            {data.description && <p className="mt-3 border-t border-slate-100 pt-3 text-sm text-slate-600">{data.description}</p>}
          </Card>
          <Card title="Address and contact">
            <ul className="space-y-3 text-sm text-slate-700">
              <li className="flex gap-2"><MapPin className="mt-0.5 h-4 w-4 shrink-0 text-slate-400" aria-hidden />{[data.address, s.city, s.state, data.postalCode].filter(Boolean).join(', ') || '—'}</li>
              <li className="flex gap-2"><Phone className="mt-0.5 h-4 w-4 shrink-0 text-slate-400" aria-hidden />{data.contactPhone ?? '—'}</li>
              <li className="flex gap-2"><Mail className="mt-0.5 h-4 w-4 shrink-0 text-slate-400" aria-hidden />{data.contactEmail ?? '—'}</li>
            </ul>
          </Card>
          <Card title="Registration history" className="lg:col-span-2" bodyClassName="p-0">
            {data.registrationHistory.length === 0 ? <p className="px-5 py-4 text-sm text-slate-500">Registered before registration tracking existed.</p> : (
              <ul className="divide-y divide-slate-100">
                {data.registrationHistory.map((r) => (
                  <li key={r.id} className="flex flex-wrap items-center justify-between gap-2 px-5 py-3 text-sm">
                    <span>{SOURCE_LABELS[r.source]} · submitted {dateTime(r.submittedAt)}{r.reviewedAt && ` · decided ${dateTime(r.reviewedAt)} by ${r.reviewedBy ?? 'system'}`}{r.reviewNote && ` · "${r.reviewNote}"`}</span>
                    <StatusPill tone={REGISTRATION_STATUS[r.status].tone}>{REGISTRATION_STATUS[r.status].label}</StatusPill>
                  </li>
                ))}
              </ul>
            )}
          </Card>
        </div>
      )}

      {tab === 'parking' && (
        <div className="space-y-6">
          <Card title="Parking areas" bodyClassName="p-0">
            {data.areas.length === 0 ? <EmptyState title="No parking areas configured" /> : (
              <ul className="divide-y divide-slate-100">
                {data.areas.map((a) => (
                  <li key={a.id} className="px-5 py-3">
                    <div className="mb-1.5 flex flex-wrap items-center justify-between gap-2 text-sm">
                      <span className="font-medium text-slate-900">{a.name} <span className="font-normal text-slate-500">· {a.areaType === 'SLOT_BASED' ? 'Slots' : 'Open bay'}{a.supportsEv ? ' · EV' : ''}</span></span>
                      <span className="tabular-nums text-slate-600">{a.occupied} occupied · {a.held} held · {a.blocked} blocked · {a.capacity} total</span>
                    </div>
                    <ProgressBar value={a.occupied + a.held} max={a.capacity} label={`${a.name} occupancy`} />
                  </li>
                ))}
              </ul>
            )}
          </Card>
          <Card title="Recent parking sessions" bodyClassName="p-0">
            {data.recentSessions.length === 0 ? <EmptyState title="No sessions yet" /> : (
              <div className="overflow-x-auto">
                <table className="w-full text-sm">
                  <thead className="bg-slate-50 text-left text-xs text-slate-500"><tr><th className="px-5 py-2 font-medium">Vehicle</th><th className="px-5 py-2 font-medium">Location</th><th className="px-5 py-2 font-medium">Entry</th><th className="px-5 py-2 font-medium">Exit</th><th className="px-5 py-2 text-right font-medium">Charge</th><th className="px-5 py-2 font-medium">Status</th></tr></thead>
                  <tbody className="divide-y divide-slate-100">
                    {data.recentSessions.map((r) => (
                      <tr key={r.id}>
                        <td className="px-5 py-2.5"><span className="font-mono font-semibold">{r.licensePlate ?? '—'}</span><span className="block text-xs text-slate-500">{VEHICLE_LABELS[r.vehicleCategory]} · {r.ticketNumber}</span></td>
                        <td className="px-5 py-2.5 text-slate-600">{r.location}</td>
                        <td className="whitespace-nowrap px-5 py-2.5 text-slate-600">{dateTime(r.entryTime)}</td>
                        <td className="whitespace-nowrap px-5 py-2.5 text-slate-600">{r.exitTime ? dateTime(r.exitTime) : '—'}</td>
                        <td className="px-5 py-2.5 text-right tabular-nums">{r.charge != null ? money(r.charge) : '—'}</td>
                        <td className="px-5 py-2.5"><StatusPill tone={r.status === 'ACTIVE' ? 'info' : 'success'}>{r.status === 'ACTIVE' ? 'Parked' : 'Exited'}</StatusPill></td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
            )}
          </Card>
        </div>
      )}

      {tab === 'people' && (
        <div className="grid gap-6 lg:grid-cols-2">
          <Card title="Facility administrators" actions={<Link to="/super-admin/admins" className="text-sm font-medium text-brand-700 hover:underline">Manage</Link>} bodyClassName="p-0">
            {data.admins.length === 0 ? <EmptyState title="No administrator assigned" /> : (
              <ul className="divide-y divide-slate-100">
                {data.admins.map((a) => (
                  <li key={a.id} className="flex items-center justify-between px-5 py-3 text-sm">
                    <span><span className="font-medium text-slate-900">{a.name}</span> <span className="text-slate-500">· {a.username}</span></span>
                    <StatusPill tone={a.active ? 'success' : 'neutral'}>{a.active ? 'Active' : 'Deactivated'}</StatusPill>
                  </li>
                ))}
              </ul>
            )}
          </Card>
          <Card title="Staff" subtitle="Managed by the facility's administrators" bodyClassName="p-0">
            {data.staff.length === 0 ? <EmptyState title="No staff accounts" /> : (
              <ul className="divide-y divide-slate-100">
                {data.staff.map((m) => (
                  <li key={m.id} className="flex items-center justify-between gap-2 px-5 py-3 text-sm">
                    <span><span className="font-medium text-slate-900">{m.name}</span> <span className="text-slate-500">· {m.role === 'STAFF_ENTRY' ? 'Entry' : 'Exit'}{m.shiftZone ? ` · ${m.shiftZone}` : ''}</span>
                      <span className="block text-xs text-slate-500">Last sign-in {m.lastLoginAt ? dateTime(m.lastLoginAt) : 'never'}</span></span>
                    <StatusPill tone={m.active ? 'success' : 'neutral'}>{m.active ? 'Active' : 'Inactive'}</StatusPill>
                  </li>
                ))}
              </ul>
            )}
          </Card>
        </div>
      )}

      {tab === 'pricing' && (
        <div className="grid gap-6 lg:grid-cols-2">
          <Card title="Pricing rules" bodyClassName="p-0">
            {data.pricing.length === 0 ? <EmptyState title="No pricing rules" /> : (
              <ul className="divide-y divide-slate-100">
                {data.pricing.map((r) => (
                  <li key={r.id} className="px-5 py-3 text-sm">
                    <div className="flex justify-between gap-2"><span className="font-medium text-slate-900">{VEHICLE_LABELS[r.vehicleCategory]}{r.electric ? ' · EV' : ''} · {r.area}</span><StatusPill tone={r.active ? 'success' : 'neutral'}>{r.active ? 'Active' : 'Inactive'}</StatusPill></div>
                    <p className="text-xs text-slate-500">{r.model.toLowerCase()} · base {money(r.baseRate)}{r.hourlyRate ? ` + ${money(r.hourlyRate)}/h` : ''} · {r.paymentTiming === 'PAY_AT_ENTRY' ? 'pay at entry' : 'pay at exit'}</p>
                  </li>
                ))}
              </ul>
            )}
          </Card>
          <div className="space-y-6">
            <Card title="Payment methods" subtitle="Bank details are masked in the platform view">
              <ul className="space-y-2 text-sm">
                {data.paymentMethods.map((m) => (
                  <li key={m.method} className="flex items-start justify-between gap-2">
                    <span><span className="font-medium text-slate-900">{m.label}</span>
                      {m.method === 'BANK_TRANSFER' && m.bankName && <span className="block text-xs text-slate-500">{m.accountHolderName} · {m.bankName} · {m.accountNumberMasked} · {m.ifscCode}</span>}
                      {m.upiId && <span className="block text-xs text-slate-500">UPI {m.upiId}</span>}</span>
                    <StatusPill tone={m.enabled ? 'success' : 'neutral'}>{m.enabled ? 'Enabled' : 'Off'}</StatusPill>
                  </li>
                ))}
              </ul>
            </Card>
            <Card title="Payments, last 30 days">
              <KeyValue label="Verified revenue" value={money(data.payments.netRevenue30d)} strong />
              <KeyValue label="Completed payments" value={count(data.payments.payments30d)} />
              {Object.entries(data.payments.byMethod30d).map(([method, amount]) => <KeyValue key={method} label={METHOD_LABELS[method as keyof typeof METHOD_LABELS] ?? method} value={money(amount)} />)}
              <KeyValue label="Awaiting verification" value={`${money(data.payments.pendingVerification)} (${data.payments.pendingCount})`} />
            </Card>
          </div>
        </div>
      )}

      {tab === 'activity' && (
        <Card title="Recent activity" subtitle="Facility operations and platform actions, newest first" bodyClassName="p-0">
          {data.activity.length === 0 ? <EmptyState title="No activity recorded" /> : (
            <ul className="divide-y divide-slate-100">
              {data.activity.map((item, index) => (
                <li key={index} className="px-5 py-2.5 text-sm">
                  <div className="flex flex-wrap items-center justify-between gap-2">
                    <span className="font-medium text-slate-900">{actionLabel(item.action)}</span>
                    <span className="text-xs text-slate-500">{dateTime(item.at)} · {item.actor ?? 'system'} · <StatusPill tone={item.source === 'PLATFORM' ? 'info' : 'neutral'}>{item.source.toLowerCase()}</StatusPill></span>
                  </div>
                  {item.details && <p className="mt-0.5 break-words text-xs text-slate-500">{item.details}</p>}
                </li>
              ))}
            </ul>
          )}
        </Card>
      )}

      <Dialog open={!!editing} wide title="Edit facility details" onClose={() => setEditing(null)}
        footer={<><Button variant="secondary" onClick={() => setEditing(null)}>Cancel</Button><Button loading={working} onClick={saveEdit}>Save changes</Button></>}>
        {dialogError && <Banner tone="danger" className="mb-4">{dialogError}</Banner>}
        {editing && <FacilityDetailsForm value={editing} onChange={setEditing} errors={editErrors} showErrors={editTouched} />}
      </Dialog>

      <Dialog open={!!statusAction} title={statusAction ? `${statusAction.label} ${s.name}?` : ''} description={statusAction?.description} onClose={() => setStatusAction(null)}
        footer={<><Button variant="secondary" onClick={() => setStatusAction(null)}>Cancel</Button>
          <Button variant={statusAction?.variant ?? 'primary'} loading={working} disabled={!!reasonRequired && reason.trim().length < 5} onClick={applyStatus}>{statusAction?.label}</Button></>}>
        {dialogError && <Banner tone="danger" className="mb-4">{dialogError}</Banner>}
        <Field label="Reason" required={!!reasonRequired} hint="Recorded in the platform audit log and shown on the facility.">
          {(fid) => <Textarea id={fid} rows={3} maxLength={500} value={reason} onChange={(e) => setReason(e.target.value)} placeholder={reasonRequired ? 'e.g. Licence renewal pending' : 'Optional'} />}
        </Field>
      </Dialog>
    </div>
  );
};
