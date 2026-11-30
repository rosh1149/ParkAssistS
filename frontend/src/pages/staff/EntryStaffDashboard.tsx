import React, { useState, useEffect } from 'react';
import { useAuth } from '../../context/AuthContext';
import { useLanguage } from '../../context/LanguageContext';
import { entryApi } from '../../api/entryApi';
import { parkingApi } from '../../api/parkingApi';
import { getErrorMessage } from '../../api/client';
import type {
  VehicleCategory,
  RequirementPreference,
  ParkingArea,
  ParkingSlot,
  ParkingFeature,
  EntryResponse,
  PaymentMethod,
  PaymentTiming,
} from '../../types';
import { Navbar } from '../../components/common/Navbar';
import { Alert } from '../../components/common/Alert';
import { TicketCard } from '../../components/ticket/TicketCard';
import { LoadingSpinner } from '../../components/common/LoadingSpinner';
import {
  Car,
  Bike,
  Truck,
  Zap,
  CheckCircle2,
  RotateCcw,
  Sparkles,
  Layers,
  ArrowRight,
  ShieldCheck,
  Check,
  QrCode,
  Banknote,
  CreditCard,
  Receipt,
  Clock,
} from 'lucide-react';

interface RecentEntry {
  ticketNumber: string;
  licensePlate: string;
  areaName: string;
  slotNumber: string | null;
  category: VehicleCategory;
  electric: boolean;
  time: string;
  paymentTiming?: PaymentTiming | null;
  paidAmount?: number | null;
  paymentMethod?: PaymentMethod | null;
  estimatedDurationMinutes?: number | null;
}

