import React, { useEffect, useState } from 'react';
import { platformApi } from '../../platform/api';
import type { PlatformSettings } from '../../platform/types';
import { getErrorMessage } from '../../api/client';
import { Banner, Button, Card, Field, Input, KeyValue, PageHeader, Skeleton, Toggle } from '../../components/ui';
import { dateTime } from '../../lib/format';

export const SettingsPage: React.FC = () => {
  const [settings, setSettings] = useState<PlatformSettings | null>(null);
  const [form, setForm] = useState({ invitationRegistrationEnabled: true, defaultInvitationExpiryHours: 72, maxInvitationUses: 1, supportEmail: '' });
  const [error, setError] = useState<string | null>(null);
  const [notice, setNotice] = useState<string | null>(null);
  const [saving, setSaving] = useState(false);

  const apply = (s: PlatformSettings) => {
    setSettings(s);
    setForm({ invitationRegistrationEnabled: s.invitationRegistrationEnabled, defaultInvitationExpiryHours: s.defaultInvitationExpiryHours, maxInvitationUses: s.maxInvitationUses, supportEmail: s.supportEmail ?? '' });
  };
  useEffect(() => { platformApi.settings().then(apply).catch((err) => setError(getErrorMessage(err))); }, []);

  const errors = {
    expiry: form.defaultInvitationExpiryHours < 1 || form.defaultInvitationExpiryHours > 720 || !Number.isInteger(form.defaultInvitationExpiryHours) ? 'Whole hours from 1 to 720' : null,
    uses: form.maxInvitationUses < 1 || form.maxInvitationUses > 1000 || !Number.isInteger(form.maxInvitationUses) ? 'A whole number from 1 to 1000' : null,
    email: form.supportEmail.trim() && !/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(form.supportEmail.trim()) ? 'Enter a valid email address' : null,
  };
  const invalid = Object.values(errors).some(Boolean);
  const dirty = !!settings && (form.invitationRegistrationEnabled !== settings.invitationRegistrationEnabled
    || form.defaultInvitationExpiryHours !== settings.defaultInvitationExpiryHours || form.maxInvitationUses !== settings.maxInvitationUses
    || form.supportEmail.trim() !== (settings.supportEmail ?? ''));

  const save = async () => {
    if (invalid) return;
    setSaving(true); setError(null);
    try {
      apply(await platformApi.updateSettings({ ...form, supportEmail: form.supportEmail.trim() || null }));
      setNotice('Settings saved.');
    } catch (err) { setError(getErrorMessage(err)); } finally { setSaving(false); }
  };

  return (
    <div className="space-y-6">
      <PageHeader title="Platform settings" subtitle="Rules that apply to every facility registration." />
      {notice && <Banner tone="success" onClose={() => setNotice(null)}>{notice}</Banner>}
      {error && <Banner tone="danger">{error}</Banner>}
      {!settings ? <Skeleton className="h-64" /> : (
        <div className="grid gap-6 lg:grid-cols-3">
          <Card title="Registration" className="lg:col-span-2"
            actions={<Button size="sm" disabled={!dirty || invalid} loading={saving} onClick={save}>Save changes</Button>}>
            <div className="space-y-5">
              <Toggle checked={form.invitationRegistrationEnabled} onChange={(v) => setForm({ ...form, invitationRegistrationEnabled: v })}
                label="Allow registration with invitation codes"
                description="When off, the public registration form refuses every invitation code. You can still register facilities yourself." />
              <div className="grid gap-4 sm:grid-cols-2">
                <Field label="Default invitation validity (hours)" required error={errors.expiry}>
                  {(id) => <Input id={id} type="number" min={1} max={720} value={form.defaultInvitationExpiryHours} onChange={(e) => setForm({ ...form, defaultInvitationExpiryHours: Number(e.target.value) })} />}
                </Field>
                <Field label="Maximum uses per invitation" required error={errors.uses}>
                  {(id) => <Input id={id} type="number" min={1} max={1000} value={form.maxInvitationUses} onChange={(e) => setForm({ ...form, maxInvitationUses: Number(e.target.value) })} />}
                </Field>
              </div>
              <Field label="Support email" hint="Shown to applicants after they submit a registration." error={errors.email}>
                {(id) => <Input id={id} type="email" maxLength={150} value={form.supportEmail} onChange={(e) => setForm({ ...form, supportEmail: e.target.value })} placeholder="support@example.com" />}
              </Field>
            </div>
          </Card>
          <Card title="Platform">
            <KeyValue label="Super Admin provisioned" value={settings.superAdminBootstrappedAt ? dateTime(settings.superAdminBootstrappedAt) : '—'} />
            <KeyValue label="Last changed" value={settings.updatedAt ? dateTime(settings.updatedAt) : '—'} />
            <p className="mt-3 text-xs text-slate-500">The Super Admin account is created once from server environment variables and cannot be re-created from here.</p>
          </Card>
        </div>
      )}
    </div>
  );
};
