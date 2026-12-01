import React, { useCallback, useEffect, useState } from 'react';
import { Check, Copy, KeyRound, Plus } from 'lucide-react';
import { platformApi } from '../../platform/api';
import type { Invitation, PageResponse, PlatformSettings } from '../../platform/types';
import { getErrorMessage } from '../../api/client';
import { Banner, Button, Card, Dialog, EmptyState, Field, Input, PageHeader, Skeleton, StatusPill, Toggle } from '../../components/ui';
import { dateTime } from '../../lib/format';

const STATUS_TONE = { ACTIVE: 'success', EXPIRED: 'neutral', REVOKED: 'danger', EXHAUSTED: 'neutral' } as const;
const STATUS_LABEL = { ACTIVE: 'Active', EXPIRED: 'Expired', REVOKED: 'Revoked', EXHAUSTED: 'Used up' } as const;

export const InvitationsPage: React.FC = () => {
  const [page, setPage] = useState(0);
  const [data, setData] = useState<PageResponse<Invitation> | null>(null);
  const [settings, setSettings] = useState<PlatformSettings | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [creating, setCreating] = useState(false);
  const [form, setForm] = useState({ intendedFor: '', expiresInHours: 72, maxUses: 1, requiresApproval: true });
  const [created, setCreated] = useState<Invitation | null>(null);
  const [revoking, setRevoking] = useState<Invitation | null>(null);
  const [copied, setCopied] = useState<string | null>(null);
  const [working, setWorking] = useState(false);
  const [dialogError, setDialogError] = useState<string | null>(null);

  const load = useCallback(() => {
    platformApi.invitations(page, 20).then((r) => { setData(r); setError(null); }).catch((err) => setError(getErrorMessage(err)));
  }, [page]);
  useEffect(() => { load(); }, [load]);
  useEffect(() => {
    platformApi.settings().then((s) => { setSettings(s); setForm((f) => ({ ...f, expiresInHours: s.defaultInvitationExpiryHours })); }).catch(() => undefined);
  }, []);

  const maxUses = settings?.maxInvitationUses ?? 1000;
  const formError = form.expiresInHours < 1 || form.expiresInHours > 720 ? 'Expiry must be 1–720 hours'
    : form.maxUses < 1 || form.maxUses > maxUses ? `Uses must be 1–${maxUses}` : null;

  const create = async () => {
    if (formError) return;
    setWorking(true);
    setDialogError(null);
    try {
      const invitation = await platformApi.createInvitation({ ...form, intendedFor: form.intendedFor.trim() || undefined });
      setCreated(invitation);
      setCreating(false);
      load();
    } catch (err) {
      setDialogError(getErrorMessage(err));
    } finally {
      setWorking(false);
    }
  };

  const revoke = async () => {
    if (!revoking) return;
    setWorking(true);
    try {
      await platformApi.revokeInvitation(revoking.id);
      setRevoking(null);
      load();
    } catch (err) {
      setDialogError(getErrorMessage(err));
    } finally {
      setWorking(false);
    }
  };

  const copy = (code: string) => {
    navigator.clipboard?.writeText(code).then(() => { setCopied(code); window.setTimeout(() => setCopied(null), 1500); }).catch(() => undefined);
  };

  return (
    <div className="space-y-6">
      <PageHeader title="Invitation codes" subtitle="Codes let a facility owner register through the public form."
        actions={<Button icon={<Plus className="h-4 w-4" />} onClick={() => { setCreating(true); setDialogError(null); }}>New invitation</Button>} />
      {settings && !settings.invitationRegistrationEnabled && <Banner tone="warning">Invitation registration is switched off in platform settings. Codes cannot be used until it is enabled.</Banner>}
      {error && <Banner tone="danger">{error}</Banner>}
      {created && (
        <Banner tone="success" title="Invitation created" onClose={() => setCreated(null)}>
          Share this code privately: <span className="font-mono font-semibold">{created.code}</span>
          <Button size="sm" variant="secondary" className="ml-2" icon={copied === created.code ? <Check className="h-4 w-4" /> : <Copy className="h-4 w-4" />} onClick={() => copy(created.code)}>{copied === created.code ? 'Copied' : 'Copy'}</Button>
          <span className="mt-1 block text-xs">Registrations with it {created.requiresApproval ? 'wait for your approval' : 'are activated immediately'}. Valid until {dateTime(created.expiresAt)}, {created.maxUses} use{created.maxUses === 1 ? '' : 's'}.</span>
        </Banner>
      )}
      <Card bodyClassName="p-0">
        {!data ? <div className="space-y-2 p-5"><Skeleton className="h-12" /><Skeleton className="h-12" /></div> : data.items.length === 0 ? (
          <EmptyState icon={<KeyRound className="h-6 w-6" />} title="No invitations yet" action={<Button onClick={() => setCreating(true)}>Create one</Button>} />
        ) : (
          <div className="overflow-x-auto">
            <table className="w-full text-sm">
              <thead className="bg-slate-50 text-left text-xs text-slate-500">
                <tr><th className="px-5 py-2.5 font-medium">Code</th><th className="px-5 py-2.5 font-medium">Intended for</th><th className="px-5 py-2.5 font-medium">Uses</th><th className="px-5 py-2.5 font-medium">Approval</th><th className="px-5 py-2.5 font-medium">Expires</th><th className="px-5 py-2.5 font-medium">Created</th><th className="px-5 py-2.5 font-medium">Status</th><th /></tr>
              </thead>
              <tbody className="divide-y divide-slate-100">
                {data.items.map((inv) => (
                  <tr key={inv.id}>
                    <td className="px-5 py-3">
                      {inv.status === 'ACTIVE' ? (
                        <button type="button" onClick={() => copy(inv.code)} className="inline-flex items-center gap-1.5 font-mono text-slate-900 hover:text-brand-700 cursor-pointer" title="Copy code">
                          {inv.code}{copied === inv.code ? <Check className="h-3.5 w-3.5 text-emerald-600" /> : <Copy className="h-3.5 w-3.5 text-slate-400" />}
                        </button>
                      ) : <span className="font-mono text-slate-400">{inv.code.slice(0, 8)}…</span>}
                    </td>
                    <td className="px-5 py-3 text-slate-600">{inv.intendedFor ?? '—'}</td>
                    <td className="px-5 py-3 tabular-nums text-slate-600">{inv.useCount} / {inv.maxUses}{inv.lastUsedBy && <span className="block text-xs text-slate-500">last by {inv.lastUsedBy}</span>}</td>
                    <td className="px-5 py-3 text-slate-600">{inv.requiresApproval ? 'Required' : 'Pre-approved'}</td>
                    <td className="whitespace-nowrap px-5 py-3 text-slate-600">{dateTime(inv.expiresAt)}</td>
                    <td className="whitespace-nowrap px-5 py-3 text-slate-600">{dateTime(inv.createdAt)}<span className="block text-xs text-slate-500">{inv.createdBy}</span></td>
                    <td className="px-5 py-3"><StatusPill tone={STATUS_TONE[inv.status]}>{STATUS_LABEL[inv.status]}</StatusPill></td>
                    <td className="px-5 py-3 text-right">{inv.status === 'ACTIVE' && <Button size="sm" variant="ghost" onClick={() => { setRevoking(inv); setDialogError(null); }}>Revoke</Button>}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )}
        {data && data.total > 20 && (
          <div className="flex justify-end gap-2 border-t border-slate-100 px-5 py-3">
            <Button size="sm" variant="secondary" disabled={page === 0} onClick={() => setPage(page - 1)}>Previous</Button>
            <Button size="sm" variant="secondary" disabled={(page + 1) * 20 >= data.total} onClick={() => setPage(page + 1)}>Next</Button>
          </div>
        )}
      </Card>

      <Dialog open={creating} title="New invitation code" onClose={() => setCreating(false)}
        footer={<><Button variant="secondary" onClick={() => setCreating(false)}>Cancel</Button><Button loading={working} disabled={!!formError} onClick={create}>Create code</Button></>}>
        <div className="space-y-4">
          {dialogError && <Banner tone="danger">{dialogError}</Banner>}
          <Field label="Intended facility or organisation" hint="Shown when you review the registration.">
            {(id) => <Input id={id} maxLength={150} value={form.intendedFor} onChange={(e) => setForm({ ...form, intendedFor: e.target.value })} placeholder="e.g. Orion Mall, Pune" />}
          </Field>
          <div className="grid gap-4 sm:grid-cols-2">
            <Field label="Valid for (hours)" required error={form.expiresInHours < 1 || form.expiresInHours > 720 ? '1–720 hours' : null}>
              {(id) => <Input id={id} type="number" min={1} max={720} value={form.expiresInHours} onChange={(e) => setForm({ ...form, expiresInHours: Number(e.target.value) })} />}
            </Field>
            <Field label="Maximum uses" required error={form.maxUses < 1 || form.maxUses > maxUses ? `1–${maxUses}` : null} hint="1 = single-use">
              {(id) => <Input id={id} type="number" min={1} max={maxUses} value={form.maxUses} onChange={(e) => setForm({ ...form, maxUses: Number(e.target.value) })} />}
            </Field>
          </div>
          <Toggle checked={form.requiresApproval} onChange={(v) => setForm({ ...form, requiresApproval: v })} label="Require my approval"
            description={form.requiresApproval ? 'Registrations wait in the Registrations queue.' : 'Registrations are activated immediately — use only for vetted recipients.'} />
        </div>
      </Dialog>

      <Dialog open={!!revoking} title="Revoke this invitation?" description="Nobody will be able to register with it. Registrations already submitted are not affected." onClose={() => setRevoking(null)}
        footer={<><Button variant="secondary" onClick={() => setRevoking(null)}>Cancel</Button><Button variant="danger" loading={working} onClick={revoke}>Revoke</Button></>}>
        {dialogError && <Banner tone="danger">{dialogError}</Banner>}
        <p className="text-sm text-slate-600">Code <span className="font-mono">{revoking?.code}</span>{revoking?.intendedFor ? ` for ${revoking.intendedFor}` : ''}.</p>
      </Dialog>
    </div>
  );
};
