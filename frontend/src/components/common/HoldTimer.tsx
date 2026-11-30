import React, { useState, useEffect } from 'react';
import { Timer, AlertTriangle } from 'lucide-react';
import { useLanguage } from '../../context/LanguageContext';

interface HoldTimerProps {
  expiresAt: string; // ISO timestamp
  onExpired?: () => void;
  className?: string;
}

export const HoldTimer: React.FC<HoldTimerProps> = ({ expiresAt, onExpired, className = '' }) => {
  const { t } = useLanguage();
  const [secondsRemaining, setSecondsRemaining] = useState<number>(() => {
    const diff = Math.floor((new Date(expiresAt).getTime() - Date.now()) / 1000);
    return Math.max(0, diff);
  });

  useEffect(() => {
    const updateCountdown = () => {
      const diff = Math.floor((new Date(expiresAt).getTime() - Date.now()) / 1000);
      if (diff <= 0) {
        setSecondsRemaining(0);
        if (onExpired) onExpired();
      } else {
        setSecondsRemaining(diff);
      }
    };

    updateCountdown();
    const interval = setInterval(updateCountdown, 1000);
    return () => clearInterval(interval);
  }, [expiresAt, onExpired]);

  const isUrgent = secondsRemaining <= 30;
  const isExpired = secondsRemaining === 0;

  const formatTime = (secs: number) => {
    const m = Math.floor(secs / 60);
    const s = secs % 60;
    return `${m}:${s < 10 ? '0' : ''}${s}`;
  };

  return (
    <div
      className={`inline-flex items-center gap-2 px-3 py-1.5 rounded-lg font-mono text-sm font-bold border transition-colors ${
        isExpired
          ? 'bg-red-100 text-red-800 border-red-300 animate-pulse'
          : isUrgent
          ? 'bg-amber-100 text-amber-900 border-amber-300 animate-pulse'
          : 'bg-blue-50 text-blue-900 border-blue-200'
      } ${className}`}
    >
      {isUrgent || isExpired ? (
        <AlertTriangle className="w-4 h-4 text-amber-600 shrink-0" />
      ) : (
        <Timer className="w-4 h-4 text-blue-600 shrink-0" />
      )}
      <span>
        {isExpired
          ? t('EXPIRED')
          : `${t('holdExpiresIn')} ${formatTime(secondsRemaining)}`}
      </span>
    </div>
  );
};
