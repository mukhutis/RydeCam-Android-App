import React, { useState } from 'react';
import {
  ShieldAlert,
  Map,
  Settings,
  FolderOpen,
  Mic,
  MicOff,
  Battery,
  BatteryCharging,
  BatteryFull,
  BatteryMedium,
  BatteryLow,
  BatteryWarning,
  Thermometer,
  Lock,
  Play,
  Square,
  Zap,
  Activity,
  Layers,
  Sparkles,
  Video,
  Navigation,
  Volume2,
  VolumeX,
  Eye,
  AlertTriangle,
  Moon,
  Sun,
  ArrowLeftRight
} from 'lucide-react';
import {
  StorageStats,
  TelemetryData,
  VideoResolutionOption,
  SpeedUnitOption,
  SpeedLimitSign,
  NightModePreference,
  SolarDayNightState,
  DriveSideOption,
  TrafficSideOption
} from '../types/dashcam';
import { strings, formatText } from '../i18n';

/**
 * Properties for the primary automotive Heads-Up Display (DashcamHUD) overlay.
 */
export interface DashcamHUDProps {
  /** Indicates whether the segmented video recording engine is actively encoding */
  isRecording: boolean;
  /** Elapsed recording time of the current active clip in seconds */
  recordingElapsedSec: number;
  /** Real-time GPS speed, coordinates, bearing, and altitude telemetry */
  telemetry: TelemetryData;
  /** Storage quota allocation, used capacity, and FIFO ring buffer diagnostics */
  storageStats: StorageStats;
  /** Video capture resolution profile ('1080p' | '4K') */
  resolution: VideoResolutionOption;
  /** Indicates if in-cabin microphone audio capture is active */
  isAudioEnabled: boolean;
  /** Unit of measure ('KMH' or 'MPH') for speedometer and distance displays */
  speedUnit: SpeedUnitOption;
  /** Current dynamic resultant G-force from accelerometer telemetry */
  currentGForce: number;
  /** Active emergency lock notice banner message, or null if no active incident */
  activeIncidentMessage: string | null;
  /** Active speed limit sign recognized by TSR or GPS database, or null */
  detectedSpeedLimit: SpeedLimitSign | null;
  /** True when current vehicle speed exceeds detected speed limit by configured tolerance */
  isOverSpeed: boolean;
  /** Quantitative overspeed margin in current speed units (speed - limit) */
  overspeedAmount: number;
  /** Toggles acoustic dual-tone alert chime for overspeed events */
  speedLimitBeepEnabled: boolean;
  /** Temporary toast notification message when a new traffic sign is recognized */
  tsrDetectionNotice: string | null;
  /** Battery charge percentage (0-100) */
  batteryLevel?: number;
  /** Indicates if the device is plugged into 12V automotive power / charging */
  isCharging?: boolean;
  /** Toggles night mode palette (high-contrast amber/red tones with lowered UI brightness) */
  nightModeEnabled?: boolean;
  /** Active night mode preference policy ('AUTO' | 'ALWAYS_ON' | 'ALWAYS_OFF') */
  nightModePreference?: NightModePreference;
  /** Cockpit drive orientation ('LHD' | 'RHD') adapting HUD button placement */
  driveSide?: DriveSideOption;
  /** Road traffic rule ('RIGHT' | 'LEFT') controlling road curb sign alignment */
  trafficSide?: TrafficSideOption;
  /** Effective sunrise/sunset solar Day/Night state */
  dayNightState?: SolarDayNightState;
  /** Callback to toggle night mode directly from the cockpit HUD */
  onToggleNightMode?: () => void;
  /** Callback to toggle Left-Hand Drive (LHD) vs Right-Hand Drive (RHD) cockpit layout */
  onToggleDriveSide?: () => void;
  /** Callback to toggle Drive-on-the-Right vs Drive-on-the-Left road traffic rule */
  onToggleTrafficSide?: () => void;
  /** Callback to toggle between 12V automotive power and internal battery backup */
  onToggleCharging?: () => void;
  /** Callback to toggle recording state (triggers guard dialog if recording is stopped) */
  onToggleRecording: () => void;
  /** Callback to toggle between KM/H and MPH measurement units */
  onToggleSpeedUnit: () => void;
  /** Callback to zero-out the persistent cumulative trip odometer */
  onResetTrip: () => void;
  /** Callback to toggle audible chime alert sound */
  onToggleBeepSound: () => void;
  /** Callback to manually cycle speed limit values for validation and testing */
  onCycleSpeedLimit: () => void;
  /** Callback to trigger an immediate manual incident lock on the rolling buffer */
  onTriggerManualLock: () => void;
  /** Callback to simulate G-sensor shock thresholds (e.g. 1.8G hard brake, 2.8G collision) */
  onSimulateShock: (gForce: number, label: string) => void;
  /** Callback to open the recorded clips and incident gallery modal */
  onOpenLibrary: () => void;
  /** Callback to open cockpit configuration and sensor settings modal */
  onOpenSettings: () => void;
  /** Callback to show the Coming soon placeholder notice for navigation */
  onOpenNavComingSoon: () => void;
  /** True while the navigation Coming soon banner is visible */
  isNavComingSoonVisible?: boolean;
  /** Callback to open the native Android Kotlin/Compose project files explorer */
  onOpenProjectExplorer: () => void;
  /** Callback to open the automated test suite runner modal */
  onOpenTestRunner: () => void;
}

/**
 * Automotive Heads-Up Display (HUD) overlay component.
 *
 * Implements a high-contrast dark OLED dashboard interface compliant with
 * automotive ergonomics:
 * - Top Status Bar: Branding, REC/STANDBY state, resolution, audio status, battery level, temperature, and FIFO disk quota.
 * - Central Telemetry Cluster: High-visibility speedometer numerals, unit toggle button, trip odometer, and compass bearing.
 * - TSR Sign Widget: Regulatory European/US speed limit circle with pulsing overspeed warning state.
 * - Cockpit Quick-Action Bar: Instant manual lock button, G-sensor test triggers, and navigation button.
 */
