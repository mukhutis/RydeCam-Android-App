import React, { useState } from 'react';
import {
  X,
  Lock,
  Unlock,
  Trash2,
  Play,
  AlertTriangle,
  Clock,
  HardDrive,
  Gauge,
  PlusCircle,
  Video
} from 'lucide-react';
import { DashcamClip, StorageStats, SpeedUnitOption } from '../types/dashcam';
import { ClipPlayerModal } from './ClipPlayerModal';
import { strings, formatText } from '../i18n';

interface GalleryModalProps {
  isOpen: boolean;
  onClose: () => void;
  clips: DashcamClip[];
  storageStats: StorageStats;
  speedUnit?: SpeedUnitOption;
  onToggleProtection: (clipId: string) => void;
  onDeleteClip: (clipId: string) => void;
  onAddSimulatedClip: () => void;
}

export const GalleryModal: React.FC<GalleryModalProps> = ({
  isOpen,
  onClose,
  clips,
  storageStats,
  speedUnit = 'KMH',
  onToggleProtection,
  onDeleteClip,
  onAddSimulatedClip
}) => {
  const [activeTab, setActiveTab] = useState<'normal' | 'protected'>('normal');
  const [selectedClip, setSelectedClip] = useState<DashcamClip | null>(null);
  const [deleteCandidate, setDeleteCandidate] = useState<DashcamClip | null>(null);

  if (!isOpen) return null;

  const normalClips = clips.filter(c => !c.isProtected);
  const protectedClips = clips.filter(c => c.isProtected);
  const displayedClips = activeTab === 'normal' ? normalClips : protectedClips;

  const formatDate = (ms: number) => {
    const d = new Date(ms);
    return d.toLocaleString('en-US', {
      month: 'short',
      day: 'numeric',
      hour: '2-digit',
      minute: '2-digit',
      second: '2-digit',
      hour12: false
    });
  };

  return (
    <div className="fixed inset-0 z-50 bg-black/85 backdrop-blur-md flex items-center justify-center p-3 sm:p-6 select-none animate-fadeIn">
      <div className="bg-neutral-900 border border-neutral-700/80 rounded-2xl w-full max-w-4xl max-h-[90vh] flex flex-col shadow-2xl overflow-hidden">

        {/* Modal Header */}
        <div className="p-4 border-b border-neutral-800 flex items-center justify-between bg-neutral-950/70">
          <div>
            <h2 className="text-base font-bold text-white tracking-wide flex items-center gap-2">
              <Video className="w-5 h-5 text-cyan-400" />
              <span>{strings.gallery.title}</span>
            </h2>
            <p className="text-xs text-neutral-400">
              {formatText(strings.gallery.subtitle, {
                used: (storageStats.usedBytes / (1024 * 1024 * 1024)).toFixed(1),
                quota: (
                  (storageStats.effectiveQuotaBytes > 0 ? storageStats.effectiveQuotaBytes : storageStats.quotaBytes) /
                  (1024 * 1024 * 1024)
                ).toFixed(storageStats.effectiveQuotaBytes < 1024 * 1024 * 1024 ? 1 : 0)
              })}
            </p>
          </div>

          <div className="flex items-center gap-2">
            <button
              onClick={onAddSimulatedClip}
              className="flex items-center gap-1.5 px-3 py-1.5 bg-neutral-800 hover:bg-neutral-700 text-cyan-300 rounded-lg text-xs font-semibold border border-neutral-700 transition"
              title={strings.gallery.addTestSegmentTitle}
            >
              <PlusCircle className="w-3.5 h-3.5 text-cyan-400" />
              <span>{strings.gallery.addTestSegment}</span>
            </button>

            <button
              onClick={onClose}
              aria-label={strings.common.close}
              className="p-1.5 rounded-lg bg-neutral-800 hover:bg-neutral-700 text-neutral-300 transition"
            >
              <X className="w-5 h-5" />
            </button>
          </div>
        </div>

        {/* Navigation Tabs */}
        <div className="flex border-b border-neutral-800 bg-neutral-950/40 px-4">
          <button
            onClick={() => setActiveTab('normal')}
            className={`py-3 px-4 text-xs font-bold tracking-wide border-b-2 transition flex items-center gap-2 ${
              activeTab === 'normal'
                ? 'border-cyan-400 text-cyan-300'
                : 'border-transparent text-neutral-400 hover:text-neutral-200'
            }`}
          >
            <span>{strings.gallery.tabNormal}</span>
            <span className="bg-neutral-800 text-neutral-300 px-2 py-0.5 rounded-full text-[10px]">
              {normalClips.length}
            </span>
          </button>

          <button
            onClick={() => setActiveTab('protected')}
            className={`py-3 px-4 text-xs font-bold tracking-wide border-b-2 transition flex items-center gap-2 ${
              activeTab === 'protected'
                ? 'border-amber-400 text-amber-300'
                : 'border-transparent text-neutral-400 hover:text-neutral-200'
            }`}
          >
            <Lock className="w-3.5 h-3.5 text-amber-400" />
            <span>{strings.gallery.tabProtected}</span>
            <span className="bg-amber-950 text-amber-300 border border-amber-800/80 px-2 py-0.5 rounded-full text-[10px]">
              {protectedClips.length}
            </span>
          </button>
        </div>

        {/* Clip List View */}
        <div className="flex-1 overflow-y-auto p-4 space-y-3">
          {displayedClips.length === 0 ? (
            <div className="text-center py-16 text-neutral-400">
              <Video className="w-12 h-12 mx-auto mb-3 text-neutral-600" />
              <p className="text-sm font-semibold text-neutral-300">
                {activeTab === 'normal'
                  ? strings.gallery.emptyNormalTitle
                  : strings.gallery.emptyProtectedTitle}
              </p>
              <p className="text-xs text-neutral-500 mt-1">
                {activeTab === 'normal'
                  ? strings.gallery.emptyNormalBody
                  : strings.gallery.emptyProtectedBody}
              </p>
            </div>
          ) : (
            displayedClips.map(clip => (
              <div
                key={clip.id}
                className="bg-neutral-950/60 border border-neutral-800/90 rounded-xl p-3.5 flex flex-col sm:flex-row sm:items-center justify-between gap-3 hover:border-neutral-700 transition"
              >
                {/* Thumbnail & Title (entire block clickable to play) */}
                <button
                  type="button"
                  onClick={() => setSelectedClip(clip)}
                  className="flex items-center gap-3 flex-1 min-w-0 text-left cursor-pointer group focus:outline-none focus-visible:ring-2 focus-visible:ring-cyan-400 rounded-lg"
                  title={formatText(strings.gallery.playClipTitle, { fileName: clip.fileName })}
                >
                  <div
                    className="relative w-24 h-16 rounded-lg bg-neutral-800 border border-neutral-700/80 overflow-hidden flex items-center justify-center shrink-0"
                    style={{ backgroundColor: clip.thumbnailColor || '#0f172a' }}
                  >
                    <Play className="w-6 h-6 text-white/80 group-hover:scale-110 group-hover:text-cyan-300 transition fill-current" />
                    <span className="absolute bottom-1 right-1 bg-black/80 text-[9px] font-mono font-bold text-white px-1 rounded">
                      {clip.durationSeconds}s
                    </span>
                  </div>

                  <div className="min-w-0">
                    <div className="flex flex-wrap items-center gap-2">
                      <span className="font-mono text-xs font-bold text-white group-hover:text-cyan-300 group-hover:underline tracking-tight transition truncate">
                        {clip.fileName}
                      </span>
                      <span
                        className={`text-[9px] font-bold px-1.5 py-0.5 rounded uppercase border ${
                          clip.resolution === '4K'
                            ? 'bg-amber-950/60 text-amber-300 border-amber-800/60'
                            : 'bg-cyan-950/60 text-cyan-300 border-cyan-800/60'
                        }`}
                      >
                        {clip.resolution}
                      </span>
                      {clip.isProtected && (
                        <span className="flex items-center gap-1 text-[9px] font-bold bg-amber-500/20 text-amber-300 border border-amber-500/40 px-1.5 py-0.5 rounded">
                          <Lock className="w-2.5 h-2.5" />
                          <span>{strings.common.lockedBadge}</span>
                        </span>
                      )}
                    </div>

                    <div className="flex flex-wrap items-center gap-3 text-[11px] text-neutral-400 font-mono mt-1">
                      <span className="flex items-center gap-1">
                        <Clock className="w-3 h-3 text-neutral-500" />
                        {formatDate(clip.startTimeMillis)}
                      </span>
                      <span className="flex items-center gap-1">
                        <HardDrive className="w-3 h-3 text-neutral-500" />
                        {(clip.fileSizeBytes / (1024 * 1024)).toFixed(0)} {strings.common.mb}
                      </span>
                      {clip.maxSpeedKmh > 0 && (
                        <span className="flex items-center gap-1 text-emerald-400">
                          <Gauge className="w-3 h-3 text-emerald-500" />
                          {formatText(strings.gallery.peakLabel, {
                            value: speedUnit === 'MPH'
                              ? `${Math.round(clip.maxSpeedKmh * 0.621371)} ${strings.common.mph}`
                              : `${Math.round(clip.maxSpeedKmh)} ${strings.common.kmh}`
                          })}
                        </span>
                      )}
                      {clip.distanceCoveredKm !== undefined && (
                        <span className="flex items-center gap-1 text-cyan-400">
                          <span>•</span>
                          {formatText(strings.gallery.distLabel, {
                            value: speedUnit === 'MPH'
                              ? `${(clip.distanceCoveredKm * 0.621371).toFixed(1)} ${strings.common.mi}`
                              : `${clip.distanceCoveredKm.toFixed(1)} ${strings.common.km}`
                          })}
                        </span>
                      )}
                    </div>

                    {clip.triggerReason && (
                      <p className="text-[10px] text-amber-300 font-semibold mt-1">
                        {formatText(strings.gallery.triggerLabel, { reason: clip.triggerReason })}
                      </p>
                    )}
                  </div>
                </button>

                {/* Actions */}
                <div className="flex items-center gap-2 self-end sm:self-center shrink-0">
                  <button
                    onClick={() => onToggleProtection(clip.id)}
                    className={`p-2 rounded-lg border text-xs font-semibold flex items-center gap-1 transition ${
                      clip.isProtected
                        ? 'bg-amber-950/70 border-amber-700/80 text-amber-300 hover:bg-amber-900'
                        : 'bg-neutral-800 border-neutral-700 text-neutral-400 hover:text-white'
                    }`}
                    title={clip.isProtected ? strings.gallery.unlockTitle : strings.gallery.lockTitle}
                  >
                    {clip.isProtected ? <Lock className="w-3.5 h-3.5" /> : <Unlock className="w-3.5 h-3.5" />}
                    <span className="hidden sm:inline">
                      {clip.isProtected ? strings.gallery.protectedBtn : strings.gallery.lockBtn}
                    </span>
                  </button>

                  <button
                    onClick={() => setSelectedClip(clip)}
                    className="p-2 bg-neutral-800 hover:bg-neutral-700 text-cyan-300 rounded-lg border border-neutral-700 transition"
                    title={strings.gallery.playBtnTitle}
                  >
                    <Play className="w-3.5 h-3.5 fill-current" />
                  </button>

                  <button
                    onClick={() => setDeleteCandidate(clip)}
                    className="p-2 bg-neutral-800 hover:bg-red-950/80 hover:text-red-300 text-neutral-400 rounded-lg border border-neutral-700 transition"
                    title={strings.gallery.deleteBtnTitle}
                  >
                    <Trash2 className="w-3.5 h-3.5" />
                  </button>
                </div>
              </div>
            ))
          )}
        </div>

        {/* Video Player Modal Replay */}
        {selectedClip && (
          <ClipPlayerModal
            clip={selectedClip}
            speedUnit={speedUnit}
            onClose={() => setSelectedClip(null)}
          />
        )}

        {/* Delete Confirmation Alert */}
        {deleteCandidate && (
          <div className="fixed inset-0 z-60 bg-black/85 flex items-center justify-center p-4">
            <div className="bg-neutral-900 border border-neutral-700 rounded-xl p-5 max-w-sm w-full text-center shadow-2xl">
              <AlertTriangle className="w-10 h-10 text-red-500 mx-auto mb-2" />
              <h3 className="text-base font-bold text-white mb-1">
                {deleteCandidate.isProtected
                  ? strings.gallery.deleteProtectedTitle
                  : strings.gallery.deleteNormalTitle}
              </h3>
              <p className="text-xs text-neutral-300 mb-4 leading-relaxed">
                {deleteCandidate.isProtected
                  ? strings.gallery.deleteProtectedBody
                  : strings.gallery.deleteNormalBody}
              </p>
              <div className="flex gap-3">
                <button
                  onClick={() => setDeleteCandidate(null)}
                  className="flex-1 py-2 rounded-lg bg-neutral-800 text-neutral-300 font-semibold text-xs border border-neutral-700"
                >
                  {strings.common.cancel}
                </button>
                <button
                  onClick={() => {
                    onDeleteClip(deleteCandidate.id);
                    setDeleteCandidate(null);
                  }}
                  className="flex-1 py-2 rounded-lg bg-red-600 hover:bg-red-500 text-white font-semibold text-xs shadow-lg shadow-red-600/40"
                >
                  {strings.gallery.deleteConfirmBtn}
                </button>
              </div>
            </div>
          </div>
        )}

      </div>
    </div>
  );
};
