import React, { useCallback, useEffect, useRef, useState } from 'react';
import {
  AlertTriangle,
  CheckCircle2,
  Clock,
  Hourglass,
  LogOut,
  Printer,
  RotateCcw,
  ScanLine,
  Search,
  ShieldCheck,
  Undo2,
  XCircle,
  Zap,
} from 'lucide-react';
import { useAuth } from '../../context/AuthContext';
import { exitApi } from '../../api/exitApi';
import { paymentApi } from '../../api/paymentApi';
import { getErrorMessage } from '../../api/client';
import type { ActiveSessionResponse, AvailablePaymentMethod, ExitResponse, PaymentMethod, PaymentResponse } from '../../types';
import { Navbar } from '../../components/common/Navbar';
import { PaymentMethodPicker, referenceError } from '../../components/payment/PaymentMethodPicker';
import { Banner, Button, Card, Dialog, EmptyState, Field, Input, KeyValue, PageHeader, StatusPill, Textarea } from '../../components/ui';
import { METHOD_LABELS, VEHICLE_LABELS, dateOnly, dateTime, duration, money, timeOnly } from '../../lib/format';

/** Minutes since entry, ticking with the server clock offset so staff see the same duration the server bills. */
function useLiveMinutes(session: ActiveSessionResponse | null) {
  const [now, setNow] = useState(Date.now());
  useEffect(() => {
    const timer = window.setInterval(() => setNow(Date.now()), 15000);
    return () => window.clearInterval(timer);
  }, []);
  if (!session) return 0;
  const offset = new Date(session.serverTime).getTime() - Date.now();
  return Math.max(0, Math.floor((now + offset - new Date(session.entryTime).getTime()) / 60000));
}

