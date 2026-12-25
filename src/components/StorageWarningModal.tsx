import React, { useEffect } from 'react';
import { X, AlertTriangle, HardDrive, Settings as SettingsIcon, FolderOpen } from 'lucide-react';
import { StorageAllocationCheck } from '../services/storageManager';
import { strings, formatText } from '../i18n';

interface StorageWarningModalProps {
  isOpen: boolean;
  checkResult: StorageAllocationCheck;
  onClose: () => void;
  onOpenSettings: () => void;
  onOpenClips: () => void;
}

function formatStorageBytes(bytes: number): string {
  const safe = Math.max(0, bytes);
  const gb = safe / (1024 * 1024 * 1024);
  if (gb >= 1) {
    return `${gb.toFixed(1)} ${strings.common.gb}`;
  }
  const mb = Math.round(safe / (1024 * 1024));
  return `${mb} ${strings.common.mb}`;
}

export const StorageWarningModal: React.FC<StorageWarningModalProps> = ({
  isOpen,
  checkResult,
  onClose,
  onOpenSettings,
  onOpenClips
}) => {
  useEffect(() => {
    if (!isOpen) return;
    const handleKeyDown = (event: KeyboardEvent) => {
      if (event.key === 'Escape') {
        onClose();
      }
    };
    window.addEventListener('keydown', handleKeyDown);
    return () => window.removeEventListener('keydown', handleKeyDown);
  }, [isOpen, onClose]);

  if (!isOpen) return null;

  const availableText = formatStorageBytes(checkResult.freeDeviceBytes);
  const shortfallText = formatStorageBytes(checkResult.shortfallBytes);
  const usedText = formatStorageBytes(checkResult.usedByAppBytes);

  return (
    <div
      className="fixed inset-0 z-50 flex items-center justify-center bg-black/80 backdrop-blur-sm p-4"
      onClick={onClose}
      role="dialog"
      aria-modal="true"
      aria-labelledby="storage-warning-title"
    >
      <div
        className="w-full max-w-md bg-neutral-950 border border-amber-500/40 rounded-2xl shadow-2xl overflow-hidden text-white"
        onClick={(e) => e.stopPropagation()}
      >
        <div className="flex items-start justify-between gap-3 px-5 pt-5 pb-3">
          <div className="flex items-center gap-3">
            <div className="w-10 h-10 rounded-xl bg-amber-500/15 border border-amber-500/30 flex items-center justify-center shrink-0">
              <AlertTriangle className="w-5 h-5 text-amber-400" />
            </div>
            <h2
              id="storage-warning-title"
              className="text-base font-bold tracking-wide text-white"
            >
              {strings.storageAlert.title}
            </h2>
          </div>
          <button
            type="button"
            onClick={onClose}
            aria-label={strings.storageAlert.closeAria}
            className="p-1.5 rounded-lg text-neutral-400 hover:text-white hover:bg-neutral-800 transition-colors cursor-pointer"
          >
            <X className="w-5 h-5" />
          </button>
        </div>

        <div className="px-5 pb-5 space-y-4">
          <div className="space-y-1.5 text-sm text-neutral-200 leading-relaxed">
            <p>
              {formatText(strings.storageAlert.body, {
                quota: checkResult.quotaGb,
                available: availableText
              })}
            </p>
            {checkResult.usedByAppBytes > 0 && (
              <p className="text-xs text-neutral-400">
                {formatText(strings.storageAlert.existingRecordings, { used: usedText })}
              </p>
            )}
          </div>

          <div className="grid grid-cols-3 gap-2 bg-neutral-900/90 border border-neutral-800 rounded-xl p-3 text-center">
            <div>
              <div className="text-[10px] uppercase tracking-wider text-neutral-400">
                {strings.storageAlert.statSelectedLabel}
              </div>
              <div className="mt-1 text-sm font-bold text-white tabular-nums">
                {formatText(strings.storageAlert.quotaValue, { quota: checkResult.quotaGb })}
              </div>
            </div>
            <div>
              <div className="text-[10px] uppercase tracking-wider text-neutral-400">
                {strings.storageAlert.statAvailableLabel}
              </div>
              <div className="mt-1 text-sm font-bold text-amber-400 tabular-nums">
                {availableText}
              </div>
            </div>
            <div>
              <div className="text-[10px] uppercase tracking-wider text-neutral-400">
                {strings.storageAlert.statShortfallLabel}
              </div>
              <div className="mt-1 text-sm font-bold text-red-400 tabular-nums">
                {shortfallText}
              </div>
            </div>
          </div>

          <p className="text-xs text-neutral-300 leading-relaxed">
            {formatText(strings.storageAlert.recommendation, { shortfall: shortfallText })}
          </p>

          <div className="flex flex-col gap-2 pt-1">
            <button
              type="button"
              onClick={() => {
                onClose();
                onOpenClips();
              }}
              className="w-full py-2.5 px-4 rounded-xl bg-amber-500 hover:bg-amber-400 text-black font-bold text-sm flex items-center justify-center gap-2 transition-colors cursor-pointer"
            >
              <FolderOpen className="w-4 h-4" />
              {strings.storageAlert.openClipsBtn}
            </button>
            <div className="grid grid-cols-2 gap-2">
              <button
                type="button"
                onClick={() => {
                  onClose();
                  onOpenSettings();
                }}
                className="py-2 px-3 rounded-xl bg-neutral-900 hover:bg-neutral-800 border border-neutral-700 text-white text-sm font-medium flex items-center justify-center gap-1.5 transition-colors cursor-pointer"
              >
                <SettingsIcon className="w-4 h-4" />
                {strings.storageAlert.openSettingsBtn}
              </button>
              <button
                type="button"
                onClick={onClose}
                className="py-2 px-3 rounded-xl bg-neutral-900/60 hover:bg-neutral-800 border border-neutral-800 text-neutral-300 hover:text-white text-sm font-medium flex items-center justify-center gap-1.5 transition-colors cursor-pointer"
              >
                <HardDrive className="w-4 h-4" />
                {strings.storageAlert.closeBtn}
              </button>
            </div>
          </div>
        </div>
      </div>
    </div>
  );
};
