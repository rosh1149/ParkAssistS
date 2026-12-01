import React, { useCallback, useEffect, useState } from 'react';
import { Car, Clock3, MapPin, RefreshCw, Search } from 'lucide-react';
import { apiClient, getErrorMessage } from '../../api/client';
import { FACILITY_TYPE_LABELS } from '../../platform/labels';
import { Banner, Button, EmptyState, Input, ProgressBar, Skeleton, StatusPill } from '../../components/ui';
import { count } from '../../lib/format';

interface PublicFacility {
  id: string;
  code: string | null;
  name: string;
  facilityType: string;
  address: string | null;
  city: string | null;
  state: string | null;
  operatingHours: string | null;
  description: string | null;
  totalSpaces: number;
  availableSpaces: number;
}

/** Public page: drivers can find active facilities and see how many spaces are free right now. */
export const FindParkingPage: React.FC = () => {
  const [q, setQ] = useState('');
  const [query, setQuery] = useState('');
  const [items, setItems] = useState<PublicFacility[] | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [loading, setLoading] = useState(false);

  useEffect(() => { const t = window.setTimeout(() => setQuery(q.trim()), 300); return () => window.clearTimeout(t); }, [q]);

  const load = useCallback(() => {
    setLoading(true);
    apiClient.get<PublicFacility[]>('/public/facilities', { params: query ? { q: query } : undefined })
      .then((res) => { setItems(res.data); setError(null); })
      .catch((err) => setError(getErrorMessage(err)))
      .finally(() => setLoading(false));
  }, [query]);
  useEffect(() => { load(); }, [load]);
  useEffect(() => { const t = window.setInterval(load, 60000); return () => window.clearInterval(t); }, [load]);

  return (
    <div className="min-h-screen bg-slate-50">
      <header className="border-b border-slate-200 bg-white">
        <div className="mx-auto flex h-16 max-w-5xl items-center justify-between px-4">
          <a href="/" className="flex items-center gap-2 font-semibold text-slate-900">
            <span className="inline-flex h-9 w-9 items-center justify-center rounded-xl bg-slate-900 text-white"><Car className="h-5 w-5" /></span>
            ParkAssist
          </a>
          <a href="/" className="text-sm font-medium text-slate-600 hover:text-slate-900">Staff sign-in</a>
        </div>
      </header>
      <main className="mx-auto max-w-5xl space-y-6 px-4 py-8">
        <div>
          <h1 className="text-2xl font-semibold tracking-tight text-slate-900">Find parking</h1>
          <p className="text-sm text-slate-500">Live availability at ParkAssist facilities. Updates every minute.</p>
        </div>
        <div className="flex gap-3">
          <div className="relative flex-1">
            <Search className="pointer-events-none absolute left-3 top-1/2 h-4 w-4 -translate-y-1/2 text-slate-400" />
            <Input aria-label="Search by name, city or area" className="pl-9" placeholder="Search by name, city or area" value={q} onChange={(e) => setQ(e.target.value)} />
          </div>
          <Button variant="secondary" icon={<RefreshCw className={`h-4 w-4 ${loading ? 'animate-spin' : ''}`} />} onClick={load}>Refresh</Button>
        </div>
        {error && <Banner tone="danger">{error}</Banner>}
        {!items ? (
          <div className="grid gap-4 sm:grid-cols-2"><Skeleton className="h-40" /><Skeleton className="h-40" /></div>
        ) : items.length === 0 ? (
          <div className="rounded-2xl border border-slate-200 bg-white"><EmptyState icon={<MapPin className="h-6 w-6" />} title={query ? 'No facilities match your search' : 'No facilities are open yet'} /></div>
        ) : (
          <ul className="grid gap-4 sm:grid-cols-2">
            {items.map((f) => {
              const pct = f.totalSpaces ? f.availableSpaces / f.totalSpaces : 0;
              const tone = f.availableSpaces === 0 ? 'danger' : pct < 0.15 ? 'warning' : 'success';
              return (
                <li key={f.id} className="rounded-2xl border border-slate-200 bg-white p-5 shadow-sm">
                  <div className="flex items-start justify-between gap-3">
                    <div className="min-w-0">
                      <h2 className="font-semibold text-slate-900">{f.name}</h2>
                      <p className="text-xs text-slate-500">{FACILITY_TYPE_LABELS[f.facilityType] ?? f.facilityType}</p>
                    </div>
                    <StatusPill tone={tone}>{f.availableSpaces === 0 ? 'Full' : `${count(f.availableSpaces)} free`}</StatusPill>
                  </div>
                  <p className="mt-3 flex items-start gap-1.5 text-sm text-slate-600"><MapPin className="mt-0.5 h-4 w-4 shrink-0 text-slate-400" />{[f.address, f.city, f.state].filter(Boolean).join(', ') || '—'}</p>
                  {f.operatingHours && <p className="mt-1 flex items-center gap-1.5 text-sm text-slate-600"><Clock3 className="h-4 w-4 text-slate-400" />{f.operatingHours}</p>}
                  <div className="mt-4 space-y-1.5">
                    <ProgressBar value={f.totalSpaces - f.availableSpaces} max={f.totalSpaces} tone={tone === 'success' ? 'brand' : tone} label="Occupancy" />
                    <p className="text-xs text-slate-500">{count(f.availableSpaces)} of {count(f.totalSpaces)} spaces available</p>
                  </div>
                  {f.description && <p className="mt-3 line-clamp-2 text-xs text-slate-500">{f.description}</p>}
                </li>
              );
            })}
          </ul>
        )}
      </main>
    </div>
  );
};
