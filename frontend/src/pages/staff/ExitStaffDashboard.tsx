import React, { useState } from 'react';
import { useAuth } from '../../context/AuthContext';
import { useLanguage } from '../../context/LanguageContext';
import { exitApi } from '../../api/exitApi';
import { getErrorMessage } from '../../api/client';
import type {
  ActiveSessionResponse,
  PaymentMethod,
  ExitResponse,
} from '../../types';
import { Navbar } from '../../components/common/Navbar';
import { Alert } from '../../components/common/Alert';
import {
  ArrowRightLeft,
  Search,
  Clock,
  CheckCircle2,
  Receipt,
  RotateCcw,
  CreditCard,
  QrCode,
  Banknote,
  Printer,
  ShieldCheck,
  AlertTriangle,
} from 'lucide-react';

export const ExitStaffDashboard: React.FC = () => {
  const { user, facility } = useAuth();
  const { t } = useLanguage();

  // Search input
  const [ticketQuery, setTicketQuery] = useState('');
  const [plateQuery, setPlateQuery] = useState('');
  const [searchMode, setSearchMode] = useState<'TICKET' | 'PLATE'>('TICKET');

  // Loaded Session
  const [session, setSession] = useState<ActiveSessionResponse | null>(null);

  // Payment state
  const [paymentMethod, setPaymentMethod] = useState<PaymentMethod>('UPI');

  // Exit completed result
  const [exitResult, setExitResult] = useState<ExitResponse | null>(null);

  // Statuses
  const [loading, setLoading] = useState(false);
  const [processingExit, setProcessingExit] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [success, setSuccess] = useState<string | null>(null);

  const handleSearch = async (e: React.FormEvent) => {
    e.preventDefault();
    setError(null);
    setSuccess(null);
    setExitResult(null);
    setSession(null);

    const query = searchMode === 'TICKET' ? ticketQuery.trim() : plateQuery.trim();
    if (!query) {
      setError(searchMode === 'TICKET' ? 'Please enter a ticket number.' : 'Please enter a license plate.');
      return;
    }

    setLoading(true);

    try {
      let activeSession: ActiveSessionResponse;
      if (searchMode === 'TICKET') {
        activeSession = await exitApi.getTicket(query);
      } else {
        activeSession = await exitApi.searchByLicensePlate(query);
      }
      setSession(activeSession);
    } catch (err) {
      setError(getErrorMessage(err));
    } finally {
      setLoading(false);
    }
  };

  const isPayAtEntry = session?.paymentTiming === 'PAY_AT_ENTRY';
  const hasOvertimeBalance = isPayAtEntry && (session?.balanceDue != null && session.balanceDue > 0);
  const hasRefundDue = isPayAtEntry && (session?.refundDue != null && session.refundDue > 0);
  const isPrepaidMatched = isPayAtEntry && !hasOvertimeBalance && !hasRefundDue && ((session?.paidAmount != null && session.paidAmount > 0) || session?.paymentStatus === 'COMPLETED');
  const isAlreadyPaid = isPrepaidMatched;

  const handleCompleteExit = async () => {
    if (!session) return;

    setError(null);
    setSuccess(null);
    setProcessingExit(true);

    try {
      let res: ExitResponse;
      if (isPayAtEntry) {
        if (hasOvertimeBalance) {
          // Additional payment required for overtime
          res = await exitApi.completeExit(session.sessionId, {
            paymentId: null,
            paymentMethod: paymentMethod,
          });
        } else if (hasRefundDue) {
          // Refund due: no payment method required, backend records refund
          res = await exitApi.completeExit(session.sessionId, {
            paymentId: null,
            paymentMethod: null,
          });
        } else if (isPrepaidMatched) {
          // Exact match: releases space
          res = await exitApi.completeExit(session.sessionId, {
            paymentId: session.paymentId || undefined,
            paymentMethod: null,
          });
        } else {
          // Pay at entry required, but was not recorded at entry gate: collect here
          const paymentRes = await exitApi.recordPayment({
            sessionId: session.sessionId,
            paymentMethod: paymentMethod,
          });
          res = await exitApi.completeExit(session.sessionId, {
            paymentId: paymentRes.id,
            paymentMethod: null,
          });
        }
      } else {
        // Standard Pay at Exit
        res = await exitApi.completeExit(session.sessionId, {
          paymentId: null,
          paymentMethod: paymentMethod,
        });
      }
      setExitResult(res);
      setSuccess(t('exitSuccessMessage'));
    } catch (err) {
      setError(getErrorMessage(err));
    } finally {
      setProcessingExit(false);
    }
  };

  const handleReset = () => {
    setTicketQuery('');
    setPlateQuery('');
    setSession(null);
    setExitResult(null);
    setError(null);
    setSuccess(null);
  };

  const calculateDuration = (entryTimeStr: string) => {
    const entry = new Date(entryTimeStr).getTime();
    const now = Date.now();
    const diffMins = Math.max(1, Math.floor((now - entry) / (1000 * 60)));
    const hours = Math.floor(diffMins / 60);
    const mins = diffMins % 60;
    if (hours === 0) return `${mins} mins`;
    return `${hours} hr ${mins} mins`;
  };

  return (
    <div className="min-h-screen bg-slate-50 flex flex-col">
      <Navbar />

      <main className="max-w-4xl mx-auto px-4 sm:px-6 lg:px-8 py-6 w-full flex-1">
        {/* Header Bar */}
        <div className="mb-6 bg-white p-4 rounded-2xl border border-slate-200 shadow-xs flex flex-col sm:flex-row sm:items-center justify-between gap-4">
          <div>
            <h2 className="text-lg font-black text-slate-900 flex items-center gap-2">
              <ArrowRightLeft className="w-5 h-5 text-blue-600" />
              {t('vehicleExitTitle')}
            </h2>
            <p className="text-xs text-slate-500 mt-0.5">
              Lookup active parking tickets, verify duration charges, record payment, and complete exit checkout
            </p>
          </div>

          {(session || exitResult) && (
            <button
              onClick={handleReset}
              className="inline-flex items-center gap-1.5 px-3 py-1.5 rounded-xl border border-slate-300 text-slate-700 hover:bg-slate-100 text-xs font-bold transition-colors cursor-pointer"
            >
              <RotateCcw className="w-3.5 h-3.5" />
              New Exit Search
            </button>
          )}
        </div>

        {error && <Alert type="error" message={error} className="mb-6" onClose={() => setError(null)} />}
        {success && <Alert type="success" message={success} className="mb-6" onClose={() => setSuccess(null)} />}

        {/* 1. SEARCH SECTION (When no exit result yet) */}
        {!exitResult && (
          <div className="space-y-6">
            <div className="bg-white rounded-2xl border border-slate-200 shadow-xs p-5 sm:p-6">
              {/* Search Mode Switcher Tabs */}
              <div className="flex gap-2 mb-4 border-b border-slate-200 pb-3">
                <button
                  type="button"
                  onClick={() => {
                    setSearchMode('TICKET');
                    setError(null);
                  }}
                  className={`px-3 py-1.5 text-xs font-bold rounded-lg transition-colors cursor-pointer ${
                    searchMode === 'TICKET'
                      ? 'bg-blue-600 text-white shadow-xs'
                      : 'bg-slate-100 text-slate-600 hover:bg-slate-200'
                  }`}
                >
                  {t('searchTicketPrompt')}
                </button>
                <button
                  type="button"
                  onClick={() => {
                    setSearchMode('PLATE');
                    setError(null);
                  }}
                  className={`px-3 py-1.5 text-xs font-bold rounded-lg transition-colors cursor-pointer ${
                    searchMode === 'PLATE'
                      ? 'bg-blue-600 text-white shadow-xs'
                      : 'bg-slate-100 text-slate-600 hover:bg-slate-200'
                  }`}
                >
                  {t('searchPlatePrompt')}
                </button>
              </div>

              <form onSubmit={handleSearch} className="flex flex-col sm:flex-row gap-3">
                <div className="relative flex-1 rounded-xl shadow-xs">
                  <div className="absolute inset-y-0 left-0 pl-3 flex items-center pointer-events-none text-slate-400">
                    <Search className="w-4 h-4" />
                  </div>
                  {searchMode === 'TICKET' ? (
                    <input
                      type="text"
                      required
                      value={ticketQuery}
                      onChange={(e) => setTicketQuery(e.target.value)}
                      placeholder="e.g. PA-20261005-XXXX or TICKET-123"
                      className="block w-full pl-10 pr-3 py-3 border border-slate-300 rounded-xl text-sm font-mono font-bold uppercase placeholder:normal-case placeholder-slate-400 focus:outline-none focus:ring-2 focus:ring-blue-500"
                    />
                  ) : (
                    <input
                      type="text"
                      required
                      value={plateQuery}
                      onChange={(e) => setPlateQuery(e.target.value)}
                      placeholder="e.g. MH12AB1234"
                      className="block w-full pl-10 pr-3 py-3 border border-slate-300 rounded-xl text-sm font-mono font-bold uppercase placeholder:normal-case placeholder-slate-400 focus:outline-none focus:ring-2 focus:ring-blue-500"
                    />
                  )}
                </div>

                <button
                  type="submit"
                  disabled={loading}
                  className="inline-flex items-center justify-center gap-2 px-6 py-3 rounded-xl bg-blue-600 text-white font-bold text-sm shadow-md hover:bg-blue-700 transition-all disabled:opacity-50 cursor-pointer"
                >
                  {loading ? (
                    t('loading')
                  ) : (
                    <>
                      <Search className="w-4 h-4" />
                      {t('searchTicketBtn')}
                    </>
                  )}
                </button>
              </form>
            </div>

            {/* 2. ACTIVE SESSION & CHECKOUT DETAILS */}
            {session && (
              <div className="bg-white rounded-2xl border-2 border-blue-500 shadow-lg p-5 sm:p-6 space-y-6 animate-fadeIn">
                <div className="flex items-center justify-between border-b border-slate-200 pb-4">
                  <div>
                    <h3 className="text-base font-bold text-slate-900">{t('sessionDetails')}</h3>
                    <p className="text-xs text-slate-500 font-mono">
                      Ticket #{session.ticketNumber}
                    </p>
                  </div>
                  {hasOvertimeBalance ? (
                    <span className="px-3 py-1 rounded-full text-xs font-extrabold bg-rose-100 text-rose-800 border border-rose-200 flex items-center gap-1.5">
                      <AlertTriangle className="w-3.5 h-3.5 text-rose-600" />
                      Overtime Stay (Additional ₹{session.balanceDue} Due)
                    </span>
                  ) : hasRefundDue ? (
                    <span className="px-3 py-1 rounded-full text-xs font-extrabold bg-purple-100 text-purple-800 border border-purple-200 flex items-center gap-1.5">
                      <RotateCcw className="w-3.5 h-3.5 text-purple-600" />
                      Early Exit (Refund ₹{session.refundDue} Due)
                    </span>
                  ) : isPrepaidMatched ? (
                    <span className="px-3 py-1 rounded-full text-xs font-extrabold bg-emerald-100 text-emerald-800 border border-emerald-200 flex items-center gap-1.5">
                      <ShieldCheck className="w-3.5 h-3.5 text-emerald-600" />
                      Paid at Entry (Prepaid Matched)
                    </span>
                  ) : isPayAtEntry ? (
                    <span className="px-3 py-1 rounded-full text-xs font-extrabold bg-amber-100 text-amber-800 border border-amber-200 flex items-center gap-1.5">
                      <AlertTriangle className="w-3.5 h-3.5 text-amber-600" />
                      Pay at Entry (Payment Pending)
                    </span>
                  ) : (
                    <span className="px-3 py-1 rounded-full text-xs font-extrabold bg-blue-100 text-blue-800 border border-blue-200">
                      Active Session (Pay at Exit)
                    </span>
                  )}
                </div>

                {/* Session Breakdown Grid */}
                <div className="grid grid-cols-1 sm:grid-cols-4 gap-3">
                  <div className="bg-slate-50 p-3.5 rounded-xl border border-slate-200">
                    <span className="text-[11px] text-slate-500 font-semibold block uppercase">
                      License Plate
                    </span>
                    <span className="font-mono font-bold text-base text-slate-900 mt-1 block">
                      {session.licensePlate || 'N/A'}
                    </span>
                  </div>

                  <div className="bg-slate-50 p-3.5 rounded-xl border border-slate-200">
                    <span className="text-[11px] text-slate-500 font-semibold block uppercase">
                      {t('entryTime')}
                    </span>
                    <span className="font-mono font-bold text-xs text-slate-900 mt-1 block">
                      {new Date(session.entryTime).toLocaleTimeString([], { hour: '2-digit', minute: '2-digit' })}
                    </span>
                    <span className="text-[10px] text-slate-500">
                      {new Date(session.entryTime).toLocaleDateString()}
                    </span>
                  </div>

                  <div className="bg-slate-50 p-3.5 rounded-xl border border-slate-200">
                    <span className="text-[11px] text-slate-500 font-semibold block uppercase">
                      Estimated Stay
                    </span>
                    <span className="font-mono font-bold text-sm text-slate-900 mt-1 block">
                      {session.estimatedDurationMinutes != null
                        ? `${Math.floor(session.estimatedDurationMinutes / 60)}h ${session.estimatedDurationMinutes % 60 > 0 ? `${session.estimatedDurationMinutes % 60}m` : ''}`
                        : 'Not specified'}
                    </span>
                    {session.paidAmount != null && (
                      <span className="text-[10px] text-slate-500 font-medium">
                        Prepaid: ₹{session.paidAmount}
                      </span>
                    )}
                  </div>

                  <div className="bg-slate-50 p-3.5 rounded-xl border border-slate-200">
                    <span className="text-[11px] text-slate-500 font-semibold block uppercase">
                      {t('durationElapsed')}
                    </span>
                    <span className="font-bold text-base text-slate-900 mt-1 block flex items-center gap-1.5">
                      <Clock className="w-4 h-4 text-slate-500" />
                      {calculateDuration(session.entryTime)}
                    </span>
                  </div>
                </div>

                {/* FEE TOTAL BANNER */}
                {hasOvertimeBalance ? (
                  <div className="bg-gradient-to-r from-amber-950 to-rose-950 text-white rounded-2xl p-6 text-center shadow-md">
                    <div className="text-xs font-bold uppercase tracking-widest text-amber-300 flex items-center justify-center gap-1.5">
                      <AlertTriangle className="w-4 h-4 text-amber-400" />
                      Overtime Stay — Additional Balance Due
                    </div>
                    <div className="text-4xl sm:text-5xl font-black tracking-tight text-amber-300 mt-1">
                      ₹{session.balanceDue}
                    </div>
                    <p className="text-xs text-amber-200 mt-2 font-medium">
                      Customer prepaid ₹{session.paidAmount} for {session.estimatedDurationMinutes} mins. Actual parking charge is ₹{session.calculatedCharge}. Collect difference of ₹{session.balanceDue}.
                    </p>
                  </div>
                ) : hasRefundDue ? (
                  <div className="bg-gradient-to-r from-slate-900 to-purple-950 text-white rounded-2xl p-6 text-center shadow-md">
                    <div className="text-xs font-bold uppercase tracking-widest text-purple-300 flex items-center justify-center gap-1.5">
                      <RotateCcw className="w-4 h-4 text-purple-400" />
                      Early Departure — Refund Due to Customer
                    </div>
                    <div className="text-4xl sm:text-5xl font-black tracking-tight text-purple-300 mt-1">
                      ₹{session.refundDue}
                    </div>
                    <p className="text-xs text-purple-200 mt-2 font-medium">
                      Customer prepaid ₹{session.paidAmount} for {session.estimatedDurationMinutes} mins. Actual parking charge is ₹{session.calculatedCharge}. Refund of ₹{session.refundDue} to be returned to customer.
                    </p>
                  </div>
                ) : isPrepaidMatched ? (
                  <div className="bg-gradient-to-r from-emerald-900 to-slate-900 text-white rounded-2xl p-6 text-center shadow-md">
                    <div className="text-xs font-bold uppercase tracking-widest text-emerald-300 flex items-center justify-center gap-1.5">
                      <CheckCircle2 className="w-4 h-4 text-emerald-400" />
                      Prepaid at Entry — Exact Match
                    </div>
                    <div className="text-4xl sm:text-5xl font-black tracking-tight text-emerald-300 mt-1">
                      ₹{session.paidAmount}
                    </div>
                    <p className="text-xs text-emerald-200 mt-2 font-semibold">
                      Prepaid via {session.paymentMethod || 'Prepaid'} covers actual stay charge (₹{session.calculatedCharge}). Space is released without collecting payment.
                    </p>
                  </div>
                ) : (
                  <div className="bg-gradient-to-r from-slate-900 to-brand-950 text-white rounded-2xl p-6 text-center shadow-md">
                    <div className="text-xs font-bold uppercase tracking-widest text-slate-400">
                      {t('calculatedFee')}
                    </div>
                    <div className="text-4xl sm:text-5xl font-black tracking-tight text-emerald-400 mt-1">
                      ₹{session.calculatedCharge}
                    </div>
                    <p className="text-[11px] text-slate-400 mt-1">
                      {isPayAtEntry
                        ? 'Pay at Entry was required but not recorded. Please collect entry fee.'
                        : 'Server-calculated amount based on facility pricing rule & elapsed duration'}
                    </p>
                  </div>
                )}

                {/* PAYMENT METHOD SELECTOR (Shown if balance is due or standard pay-at-exit) */}
                {(!isAlreadyPaid && !hasRefundDue) && (
                  <div>
                    <label className="block text-xs font-bold text-slate-700 uppercase tracking-wider mb-2">
                      {hasOvertimeBalance ? `Payment Method for Difference (₹${session.balanceDue})` : t('paymentMethod')}
                    </label>
                    <div className="grid grid-cols-2 sm:grid-cols-4 gap-3">
                      {(['UPI', 'CASH', 'CARD', 'OTHER'] as PaymentMethod[]).map((method) => (
                        <button
                          key={method}
                          type="button"
                          onClick={() => setPaymentMethod(method)}
                          className={`p-3 rounded-xl border text-xs font-bold transition-all flex flex-col items-center gap-2 cursor-pointer ${
                            paymentMethod === method
                              ? 'bg-brand-600 text-white border-brand-700 shadow-md ring-2 ring-brand-300'
                              : 'bg-slate-50 text-slate-700 border-slate-200 hover:bg-slate-100'
                          }`}
                        >
                          {method === 'UPI' && <QrCode className="w-5 h-5" />}
                          {method === 'CASH' && <Banknote className="w-5 h-5" />}
                          {method === 'CARD' && <CreditCard className="w-5 h-5" />}
                          {method === 'OTHER' && <Receipt className="w-5 h-5" />}
                          <span>{t(method)}</span>
                        </button>
                      ))}
                    </div>
                  </div>
                )}

                {/* ACTION BUTTON */}
                <button
                  type="button"
                  onClick={handleCompleteExit}
                  disabled={processingExit}
                  className={`w-full flex justify-center items-center gap-2 py-4 px-6 rounded-xl shadow-xl text-base font-black text-white transition-all cursor-pointer disabled:opacity-50 ${
                    hasOvertimeBalance
                      ? 'bg-amber-600 hover:bg-amber-700'
                      : hasRefundDue
                      ? 'bg-purple-600 hover:bg-purple-700'
                      : isPrepaidMatched
                      ? 'bg-emerald-600 hover:bg-emerald-700'
                      : 'bg-blue-600 hover:bg-blue-700'
                  }`}
                >
                  {processingExit ? (
                    t('loading')
                  ) : hasOvertimeBalance ? (
                    <>
                      <CheckCircle2 className="w-5 h-5" />
                      Collect Difference of ₹{session.balanceDue} & Complete Exit
                    </>
                  ) : hasRefundDue ? (
                    <>
                      <RotateCcw className="w-5 h-5" />
                      Record Refund of ₹{session.refundDue} & Complete Exit
                    </>
                  ) : isPrepaidMatched ? (
                    <>
                      <CheckCircle2 className="w-5 h-5" />
                      Release Space & Complete Exit
                    </>
                  ) : (
                    <>
                      <CheckCircle2 className="w-5 h-5" />
                      {t('recordPaymentAndExit')} (₹{session.calculatedCharge})
                    </>
                  )}
                </button>
              </div>
            )}
          </div>
        )}

        {/* 3. EXIT CONFIRMATION RECEIPT (After successful checkout) */}
        {exitResult && (
          <div className="max-w-md mx-auto py-4 animate-fadeIn">
            <div
              id="printable-ticket"
              className="bg-white rounded-2xl border-2 border-slate-900 p-6 shadow-xl relative"
            >
              <div className="text-center border-b-2 border-dashed border-slate-300 pb-4 mb-4">
                <div className="inline-flex items-center justify-center p-2 rounded-xl bg-emerald-600 text-white mb-2">
                  <CheckCircle2 className="w-7 h-7" />
                </div>
                <h2 className="text-xl font-black uppercase tracking-wider text-slate-900">
                  {facility?.name || 'ParkAssist Parking'}
                </h2>
                <p className="text-xs text-slate-500 font-mono mt-0.5">
                  Exit & Payment Receipt
                </p>
              </div>

              {exitResult.refundAmount && exitResult.refundAmount > 0 ? (
                <div className="bg-purple-50 text-purple-950 rounded-xl p-4 text-center my-4 border border-purple-200">
                  <div className="text-[11px] font-bold uppercase tracking-widest text-purple-700">
                    Refund Issued to Customer
                  </div>
                  <div className="text-3xl font-black text-purple-700 mt-1">
                    ₹{exitResult.refundAmount}
                  </div>
                  <div className="text-xs font-semibold text-purple-800 mt-0.5">
                    Early Exit Adjustment • Net Parking Charge: ₹{exitResult.amountPaid}
                  </div>
                </div>
              ) : hasOvertimeBalance ? (
                <div className="bg-amber-50 text-amber-950 rounded-xl p-4 text-center my-4 border border-amber-200">
                  <div className="text-[11px] font-bold uppercase tracking-widest text-amber-700">
                    Total Amount Paid (Including Overtime)
                  </div>
                  <div className="text-3xl font-black text-amber-800 mt-1">
                    ₹{exitResult.amountPaid}
                  </div>
                  <div className="text-xs font-semibold text-amber-800 mt-0.5">
                    Prepaid: ₹{session?.paidAmount} • Overtime Difference: ₹{session?.balanceDue} via {paymentMethod}
                  </div>
                </div>
              ) : (
                <div className="bg-emerald-50 text-emerald-950 rounded-xl p-4 text-center my-4 border border-emerald-200">
                  <div className="text-[11px] font-bold uppercase tracking-widest text-emerald-700">
                    {isAlreadyPaid ? 'Amount Prepaid at Entry' : 'Amount Paid'}
                  </div>
                  <div className="text-3xl font-black text-emerald-700 mt-1">
                    ₹{exitResult.amountPaid}
                  </div>
                  <div className="text-xs font-semibold text-emerald-800 mt-0.5">
                    {isAlreadyPaid
                      ? `Prepaid via ${session?.paymentMethod || 'Entry Payment'}`
                      : `Paid via ${paymentMethod}`}
                  </div>
                </div>
              )}

              <div className="space-y-2 text-xs text-slate-700 py-2 border-b-2 border-dashed border-slate-300">
                <div className="flex justify-between items-center">
                  <span className="font-semibold text-slate-500">Session ID:</span>
                  <span className="font-mono text-slate-900 text-[11px]">
                    {exitResult.sessionId.slice(0, 13)}...
                  </span>
                </div>
                <div className="flex justify-between items-center">
                  <span className="font-semibold text-slate-500">Exit Timestamp:</span>
                  <span className="font-mono text-slate-900">
                    {new Date(exitResult.exitTime).toLocaleString()}
                  </span>
                </div>
                <div className="flex justify-between items-center">
                  <span className="font-semibold text-slate-500">Exit Operator:</span>
                  <span className="font-medium text-slate-900">{user?.username}</span>
                </div>
                <div className="flex justify-between items-center">
                  <span className="font-semibold text-slate-500">Status:</span>
                  <span className="font-bold text-emerald-700 uppercase">Released & Closed</span>
                </div>
              </div>

              <div className="text-center pt-4 text-slate-500 text-[11px] italic">
                Thank you for parking with us! Drive safely.
              </div>
            </div>

            <div className="mt-5 flex gap-3 no-print">
              <button
                type="button"
                onClick={() => window.print()}
                className="flex-1 inline-flex items-center justify-center gap-2 px-4 py-3 rounded-xl bg-slate-900 text-white font-bold text-sm shadow-md hover:bg-slate-800 transition-all cursor-pointer"
              >
                <Printer className="w-4 h-4" />
                Print Receipt
              </button>
              <button
                type="button"
                onClick={handleReset}
                className="flex-1 inline-flex items-center justify-center gap-2 px-4 py-3 rounded-xl bg-blue-600 text-white font-bold text-sm shadow-md hover:bg-blue-700 transition-all cursor-pointer"
              >
                <RotateCcw className="w-4 h-4" />
                Next Exit
              </button>
            </div>
          </div>
        )}
      </main>
    </div>
  );
};