export const DashcamHUD: React.FC<DashcamHUDProps> = ({
  isRecording,
  recordingElapsedSec,
  telemetry,
  storageStats,
  resolution,
  isAudioEnabled,
  speedUnit,
  driveSide = 'RHD',
  trafficSide = 'LEFT',
  currentGForce,
  activeIncidentMessage,
  detectedSpeedLimit,
  isOverSpeed,
  overspeedAmount,
  speedLimitBeepEnabled,
  tsrDetectionNotice,
  batteryLevel = 94,
  isCharging = true,
  nightModeEnabled = false,
  nightModePreference = 'AUTO',
  dayNightState,
  onToggleNightMode,
  onToggleDriveSide,
  onToggleTrafficSide,
  onToggleCharging,
  onToggleRecording,
  onToggleSpeedUnit,
  onResetTrip,
  onToggleBeepSound,
  onCycleSpeedLimit,
  onTriggerManualLock,
  onSimulateShock,
  onOpenLibrary,
  onOpenSettings,
  onOpenNavComingSoon,
  isNavComingSoonVisible = false,
  onOpenProjectExplorer,
  onOpenTestRunner
}) => {
  const [showStopConfirm, setShowStopConfirm] = useState(false);

  const isRhd = driveSide === 'RHD';
  const isLeftTraffic = trafficSide === 'LEFT';
  const isMph = speedUnit === 'MPH';
  const speedUnitLabel = isMph ? strings.common.mph : strings.common.kmh;
  const distanceUnitLabel = isMph ? strings.common.miles : strings.common.km;
  const displaySpeed = telemetry.isGpsLocked && !telemetry.isSignalStale
    ? Math.round(isMph ? telemetry.speedMph : telemetry.speedKmh)
    : strings.common.unknownSpeed;
  const displayDistance = isMph
    ? (telemetry.tripDistanceKm * 0.621371).toFixed(1)
    : telemetry.tripDistanceKm.toFixed(1);

  const formatTimer = (sec: number) => {
    const m = Math.floor(sec / 60);
    const s = sec % 60;
    return `${m.toString().padStart(2, '0')}:${s.toString().padStart(2, '0')}`;
  };

  const activeQuotaBytes = storageStats.effectiveQuotaBytes > 0 ? storageStats.effectiveQuotaBytes : storageStats.quotaBytes;
  const usedGb = (storageStats.usedBytes / (1024 * 1024 * 1024)).toFixed(1);
  const quotaGb = (activeQuotaBytes / (1024 * 1024 * 1024)).toFixed(activeQuotaBytes < 1024 * 1024 * 1024 ? 1 : 0);
  const remainingMin = Math.floor(storageStats.estimatedRemainingSeconds / 60);

  const usagePercent = activeQuotaBytes > 0 ? Math.min(100, Math.round((storageStats.usedBytes / activeQuotaBytes) * 100)) : 100;

  return (
    <div className={`absolute inset-0 pointer-events-none flex flex-col justify-between z-10 p-3 select-none transition-all duration-300 ${
      nightModeEnabled ? 'filter brightness-[0.84] contrast-[1.08]' : ''
    }`}>

      {/* 1. TOP STATUS BAR */}
      <div className={`pointer-events-auto backdrop-blur-md rounded-xl p-3 border shadow-2xl transition-colors duration-300 ${
        nightModeEnabled
          ? 'bg-black/94 border-amber-950/80 shadow-amber-950/20'
          : 'bg-neutral-950/85 border-neutral-800/80'
      }`}>
        <div className={`flex items-center justify-between gap-2 transition-all duration-300 ${
          isRhd ? 'flex-row-reverse' : 'flex-row'
        }`}>

          {/* Driver-Side: RydeCam Brand Title, REC Indicator & Elapsed Timer */}
          <div className={`flex items-center gap-3 ${isRhd ? 'flex-row-reverse' : 'flex-row'}`}>
            <div className={`flex items-center gap-2 ${
              isRhd
                ? `flex-row-reverse pl-3 border-l ${nightModeEnabled ? 'border-amber-950/80' : 'border-neutral-800'}`
                : `pr-3 border-r ${nightModeEnabled ? 'border-amber-950/80' : 'border-neutral-800'}`
            }`}>
              <div className={`w-8 h-8 rounded-lg overflow-hidden border flex items-center justify-center shrink-0 shadow-md ${
                nightModeEnabled
                  ? 'border-amber-700/70 bg-black shadow-amber-950/40'
                  : 'border-cyan-500/60 bg-black shadow-cyan-950/40'
              }`}>
                <img
                  src="/assets/aistudio/Neon_Road_Camera_Aperture_52fc4fc0.png"
                  alt={strings.common.appIconAlt}
                  className="w-full h-full object-cover"
                />
              </div>
              <div className={`flex flex-col ${isRhd ? 'items-end' : 'items-start'}`}>
                <div className="flex items-center gap-1.5 leading-none">
                  <span className={`font-black text-sm tracking-wider ${
                    nightModeEnabled ? 'text-amber-100' : 'text-white'
                  }`}>{strings.common.appName}</span>
                  <span className={`text-[9px] px-1 py-0.5 rounded font-mono font-bold leading-none border ${
                    nightModeEnabled
                      ? 'bg-red-950 text-red-400 border-red-900'
                      : 'bg-red-950 text-red-300 border-red-800'
                  }`}>{strings.common.proBadge}</span>
                </div>
                <span className={`text-[9px] font-mono leading-none mt-0.5 ${
                  nightModeEnabled ? 'text-amber-200/60' : 'text-neutral-400'
                }`}>{strings.common.packageName}</span>
              </div>
            </div>

            <div className="flex items-center gap-2">
              <span
                className={`w-3.5 h-3.5 rounded-full transition-all duration-300 ${
                  isRecording
                    ? 'bg-red-500 shadow-lg shadow-red-500/80 animate-pulse'
                    : 'bg-neutral-600'
                }`}
              />
              <span
                className={`text-xs font-black tracking-widest ${
                  isRecording
                    ? nightModeEnabled ? 'text-red-400' : 'text-red-400'
                    : nightModeEnabled ? 'text-amber-200/50' : 'text-neutral-400'
                }`}
              >
                {isRecording ? strings.hud.rec : strings.hud.standby}
              </span>
            </div>
            <div className={`font-mono text-sm font-bold px-2.5 py-0.5 rounded border ${
              nightModeEnabled
                ? 'text-amber-200 bg-neutral-950 border-amber-900/60'
                : 'text-white bg-neutral-900/90 border-neutral-700/60'
            }`}>
              {formatTimer(recordingElapsedSec)}
            </div>
          </div>

          {/* Opposite-Side Badges: LHD/RHD Toggle, Night Mode Toggle, Resolution, Mic, Battery, Temp */}
          <div className={`flex items-center gap-2 ${isRhd ? 'flex-row-reverse' : 'flex-row'}`}>
            {/* Quick LHD / RHD Car Steering Toggle */}
            <button
              onClick={onToggleDriveSide}
              className={`flex items-center gap-1 text-[11px] px-2 py-0.5 rounded border transition-colors cursor-pointer select-none whitespace-nowrap shrink-0 ${
                nightModeEnabled
                  ? isRhd
                    ? 'bg-amber-950/90 text-amber-200 border-amber-500/70 hover:bg-amber-900'
                    : 'bg-neutral-950 text-amber-300 border-amber-900/60 hover:bg-neutral-900'
                  : isRhd
                    ? 'bg-cyan-950/80 text-cyan-300 border-cyan-500/70 hover:bg-cyan-900'
                    : 'bg-neutral-900/90 text-neutral-300 border-neutral-700/60 hover:text-white hover:bg-neutral-800'
              }`}
              title={
                isRhd
                  ? strings.hud.driveSideRhdTitle
                  : strings.hud.driveSideLhdTitle
              }
            >
              <ArrowLeftRight className={`w-3 h-3 ${nightModeEnabled ? 'text-amber-400' : 'text-cyan-400'}`} />
              <span className="font-mono font-bold text-[10px]">{driveSide}</span>
            </button>

            {/* Quick Drive-on-Right / Drive-on-Left Traffic Rule Toggle */}
            <button
              onClick={onToggleTrafficSide}
              className={`flex items-center gap-1 text-[11px] px-2 py-0.5 rounded border transition-colors cursor-pointer select-none whitespace-nowrap shrink-0 ${
                nightModeEnabled
                  ? isLeftTraffic
                    ? 'bg-amber-950/90 text-amber-200 border-amber-500/70 hover:bg-amber-900'
                    : 'bg-neutral-950 text-amber-300 border-amber-900/60 hover:bg-neutral-900'
                  : isLeftTraffic
                    ? 'bg-emerald-950/80 text-emerald-300 border-emerald-500/70 hover:bg-emerald-900'
                    : 'bg-neutral-900/90 text-neutral-300 border-neutral-700/60 hover:text-white hover:bg-neutral-800'
              }`}
              title={
                isLeftTraffic
                  ? strings.hud.trafficLeftTitle
                  : strings.hud.trafficRightTitle
              }
            >
              <Navigation className={`w-3 h-3 ${nightModeEnabled ? 'text-amber-400' : 'text-emerald-400'}`} />
              <span className="font-mono font-bold text-[10px]">
                {isLeftTraffic ? strings.hud.driveLeftShort : strings.hud.driveRightShort}
              </span>
            </button>

            {/* Quick Day / Night Mode Toggle */}
            <button
              onClick={onToggleNightMode}
              className={`flex items-center gap-1.5 text-[11px] px-2.5 py-0.5 rounded border transition-colors cursor-pointer select-none whitespace-nowrap shrink-0 ${
                nightModeEnabled
                  ? 'bg-amber-950/80 text-amber-300 border-amber-500/60 hover:bg-amber-900 shadow-sm'
                  : 'bg-neutral-900/90 text-neutral-400 border-neutral-700/60 hover:text-neutral-200'
              }`}
              title={
                nightModePreference === 'AUTO'
                  ? dayNightState?.isUsingFallbackSchedule
                    ? formatText(strings.hud.nightAutoFallbackTitle, {
                        mode: nightModeEnabled ? strings.hud.modeNight : strings.hud.modeDay,
                        zoneId: dayNightState.zoneId
                      })
                    : dayNightState?.solarStatus === 'POLAR_DAY'
                      ? formatText(strings.hud.nightAutoPolarDayTitle, { zoneId: dayNightState.zoneId })
                      : dayNightState?.solarStatus === 'POLAR_NIGHT'
                        ? formatText(strings.hud.nightAutoPolarNightTitle, { zoneId: dayNightState.zoneId })
                        : formatText(strings.hud.nightAutoSolarTitle, {
                            mode: nightModeEnabled ? strings.hud.modeNight : strings.hud.modeDay,
                            sunrise: dayNightState?.sunriseFormatted ?? '--:--',
                            sunset: dayNightState?.sunsetFormatted ?? '--:--',
                            zoneId: dayNightState?.zoneId ?? ''
                          })
                  : nightModeEnabled
                    ? strings.hud.nightManualNightTitle
                    : strings.hud.nightManualDayTitle
              }
            >
              {nightModeEnabled ? (
                <Moon className="w-3.5 h-3.5 text-amber-400" />
              ) : (
                <Sun className="w-3.5 h-3.5 text-neutral-400" />
              )}
              <span className="font-mono font-bold text-[10px] hidden sm:inline">
                {nightModePreference === 'AUTO'
                  ? dayNightState?.isUsingFallbackSchedule
                    ? nightModeEnabled
                      ? strings.hud.autoNightFallbackLabel
                      : strings.hud.autoDayFallbackLabel
                    : nightModeEnabled
                      ? strings.hud.autoNightLabel
                      : strings.hud.autoDayLabel
                  : nightModeEnabled
                    ? strings.hud.nightLabel
                    : strings.hud.dayLabel}
              </span>
            </button>

            <span
              className={`text-[10px] font-bold px-2 py-0.5 rounded uppercase tracking-wider border ${
                nightModeEnabled
                  ? 'bg-amber-950/70 text-amber-300 border-amber-700/50'
                  : resolution === '4K'
                    ? 'bg-amber-500/20 text-amber-300 border-amber-500/40'
                    : 'bg-cyan-500/20 text-cyan-300 border-cyan-500/40'
              }`}
            >
              {formatText(strings.hud.resolutionFps, { resolution })}
            </span>

            <div
              className={`flex items-center gap-1 text-[11px] px-2 py-0.5 rounded border ${
                isAudioEnabled
                  ? nightModeEnabled
                    ? 'bg-amber-950/70 text-amber-300 border-amber-600/50'
                    : 'bg-emerald-500/20 text-emerald-300 border-emerald-500/40'
                  : 'bg-neutral-800 text-neutral-400 border-neutral-700'
              }`}
              title={isAudioEnabled ? strings.hud.audioOnTitle : strings.hud.audioMutedTitle}
            >
              {isAudioEnabled ? <Mic className="w-3 h-3" /> : <MicOff className="w-3 h-3" />}
              <span className="hidden sm:inline font-mono">
                {isAudioEnabled ? strings.hud.audioOn : strings.hud.audioMute}
              </span>
            </div>

            {/* Battery Level Percentage & Power Charging Status */}
            <div
              onClick={onToggleCharging}
              className={`flex items-center gap-1.5 text-[11px] px-2.5 py-0.5 rounded border transition-colors cursor-pointer select-none ${
                isCharging
                  ? nightModeEnabled
                    ? 'bg-amber-950/80 border-amber-500/60 text-amber-300 hover:bg-amber-900'
                    : 'bg-emerald-950/70 border-emerald-500/60 text-emerald-300 hover:bg-emerald-950'
                  : batteryLevel <= 20
                    ? 'bg-red-950/80 border-red-500/80 text-red-300 animate-pulse'
                    : batteryLevel <= 40
                      ? 'bg-amber-950/70 border-amber-500/60 text-amber-300'
                      : nightModeEnabled
                        ? 'bg-neutral-900/90 border-amber-900/50 text-amber-200/90 hover:bg-neutral-850'
                        : 'bg-neutral-900/90 border-neutral-700/60 text-neutral-300 hover:bg-neutral-800'
              }`}
              title={
                isCharging
                  ? formatText(strings.hud.powerChargingTitle, { level: batteryLevel })
                  : formatText(strings.hud.powerBatteryTitle, { level: batteryLevel })
              }
            >
              {isCharging ? (
                <div className="relative flex items-center">
                  <BatteryCharging className={`w-3.5 h-3.5 ${nightModeEnabled ? 'text-amber-400' : 'text-emerald-400'}`} />
                  <Zap className="w-2.5 h-2.5 text-amber-300 fill-amber-300 absolute -top-1 -right-1 animate-pulse" />
                </div>
              ) : batteryLevel <= 20 ? (
                <BatteryWarning className="w-3.5 h-3.5 text-red-400" />
              ) : batteryLevel <= 40 ? (
                <BatteryLow className="w-3.5 h-3.5 text-amber-400" />
              ) : batteryLevel <= 70 ? (
                <BatteryMedium className={`w-3.5 h-3.5 ${nightModeEnabled ? 'text-amber-200/80' : 'text-neutral-300'}`} />
              ) : (
                <BatteryFull className={`w-3.5 h-3.5 ${nightModeEnabled ? 'text-amber-400' : 'text-emerald-400'}`} />
              )}

              <span className="font-mono font-bold tracking-tight">{batteryLevel}%</span>

              {isCharging ? (
                <span className={`flex items-center gap-0.5 text-[9px] px-1 rounded font-mono font-semibold border ${
                  nightModeEnabled
                    ? 'bg-amber-500/20 text-amber-300 border-amber-500/40'
                    : 'bg-emerald-500/20 text-emerald-300 border-emerald-500/40'
                }`}>
                  <Zap className="w-2.5 h-2.5 fill-current" />
                  <span>{strings.hud.chargingBadge}</span>
                </span>
              ) : (
                <span className="hidden lg:inline text-[9px] bg-neutral-800 text-neutral-400 px-1 rounded font-mono">
                  {strings.hud.batteryBadge}
                </span>
              )}
            </div>

            <div className={`hidden md:flex items-center gap-1 text-[11px] px-2 py-0.5 rounded border ${
              nightModeEnabled
                ? 'text-amber-200/90 bg-neutral-950 border-amber-900/50'
                : 'text-neutral-300 bg-neutral-900/90 border-neutral-700/60'
            }`}>
              <Thermometer className={`w-3.5 h-3.5 ${nightModeEnabled ? 'text-amber-400' : 'text-cyan-400'}`} />
              <span className="font-mono">{strings.hud.tempNormal}</span>
            </div>
          </div>
        </div>

        {/* Storage Bar & FIFO Progress */}
        <div className={`mt-2.5 pt-2 border-t ${nightModeEnabled ? 'border-amber-950/80' : 'border-neutral-800/80'}`}>
          <div className="flex items-center justify-between text-[11px] text-neutral-300 font-mono mb-1">
            <div className="flex items-center gap-1.5">
              <span className={nightModeEnabled ? 'text-amber-200/70' : 'text-neutral-400'}>{strings.hud.storageLabel}</span>
              <span className={`font-bold ${nightModeEnabled ? 'text-amber-200' : 'text-white'}`}>
                {formatText(strings.hud.storageUsage, { used: usedGb, quota: quotaGb })}
              </span>
              <span className={`text-[10px] px-1 rounded border font-sans ${
                nightModeEnabled
                  ? 'text-amber-300 bg-amber-950/80 border-amber-700/60'
                  : 'text-cyan-400 bg-cyan-950/70 border-cyan-800/60'
              }`}>{strings.hud.fifoAutoRotate}</span>
            </div>
            <div className={nightModeEnabled ? 'text-amber-200/70' : 'text-neutral-400'}>
              {strings.hud.estRemainingLabel}{' '}
              <span className={`font-bold ${
                nightModeEnabled ? 'text-amber-300' : 'text-emerald-300'
              }`}>
                {formatText(strings.hud.estRemainingValue, {
                  hours: Math.floor(remainingMin / 60),
                  minutes: remainingMin % 60
                })}
              </span>
            </div>
          </div>

          <div className={`w-full h-1.5 rounded-full overflow-hidden flex ${
            nightModeEnabled ? 'bg-amber-950/60' : 'bg-neutral-800'
          }`}>
            <div
              className={`h-full transition-all duration-500 ${
                usagePercent > 90
                  ? 'bg-red-500'
                  : nightModeEnabled
                    ? 'bg-amber-500'
                    : 'bg-cyan-500'
              }`}
              style={{ width: `${usagePercent}%` }}
            />
          </div>
        </div>
      </div>

      {/* 2. CENTER HUD: SPEEDOMETER, GPS STATUS & G-FORCE */}
      <div className="flex flex-col items-center justify-center my-auto pointer-events-none">

        {/* Emergency Alert Toast */}
        {activeIncidentMessage && (
          <div className="mb-4 bg-red-600/95 border-2 border-amber-300 text-white px-5 py-2.5 rounded-xl shadow-2xl animate-bounce flex items-center gap-3 backdrop-blur-md">
            <ShieldAlert className="w-6 h-6 text-amber-200 shrink-0" />
            <div>
              <p className="text-xs font-black uppercase tracking-wider text-amber-100">
                {strings.hud.incidentPreserved}
              </p>
              <p className="text-sm font-bold">{activeIncidentMessage}</p>
            </div>
          </div>
        )}

        {/* Navigation Coming Soon Notice */}
        {isNavComingSoonVisible && (
          <div
            role="status"
            aria-live="polite"
            className={`mb-3 px-5 py-2.5 rounded-xl border shadow-2xl flex items-center gap-2.5 backdrop-blur-md pointer-events-auto ${
              nightModeEnabled
                ? 'bg-neutral-950/95 border-amber-500/80 text-amber-200'
                : 'bg-neutral-950/95 border-cyan-500/80 text-cyan-200'
            }`}
          >
            <Map className={`w-4 h-4 shrink-0 ${nightModeEnabled ? 'text-amber-400' : 'text-cyan-400'}`} />
            <span className="text-sm font-bold tracking-wide">{strings.common.comingSoon}</span>
          </div>
        )}

        {/* TSR Road Sign Detection Notification */}
        {tsrDetectionNotice && (
          <div className="mb-2 bg-cyan-950/90 border border-cyan-500/80 text-cyan-200 px-3.5 py-1.5 rounded-lg shadow-xl flex items-center gap-2 backdrop-blur-md animate-fadeIn pointer-events-auto">
            <Eye className="w-4 h-4 text-cyan-400 shrink-0" />
            <span className="text-xs font-mono font-bold">{tsrDetectionNotice}</span>
          </div>
        )}

        {/* Overspeed Warning Alert Banner */}
        {isOverSpeed && (
          <div className="mb-2 bg-red-600/95 border-2 border-amber-300 text-white px-4 py-2 rounded-xl shadow-2xl flex items-center gap-3 backdrop-blur-md animate-pulse pointer-events-auto">
            <AlertTriangle className="w-5 h-5 text-amber-300 shrink-0" />
            <div className="flex flex-col">
              <span className="text-[10px] font-black uppercase tracking-widest text-amber-200">
                {strings.hud.overspeedWarning}
              </span>
              <span className="text-xs font-bold font-mono">
                {formatText(strings.hud.overspeedMargin, {
                  amount: overspeedAmount,
                  unit: speedUnitLabel,
                  limit: isMph ? (detectedSpeedLimit?.limitMph ?? 45) : (detectedSpeedLimit?.limitKmh ?? 60)
                })}
              </span>
            </div>
            <button
              onClick={onToggleBeepSound}
              className={`ml-2 px-2.5 py-1 rounded-md text-[10px] font-mono font-bold flex items-center gap-1 transition ${
                speedLimitBeepEnabled
                  ? 'bg-neutral-900/90 hover:bg-black text-amber-300 border border-amber-400/60'
                  : 'bg-neutral-800 text-neutral-400 border border-neutral-700'
              }`}
              title={speedLimitBeepEnabled ? strings.hud.muteChimeTitle : strings.hud.unmuteChimeTitle}
            >
              {speedLimitBeepEnabled ? <Volume2 className="w-3.5 h-3.5 text-amber-300" /> : <VolumeX className="w-3.5 h-3.5 text-neutral-400" />}
              <span>{speedLimitBeepEnabled ? strings.hud.beepOn : strings.hud.muted}</span>
            </button>
          </div>
        )}

        {/* Speedometer numerals and Traffic Sign Recognition (TSR) Badge (Mirrored by trafficSide to match road curb sign side) */}
        <div className={`flex items-center justify-center gap-3 sm:gap-6 transition-all duration-300 ${
          isLeftTraffic ? 'flex-row-reverse' : 'flex-row'
        }`}>
          {/* Main Speedometer */}
          <div className="flex items-baseline justify-center">
            <span
              className={`font-mono text-7xl sm:text-8xl md:text-9xl font-black tracking-tighter transition-colors duration-300 ${
                isOverSpeed
                  ? 'text-red-500 drop-shadow-[0_4px_30px_rgba(239,68,68,0.7)] animate-pulse'
                  : nightModeEnabled
                    ? 'text-amber-400 drop-shadow-[0_4px_24px_rgba(245,158,11,0.4)]'
                    : 'text-emerald-400 drop-shadow-[0_4px_24px_rgba(16,185,129,0.35)]'
              }`}
            >
              {displaySpeed}
            </span>
            <button
              onClick={onToggleSpeedUnit}
              className="pointer-events-auto ml-2 flex items-center gap-1 group transition"
              title={formatText(strings.hud.toggleSpeedUnitTitle, { unit: speedUnitLabel })}
            >
              <span className={`text-xl sm:text-2xl font-black tracking-wider font-mono transition-colors ${
                nightModeEnabled
                  ? 'text-amber-300/90 group-hover:text-amber-200'
                  : 'text-emerald-300/90 group-hover:text-emerald-200'
              }`}>
                {speedUnitLabel}
              </span>
              <span className={`text-[10px] px-1.5 py-0.5 rounded font-mono font-bold tracking-tight border transition-colors ${
                nightModeEnabled
                  ? 'text-amber-300 bg-amber-950/80 group-hover:bg-amber-900 border-amber-700/60'
                  : 'text-emerald-400 bg-emerald-950/80 group-hover:bg-emerald-900 border-emerald-700/60'
              }`}>
                ⇄
              </span>
            </button>
          </div>

          {/* Road Speed Limit Sign (Detected via Front Camera TSR) */}
          {detectedSpeedLimit && (
            <div className="flex flex-col items-center pointer-events-auto">
              <button
                onClick={onCycleSpeedLimit}
                className={`relative w-15 h-15 sm:w-18 sm:h-18 rounded-full border-4 bg-white flex flex-col items-center justify-center shadow-2xl transition hover:scale-105 active:scale-95 cursor-pointer ${
                  isOverSpeed
                    ? 'border-red-600 ring-4 ring-red-500/70 animate-bounce'
                    : nightModeEnabled
                      ? 'border-red-600 ring-2 ring-amber-500/50'
                      : 'border-red-600 ring-2 ring-black/40'
                }`}
                title={strings.hud.speedSignTitle}
              >
                <span className="text-[8px] font-black uppercase text-neutral-600 tracking-tighter leading-none mt-0.5">
                  {strings.hud.limitLabel}
                </span>
                <span className="font-mono text-2xl sm:text-3xl font-black text-black leading-none my-0.5">
                  {isMph ? detectedSpeedLimit.limitMph : detectedSpeedLimit.limitKmh}
                </span>
                <span className="text-[8px] font-bold text-neutral-500 uppercase leading-none">
                  {speedUnitLabel}
                </span>
              </button>
              <div className={`flex items-center gap-1 mt-1 backdrop-blur-sm px-2 py-0.5 rounded-full border ${
                nightModeEnabled ? 'bg-black/90 border-amber-800/80' : 'bg-black/80 border-neutral-700/80'
              }`}>
                <span className={`w-1.5 h-1.5 rounded-full animate-pulse ${
                  nightModeEnabled ? 'bg-amber-400' : 'bg-cyan-400'
                }`}></span>
                <span className={`text-[9px] font-mono font-bold ${
                  nightModeEnabled ? 'text-amber-300' : 'text-cyan-300'
                }`}>{strings.hud.tsrAiBadge}</span>
              </div>
            </div>
          )}
        </div>

        {/* Trip Distance Odometer bar */}
        <div className="flex items-center justify-center gap-2 mt-0.5 mb-1.5">
          <div className={`flex items-center gap-2 px-3 py-1 rounded-full backdrop-blur-md border pointer-events-auto shadow-lg transition-colors ${
            nightModeEnabled
              ? 'bg-black/90 border-amber-900/70 text-amber-200'
              : 'bg-neutral-950/80 border-neutral-800/90 text-white'
          }`}>
            <Navigation className={`w-3.5 h-3.5 shrink-0 ${nightModeEnabled ? 'text-amber-400' : 'text-cyan-400'}`} />
            <span className={`text-[11px] font-mono ${nightModeEnabled ? 'text-amber-200/70' : 'text-neutral-400'}`}>
              {strings.hud.tripDistanceLabel}
            </span>
            <span className={`text-xs font-mono font-bold tracking-wide ${nightModeEnabled ? 'text-amber-200' : 'text-white'}`}>
              {displayDistance} {distanceUnitLabel}
            </span>
            <button
              onClick={onResetTrip}
              title={strings.hud.resetTripTitle}
              className={`text-[9px] font-mono font-semibold px-1.5 py-0.5 rounded border transition ${
                nightModeEnabled
                  ? 'text-amber-300 bg-amber-950/60 hover:bg-amber-900 border-amber-800/80'
                  : 'text-neutral-400 hover:text-white bg-neutral-800 hover:bg-neutral-700 border-neutral-700'
              }`}
            >
              {strings.common.reset}
            </button>
          </div>

          <button
            onClick={onToggleSpeedUnit}
            className={`pointer-events-auto px-2.5 py-1 rounded-full border text-[11px] font-mono font-bold flex items-center gap-1 transition shadow-lg ${
              nightModeEnabled
                ? 'bg-black/90 hover:bg-neutral-900 border-amber-800/70 text-amber-300 hover:text-amber-200'
                : 'bg-neutral-900/90 hover:bg-neutral-800 border-neutral-700 text-cyan-400 hover:text-cyan-300'
            }`}
            title={strings.hud.unitButtonTitle}
          >
            <span>{formatText(strings.hud.unitButton, { unit: speedUnitLabel })}</span>
          </button>
        </div>

        {/* GPS coordinates & G-Meter */}
        <div className={`flex flex-wrap items-center justify-center gap-4 mt-1 backdrop-blur-md px-4 py-1.5 rounded-full border transition-colors ${
          nightModeEnabled
            ? 'bg-black/85 border-amber-900/60'
            : 'bg-neutral-950/70 border-neutral-800/80'
        }`}>
          <div className="flex items-center gap-1.5">
            <span
              className={`w-2 h-2 rounded-full ${
                telemetry.isGpsLocked && !telemetry.isSignalStale
                  ? nightModeEnabled ? 'bg-amber-400 animate-pulse' : 'bg-emerald-400 animate-pulse'
                  : 'bg-red-500'
              }`}
            />
            <span className={`text-[11px] font-mono font-semibold ${
              nightModeEnabled ? 'text-amber-200/90' : 'text-neutral-300'
            }`}>
              {telemetry.isGpsLocked && !telemetry.isSignalStale ? strings.hud.gpsLocked : strings.hud.searchingGps}
            </span>
          </div>

          <div className={`text-[11px] font-mono hidden sm:inline ${
            nightModeEnabled ? 'text-amber-200/60' : 'text-neutral-400'
          }`}>
            {formatText(strings.hud.coordsFormat, {
              lat: telemetry.latitude.toFixed(4),
              lng: telemetry.longitude.toFixed(4)
            })}
          </div>

          <div className="flex items-center gap-1 text-[11px] font-mono">
            <Activity className={`w-3.5 h-3.5 ${nightModeEnabled ? 'text-amber-400' : 'text-cyan-400'}`} />
            <span className={nightModeEnabled ? 'text-amber-200/60' : 'text-neutral-400'}>{strings.hud.gForceLabel}</span>
            <span
              className={`font-bold ${
                currentGForce > 2.0
                  ? 'text-red-400 animate-pulse'
                  : nightModeEnabled
                    ? 'text-amber-300'
                    : 'text-cyan-300'
              }`}
            >
              {formatText(strings.hud.gForceValue, { value: currentGForce.toFixed(2) })}
            </span>
          </div>

          <div className="flex items-center gap-1 text-[11px] font-mono">
            {nightModeEnabled ? (
              <Moon className="w-3.5 h-3.5 text-amber-400" />
            ) : (
              <Sun className="w-3.5 h-3.5 text-amber-400" />
            )}
            <span className={nightModeEnabled ? 'text-amber-200/60' : 'text-neutral-400'}>{strings.hud.solarLabel}</span>
            <span
              className={`font-bold ${
                nightModeEnabled ? 'text-amber-300' : 'text-cyan-300'
              }`}
            >
              {nightModeEnabled ? strings.hud.solarNight : strings.hud.solarDay}
            </span>
            {nightModePreference === 'AUTO' && (
              <span className={`text-[8px] font-bold px-1 py-0.2 rounded border ${
                dayNightState?.isUsingFallbackSchedule
                  ? 'bg-amber-950/80 text-amber-300 border-amber-700/80'
                  : nightModeEnabled
                    ? 'bg-amber-950/80 text-amber-300 border-amber-800/80'
                    : 'bg-neutral-800 text-neutral-300 border-neutral-700'
              }`}>
                {dayNightState?.isUsingFallbackSchedule ? strings.common.fallback : strings.common.auto}
              </span>
            )}
          </div>
        </div>

        {/* Sensor Shock Simulation Quick Bar */}
        <div className="pointer-events-auto mt-4 flex flex-wrap items-center justify-center gap-2">
          <span className={`text-[10px] font-bold uppercase tracking-widest hidden md:inline ${
            nightModeEnabled ? 'text-amber-200/60' : 'text-neutral-400'
          }`}>
            {strings.hud.testSensorsLabel}
          </span>
          <button
            onClick={() => onSimulateShock(1.2, strings.hud.potholeIncidentLabel)}
            className={`text-[10px] font-semibold px-2.5 py-1 rounded border transition ${
              nightModeEnabled
                ? 'bg-neutral-950 hover:bg-neutral-900 text-amber-200/80 border-amber-900/50'
                : 'bg-neutral-900/80 hover:bg-neutral-800 text-neutral-300 border-neutral-700'
            }`}
          >
            {strings.hud.potholeBtn}
          </button>
          <button
            onClick={() => onSimulateShock(2.0, strings.hud.hardBrakeIncidentLabel)}
            className={`text-[10px] font-semibold px-2.5 py-1 rounded border transition ${
              nightModeEnabled
                ? 'bg-amber-950/80 hover:bg-amber-900 text-amber-200 border-amber-600/70'
                : 'bg-amber-950/80 hover:bg-amber-900 text-amber-200 border-amber-700/80'
            }`}
          >
            {strings.hud.hardBrakeBtn}
          </button>
          <button
            onClick={() => onSimulateShock(3.4, strings.hud.crashIncidentLabel)}
            className="text-[10px] font-bold bg-red-950/80 hover:bg-red-900 text-red-200 px-2.5 py-1 rounded border border-red-700/90 transition shadow-lg shadow-red-900/30 flex items-center gap-1"
          >
            <Zap className="w-3 h-3 text-red-400" />
            {strings.hud.crashBtn}
          </button>
        </div>
      </div>

      {/* 3. BOTTOM AUTOMOTIVE DOCK (Fixed NAV - LOCK - RECORD - CLIPS - SETTINGS order matching Android) */}
      <div className={`pointer-events-auto backdrop-blur-md rounded-2xl p-3 border shadow-2xl flex flex-col gap-2 transition-colors ${
        nightModeEnabled
          ? 'bg-black/94 border-amber-950/80 shadow-amber-950/30'
          : 'bg-neutral-950/90 border-neutral-800'
      }`}>
        <div className="flex flex-row items-center justify-around gap-2 max-w-2xl mx-auto w-full transition-all duration-300">

          {/* Navigation Button (Displays "Coming soon" for 3 seconds) */}
          <button
            onClick={onOpenNavComingSoon}
            className={`relative flex flex-col items-center justify-center gap-1 w-14 h-14 rounded-xl border transition cursor-pointer ${
              isNavComingSoonVisible
                ? nightModeEnabled
                  ? 'bg-amber-500/25 border-amber-400 text-amber-200 shadow-lg shadow-amber-500/25'
                  : 'bg-cyan-500/25 border-cyan-400 text-cyan-200 shadow-lg shadow-cyan-500/25'
                : nightModeEnabled
                  ? 'bg-neutral-950 hover:bg-neutral-900 border-amber-900/60 text-amber-400 hover:text-amber-300'
                  : 'bg-neutral-900 hover:bg-neutral-800 border-neutral-700/80 text-cyan-400'
            }`}
            title={strings.hud.dockNavTitle}
          >
            <Map className="w-5 h-5" />
            <span className="text-[9px] font-bold tracking-wider">{strings.hud.dockNav}</span>
          </button>

          {/* Manual Incident Lock Button (Yellow/Amber Shield) */}
          <button
            onClick={onTriggerManualLock}
            className="flex flex-col items-center justify-center gap-1 w-14 h-14 rounded-xl bg-amber-500/20 hover:bg-amber-500/30 border border-amber-500/60 text-amber-300 transition shadow-lg shadow-amber-500/20 active:scale-95"
            title={strings.hud.dockLockTitle}
          >
            <Lock className="w-5 h-5" />
            <span className="text-[9px] font-black tracking-wider text-amber-200">{strings.hud.dockLock}</span>
          </button>

          {/* Main Record / Stop Giant Button */}
          <button
            onClick={() => {
              if (isRecording) {
                setShowStopConfirm(true);
              } else {
                onToggleRecording();
              }
            }}
            className={`w-16 h-16 rounded-full flex items-center justify-center shadow-2xl transition-all duration-200 active:scale-90 ${
              isRecording
                ? 'bg-red-600 hover:bg-red-500 text-white shadow-red-600/50 ring-4 ring-red-600/30'
                : nightModeEnabled
                  ? 'bg-amber-500 hover:bg-amber-400 text-black shadow-amber-500/50 ring-4 ring-amber-500/30'
                  : 'bg-emerald-500 hover:bg-emerald-400 text-neutral-950 shadow-emerald-500/50 ring-4 ring-emerald-500/30'
            }`}
            title={isRecording ? strings.hud.dockRecordStopTitle : strings.hud.dockRecordStartTitle}
          >
            {isRecording ? (
              <Square className="w-7 h-7 fill-current" />
            ) : (
              <Play className="w-8 h-8 fill-current ml-1" />
            )}
          </button>

          {/* Library / Archive Button */}
          <button
            onClick={onOpenLibrary}
            className={`flex flex-col items-center justify-center gap-1 w-14 h-14 rounded-xl border transition ${
              nightModeEnabled
                ? 'bg-neutral-950 hover:bg-neutral-900 border-amber-900/50 text-amber-200/80 hover:text-amber-100'
                : 'bg-neutral-900 hover:bg-neutral-800 border-neutral-700/80 text-neutral-200'
            }`}
            title={strings.hud.dockClipsTitle}
          >
            <FolderOpen className={`w-5 h-5 ${nightModeEnabled ? 'text-amber-300/80' : 'text-neutral-300'}`} />
            <span className="text-[9px] font-bold tracking-wider">{strings.hud.dockClips}</span>
          </button>

          {/* Settings Button */}
          <button
            onClick={onOpenSettings}
            className={`flex flex-col items-center justify-center gap-1 min-w-14 px-1.5 h-14 rounded-xl border transition ${
              nightModeEnabled
                ? 'bg-neutral-950 hover:bg-neutral-900 border-amber-900/50 text-amber-200/80 hover:text-amber-100'
                : 'bg-neutral-900 hover:bg-neutral-800 border-neutral-700/80 text-neutral-300'
            }`}
            title={strings.hud.dockSettingsTitle}
          >
            <Settings className="w-5 h-5" />
            <span className="text-[9px] font-bold tracking-wider whitespace-nowrap">{strings.hud.dockSettings}</span>
          </button>
        </div>

        {/* Secondary Utility Dock: Android Code Explorer & Verification Test Runner */}
        <div className={`flex flex-wrap items-center justify-center gap-3 pt-1 border-t text-xs ${
          nightModeEnabled ? 'border-amber-950/60' : 'border-neutral-800/60'
        } ${isRhd ? 'flex-row-reverse' : 'flex-row'}`}>
          <button
            onClick={onOpenProjectExplorer}
            className={`flex items-center gap-1.5 font-semibold px-3 py-1 rounded border transition whitespace-nowrap ${
              nightModeEnabled
                ? 'text-amber-400 hover:text-amber-300 bg-neutral-950 hover:bg-neutral-900 border-amber-900/50'
                : 'text-cyan-400 hover:text-cyan-300 bg-neutral-900/60 hover:bg-neutral-900 border-neutral-700/50'
            }`}
          >
            <Layers className="w-3.5 h-3.5" />
            <span>{strings.hud.androidExplorerBtn}</span>
          </button>

          <span className={`text-[10px] font-mono hidden sm:inline ${
            nightModeEnabled ? 'text-amber-300/60' : 'text-neutral-500'
          }`}>
            {isRhd ? strings.hud.carRhdLabel : strings.hud.carLhdLabel} ·{' '}
            {isLeftTraffic ? strings.hud.roadDriveLeftLabel : strings.hud.roadDriveRightLabel}
          </span>

          <button
            onClick={onOpenTestRunner}
            className={`flex items-center gap-1.5 font-semibold px-3 py-1 rounded border transition whitespace-nowrap ${
              nightModeEnabled
                ? 'text-amber-400 hover:text-amber-300 bg-neutral-950 hover:bg-neutral-900 border-amber-900/50'
                : 'text-emerald-400 hover:text-emerald-300 bg-neutral-900/60 hover:bg-neutral-900 border-neutral-700/50'
            }`}
          >
            <Sparkles className="w-3.5 h-3.5" />
            <span>{strings.hud.testRunnerBtn}</span>
          </button>
        </div>
      </div>

      {/* Accidental Stop Guard Dialog */}
      {showStopConfirm && (
        <div className="fixed inset-0 z-50 bg-black/80 backdrop-blur-sm flex items-center justify-center p-4 pointer-events-auto">
          <div className="bg-neutral-900 border border-neutral-700 rounded-xl p-5 max-w-sm w-full text-center shadow-2xl">
            <h3 className="text-base font-bold text-white mb-2">{strings.hud.stopDialogTitle}</h3>
            <p className="text-xs text-neutral-300 mb-5 leading-relaxed">
              {strings.hud.stopDialogBody}
            </p>
            <div className="flex gap-3">
              <button
                onClick={() => setShowStopConfirm(false)}
                className="flex-1 py-2 rounded-lg bg-neutral-800 hover:bg-neutral-700 text-white font-semibold text-xs border border-neutral-600 transition"
              >
                {strings.hud.stopDialogKeep}
              </button>
              <button
                onClick={() => {
                  setShowStopConfirm(false);
                  onToggleRecording();
                }}
                className="flex-1 py-2 rounded-lg bg-red-600 hover:bg-red-500 text-white font-semibold text-xs shadow-lg shadow-red-600/40 transition"
              >
                {strings.hud.stopDialogConfirm}
              </button>
            </div>
          </div>
        </div>
      )}
    </div>
  );
};
