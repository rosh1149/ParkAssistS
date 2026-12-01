import React from 'react';

/**
 * Validated categorical slots (light surface), assigned in fixed order and never cycled.
 * Slots 2–5 sit below 3:1 contrast on white, so every chart using them also shows values in a legend or table.
 */
export const SERIES = ['#257de0', '#f47230', '#00b894', '#f2a600', '#ee7fac'] as const;
/** Single-hue sequential ramp (light → dark) for magnitude, e.g. the heatmap. */
export const SEQUENTIAL = ['#eef5fe', '#cce3fd', '#9dc8f7', '#6aabf1', '#338ced', '#2370cd', '#1757ac', '#0e3d7e'] as const;
export const NEUTRAL_FILL = '#cbd5e1';
export const EMPTY_FILL = '#eef2f6';
export const GRID = '#e2e8f0';
export const AXIS_TICK = { fill: '#64748b', fontSize: 11 } as const;

export const ChartTooltip: React.FC<{
  active?: boolean;
  label?: React.ReactNode;
  payload?: { name?: string; value?: number | string; color?: string; dataKey?: string | number }[];
  format?: (value: number, key: string) => string;
  labelFormat?: (label: React.ReactNode) => React.ReactNode;
}> = ({ active, payload, label, format, labelFormat }) => {
  if (!active || !payload || payload.length === 0) return null;
  return (
    <div className="rounded-lg border border-slate-200 bg-white px-3 py-2 text-xs shadow-lg">
      {label !== undefined && <p className="mb-1 font-semibold text-slate-900">{labelFormat ? labelFormat(label) : label}</p>}
      {payload.map((item) => (
        <p key={String(item.dataKey ?? item.name)} className="flex items-center gap-2 text-slate-700">
          <span className="h-2 w-2 rounded-sm" style={{ background: item.color }} aria-hidden />
          <span>{item.name}</span>
          <span className="ml-auto pl-3 font-semibold tabular-nums text-slate-900">
            {format ? format(Number(item.value), String(item.dataKey)) : item.value}
          </span>
        </p>
      ))}
    </div>
  );
};

export const LegendList: React.FC<{ items: { label: string; color: string; value?: React.ReactNode; detail?: React.ReactNode }[] }> = ({ items }) => (
  <ul className="space-y-1.5 text-sm">
    {items.map((item) => (
      <li key={item.label} className="flex items-center gap-2">
        <span className="h-2.5 w-2.5 shrink-0 rounded-sm" style={{ background: item.color }} aria-hidden />
        <span className="text-slate-700">{item.label}</span>
        {item.value !== undefined && <span className="ml-auto font-semibold tabular-nums text-slate-900">{item.value}</span>}
        {item.detail !== undefined && <span className="w-14 text-right text-xs tabular-nums text-slate-500">{item.detail}</span>}
      </li>
    ))}
  </ul>
);

export const InlineLegend: React.FC<{ items: { label: string; color: string }[] }> = ({ items }) => (
  <div className="flex flex-wrap items-center gap-x-4 gap-y-1 text-xs text-slate-600">
    {items.map((item) => (
      <span key={item.label} className="inline-flex items-center gap-1.5">
        <span className="h-2.5 w-2.5 rounded-sm" style={{ background: item.color }} aria-hidden />
        {item.label}
      </span>
    ))}
  </div>
);