export const ExitStaffDashboard: React.FC = () => {
  const { user, facility } = useAuth();
  const isAdmin = user?.role === 'ADMIN';
  const searchRef = useRef<HTMLInputElement>(null);

  const [query, setQuery] = useState('');
  const [session, setSession] = useState<ActiveSessionResponse | null>(null);
  const [methods, setMethods] = useState<AvailablePaymentMethod[]>([]);
  const [method, setMethod] = useState<PaymentMethod | null>(null);
  const [reference, setReference] = useState('');
  const [referenceTouched, setReferenceTouched] = useState(false);
  const [pending, setPending] = useState<PaymentResponse[]>([]);
  const [receipt, setReceipt] = useState<{ exit: ExitResponse; session: ActiveSessionResponse } | null>(null);

  const [searching, setSearching] = useState(false);
  const [working, setWorking] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [notice, setNotice] = useState<string | null>(null);
  const [rejecting, setRejecting] = useState<PaymentResponse | null>(null);
  const [rejectReason, setRejectReason] = useState('');
  const [overrideOpen, setOverrideOpen] = useState(false);
  const [overrideReason, setOverrideReason] = useState('');

  const minutes = useLiveMinutes(session);

  const loadPending = useCallback(() => {
    paymentApi.pending().then(setPending).catch(() => setPending([]));
  }, []);

  useEffect(() => {
    paymentApi.available().then((list) => {
      setMethods(list);
      setMethod((current) => current ?? list.find((m) => !m.requiresVerification)?.method ?? list[0]?.method ?? null);
    }).catch(() => setMethods([]));
    loadPending();
  }, [loadPending]);

  const lookup = useCallback(async (value: string) => {
    const text = value.trim();
    if (!text) {
      setError('Enter or scan a ticket number or registration number.');
      return;
    }
    setSearching(true);
    setError(null);
    setNotice(null);
    setReceipt(null);
    try {
      setSession(await exitApi.lookup(text));
      setReference('');
      setReferenceTouched(false);
    } catch (err) {
      setSession(null);
      setError(getErrorMessage(err));
    } finally {
      setSearching(false);
    }
  }, []);

  const refreshSession = useCallback(async () => {
    if (!session) return;
    try {
      setSession(await exitApi.lookup(session.ticketNumber));
    } catch (err) {
      setError(getErrorMessage(err));
    }
  }, [session]);

  // Keep the quote current while the vehicle is at the barrier.
  useEffect(() => {
    if (!session) return;
    const timer = window.setInterval(refreshSession, 60000);
    return () => window.clearInterval(timer);
  }, [session, refreshSession]);

  const reset = () => {
    setSession(null);
    setReceipt(null);
    setQuery('');
    setError(null);
    setNotice(null);
    loadPending();
    window.setTimeout(() => searchRef.current?.focus(), 50);
  };

  const run = async (action: () => Promise<void>) => {
    setWorking(true);
    setError(null);
    setNotice(null);
    try {
      await action();
    } catch (err) {
      setError(getErrorMessage(err));
      await refreshSession();
    } finally {
      setWorking(false);
    }
  };

  const selected = methods.find((m) => m.method === method) ?? null;
  const pendingForSession = session?.payments.filter((p) => p.paymentStatus === 'PENDING') ?? [];
  const hasPending = pendingForSession.length > 0;
  const balance = session?.balanceDue ?? 0;
  const refund = session?.refundDue ?? 0;
  const refProblem = selected?.requiresVerification ? referenceError(reference) : null;

  const collectAndExit = () =>
    run(async () => {
      if (!session || !method) return;
      if (selected?.requiresVerification) {
        setReferenceTouched(true);
        if (refProblem) return;
        await paymentApi.record({ sessionId: session.sessionId, paymentMethod: method, transactionReference: reference.trim() });
        setNotice('Bank transfer recorded. Confirm it once the amount shows in the account, then complete the exit.');
        await refreshSession();
        loadPending();
        return;
      }
      const exit = await exitApi.completeExit(session.sessionId, { paymentMethod: method });
      setReceipt({ exit, session: { ...session, paymentMethod: method } });
    });

  const completeExit = () =>
    run(async () => {
      if (!session) return;
      const exit = await exitApi.completeExit(session.sessionId, {});
      setReceipt({ exit, session });
    });

  const verify = (payment: PaymentResponse, approved: boolean, note?: string) =>
    run(async () => {
      await paymentApi.verify(payment.id, approved, note);
      setNotice(approved ? `Transfer ${payment.transactionReference} confirmed.` : `Transfer ${payment.transactionReference} rejected.`);
      setRejecting(null);
      setRejectReason('');
      loadPending();
      if (session && payment.sessionId === session.sessionId) await refreshSession();
    });

  const override = () =>
    run(async () => {
      if (!session) return;
      const exit = await exitApi.overrideExit(session.sessionId, overrideReason.trim());
      setOverrideOpen(false);
      setOverrideReason('');
      setReceipt({ exit, session });
    });

  const statusPill = () => {
    if (!session) return null;
    if (hasPending) return <StatusPill tone="warning" icon={<Hourglass className="h-3 w-3" aria-hidden />}>Transfer awaiting verification</StatusPill>;
    if (refund > 0) return <StatusPill tone="info" icon={<Undo2 className="h-3 w-3" aria-hidden />}>Refund due</StatusPill>;
    if (session.exitAllowed) return <StatusPill tone="success" icon={<CheckCircle2 className="h-3 w-3" aria-hidden />}>Paid — ready to exit</StatusPill>;
    return <StatusPill tone="danger" icon={<AlertTriangle className="h-3 w-3" aria-hidden />}>Payment due</StatusPill>;
  };

  return (
    <div className="flex min-h-screen flex-col bg-slate-50">
      <Navbar />
      <main className="mx-auto w-full max-w-7xl flex-1 space-y-6 px-4 py-6 sm:px-6 lg:px-8">
        <PageHeader
          icon={<LogOut className="h-5 w-5" />}
          title="Exit gate"
          subtitle="Find the vehicle, settle the fee and release the space."
          actions={(session || receipt) && <Button variant="secondary" icon={<RotateCcw className="h-4 w-4" />} onClick={reset}>Next vehicle</Button>}
        />

        {isAdmin && (
          <Banner tone="info" title="Administrator view">
            Look up vehicles, verify bank transfers and authorise exits with an unpaid balance. Routine exits are completed by exit staff.
          </Banner>
        )}
        {error && <Banner tone="danger" onClose={() => setError(null)}>{error}</Banner>}
        {notice && <Banner tone="success" onClose={() => setNotice(null)}>{notice}</Banner>}

        {receipt ? (
          <ExitReceipt facilityName={facility?.name} operator={user?.username} exit={receipt.exit} session={receipt.session} onNext={reset} />
        ) : (
          <div className="grid grid-cols-1 gap-6 lg:grid-cols-12">
            <div className="space-y-6 lg:col-span-8">
              <Card>
                <form
                  onSubmit={(event) => {
                    event.preventDefault();
                    lookup(query);
                  }}
                  className="flex flex-col gap-3 sm:flex-row"
                >
                  <div className="relative flex-1">
                    <ScanLine className="pointer-events-none absolute left-3 top-1/2 h-5 w-5 -translate-y-1/2 text-slate-400" aria-hidden />
                    <label htmlFor="exit-search" className="sr-only">Ticket or registration number</label>
                    <Input
                      id="exit-search"
                      ref={searchRef}
                      autoFocus
                      autoComplete="off"
                      spellCheck={false}
                      value={query}
                      onChange={(event) => setQuery(event.target.value.toUpperCase())}
                      placeholder="Scan ticket or type registration number"
                      className="h-14 pl-11 font-mono text-lg font-semibold uppercase tracking-wide placeholder:font-sans placeholder:text-base placeholder:font-normal placeholder:normal-case placeholder:tracking-normal"
                    />
                  </div>
                  <Button type="submit" size="lg" loading={searching} icon={<Search className="h-5 w-5" />} className="h-14">
                    Find vehicle
                  </Button>
                </form>
                <p className="mt-2 text-xs text-slate-500">Lost ticket? Search by registration number — any spacing or hyphens work.</p>
              </Card>

              {!session ? (
                <Card>
                  <EmptyState icon={<Search className="h-6 w-6" />} title="No vehicle selected">
                    Scan the customer's ticket or enter the registration number to see the parking duration and fee.
                  </EmptyState>
                </Card>
              ) : (
                <Card
                  title={
                    <span className="flex flex-wrap items-center gap-3">
                      <span className="font-mono text-xl tracking-wide">{session.licensePlate ?? 'Unregistered'}</span>
                      {statusPill()}
                    </span>
                  }
                  subtitle={
                    <span>
                      Ticket <span className="font-mono">{session.ticketNumber}</span> · {VEHICLE_LABELS[session.vehicleCategory]}
                      {session.electric && <Zap className="ml-1 inline h-3 w-3 text-amber-500" aria-label="EV" />} ·{' '}
                      {session.slotNumber ? `${session.areaName} · ${session.slotNumber}` : session.areaName}
                    </span>
                  }
                >
                  <div className="grid grid-cols-1 gap-6 md:grid-cols-2">
                    <div>
                      <div className="grid grid-cols-2 gap-3">
                        <div className="rounded-xl bg-slate-50 p-3">
                          <p className="text-xs text-slate-500">Entered</p>
                          <p className="text-lg font-semibold text-slate-900">{timeOnly(session.entryTime)}</p>
                          <p className="text-xs text-slate-500">{dateOnly(session.entryTime)}</p>
                        </div>
                        <div className="rounded-xl bg-slate-50 p-3">
                          <p className="text-xs text-slate-500">Parked for</p>
                          <p className="flex items-center gap-1.5 text-lg font-semibold text-slate-900">
                            <Clock className="h-4 w-4 text-slate-400" aria-hidden /> {duration(minutes)}
                          </p>
                          <p className="text-xs text-slate-500">Measured by server</p>
                        </div>
                      </div>
                      <p className="mt-3 text-xs text-slate-500">Tariff: {session.tariff}</p>
                      {session.payments.length > 0 && (
                        <div className="mt-4">
                          <p className="mb-1 text-xs font-semibold text-slate-700">Payments</p>
                          <ul className="divide-y divide-slate-100 text-sm">
                            {session.payments.map((payment) => (
                              <li key={payment.id} className="flex items-center justify-between gap-2 py-1.5">
                                <span className="text-slate-600">
                                  {METHOD_LABELS[payment.paymentMethod]}
                                  {payment.transactionReference && <span className="ml-1 font-mono text-xs">{payment.transactionReference}</span>}
                                </span>
                                <span className="flex items-center gap-2">
                                  <span className="font-medium tabular-nums">{money(payment.amount)}</span>
                                  <StatusPill tone={payment.paymentStatus === 'COMPLETED' ? 'success' : payment.paymentStatus === 'PENDING' ? 'warning' : payment.paymentStatus === 'REFUNDED' ? 'info' : 'danger'}>
                                    {payment.paymentStatus.toLowerCase()}
                                  </StatusPill>
                                </span>
                              </li>
                            ))}
                          </ul>
                        </div>
                      )}
                    </div>

                    <div className="rounded-xl border border-slate-200 p-4">
                      <KeyValue label="Parking charge" value={money(session.calculatedCharge)} />
                      <KeyValue label="Paid" value={money(session.paidAmount)} />
                      {session.pendingAmount > 0 && <KeyValue label="Awaiting verification" value={money(session.pendingAmount)} />}
                      <div className="mt-2 border-t border-slate-200 pt-3">
                        {refund > 0 ? (
                          <>
                            <p className="text-xs font-medium text-sky-700">Refund to customer</p>
                            <p className="text-3xl font-semibold tabular-nums text-sky-700">{money(refund)}</p>
                          </>
                        ) : (
                          <>
                            <p className="text-xs font-medium text-slate-500">{session.outstandingAmount > 0 ? 'Amount due' : 'Balance'}</p>
                            <p className={`text-3xl font-semibold tabular-nums ${session.outstandingAmount > 0 ? 'text-slate-900' : 'text-emerald-700'}`}>
                              {money(session.outstandingAmount)}
                            </p>
                          </>
                        )}
                      </div>
                    </div>
                  </div>

                  <div className="mt-6 border-t border-slate-100 pt-5">
                    {hasPending ? (
                      <div className="space-y-3">
                        {pendingForSession.map((payment) => (
                          <Banner key={payment.id} tone="warning" title={`Bank transfer ${money(payment.amount)} · ref ${payment.transactionReference}`}>
                            Check the facility's bank account for this credit before releasing the vehicle.
                            <div className="mt-3 flex flex-wrap gap-2">
                              <Button size="sm" variant="success" loading={working} icon={<ShieldCheck className="h-4 w-4" />} onClick={() => verify(payment, true)}>
                                Received — confirm
                              </Button>
                              <Button size="sm" variant="secondary" disabled={working} icon={<XCircle className="h-4 w-4" />} onClick={() => setRejecting(payment)}>
                                Not received
                              </Button>
                            </div>
                          </Banner>
                        ))}
                      </div>
                    ) : refund > 0 ? (
                      !isAdmin && (
                        <Button size="lg" block loading={working} icon={<Undo2 className="h-5 w-5" />} onClick={completeExit}>
                          Return {money(refund)} & complete exit
                        </Button>
                      )
                    ) : balance > 0 ? (
                      <div className="space-y-4">
                        {!isAdmin && (
                          <>
                            <p className="text-sm font-semibold text-slate-900">Collect {money(balance)}</p>
                            {methods.length === 0 ? (
                              <Banner tone="warning">No payment methods are enabled. Ask an administrator to enable one.</Banner>
                            ) : (
                              <PaymentMethodPicker
                                methods={methods}
                                value={method}
                                onChange={setMethod}
                                reference={reference}
                                onReferenceChange={setReference}
                                referenceError={referenceTouched ? refProblem : null}
                                disabled={working}
                              />
                            )}
                            <Button size="lg" block loading={working} disabled={!method} icon={<CheckCircle2 className="h-5 w-5" />} onClick={collectAndExit}>
                              {selected?.requiresVerification ? `Record transfer of ${money(balance)}` : `Collect ${money(balance)} & release vehicle`}
                            </Button>
                          </>
                        )}
                        {isAdmin && (
                          <Button variant="warning" block icon={<ShieldCheck className="h-4 w-4" />} onClick={() => setOverrideOpen(true)}>
                            Authorise exit without full payment
                          </Button>
                        )}
                      </div>
                    ) : (
                      !isAdmin && (
                        <Button size="lg" variant="success" block loading={working} icon={<LogOut className="h-5 w-5" />} onClick={completeExit}>
                          Complete exit & release space
                        </Button>
                      )
                    )}
                    {isAdmin && hasPending && (
                      <Button variant="ghost" className="mt-3" onClick={() => setOverrideOpen(true)}>Authorise exit without waiting</Button>
                    )}
                  </div>
                </Card>
              )}
            </div>

            <aside className="space-y-6 lg:col-span-4">
              <Card title="Transfers to verify" subtitle="Bank transfers recorded but not yet confirmed" bodyClassName="p-0">
                {pending.length === 0 ? (
                  <p className="px-5 py-6 text-sm text-slate-500">Nothing waiting.</p>
                ) : (
                  <ul className="divide-y divide-slate-100">
                    {pending.map((payment) => (
                      <li key={payment.id} className="px-5 py-3">
                        <div className="flex items-center justify-between gap-2 text-sm">
                          <button type="button" className="font-mono font-semibold text-brand-700 hover:underline cursor-pointer" onClick={() => { setQuery(payment.ticketNumber ?? ''); lookup(payment.ticketNumber ?? ''); }}>
                            {payment.licensePlate ?? payment.ticketNumber}
                          </button>
                          <span className="font-semibold tabular-nums">{money(payment.amount)}</span>
                        </div>
                        <p className="text-xs text-slate-500">Ref {payment.transactionReference} · {dateTime(payment.paymentTime)}</p>
                        <div className="mt-2 flex gap-2">
                          <Button size="sm" variant="secondary" disabled={working} onClick={() => verify(payment, true)}>Confirm</Button>
                          <Button size="sm" variant="ghost" disabled={working} onClick={() => setRejecting(payment)}>Reject</Button>
                        </div>
                      </li>
                    ))}
                  </ul>
                )}
              </Card>
            </aside>
          </div>
        )}
      </main>

      <Dialog
        open={!!rejecting}
        title="Reject bank transfer"
        description="The customer will need to pay again with another method."
        onClose={() => setRejecting(null)}
        footer={
          <>
            <Button variant="secondary" onClick={() => setRejecting(null)}>Cancel</Button>
            <Button variant="danger" loading={working} disabled={rejectReason.trim().length < 3} onClick={() => rejecting && verify(rejecting, false, rejectReason.trim())}>
              Reject transfer
            </Button>
          </>
        }
      >
        <Field label="Reason" required hint="Recorded in the audit log.">
          {(id) => <Textarea id={id} rows={3} value={rejectReason} onChange={(e) => setRejectReason(e.target.value)} placeholder="e.g. No matching credit in the bank statement" />}
        </Field>
      </Dialog>

      <Dialog
        open={overrideOpen}
        title="Authorise exit with unpaid balance"
        description={session ? `${money(session.outstandingAmount)} will be written off for ${session.licensePlate}.` : undefined}
        onClose={() => setOverrideOpen(false)}
        footer={
          <>
            <Button variant="secondary" onClick={() => setOverrideOpen(false)}>Cancel</Button>
            <Button variant="warning" loading={working} disabled={overrideReason.trim().length < 10} onClick={override}>
              Authorise exit
            </Button>
          </>
        }
      >
        <Field label="Reason" required hint="At least 10 characters. Your name, the amount and this reason are recorded in the audit log.">
          {(id) => <Textarea id={id} rows={3} value={overrideReason} onChange={(e) => setOverrideReason(e.target.value)} placeholder="e.g. Ambulance on duty — fee waived by duty manager" />}
        </Field>
      </Dialog>
    </div>
  );
};

