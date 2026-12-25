import React, { useEffect, useRef, useState } from 'react';
import {
  X,
  Play,
  Pause,
  Share2,
  Lock,
  RotateCcw,
  Volume2,
  VolumeX
} from 'lucide-react';
import { DashcamClip, SpeedUnitOption } from '../types/dashcam';
import { strings, formatText } from '../i18n';

interface ClipPlayerModalProps {
  clip: DashcamClip;
  speedUnit: SpeedUnitOption;
  onClose: () => void;
}

const formatClock = (seconds: number): string => {
  const clamped = Math.max(0, Math.floor(seconds));
  const m = Math.floor(clamped / 60);
  const s = clamped % 60;
  return `${m.toString().padStart(2, '0')}:${s.toString().padStart(2, '0')}`;
};

const formatDateTime = (ms: number): string => {
  return new Date(ms).toLocaleString('en-US', {
    month: 'short',
    day: 'numeric',
    hour: '2-digit',
    minute: '2-digit',
    second: '2-digit',
    hour12: false
  });
};

export const ClipPlayerModal: React.FC<ClipPlayerModalProps> = ({
  clip,
  speedUnit,
  onClose
}) => {
  const hasRealVideo = Boolean(clip.videoBlobUrl);
  const canvasRef = useRef<HTMLCanvasElement | null>(null);
  const rafRef = useRef<number | null>(null);
  const lastFrameRef = useRef<number | null>(null);
  const roadOffsetRef = useRef(0);

  const [isPlaying, setIsPlaying] = useState(true);
  const [currentTime, setCurrentTime] = useState(0);
  const [playbackRate, setPlaybackRate] = useState<1 | 2 | 4>(1);
  const [isMuted, setIsMuted] = useState(!clip.hasAudio);
  const [shareNotice, setShareNotice] = useState<string | null>(null);

  const duration = Math.max(1, clip.durationSeconds);

  // Reset state whenever clip changes
  useEffect(() => {
    setIsPlaying(true);
    setCurrentTime(0);
    setPlaybackRate(1);
    roadOffsetRef.current = 0;
    lastFrameRef.current = null;
  }, [clip.id]);

  // Keyboard shortcuts: Escape closes, Space toggles play/pause for simulated replay
  useEffect(() => {
    const handleKeyDown = (e: KeyboardEvent) => {
      if (e.key === 'Escape') {
        onClose();
      } else if (e.key === ' ' && !hasRealVideo) {
        e.preventDefault();
        setIsPlaying((prev) => !prev);
      }
    };
    window.addEventListener('keydown', handleKeyDown);
    return () => window.removeEventListener('keydown', handleKeyDown);
  }, [hasRealVideo, onClose]);

  // Simulated dashcam playback loop & timer
  useEffect(() => {
    if (hasRealVideo || !isPlaying) {
      lastFrameRef.current = null;
      if (rafRef.current !== null) {
        cancelAnimationFrame(rafRef.current);
        rafRef.current = null;
      }
      return;
    }

    const tick = (now: number) => {
      if (lastFrameRef.current === null) {
        lastFrameRef.current = now;
      }
      const dtSec = Math.min(0.1, (now - lastFrameRef.current) / 1000);
      lastFrameRef.current = now;

      setCurrentTime((prev) => {
        const next = prev + dtSec * playbackRate;
        if (next >= duration) {
          setIsPlaying(false);
          return duration;
        }
        return next;
      });

      roadOffsetRef.current += dtSec * playbackRate * (clip.averageSpeedKmh > 0 ? clip.averageSpeedKmh : 60) * 0.45;
      rafRef.current = requestAnimationFrame(tick);
    };

    rafRef.current = requestAnimationFrame(tick);
    return () => {
      if (rafRef.current !== null) {
        cancelAnimationFrame(rafRef.current);
        rafRef.current = null;
      }
    };
  }, [hasRealVideo, isPlaying, playbackRate, duration, clip.averageSpeedKmh]);

  // Draw simulated dashcam road replay frame
  useEffect(() => {
    if (hasRealVideo) return;
    const canvas = canvasRef.current;
    if (!canvas) return;
    const ctx = canvas.getContext('2d');
    if (!ctx) return;

    const w = canvas.width;
    const h = canvas.height;
    const horizonY = h * 0.46;
    const centerX = w * 0.5;
    const progress = currentTime / duration;

    // Sky gradient (darker tint for protected / night-feeling clips)
    const sky = ctx.createLinearGradient(0, 0, 0, horizonY);
    if (clip.isProtected) {
      sky.addColorStop(0, '#120b14');
      sky.addColorStop(1, '#2a1a24');
    } else {
      sky.addColorStop(0, '#071324');
      sky.addColorStop(1, '#12314d');
    }
    ctx.fillStyle = sky;
    ctx.fillRect(0, 0, w, horizonY);

    // Subtle horizon glow
    const glow = ctx.createRadialGradient(centerX, horizonY, 10, centerX, horizonY, w * 0.45);
    glow.addColorStop(0, clip.isProtected ? 'rgba(245, 158, 11, 0.22)' : 'rgba(34, 211, 238, 0.18)');
    glow.addColorStop(1, 'rgba(0, 0, 0, 0)');
    ctx.fillStyle = glow;
    ctx.fillRect(0, 0, w, horizonY + 20);

    // Distant silhouette hills
    ctx.fillStyle = '#090e17';
    ctx.beginPath();
    ctx.moveTo(0, horizonY);
    for (let x = 0; x <= w; x += 40) {
      const ridge = Math.sin((x + roadOffsetRef.current * 0.15) * 0.012) * 14 + Math.cos(x * 0.025) * 8;
      ctx.lineTo(x, horizonY - 12 - Math.abs(ridge));
    }
    ctx.lineTo(w, horizonY);
    ctx.closePath();
    ctx.fill();

    // Ground shoulder
    ctx.fillStyle = '#0d1117';
    ctx.fillRect(0, horizonY, w, h - horizonY);

    // Asphalt trapezoid
    const roadTopW = w * 0.1;
    const roadBottomW = w * 0.88;
    const asphalt = ctx.createLinearGradient(0, horizonY, 0, h);
    asphalt.addColorStop(0, '#1e2430');
    asphalt.addColorStop(1, '#11161f');
    ctx.fillStyle = asphalt;
    ctx.beginPath();
    ctx.moveTo(centerX - roadTopW / 2, horizonY);
    ctx.lineTo(centerX + roadTopW / 2, horizonY);
    ctx.lineTo(centerX + roadBottomW / 2, h);
    ctx.lineTo(centerX - roadBottomW / 2, h);
    ctx.closePath();
    ctx.fill();

    // Shoulder edge lines
    ctx.strokeStyle = 'rgba(226, 232, 240, 0.72)';
    ctx.lineWidth = 3;
    ctx.beginPath();
    ctx.moveTo(centerX - roadTopW / 2, horizonY);
    ctx.lineTo(centerX - roadBottomW / 2 + 12, h);
    ctx.moveTo(centerX + roadTopW / 2, horizonY);
    ctx.lineTo(centerX + roadBottomW / 2 - 12, h);
    ctx.stroke();

    // Animated dashed center lane dividers
    const numSegments = 14;
    const scrollPhase = (roadOffsetRef.current * 0.06) % 1;
    for (let i = 0; i < numSegments; i++) {
      const t0 = Math.pow((i + scrollPhase) / numSegments, 2.2);
      const t1 = Math.pow((i + scrollPhase + 0.45) / numSegments, 2.2);
      if (t0 > 1) continue;
      const y0 = horizonY + t0 * (h - horizonY);
      const y1 = horizonY + Math.min(1, t1) * (h - horizonY);
      const halfW = 1.2 + t0 * 5.5;

      ctx.fillStyle = clip.isProtected ? 'rgba(251, 191, 36, 0.85)' : 'rgba(248, 250, 252, 0.85)';
      ctx.beginPath();
      ctx.moveTo(centerX - halfW * 0.6, y0);
      ctx.lineTo(centerX + halfW * 0.6, y0);
      ctx.lineTo(centerX + halfW, y1);
      ctx.lineTo(centerX - halfW, y1);
      ctx.closePath();
      ctx.fill();
    }

    // Subtle roadside guide posts rushing past
    for (let i = 0; i < 8; i++) {
      const t = Math.pow((i + scrollPhase) / 8, 2.3);
      if (t <= 0.04 || t > 1) continue;
      const y = horizonY + t * (h - horizonY);
      const curHalfRoad = (roadTopW + t * (roadBottomW - roadTopW)) / 2;
      const postH = 4 + t * 34;
      const postW = 2 + t * 4;
      ctx.fillStyle = 'rgba(203, 213, 225, 0.5)';
      ctx.fillRect(centerX - curHalfRoad - postW - t * 10, y - postH, postW, postH);
      ctx.fillRect(centerX + curHalfRoad + t * 10, y - postH, postW, postH);
    }

    // Slight dashcam lens vignette
    const vignette = ctx.createRadialGradient(centerX, h * 0.5, w * 0.25, centerX, h * 0.5, w * 0.72);
    vignette.addColorStop(0, 'rgba(0,0,0,0)');
    vignette.addColorStop(1, 'rgba(0,0,0,0.45)');
    ctx.fillStyle = vignette;
    ctx.fillRect(0, 0, w, h);

    // Subtle impact flash on protected incident clip around midpoint
    if (clip.isProtected && progress > 0.48 && progress < 0.54) {
      const intensity = 1 - Math.abs(progress - 0.51) / 0.03;
      ctx.fillStyle = `rgba(239, 68, 68, ${Math.max(0, intensity * 0.28)})`;
      ctx.fillRect(0, 0, w, h);
    }
  }, [hasRealVideo, currentTime, duration, clip.isProtected]);

  const handleTogglePlay = () => {
    if (currentTime >= duration) {
      setCurrentTime(0);
      setIsPlaying(true);
    } else {
      setIsPlaying((prev) => !prev);
    }
  };

  const handleSeek = (e: React.ChangeEvent<HTMLInputElement>) => {
    const val = parseFloat(e.target.value);
    if (Number.isFinite(val)) {
      setCurrentTime(val);
    }
  };

  const handleCycleSpeed = () => {
    setPlaybackRate((prev) => (prev === 1 ? 2 : prev === 2 ? 4 : 1));
  };

  const handleShare = () => {
    setShareNotice(strings.player.sharePrepared);
    setTimeout(() => setShareNotice(null), 3000);
  };

  const progressFraction = duration > 0 ? currentTime / duration : 0;
  const speedVariation = Math.sin(progressFraction * Math.PI * 3) * Math.max(0, (clip.maxSpeedKmh - clip.averageSpeedKmh) * 0.75);
  const displaySpeedKmh = Math.max(0, (clip.averageSpeedKmh || 0) + speedVariation);
  const displaySpeedText =
    speedUnit === 'MPH'
      ? `${Math.round(displaySpeedKmh * 0.621371)} ${strings.common.mphUpper}`
      : `${Math.round(displaySpeedKmh)} ${strings.common.kmhUpper}`;
  const displayTimestamp = clip.startTimeMillis + currentTime * 1000;
  const displayLat = clip.latitude + progressFraction * 0.008;
  const displayLng = clip.longitude + progressFraction * 0.005;
  const displayDistanceKm = (clip.distanceCoveredKm ?? 0) * progressFraction;

  return (
    <div
      className="fixed inset-0 z-60 bg-black/90 flex items-center justify-center p-4"
      onClick={(e) => {
        if (e.target === e.currentTarget) onClose();
      }}
    >
      <div className="bg-neutral-900 border border-neutral-700 rounded-2xl w-full max-w-2xl overflow-hidden shadow-2xl">
        {/* Header */}
        <div className="p-3 border-b border-neutral-800 flex items-center justify-between gap-2">
          <div className="min-w-0">
            <div className="flex items-center gap-2">
              <h3 className="text-sm font-bold text-white font-mono truncate">{clip.fileName}</h3>
              {clip.isProtected && (
                <span className="flex items-center gap-1 text-[9px] font-bold bg-amber-500/20 text-amber-300 border border-amber-500/40 px-1.5 py-0.5 rounded shrink-0">
                  <Lock className="w-2.5 h-2.5" />
                  {strings.common.lockedBadge}
                </span>
              )}
            </div>
            <p className="text-[11px] text-neutral-400">
              {formatText(strings.player.recordedMeta, {
                date: formatDateTime(clip.startTimeMillis),
                duration: clip.durationSeconds,
                resolution: clip.resolution
              })}
            </p>
          </div>
          <button
            type="button"
            onClick={onClose}
            className="p-1.5 rounded-lg bg-neutral-800 text-neutral-300 hover:text-white hover:bg-neutral-700 transition shrink-0"
            aria-label={strings.player.closeAria}
          >
            <X className="w-4 h-4" />
          </button>
        </div>

        {/* Video Area */}
        <div className="relative aspect-video bg-neutral-950 flex items-center justify-center overflow-hidden">
          {hasRealVideo ? (
            <video
              src={clip.videoBlobUrl}
              controls
              autoPlay
              playsInline
              muted={isMuted}
              className="w-full h-full object-contain bg-black"
            />
          ) : (
            <>
              <canvas
                ref={canvasRef}
                width={960}
                height={540}
                onClick={handleTogglePlay}
                className="w-full h-full object-cover cursor-pointer"
              />

              {/* Centered Play/Replay Overlay when paused */}
              {!isPlaying && (
                <button
                  type="button"
                  onClick={handleTogglePlay}
                  className="absolute inset-0 flex items-center justify-center bg-black/35 hover:bg-black/25 transition cursor-pointer"
                  aria-label={currentTime >= duration ? strings.player.replayAria : strings.player.playAria}
                >
                  <div className="w-16 h-16 rounded-full bg-cyan-500/90 hover:bg-cyan-400 text-neutral-950 flex items-center justify-center shadow-2xl transition">
                    {currentTime >= duration ? (
                      <RotateCcw className="w-7 h-7" />
                    ) : (
                      <Play className="w-7 h-7 fill-current ml-0.5" />
                    )}
                  </div>
                </button>
              )}

              {/* Replay Telemetry Overlay */}
              <div className="pointer-events-none absolute top-3 left-3 bg-black/75 backdrop-blur-sm px-2.5 py-1 rounded text-[10px] font-mono text-cyan-300 flex items-center gap-2 border border-white/10">
                <span>{formatText(strings.player.speedLabel, { speed: displaySpeedText })}</span>
                {clip.distanceCoveredKm !== undefined && (
                  <span>
                    {formatText(strings.player.distLabel, {
                      dist: speedUnit === 'MPH'
                        ? `${(displayDistanceKm * 0.621371).toFixed(2)} ${strings.common.miUpper}`
                        : `${displayDistanceKm.toFixed(2)} ${strings.common.kmUpper}`
                    })}
                  </span>
                )}
                <span className="hidden sm:inline">
                  {formatText(strings.player.gpsLabel, {
                    lat: displayLat.toFixed(4),
                    lng: displayLng.toFixed(4)
                  })}
                </span>
              </div>

              <div className="pointer-events-none absolute top-3 right-3 bg-black/75 backdrop-blur-sm px-2 py-0.5 rounded text-[9px] font-mono font-bold text-neutral-300 border border-white/10 flex items-center gap-1.5">
                <span className={`w-1.5 h-1.5 rounded-full ${isPlaying ? 'bg-emerald-400 animate-pulse' : 'bg-neutral-500'}`} />
                <span>{isPlaying ? strings.player.simulatedReplay : strings.player.paused}</span>
              </div>

              <div className="pointer-events-none absolute bottom-3 left-3 bg-black/75 backdrop-blur-sm px-2 py-1 rounded text-[10px] font-mono text-neutral-200 border border-white/10">
                {formatDateTime(displayTimestamp)}
              </div>

              <div className="pointer-events-none absolute bottom-3 right-3 bg-black/75 backdrop-blur-sm px-2 py-1 rounded text-[10px] font-mono text-neutral-400 border border-white/10">
                {formatText(strings.player.codecInfo, { resolution: clip.resolution })}
              </div>
            </>
          )}
        </div>

        {/* Transport Controls for Simulated Replay */}
        {!hasRealVideo && (
          <div className="px-3.5 py-2.5 bg-neutral-950/90 border-t border-neutral-800 space-y-2">
            <div className="flex items-center gap-2.5">
              <button
                type="button"
                onClick={handleTogglePlay}
                className="p-1.5 rounded-lg bg-cyan-600 hover:bg-cyan-500 text-white transition shrink-0"
                aria-label={isPlaying ? strings.player.pauseAria : strings.player.playAria}
              >
                {currentTime >= duration ? (
                  <RotateCcw className="w-4 h-4" />
                ) : isPlaying ? (
                  <Pause className="w-4 h-4 fill-current" />
                ) : (
                  <Play className="w-4 h-4 fill-current" />
                )}
              </button>

              <span className="font-mono text-[11px] text-neutral-300 tabular-nums w-10 text-right shrink-0">
                {formatClock(currentTime)}
              </span>

              <input
                type="range"
                min={0}
                max={duration}
                step={0.1}
                value={currentTime}
                onChange={handleSeek}
                className="flex-1 accent-cyan-400 cursor-pointer h-1.5 bg-neutral-800 rounded-lg"
                aria-label={strings.player.seekAria}
              />

              <span className="font-mono text-[11px] text-neutral-500 tabular-nums w-10 shrink-0">
                {formatClock(duration)}
              </span>

              <button
                type="button"
                onClick={handleCycleSpeed}
                className="px-2 py-1 rounded bg-neutral-800 hover:bg-neutral-700 border border-neutral-700 text-[10px] font-mono font-bold text-cyan-300 shrink-0"
                title={strings.player.speedTooltip}
              >
                {playbackRate}x
              </button>

              <button
                type="button"
                onClick={() => setIsMuted((prev) => !prev)}
                className="p-1.5 rounded bg-neutral-800 hover:bg-neutral-700 border border-neutral-700 text-neutral-300 shrink-0"
                title={isMuted ? strings.player.unmuteTooltip : strings.player.muteTooltip}
              >
                {isMuted ? <VolumeX className="w-3.5 h-3.5" /> : <Volume2 className="w-3.5 h-3.5" />}
              </button>
            </div>
          </div>
        )}

        {/* Footer */}
        <div className="p-3 bg-neutral-950 border-t border-neutral-800/80 flex items-center justify-between gap-2">
          <span className="text-xs text-neutral-400 font-mono">
            {formatText(strings.player.containerInfo, { sizeMb: (clip.fileSizeBytes / 1e6).toFixed(0) })}
          </span>
          <div className="flex items-center gap-2">
            {shareNotice && (
              <span className="text-[11px] text-emerald-400 font-mono">
                {shareNotice}
              </span>
            )}
            <button
              type="button"
              onClick={handleShare}
              className="flex items-center gap-1.5 px-3 py-1.5 bg-cyan-600 hover:bg-cyan-500 text-white rounded-lg text-xs font-semibold transition"
            >
              <Share2 className="w-3.5 h-3.5" />
              <span>{strings.player.shareBtn}</span>
            </button>
          </div>
        </div>
      </div>
    </div>
  );
};
