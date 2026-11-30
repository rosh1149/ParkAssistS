import React from 'react';
import { useLanguage } from '../../context/LanguageContext';
import { translations } from '../../i18n/translations';

interface BadgeProps {
  status: string;
  size?: 'sm' | 'md';
  className?: string;
}

export const Badge: React.FC<BadgeProps> = ({ status, size = 'md', className = '' }) => {
  const { t } = useLanguage();

  const getStyle = () => {
    switch (status) {
      case 'AVAILABLE':
        return 'bg-emerald-100 text-emerald-800 border-emerald-300';
      case 'OCCUPIED':
        return 'bg-red-100 text-red-800 border-red-300';
      case 'HELD':
        return 'bg-amber-100 text-amber-800 border-amber-300';
      case 'BLOCKED':
        return 'bg-slate-200 text-slate-700 border-slate-400';
      case 'FULL':
        return 'bg-rose-100 text-rose-800 border-rose-300';
      case 'ACTIVE':
        return 'bg-blue-100 text-blue-800 border-blue-300';
      case 'COMPLETED':
        return 'bg-emerald-100 text-emerald-800 border-emerald-300';
      case 'CANCELLED':
        return 'bg-slate-100 text-slate-800 border-slate-300';
      case 'EXPIRED':
        return 'bg-gray-200 text-gray-700 border-gray-400';
      default:
        return 'bg-slate-100 text-slate-800 border-slate-300';
    }
  };

  const sizeClass = size === 'sm' ? 'px-2 py-0.5 text-xs' : 'px-2.5 py-1 text-xs font-semibold';
  const labelKey = status as keyof typeof translations['en'];
  const labelText = t(labelKey) || status;

  return (
    <span
      className={`inline-flex items-center rounded-full font-medium border uppercase tracking-wider ${getStyle()} ${sizeClass} ${className}`}
    >
      {labelText}
    </span>
  );
};
