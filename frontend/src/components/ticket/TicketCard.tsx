import React from 'react';
import { Printer, Car, Zap, CheckCircle2 } from 'lucide-react';
import { useAuth } from '../../context/AuthContext';
import { useLanguage } from '../../context/LanguageContext';
import type { PaymentMethod, PaymentTiming } from '../../types';

interface TicketCardProps {
  ticketNumber: string;
  issuedAt: string;
  vehicleCategory?: string;
  licensePlate?: string | null;
  electric?: boolean;
  areaName?: string;
  slotNumber?: string | null;
  operatorName?: string;
  paymentTiming?: PaymentTiming | string | null;
  paidAmount?: number | null;
  paymentMethod?: PaymentMethod | string | null;
  paymentStatus?: string | null;
  estimatedDurationMinutes?: number | null;
  onDone?: () => void;
}

export const TicketCard: React.FC<TicketCardProps> = ({
  ticketNumber,
  issuedAt,
  vehicleCategory = 'FOUR_WHEELER',
  licensePlate,
  electric = false,
  areaName = 'Main Parking',
  slotNumber,
  operatorName,
  paymentTiming,
  paidAmount,
  paymentMethod,
  paymentStatus,
  estimatedDurationMinutes,
  onDone,
}) => {
  const { facility, user } = useAuth();
  const { t } = useLanguage();

  const handlePrint = () => {
    window.print();
  };

  const formattedDate = new Date(issuedAt).toLocaleString();
  const isPaidAtEntry = paymentTiming === 'PAY_AT_ENTRY' || paidAmount != null || paymentStatus === 'COMPLETED';

  return (
    <div className="max-w-md mx-auto">
      {/* Printable Ticket Receipt Card */}
      <div
        id="printable-ticket"
        className="bg-white rounded-2xl border-2 border-slate-900 p-6 shadow-xl relative overflow-hidden"
      >
        {/* Top Decorative Header */}
        <div className="text-center border-b-2 border-dashed border-slate-300 pb-4 mb-4">
          <div className="inline-flex items-center justify-center p-2 rounded-xl bg-slate-900 text-white mb-2">
            <Car className="w-6 h-6" />
          </div>
          <h2 className="text-xl font-black uppercase tracking-wider text-slate-900">
            {facility?.name || 'ParkAssist Parking'}
          </h2>
          <p className="text-xs text-slate-500 font-mono mt-0.5">
            {facility?.address || 'Official Parking Ticket'}
          </p>
        </div>

        {/* PROMINENT ASSIGNED LOCATION BANNER */}
        <div className="bg-slate-900 text-white rounded-xl p-4 text-center my-3 shadow-md">
          <div className="text-[11px] font-bold uppercase tracking-widest text-slate-400">
            Assigned Parking Location
          </div>
          <div className="text-2xl sm:text-3xl font-black tracking-tight text-brand-300 mt-1">
            {slotNumber ? `${areaName} — ${slotNumber}` : areaName}
          </div>
        </div>

        {/* PAYMENT TIMING BANNER */}
        {isPaidAtEntry ? (
          <div className="bg-emerald-50 rounded-xl p-3 text-center my-3 border border-emerald-200">
            <div className="inline-flex items-center gap-1.5 text-xs font-bold text-emerald-800 uppercase tracking-wider">
              <CheckCircle2 className="w-4 h-4 text-emerald-600" />
              Paid at Entry (Prepaid)
            </div>
            {paidAmount != null && (
              <div className="text-xl font-black text-emerald-700 mt-0.5">
                ₹{paidAmount}
                {paymentMethod && (
                  <span className="text-xs font-semibold text-emerald-600 ml-1.5">
                    via {paymentMethod}
                  </span>
                )}
              </div>
            )}
            <p className="text-[10px] text-emerald-600 mt-0.5 font-medium">
              Payment confirmed. Space released automatically upon exit checkout.
            </p>
          </div>
        ) : (
          <div className="bg-blue-50 rounded-xl p-2.5 text-center my-3 border border-blue-200">
            <div className="text-xs font-bold text-blue-800 uppercase tracking-wider">
              Payment Timing: Pay at Exit
            </div>
            <div className="text-[11px] text-blue-600 mt-0.5">
              Parking fee will be calculated and collected upon exit checkout.
            </div>
          </div>
        )}

        {/* Ticket Details Grid */}
        <div className="space-y-2.5 text-xs text-slate-700 py-2 border-b-2 border-dashed border-slate-300">
          <div className="flex justify-between items-center py-1">
            <span className="font-semibold text-slate-500 uppercase tracking-wider">Ticket No:</span>
            <span className="font-mono font-bold text-slate-900 text-sm bg-slate-100 px-2 py-0.5 rounded-sm border border-slate-200">
              {ticketNumber}
            </span>
          </div>

          <div className="flex justify-between items-center">
            <span className="font-semibold text-slate-500">License Plate:</span>
            <span className="font-mono font-bold text-slate-900">
              {licensePlate && licensePlate.trim() ? licensePlate.toUpperCase() : 'Unregistered'}
            </span>
          </div>

          <div className="flex justify-between items-center">
            <span className="font-semibold text-slate-500">Vehicle Type:</span>
            <span className="font-medium text-slate-900 flex items-center gap-1">
              {vehicleCategory}
              {electric && (
                <span className="inline-flex items-center gap-0.5 text-emerald-700 bg-emerald-100 px-1.5 py-0.2 rounded-xs font-bold text-[10px]">
                  <Zap className="w-2.5 h-2.5 fill-emerald-600" /> EV
                </span>
              )}
            </span>
          </div>

          <div className="flex justify-between items-center">
            <span className="font-semibold text-slate-500">Payment Status:</span>
            <span className={`font-bold ${isPaidAtEntry ? 'text-emerald-700' : 'text-blue-700'}`}>
              {isPaidAtEntry ? `PAID (${paymentMethod || 'Prepaid'})` : 'DUE AT EXIT'}
            </span>
          </div>

          {estimatedDurationMinutes != null && (
            <div className="flex justify-between items-center">
              <span className="font-semibold text-slate-500">Estimated Stay:</span>
              <span className="font-mono text-slate-900 font-bold">
                {Math.floor(estimatedDurationMinutes / 60) > 0 ? `${Math.floor(estimatedDurationMinutes / 60)} hr ` : ''}
                {estimatedDurationMinutes % 60 > 0 ? `${estimatedDurationMinutes % 60} mins` : ''}
                {estimatedDurationMinutes === 0 ? '0 mins' : ''}
              </span>
            </div>
          )}

          <div className="flex justify-between items-center">
            <span className="font-semibold text-slate-500">Entry Time:</span>
            <span className="font-mono text-slate-900">{formattedDate}</span>
          </div>

          <div className="flex justify-between items-center">
            <span className="font-semibold text-slate-500">Issued By:</span>
            <span className="font-medium text-slate-900">
              {operatorName || user?.username || 'Staff'}
            </span>
          </div>
        </div>

        {/* Barcode / Verification Simulation */}
        <div className="text-center pt-4 pb-2">
          <div className="flex justify-center items-center gap-1 my-2">
            {[...Array(28)].map((_, i) => (
              <div
                key={i}
                className="bg-slate-900 h-10"
                style={{ width: i % 3 === 0 ? '4px' : i % 2 === 0 ? '2px' : '1px' }}
              />
            ))}
          </div>
          <div className="font-mono text-[11px] tracking-widest text-slate-600 font-bold">
            *{ticketNumber}*
          </div>
          <p className="text-[10px] text-slate-400 mt-2 italic">
            Please retain this ticket. Required at checkout.
          </p>
        </div>
      </div>

      {/* Screen Action Buttons */}
      <div className="mt-5 flex gap-3 no-print">
        <button
          type="button"
          onClick={handlePrint}
          className="flex-1 inline-flex items-center justify-center gap-2 px-4 py-3 rounded-xl bg-slate-900 text-white font-bold text-sm shadow-md hover:bg-slate-800 transition-all cursor-pointer"
        >
          <Printer className="w-4 h-4" />
          {t('print')}
        </button>

        {onDone && (
          <button
            type="button"
            onClick={onDone}
            className="flex-1 inline-flex items-center justify-center gap-2 px-4 py-3 rounded-xl bg-brand-600 text-white font-bold text-sm shadow-md hover:bg-brand-700 transition-all cursor-pointer"
          >
            <CheckCircle2 className="w-4 h-4" />
            Next Vehicle
          </button>
        )}
      </div>
    </div>
  );
};
