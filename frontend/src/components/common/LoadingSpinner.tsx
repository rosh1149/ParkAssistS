import React from 'react';
import { Loader2 } from 'lucide-react';
import { useLanguage } from '../../context/LanguageContext';

interface LoadingSpinnerProps {
  message?: string;
  size?: 'sm' | 'md' | 'lg';
  className?: string;
}

export const LoadingSpinner: React.FC<LoadingSpinnerProps> = ({
  message,
  size = 'md',
  className = '',
}) => {
  const { t } = useLanguage();

  const sizeClasses = {
    sm: 'w-4 h-4',
    md: 'w-6 h-6',
    lg: 'w-10 h-10',
  };

  return (
    <div className={`flex flex-col items-center justify-center py-8 gap-3 text-slate-500 ${className}`}>
      <Loader2 className={`${sizeClasses[size]} animate-spin text-brand-600`} />
      <span className="text-sm font-medium">{message || t('loading')}</span>
    </div>
  );
};