const ExitReceipt: React.FC<{
  facilityName?: string;
  operator?: string;
  exit: ExitResponse;
  session: ActiveSessionResponse;
  onNext: () => void;
}> = ({ facilityName, operator, exit, session, onNext }) => (
  <div className="mx-auto w-full max-w-md">
    <div id="printable-ticket" className="overflow-hidden rounded-2xl border border-slate-200 bg-white shadow-lg">
      <div className={`px-6 py-5 text-white ${exit.overridden ? 'bg-amber-600' : 'bg-emerald-600'}`}>
        <p className="flex items-center gap-1.5 text-sm font-medium">
          <CheckCircle2 className="h-4 w-4" aria-hidden /> {exit.overridden ? 'Exit authorised by administrator' : 'Exit complete — space released'}
        </p>
        <p className="mt-1 text-lg font-semibold">{facilityName ?? 'ParkAssist'}</p>
      </div>
      <div className="px-6 py-5">
        <p className="font-mono text-xl font-semibold tracking-wide text-slate-900">{exit.licensePlate}</p>
        <p className="text-sm text-slate-500">Ticket <span className="font-mono">{exit.ticketNumber}</span></p>
        <div className="mt-4 divide-y divide-slate-100">
          <KeyValue label="Entry" value={dateTime(exit.entryTime)} />
          <KeyValue label="Exit" value={dateTime(exit.exitTime)} />
          <KeyValue label="Duration" value={duration(exit.durationMinutes)} />
          <KeyValue label="Parking charge" value={money(exit.totalActualCharge)} />
          <KeyValue label="Paid" value={money(exit.amountPaid)} strong />
          {exit.refundAmount > 0 && <KeyValue label="Refunded" value={money(exit.refundAmount)} />}
          {exit.waivedAmount > 0 && <KeyValue label="Waived" value={money(exit.waivedAmount)} />}
          {session.paymentMethod && <KeyValue label="Method" value={METHOD_LABELS[session.paymentMethod]} />}
          {operator && <KeyValue label="Operator" value={operator} />}
        </div>
        <p className="mt-4 text-center text-xs text-slate-400">Thank you — drive safely.</p>
      </div>
    </div>
    <div className="mt-4 grid grid-cols-2 gap-3 no-print">
      <Button variant="secondary" icon={<Printer className="h-4 w-4" />} onClick={() => window.print()}>Print receipt</Button>
      <Button icon={<RotateCcw className="h-4 w-4" />} onClick={onNext} autoFocus>Next vehicle</Button>
    </div>
  </div>
);