export const EntryStaffDashboard: React.FC = () => {
  const { user } = useAuth();
  const { t } = useLanguage();

  // Workflow step: 'FORM' for input entry details, 'TICKET' once auto-allocated
  const [step, setStep] = useState<'FORM' | 'TICKET'>('FORM');

  // Form input states
  const [vehicleCategory, setVehicleCategory] = useState<VehicleCategory>('FOUR_WHEELER');
  const [electric, setElectric] = useState<boolean>(false);
  const [licensePlate, setLicensePlate] = useState<string>('');
  const [preference, setPreference] = useState<RequirementPreference>('ANY');
  const [requestedFeatureId, setRequestedFeatureId] = useState<string>('');
  const [expectedDurationMinutes, setExpectedDurationMinutes] = useState<number>(180); // Default: 3 hours
  const [paymentMethod, setPaymentMethod] = useState<PaymentMethod>('UPI');

  // Loaded metadata & live facility status
  const [areas, setAreas] = useState<ParkingArea[]>([]);
  const [slots, setSlots] = useState<ParkingSlot[]>([]);
  const [features, setFeatures] = useState<ParkingFeature[]>([]);

  // Generated Ticket info
  const [issuedEntry, setIssuedEntry] = useState<EntryResponse | null>(null);
  const [allocatedAreaName, setAllocatedAreaName] = useState<string>('');
  const [allocatedSlotNumber, setAllocatedSlotNumber] = useState<string | null>(null);
  const [paidEntryAmount, setPaidEntryAmount] = useState<number | null>(null);
  const [paidEntryMethod, setPaidEntryMethod] = useState<PaymentMethod | null>(null);

  // Recent entries for the current session
  const [recentEntries, setRecentEntries] = useState<RecentEntry[]>([]);

  // UI status
  const [loading, setLoading] = useState(false);
  const [fetchingData, setFetchingData] = useState(true);
  const [error, setError] = useState<string | null>(null);
  const [success, setSuccess] = useState<string | null>(null);

  const fetchParkingState = async () => {
    try {
      const [areasData, slotsData, featuresData] = await Promise.all([
        parkingApi.listAreas(),
        parkingApi.listSlots(),
        parkingApi.listFeatures(),
      ]);
      setAreas(areasData);
      setSlots(slotsData);
      setFeatures(featuresData);
    } catch (err) {
      console.error('Failed to load facility data', err);
    } finally {
      setFetchingData(false);
    }
  };

  useEffect(() => {
    fetchParkingState();
  }, []);

  // 100% Fully Automated Slot Allocation, Pay-at-Entry processing & Ticket Issuance
  const handleAutoAllocateAndSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    setError(null);
    setSuccess(null);
    setLoading(true);

    try {
      // Step 1: Query rule engine for the best available slot automatically
      const recResponse = await entryApi.getRecommendation({
        vehicleCategory,
        electric,
        preference,
        requestedFeatureId: preference === 'FEATURE' && requestedFeatureId ? requestedFeatureId : null,
        expectedDurationMinutes,
      });

      if (!recResponse.recommendation) {
        setError(
          recResponse.message ||
            'No available parking slot found matching the requested category and requirements.'
        );
        setLoading(false);
        return;
      }

      const rec = recResponse.recommendation;

      // Step 2: Create vehicle record
      const vehicle = await entryApi.createVehicle({
        vehicleCategory,
        electric,
        licensePlate: licensePlate.trim() ? licensePlate.trim().toUpperCase() : undefined,
      });

      // Step 3: Automatically assign and reserve the recommended parking slot
      const assignment = await entryApi.assignParking({
        vehicleId: vehicle.id,
        areaId: rec.areaId,
        slotId: rec.slotId,
        recommendedAreaId: rec.areaId,
        recommendedSlotId: rec.slotId,
        preference,
        requestedFeatureId: preference === 'FEATURE' && requestedFeatureId ? requestedFeatureId : null,
      });

      // Step 4: Finalize session with paymentMethod & expectedDurationMinutes
      const isPayAtEntry = rec.paymentTiming === 'PAY_AT_ENTRY';
      const entryResult = await entryApi.createSession(
        assignment.assignmentId,
        isPayAtEntry ? paymentMethod : undefined,
        expectedDurationMinutes
      );

      let recordedAmount: number | null = null;
      let recordedMethod: PaymentMethod | null = null;

      if (entryResult.payment) {
        recordedAmount = entryResult.payment.amount;
        recordedMethod = entryResult.payment.paymentMethod;
      } else if (entryResult.paymentTiming === 'PAY_AT_ENTRY') {
        // Fallback: if session was created without payment, record via /payments
        const payRes = await entryApi.recordPayment({
          sessionId: entryResult.sessionId,
          paymentMethod,
        });
        recordedAmount = payRes.amount;
        recordedMethod = payRes.paymentMethod;
      }

      setIssuedEntry(entryResult);
      setAllocatedAreaName(rec.areaName);
      setAllocatedSlotNumber(rec.slotNumber);
      setPaidEntryAmount(recordedAmount);
      setPaidEntryMethod(recordedMethod);
      setStep('TICKET');
      setSuccess(
        isPayAtEntry
          ? `Slot allocated, ₹${recordedAmount || rec.estimatedPrice || ''} payment recorded via ${recordedMethod || paymentMethod}, and ticket issued!`
          : t('entrySuccessMessage')
      );

      // Add to session's recent entries
      setRecentEntries((prev) => [
        {
          ticketNumber: entryResult.ticket.ticketNumber,
          licensePlate: licensePlate.trim() ? licensePlate.trim().toUpperCase() : 'Unregistered',
          areaName: rec.areaName,
          slotNumber: rec.slotNumber,
          category: vehicleCategory,
          electric,
          time: new Date().toLocaleTimeString([], { hour: '2-digit', minute: '2-digit' }),
          paymentTiming: entryResult.paymentTiming,
          paidAmount: recordedAmount,
          paymentMethod: recordedMethod,
          estimatedDurationMinutes: expectedDurationMinutes,
        },
        ...prev.slice(0, 4),
      ]);

      // Refresh live parking availability numbers
      fetchParkingState();
    } catch (err) {
      setError(getErrorMessage(err));
    } finally {
      setLoading(false);
    }
  };

  const handleResetForNextVehicle = () => {
    setStep('FORM');
    setLicensePlate('');
    setPreference('ANY');
    setRequestedFeatureId('');
    setIssuedEntry(null);
    setAllocatedAreaName('');
    setAllocatedSlotNumber(null);
    setPaidEntryAmount(null);
    setPaidEntryMethod(null);
    setError(null);
    setSuccess(null);
    fetchParkingState();
  };

  // Compute live availability stats
  const availableSlotsList = slots.filter((s) => s.status === 'AVAILABLE');
  const occupiedSlotsList = slots.filter((s) => s.status === 'OCCUPIED' || s.status === 'HELD');
  const availableEV = slots.filter((s) => s.status === 'AVAILABLE' && s.supportsEv).length;

  return (
    <div className="min-h-screen bg-slate-50 flex flex-col">
      <Navbar />

      <main className="max-w-7xl mx-auto px-4 sm:px-6 lg:px-8 py-6 w-full flex-1">
        {/* Top Header Card */}
        <div className="mb-6 bg-white p-4 sm:p-5 rounded-2xl border border-slate-200 shadow-xs flex flex-col sm:flex-row sm:items-center justify-between gap-4">
          <div>
            <div className="flex items-center gap-2">
              <span className="inline-flex items-center justify-center p-2 rounded-xl bg-brand-50 text-brand-700">
                <Car className="w-5 h-5" />
              </span>
              <div>
                <h1 className="text-xl font-black text-slate-900 tracking-tight">
                  {t('vehicleEntryTitle')}
                </h1>
                <p className="text-xs text-slate-500 mt-0.5">
                  Automated entry console with Pay-at-Entry and Pay-at-Exit policy support
                </p>
              </div>
            </div>
          </div>

          <div className="flex items-center gap-3">
            <div className="hidden sm:flex items-center gap-2 px-3 py-1.5 rounded-xl bg-emerald-50 border border-emerald-200 text-emerald-800 text-xs font-bold">
              <span className="w-2 h-2 rounded-full bg-emerald-500 animate-pulse" />
              Auto-Allocation Active
            </div>

            {step === 'TICKET' && (
              <button
                type="button"
                onClick={handleResetForNextVehicle}
                className="inline-flex items-center gap-1.5 px-4 py-2 rounded-xl bg-brand-600 hover:bg-brand-700 text-white text-xs font-bold transition-all shadow-xs cursor-pointer"
              >
                <RotateCcw className="w-3.5 h-3.5" />
                Next Vehicle Entry
              </button>
            )}
          </div>
        </div>

        {error && <Alert type="error" message={error} className="mb-6" onClose={() => setError(null)} />}
        {success && <Alert type="success" message={success} className="mb-6" onClose={() => setSuccess(null)} />}

        {/* STEP: TICKET ISSUED VIEW */}
        {step === 'TICKET' && issuedEntry && (
          <div className="py-4 animate-fadeIn">
            <TicketCard
              ticketNumber={issuedEntry.ticket.ticketNumber}
              issuedAt={issuedEntry.ticket.issuedAt}
              vehicleCategory={vehicleCategory}
              licensePlate={licensePlate}
              electric={electric}
              areaName={allocatedAreaName}
              slotNumber={allocatedSlotNumber}
              operatorName={user?.username}
              paymentTiming={issuedEntry.paymentTiming}
              paidAmount={paidEntryAmount}
              paymentMethod={paidEntryMethod}
              paymentStatus={paidEntryAmount != null ? 'COMPLETED' : undefined}
              estimatedDurationMinutes={expectedDurationMinutes}
              onDone={handleResetForNextVehicle}
            />
          </div>
        )}

        {/* STEP: CLEAN AUTOMATED ENTRY FORM */}
        {step === 'FORM' && (
          <div className="grid grid-cols-1 lg:grid-cols-12 gap-6">
            {/* Left Primary Column: Entry Form (7 cols) */}
            <div className="lg:col-span-7">
              <div className="bg-white rounded-2xl border border-slate-200 shadow-sm p-6 sm:p-8">
                <div className="border-b border-slate-100 pb-4 mb-6">
                  <h2 className="text-base font-bold text-slate-900 flex items-center gap-2">
                    <Sparkles className="w-5 h-5 text-brand-600" />
                    {t('step1Vehicle')}
                  </h2>
                  <p className="text-xs text-slate-500 mt-1">
                    Fill in vehicle information. The system automatically allocates the optimal slot and processes Pay-at-Entry or Pay-at-Exit policies.
                  </p>
                </div>

                <form onSubmit={handleAutoAllocateAndSubmit} className="space-y-6">
                  {/* 1. Vehicle Category Selection */}
                  <div>
                    <label className="block text-xs font-bold text-slate-700 uppercase tracking-wider mb-2.5">
                      {t('category')} <span className="text-rose-500">*</span>
                    </label>
                    <div className="grid grid-cols-3 gap-3">
                      {/* 4 Wheeler */}
                      <button
                        type="button"
                        onClick={() => setVehicleCategory('FOUR_WHEELER')}
                        className={`p-4 rounded-xl border-2 text-left transition-all flex flex-col justify-between cursor-pointer ${
                          vehicleCategory === 'FOUR_WHEELER'
                            ? 'bg-brand-50/80 border-brand-600 text-brand-900 shadow-xs'
                            : 'bg-slate-50/70 border-slate-200 text-slate-700 hover:bg-slate-100'
                        }`}
                      >
                        <div className="flex items-center justify-between">
                          <Car className={`w-6 h-6 ${vehicleCategory === 'FOUR_WHEELER' ? 'text-brand-600' : 'text-slate-500'}`} />
                          {vehicleCategory === 'FOUR_WHEELER' && (
                            <div className="w-4 h-4 rounded-full bg-brand-600 text-white flex items-center justify-center">
                              <Check className="w-3 h-3 stroke-[3]" />
                            </div>
                          )}
                        </div>
                        <div className="mt-3">
                          <div className="text-sm font-bold">Car / 4W</div>
                          <div className="text-[11px] text-slate-500 font-medium">Four Wheeler</div>
                        </div>
                      </button>

                      {/* 2 Wheeler */}
                      <button
                        type="button"
                        onClick={() => setVehicleCategory('TWO_WHEELER')}
                        className={`p-4 rounded-xl border-2 text-left transition-all flex flex-col justify-between cursor-pointer ${
                          vehicleCategory === 'TWO_WHEELER'
                            ? 'bg-brand-50/80 border-brand-600 text-brand-900 shadow-xs'
                            : 'bg-slate-50/70 border-slate-200 text-slate-700 hover:bg-slate-100'
                        }`}
                      >
                        <div className="flex items-center justify-between">
                          <Bike className={`w-6 h-6 ${vehicleCategory === 'TWO_WHEELER' ? 'text-brand-600' : 'text-slate-500'}`} />
                          {vehicleCategory === 'TWO_WHEELER' && (
                            <div className="w-4 h-4 rounded-full bg-brand-600 text-white flex items-center justify-center">
                              <Check className="w-3 h-3 stroke-[3]" />
                            </div>
                          )}
                        </div>
                        <div className="mt-3">
                          <div className="text-sm font-bold">Bike / 2W</div>
                          <div className="text-[11px] text-slate-500 font-medium">Two Wheeler</div>
                        </div>
                      </button>

                      {/* Commercial */}
                      <button
                        type="button"
                        onClick={() => setVehicleCategory('COMMERCIAL')}
                        className={`p-4 rounded-xl border-2 text-left transition-all flex flex-col justify-between cursor-pointer ${
                          vehicleCategory === 'COMMERCIAL'
                            ? 'bg-brand-50/80 border-brand-600 text-brand-900 shadow-xs'
                            : 'bg-slate-50/70 border-slate-200 text-slate-700 hover:bg-slate-100'
                        }`}
                      >
                        <div className="flex items-center justify-between">
                          <Truck className={`w-6 h-6 ${vehicleCategory === 'COMMERCIAL' ? 'text-brand-600' : 'text-slate-500'}`} />
                          {vehicleCategory === 'COMMERCIAL' && (
                            <div className="w-4 h-4 rounded-full bg-brand-600 text-white flex items-center justify-center">
                              <Check className="w-3 h-3 stroke-[3]" />
                            </div>
                          )}
                        </div>
                        <div className="mt-3">
                          <div className="text-sm font-bold">Commercial</div>
                          <div className="text-[11px] text-slate-500 font-medium">Bus / Truck / Van</div>
                        </div>
                      </button>
                    </div>
                  </div>

                  {/* 2. EV (Electric Vehicle) Toggle */}
                  <div
                    onClick={() => setElectric(!electric)}
                    className={`p-4 rounded-xl border-2 transition-all flex items-center justify-between cursor-pointer ${
                      electric
                        ? 'bg-emerald-50 border-emerald-500 text-emerald-950 shadow-xs'
                        : 'bg-slate-50/70 border-slate-200 text-slate-700 hover:bg-slate-100'
                    }`}
                  >
                    <div className="flex items-center gap-3">
                      <div
                        className={`p-2 rounded-lg ${
                          electric ? 'bg-emerald-600 text-white' : 'bg-slate-200 text-slate-600'
                        }`}
                      >
                        <Zap className="w-5 h-5 fill-current" />
                      </div>
                      <div>
                        <div className="text-sm font-bold flex items-center gap-2">
                          {t('electric')}
                          {electric && (
                            <span className="text-[10px] uppercase font-black tracking-wider bg-emerald-200 text-emerald-900 px-1.5 py-0.5 rounded">
                              EV Required
                            </span>
                          )}
                        </div>
                        <div className="text-xs text-slate-500">
                          Allocates to an EV-charging equipped parking bay
                        </div>
                      </div>
                    </div>

                    <div className="relative inline-flex items-center">
                      <input
                        type="checkbox"
                        checked={electric}
                        onChange={(e) => setElectric(e.target.checked)}
                        className="sr-only peer"
                      />
                      <div className="w-11 h-6 bg-slate-200 peer-focus:outline-none rounded-full peer peer-checked:after:translate-x-full peer-checked:after:border-white after:content-[''] after:absolute after:top-[2px] after:left-[2px] after:bg-white after:border-slate-300 after:border after:rounded-full after:h-5 after:w-5 after:transition-all peer-checked:bg-emerald-600"></div>
                    </div>
                  </div>

                  {/* 3. License Plate */}
                  <div>
                    <div className="flex justify-between items-center mb-1.5">
                      <label className="block text-xs font-bold text-slate-700 uppercase tracking-wider">
                        {t('licensePlate')}
                      </label>
                      <span className="text-[11px] text-slate-400 font-medium">Optional</span>
                    </div>
                    <input
                      type="text"
                      value={licensePlate}
                      onChange={(e) => setLicensePlate(e.target.value.toUpperCase())}
                      placeholder="e.g. MH 12 AB 1234"
                      className="block w-full px-4 py-3 border border-slate-300 rounded-xl text-base font-mono font-bold uppercase placeholder:normal-case placeholder-slate-400 focus:outline-none focus:ring-2 focus:ring-brand-500 focus:border-brand-500 bg-white shadow-xs tracking-wider"
                    />
                  </div>

                  {/* 4. Allocation Preference & Features */}
                  <div className="grid grid-cols-1 sm:grid-cols-2 gap-4">
                    <div>
                      <label className="block text-xs font-bold text-slate-700 uppercase tracking-wider mb-1.5">
                        {t('preference')}
                      </label>
                      <select
                        value={preference}
                        onChange={(e) => setPreference(e.target.value as RequirementPreference)}
                        className="block w-full px-3.5 py-2.5 border border-slate-300 rounded-xl text-sm font-medium focus:outline-none focus:ring-2 focus:ring-brand-500 bg-white"
                      >
                        <option value="ANY">{t('ANY')}</option>
                        <option value="LOWEST_PRICE">{t('LOWEST_PRICE')}</option>
                        <option value="FEATURE">{t('FEATURE')}</option>
                      </select>
                    </div>

                    {preference === 'FEATURE' && (
                      <div>
                        <label className="block text-xs font-bold text-slate-700 uppercase tracking-wider mb-1.5">
                          {t('selectFeature')} <span className="text-rose-500">*</span>
                        </label>
                        <select
                          value={requestedFeatureId}
                          onChange={(e) => setRequestedFeatureId(e.target.value)}
                          required={preference === 'FEATURE'}
                          className="block w-full px-3.5 py-2.5 border border-slate-300 rounded-xl text-sm font-medium focus:outline-none focus:ring-2 focus:ring-brand-500 bg-white"
                        >
                          <option value="">-- Choose Feature --</option>
                          {features.map((f) => (
                            <option key={f.id} value={f.id}>
                              {f.featureName}
                            </option>
                          ))}
                        </select>
                      </div>
                    )}
                  </div>

                  {/* 5. Expected Parking Duration */}
                  <div className="p-4 bg-blue-50/70 rounded-xl border border-blue-200">
                    <div className="flex items-center justify-between mb-2">
                      <label className="block text-xs font-bold text-slate-800 uppercase tracking-wider flex items-center gap-1.5">
                        <Clock className="w-3.5 h-3.5 text-blue-600" />
                        {t('expectedDuration')}
                      </label>
                      <span className="text-[11px] font-bold text-blue-700 bg-blue-100 px-2 py-0.5 rounded-full border border-blue-200">
                        {Math.floor(expectedDurationMinutes / 60)} hr {expectedDurationMinutes % 60 > 0 ? `${expectedDurationMinutes % 60}m` : ''}
                      </span>
                    </div>

                    <div className="grid grid-cols-5 gap-2 mb-2.5">
                      {[
                        { label: '1 hr', mins: 60 },
                        { label: '2 hrs', mins: 120 },
                        { label: '3 hrs', mins: 180 },
                        { label: '4 hrs', mins: 240 },
                        { label: '8 hrs', mins: 480 },
                      ].map((preset) => (
                        <button
                          key={preset.mins}
                          type="button"
                          onClick={() => setExpectedDurationMinutes(preset.mins)}
                          className={`py-1.5 px-1 rounded-lg text-xs font-bold transition-all cursor-pointer ${
                            expectedDurationMinutes === preset.mins
                              ? 'bg-blue-600 text-white shadow-xs'
                              : 'bg-white text-slate-700 border border-slate-200 hover:bg-slate-100'
                          }`}
                        >
                          {preset.label}
                        </button>
                      ))}
                    </div>

                    <div className="flex items-center gap-2 text-xs">
                      <span className="text-slate-600 font-medium">Custom Duration:</span>
                      <input
                        type="number"
                        min="15"
                        max="1440"
                        step="15"
                        value={expectedDurationMinutes}
                        onChange={(e) => setExpectedDurationMinutes(Math.max(15, parseInt(e.target.value) || 60))}
                        className="w-24 px-2 py-1 bg-white border border-slate-300 rounded-md font-mono font-bold text-slate-900 focus:outline-none focus:ring-1 focus:ring-blue-500"
                      />
                      <span className="text-slate-500 font-medium">minutes</span>
                    </div>
                    <p className="text-[10px] text-slate-500 mt-2">
                      Used to calculate upfront fees for Pay-at-Entry rules. Duration is settled upon exit (additional payment for overtime or refund for early departure).
                    </p>
                  </div>

                  {/* 6. Payment Method Selection (Active if Pay-at-Entry applies) */}
                  <div className="p-4 bg-slate-50/80 rounded-xl border border-slate-200">
                    <div className="flex items-center justify-between mb-2">
                      <label className="block text-xs font-bold text-slate-700 uppercase tracking-wider">
                        {t('paymentMethod')}
                      </label>
                      <span className="text-[11px] font-semibold text-brand-700 bg-brand-50 px-2 py-0.5 rounded-full border border-brand-200">
                        For Pay-at-Entry Rules
                      </span>
                    </div>
                    <div className="grid grid-cols-4 gap-2">
                      {(['UPI', 'CASH', 'CARD', 'OTHER'] as PaymentMethod[]).map((method) => (
                        <button
                          key={method}
                          type="button"
                          onClick={() => setPaymentMethod(method)}
                          className={`py-2 px-1 rounded-lg border text-xs font-bold transition-all flex flex-col items-center gap-1 cursor-pointer ${
                            paymentMethod === method
                              ? 'bg-brand-600 text-white border-brand-700 shadow-xs ring-1 ring-brand-300'
                              : 'bg-white text-slate-700 border-slate-200 hover:bg-slate-100'
                          }`}
                        >
                          {method === 'UPI' && <QrCode className="w-4 h-4" />}
                          {method === 'CASH' && <Banknote className="w-4 h-4" />}
                          {method === 'CARD' && <CreditCard className="w-4 h-4" />}
                          {method === 'OTHER' && <Receipt className="w-4 h-4" />}
                          <span className="text-[11px]">{t(method)}</span>
                        </button>
                      ))}
                    </div>
                    <p className="text-[10px] text-slate-400 mt-2">
                      If the facility pricing policy requires payment at entry, it will be automatically collected via this method. Pay-at-Exit policies remain free at admission.
                    </p>
                  </div>

                  {/* Submit Button */}
                  <div className="pt-2">
                    <button
                      type="submit"
                      disabled={loading}
                      className="w-full flex justify-center items-center gap-3 py-4 px-6 rounded-xl shadow-md text-base font-bold text-white bg-brand-600 hover:bg-brand-700 active:scale-[0.99] transition-all cursor-pointer disabled:opacity-50 disabled:cursor-not-allowed"
                    >
                      {loading ? (
                        <>
                          <div className="w-5 h-5 border-2 border-white border-t-transparent rounded-full animate-spin" />
                          <span>{t('processingEntry')}</span>
                        </>
                      ) : (
                        <>
                          <Sparkles className="w-5 h-5" />
                          <span>{t('autoAllocateAndIssue')}</span>
                          <ArrowRight className="w-5 h-5" />
                        </>
                      )}
                    </button>
                    <p className="text-center text-[11px] text-slate-500 mt-2.5 flex items-center justify-center gap-1.5">
                      <ShieldCheck className="w-3.5 h-3.5 text-emerald-600" />
                      {t('instantAllocationNotice')}
                    </p>
                  </div>
                </form>
              </div>
            </div>

            {/* Right Column: Live Facility Availability & Summary (5 cols) */}
            <div className="lg:col-span-5 space-y-6">
              {/* Live Availability Card */}
              <div className="bg-white rounded-2xl border border-slate-200 shadow-xs p-6">
                <div className="flex items-center justify-between border-b border-slate-100 pb-3 mb-4">
                  <h3 className="text-sm font-bold text-slate-900 uppercase tracking-wider flex items-center gap-2">
                    <Layers className="w-4 h-4 text-brand-600" />
                    {t('liveAvailability')}
                  </h3>
                  <span className="text-[11px] font-bold px-2 py-0.5 rounded-full bg-brand-50 text-brand-700">
                    {availableSlotsList.length} Free Spots
                  </span>
                </div>

                {fetchingData ? (
                  <LoadingSpinner />
                ) : (
                  <>
                    {/* Key Counter Badges */}
                    <div className="grid grid-cols-2 gap-3 mb-5">
                      <div className="p-3 bg-emerald-50/70 rounded-xl border border-emerald-200">
                        <span className="text-[11px] font-bold text-emerald-700 block uppercase">
                          Available Slots
                        </span>
                        <span className="text-2xl font-black text-emerald-950 mt-0.5 block">
                          {availableSlotsList.length}
                        </span>
                      </div>
                      <div className="p-3 bg-slate-50 rounded-xl border border-slate-200">
                        <span className="text-[11px] font-bold text-slate-500 block uppercase">
                          Occupied / Held
                        </span>
                        <span className="text-2xl font-black text-slate-900 mt-0.5 block">
                          {occupiedSlotsList.length}
                        </span>
                      </div>
                      <div className="p-3 bg-blue-50/70 rounded-xl border border-blue-200">
                        <span className="text-[11px] font-bold text-blue-700 block uppercase flex items-center gap-1">
                          <Zap className="w-3 h-3 fill-blue-600" /> EV Ready
                        </span>
                        <span className="text-2xl font-black text-blue-950 mt-0.5 block">
                          {availableEV}
                        </span>
                      </div>
                      <div className="p-3 bg-purple-50/70 rounded-xl border border-purple-200">
                        <span className="text-[11px] font-bold text-purple-700 block uppercase">
                          Total Configured
                        </span>
                        <span className="text-2xl font-black text-purple-950 mt-0.5 block">
                          {slots.length}
                        </span>
                      </div>
                    </div>

                    {/* Parking Areas Live Status */}
                    <div className="space-y-3">
                      <div className="text-xs font-bold text-slate-600 uppercase tracking-wider">
                        Area Capacity Status
                      </div>
                      <div className="space-y-2 max-h-56 overflow-y-auto pr-1">
                        {areas.map((area) => {
                          const areaSlots = slots.filter((s) => s.areaId === area.id);
                          const isCapacity = area.areaType === 'CAPACITY_BASED';
                          const total = isCapacity ? area.maxCapacity || 0 : areaSlots.length;
                          const occupied = isCapacity
                            ? area.currentOccupancy || 0
                            : areaSlots.filter((s) => s.status === 'OCCUPIED' || s.status === 'HELD').length;
                          const free = Math.max(0, total - occupied);
                          const pct = total > 0 ? Math.min(100, Math.round((occupied / total) * 100)) : 0;

                          return (
                            <div
                              key={area.id}
                              className="p-3 bg-slate-50 rounded-xl border border-slate-200 text-xs"
                            >
                              <div className="flex justify-between items-center mb-1.5">
                                <span className="font-bold text-slate-900">{area.name}</span>
                                <span className="font-semibold text-slate-600">
                                  {free} / {total} free
                                </span>
                              </div>
                              <div className="w-full bg-slate-200 rounded-full h-2 overflow-hidden">
                                <div
                                  className={`h-2 rounded-full transition-all duration-500 ${
                                    pct > 90 ? 'bg-rose-500' : pct > 70 ? 'bg-amber-500' : 'bg-brand-500'
                                  }`}
                                  style={{ width: `${pct}%` }}
                                />
                              </div>
                            </div>
                          );
                        })}
                      </div>
                    </div>
                  </>
                )}
              </div>

              {/* Recent Entries Feed */}
              <div className="bg-white rounded-2xl border border-slate-200 shadow-xs p-6">
                <div className="flex items-center justify-between border-b border-slate-100 pb-3 mb-3">
                  <h3 className="text-sm font-bold text-slate-900 uppercase tracking-wider flex items-center gap-2">
                    <CheckCircle2 className="w-4 h-4 text-emerald-600" />
                    {t('recentEntries')}
                  </h3>
                  <span className="text-[11px] text-slate-500 font-medium">This shift</span>
                </div>

                {recentEntries.length === 0 ? (
                  <p className="text-xs text-slate-400 py-4 text-center italic">
                    {t('noRecentEntries')}
                  </p>
                ) : (
                  <div className="space-y-2">
                    {recentEntries.map((item, idx) => (
                      <div
                        key={idx}
                        className="p-2.5 bg-slate-50 rounded-xl border border-slate-200 flex items-center justify-between text-xs"
                      >
                        <div>
                          <div className="font-mono font-bold text-slate-900">
                            {item.licensePlate}
                          </div>
                          <div className="text-[11px] text-slate-500">
                            {item.slotNumber ? `${item.areaName} - ${item.slotNumber}` : item.areaName}
                            {item.estimatedDurationMinutes ? ` • Est: ${Math.round(item.estimatedDurationMinutes / 60)}h` : ''}
                          </div>
                        </div>
                        <div className="text-right">
                          <span className="font-mono font-bold text-slate-700 bg-white px-2 py-0.5 rounded border border-slate-200 block text-[11px]">
                            {item.ticketNumber}
                          </span>
                          <span className="text-[10px] text-slate-400 mt-0.5 block">{item.time}</span>
                          {item.paymentTiming === 'PAY_AT_ENTRY' && item.paidAmount != null ? (
                            <span className="inline-block mt-0.5 px-1.5 py-0.2 rounded text-[10px] font-bold bg-emerald-100 text-emerald-800">
                              Paid ₹{item.paidAmount} ({item.paymentMethod})
                            </span>
                          ) : (
                            <span className="inline-block mt-0.5 px-1.5 py-0.2 rounded text-[10px] font-bold bg-blue-50 text-blue-700">
                              Pay at Exit
                            </span>
                          )}
                        </div>
                      </div>
                    ))}
                  </div>
                )}
              </div>
            </div>
          </div>
        )}
      </main>
    </div>
  );
};
