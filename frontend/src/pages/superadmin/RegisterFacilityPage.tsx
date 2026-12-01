import React, { useEffect, useMemo, useState } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import { ArrowLeft, Building2 } from 'lucide-react';
import { platformApi } from '../../platform/api';
import type { FacilityAdmin, FacilityDetailsInput, NewAdminAccount } from '../../platform/types';
import { getErrorMessage } from '../../api/client';
import { Banner, Button, Card, Field, Input, PageHeader, Segmented } from '../../components/ui';
import { FacilityDetailsForm, emptyFacility, normaliseFacility, validateFacility } from './FacilityDetailsForm';

export const validateAccount = (a: NewAdminAccount, confirm: string): Record<string, string> => {
  const e: Record<string, string> = {};
  if (!a.name.trim()) e.adminName = 'Full name is required';
  if (!/^[A-Za-z0-9._-]{3,100}$/.test(a.username)) e.username = '3-100 letters, digits, dots, hyphens or underscores';
  if (a.password.length < 8 || !/[A-Za-z]/.test(a.password) || !/\d/.test(a.password)) e.password = 'At least 8 characters with letters and digits';
  if (confirm !== a.password) e.confirm = 'Passwords do not match';
  return e;
};

export const RegisterFacilityPage: React.FC = () => {
  const navigate = useNavigate();
  const [facility, setFacility] = useState<FacilityDetailsInput>(emptyFacility);
  const [mode, setMode] = useState<'NEW' | 'EXISTING'>('NEW');
  const [account, setAccount] = useState<NewAdminAccount>({ name: '', username: '', password: '' });
  const [confirm, setConfirm] = useState('');
  const [admins, setAdmins] = useState<FacilityAdmin[]>([]);
  const [selectedAdmins, setSelectedAdmins] = useState<string[]>([]);
  const [touched, setTouched] = useState(false);
  const [saving, setSaving] = useState(false);
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    platformApi.admins({ active: true, page: 0, size: 100 }).then((r) => setAdmins(r.items)).catch(() => setAdmins([]));
  }, []);

  const errors = useMemo(() => {
    const e = validateFacility(facility);
    if (mode === 'NEW') Object.assign(e, validateAccount(account, confirm));
    else if (selectedAdmins.length === 0) e.existing = 'Choose at least one administrator';
    return e;
  }, [facility, mode, account, confirm, selectedAdmins]);
  const show = (key: string) => (touched ? errors[key] : undefined);

  const submit = async (event: React.FormEvent) => {
    event.preventDefault();
    setTouched(true);
    if (Object.keys(errors).length) return;
    setSaving(true);
    setError(null);
    try {
      const created = await platformApi.registerFacility(normaliseFacility(facility), mode === 'NEW' ? { ...account, username: account.username.trim(), name: account.name.trim() } : null,
        mode === 'EXISTING' ? selectedAdmins : []);
      navigate(`/super-admin/facilities/${created.summary.id}`, { state: { notice: `${created.summary.name} registered and active.` } });
    } catch (err) {
      setError(getErrorMessage(err));
      window.scrollTo({ top: 0, behavior: 'smooth' });
    } finally {
      setSaving(false);
    }
  };

  return (
    <form onSubmit={submit} className="space-y-6" noValidate>
      <Link to="/super-admin/facilities" className="inline-flex items-center gap-1 text-sm text-slate-500 hover:text-slate-900"><ArrowLeft className="h-4 w-4" aria-hidden /> Facilities</Link>
      <PageHeader icon={<Building2 className="h-5 w-5" />} title="Register a facility" subtitle="Registered directly by you, the facility is active immediately." />
      {error && <Banner tone="danger" onClose={() => setError(null)}>{error}</Banner>}
      <Card title="Facility details">
        <FacilityDetailsForm value={facility} onChange={setFacility} errors={errors} showErrors={touched} />
      </Card>
      <Card title="Facility administrator" subtitle="The person who will manage this facility.">
        <div className="space-y-4">
          <Segmented ariaLabel="Administrator" value={mode} onChange={setMode} options={[{ value: 'NEW', label: 'Create new account' }, { value: 'EXISTING', label: 'Assign existing admins' }]} />
          {mode === 'NEW' ? (
            <div className="grid gap-4 sm:grid-cols-2">
              <Field label="Full name" required error={show('adminName')}>
                {(id) => <Input id={id} maxLength={150} value={account.name} onChange={(e) => setAccount({ ...account, name: e.target.value })} invalid={!!show('adminName')} />}
              </Field>
              <Field label="Username" required error={show('username')}>
                {(id) => <Input id={id} maxLength={100} autoComplete="off" value={account.username} onChange={(e) => setAccount({ ...account, username: e.target.value })} invalid={!!show('username')} />}
              </Field>
              <Field label="Temporary password" required error={show('password')} hint="Share it securely; they can change it after signing in.">
                {(id) => <Input id={id} type="password" autoComplete="new-password" value={account.password} onChange={(e) => setAccount({ ...account, password: e.target.value })} invalid={!!show('password')} />}
              </Field>
              <Field label="Confirm password" required error={show('confirm')}>
                {(id) => <Input id={id} type="password" autoComplete="new-password" value={confirm} onChange={(e) => setConfirm(e.target.value)} invalid={!!show('confirm')} />}
              </Field>
            </div>
          ) : admins.length === 0 ? (
            <Banner tone="info">There are no active facility administrators yet. Create a new account instead.</Banner>
          ) : (
            <div>
              {show('existing') && <p className="mb-2 text-xs font-medium text-rose-600">{show('existing')}</p>}
              <ul className="max-h-72 divide-y divide-slate-100 overflow-y-auto rounded-xl border border-slate-200">
                {admins.map((a) => (
                  <li key={a.id}>
                    <label className="flex cursor-pointer items-center gap-3 px-4 py-2.5 hover:bg-slate-50">
                      <input type="checkbox" className="h-4 w-4 rounded border-slate-300" checked={selectedAdmins.includes(a.id)}
                        onChange={(e) => setSelectedAdmins(e.target.checked ? [...selectedAdmins, a.id] : selectedAdmins.filter((x) => x !== a.id))} />
                      <span className="text-sm"><span className="font-medium text-slate-900">{a.name}</span> <span className="text-slate-500">· {a.username} · {a.facilities.length} facilit{a.facilities.length === 1 ? 'y' : 'ies'}</span></span>
                    </label>
                  </li>
                ))}
              </ul>
            </div>
          )}
        </div>
      </Card>
      <div className="flex justify-end gap-2">
        <Button variant="secondary" onClick={() => navigate('/super-admin/facilities')}>Cancel</Button>
        <Button type="submit" loading={saving}>Register facility</Button>
      </div>
    </form>
  );
};
