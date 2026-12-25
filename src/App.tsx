import React, { useState, useEffect, useRef, useCallback, useMemo, Suspense, lazy } from 'react';
import { RoadCanvas } from './components/RoadCanvas';
import { DashcamHUD } from './components/DashcamHUD';
import { webStorage, StorageAllocationCheck } from './services/storageManager';
import { soundAlert } from './services/soundAlertManager';
import { evaluateDayNightState, hasMovedMeaningfully } from './services/solarDayNight';
import { RYDECAM_CONFIG } from './config/rydecamConfig';
import {
  strings,
  formatText,
  SupportedLocale,
  detectLocaleFromBrowser,
  detectLocaleFromCoordinates,
  getActiveLocale,
  setActiveLocale
} from './i18n';
import {
  DashcamSettings,
  BillingEntitlements,
  TelemetryData,
  StorageStats,
  DashcamClip,
  SpeedLimitSign,
  NightModePreference
} from './types/dashcam';

const GalleryModal = lazy(() =>
  import('./components/GalleryModal').then((m) => ({ default: m.GalleryModal }))
);
const SettingsModal = lazy(() =>
  import('./components/SettingsModal').then((m) => ({ default: m.SettingsModal }))
);
const PaywallModal = lazy(() =>
  import('./components/PaywallModal').then((m) => ({ default: m.PaywallModal }))
);
const AndroidProjectExplorer = lazy(() =>
  import('./components/AndroidProjectExplorer').then((m) => ({ default: m.AndroidProjectExplorer }))
);
const TestRunnerModal = lazy(() =>
  import('./components/TestRunnerModal').then((m) => ({ default: m.TestRunnerModal }))
);
const StorageWarningModal = lazy(() =>
  import('./components/StorageWarningModal').then((m) => ({ default: m.StorageWarningModal }))
);
const AboutModal = lazy(() =>
  import('./components/AboutModal').then((m) => ({ default: m.AboutModal }))
);

/**
 * @fileoverview RydeCam Automotive Dashcam Cockpit Root Application.
 *
 * Coordinates the full automotive dashcam execution loop:
 * 1. Video Pipeline: Live road visualization with highway simulation or physical camera capture.
 * 2. Heads-Up Display (HUD): Dark OLED cockpit instrument cluster showing speed, storage, battery, and incident status.
 * 3. Optical Traffic Sign Recognition (TSR): Automated speed limit detection and audible overspeed warning chimes.
 * 4. G-Sensor & Incident Engine: Continuous acceleration monitoring with automated pre/post-event clip locking.
 * 5. Storage Quota & FIFO Recycler: Circular buffer retention with protected file safeguards.
 * 6. Power Management: Battery status synchronization via Navigator Battery API with 12V automotive power simulation.
 *
 * @module App
 */

/** LocalStorage key for persisting user configuration settings */
const SETTINGS_KEY = 'rydecam_settings_v1';
/** LocalStorage key for persisting the cumulative trip odometer distance */
const TRIP_ODOMETER_KEY = 'rydecam_trip_odometer_v1';

/**
 * Standard factory default cockpit settings for fresh application installations.
 */
const DEFAULT_SETTINGS: DashcamSettings = {
  storageQuotaGb: 16,
  videoResolution: '1080p',
  frontCameraEnabled: false,
  audioRecordingEnabled: false,
  gpsOverlayEnabled: true,
  speedUnit: 'KMH',
  driveSide: 'RHD',
  trafficSide: 'LEFT',
  accidentDetectionEnabled: true,
  accidentSensitivity: 'MEDIUM',
  customGThreshold: 2.4,
  postEventSeconds: 30,
  screenOffBehavior: 'DIM_AFTER_1_MIN',
  speedLimitAlertEnabled: true,
  speedLimitBeepEnabled: true,
  speedLimitTolerance: 5,
  nightModeEnabled: false,
  nightModePreference: 'AUTO'
};

/**
 * Retrieves persisted cockpit settings from browser LocalStorage with fallback to defaults.
 *
 * @returns Validated DashcamSettings object
 */
function getSavedSettings(): DashcamSettings {
  try {
    const saved = localStorage.getItem(SETTINGS_KEY);
    if (saved) {
      const parsed = JSON.parse(saved);
      delete parsed.autoNightLuxThreshold;
      delete parsed.segmentLengthMinutes;
      return { ...DEFAULT_SETTINGS, ...parsed };
    }
  } catch (e) {
    console.warn('Could not read settings from storage', e);
  }
  return DEFAULT_SETTINGS;
}

/**
 * Retrieves the persistent cumulative trip odometer reading in kilometers from LocalStorage.
 *
 * @returns Cumulative trip distance in km (defaults to 14.8 km on first boot)
 */
function getSavedTripDistance(): number {
  try {
    const saved = localStorage.getItem(TRIP_ODOMETER_KEY);
    if (saved) {
      const parsed = parseFloat(saved);
      if (!isNaN(parsed) && parsed >= 0) return parsed;
    }
  } catch (e) {
    console.warn('Could not read odometer from storage', e);
  }
  return 14.8; // Realistic initial trip odometer in km
}

/**
 * Root component orchestrating the dashcam recording engine, telemetry loop, and cockpit UI modals.
 */
export default function App() {
  // App state & settings with persistent storage
  const [settings, setSettings] = useState<DashcamSettings>(getSavedSettings);

  const [entitlements, setEntitlements] = useState<BillingEntitlements>({
    isProUnlocked: false,
    canUse64GbQuota: false,
    canUse4kResolution: false,
    canUseFrontCamera: false,
    activePlan: 'NONE'
  });

  // Recording engine state (starts in STANDBY at 00:00, matching Android app)
  const [isRecording, setIsRecording] = useState(false);
  const [recordingElapsedSec, setRecordingElapsedSec] = useState(0);
  const currentSegmentElapsedRef = useRef(0);
  const [clips, setClips] = useState<DashcamClip[]>(webStorage.getClips());
  const [storageStats, setStorageStats] = useState<StorageStats>(webStorage.getStorageStats());
  const [storageWarning, setStorageWarning] = useState<StorageAllocationCheck | null>(null);
  const hasCheckedStorageOnLaunchRef = useRef(false);

  // Check once on launch whether available storage can allot the selected recording quota.
  useEffect(() => {
    if (hasCheckedStorageOnLaunchRef.current) return;
    let cancelled = false;

    webStorage.setQuotaGb(settings.storageQuotaGb);
    setStorageStats(webStorage.getStorageStats());

    webStorage.checkQuotaAllocationAsync().then((result) => {
      if (!cancelled) {
        hasCheckedStorageOnLaunchRef.current = true;
        setStorageStats(webStorage.getStorageStats());
        if (!result.canAllocate) {
          setStorageWarning(result);
        }
      }
    });

    return () => {
      cancelled = true;
    };
  }, [settings.storageQuotaGb]);

  // Incident & G-sensor state
  const [currentGForce, setCurrentGForce] = useState(1.02);
  const [activeIncidentMessage, setActiveIncidentMessage] = useState<string | null>(null);

  // Traffic Sign Recognition (TSR) & Speed Limit State
  const [detectedSpeedLimit, setDetectedSpeedLimit] = useState<SpeedLimitSign>({
    limitKmh: 60,
    limitMph: 40,
    detectedAtMillis: Date.now(),
    confidencePercent: 98,
    signType: 'STANDARD',
    source: 'OPTICAL_TSR'
  });
  const [tsrDetectionNotice, setTsrDetectionNotice] = useState<string | null>(null);

  // Device Battery & 12V Power Charging State
  const [batteryLevel, setBatteryLevel] = useState(94);
  const [isCharging, setIsCharging] = useState(true);

  // Solar Sunrise/Sunset Automatic Day/Night Mode State (real coordinates only; never placeholder telemetry)
  const [solarCoords, setSolarCoords] = useState<{ latitude: number; longitude: number } | null>(() => {
    const saved = getSavedSettings();
    if (
      typeof saved.solarLastLatitude === 'number' &&
      Number.isFinite(saved.solarLastLatitude) &&
      typeof saved.solarLastLongitude === 'number' &&
      Number.isFinite(saved.solarLastLongitude)
    ) {
      return { latitude: saved.solarLastLatitude, longitude: saved.solarLastLongitude };
    }
    return null;
  });

  const [locationPermissionStatus, setLocationPermissionStatus] = useState<
    'granted' | 'prompt' | 'denied' | 'unavailable'
  >(() => (typeof navigator !== 'undefined' && 'geolocation' in navigator ? 'prompt' : 'unavailable'));

  const [clockTick, setClockTick] = useState(0);
  const [activeLocale, setActiveLocaleState] = useState<SupportedLocale>(() => getActiveLocale());
  const solarCoordsRef = useRef<{ latitude: number; longitude: number } | null>(solarCoords);
  solarCoordsRef.current = solarCoords;

  // Auto-switch locale when real GPS coordinates resolve to a supported region (e.g. Australia).
  useEffect(() => {
    const browserLocale = detectLocaleFromBrowser();
    const coordLocale = solarCoords
      ? detectLocaleFromCoordinates(solarCoords.latitude, solarCoords.longitude)
      : null;
    const nextLocale: SupportedLocale = coordLocale ?? browserLocale;
    if (nextLocale !== getActiveLocale()) {
      setActiveLocale(nextLocale);
      setActiveLocaleState(nextLocale);
    }
  }, [solarCoords]);

  const requestLocationForSolar = useCallback(() => {
    if (typeof navigator === 'undefined' || !('geolocation' in navigator)) {
      setLocationPermissionStatus('unavailable');
      return;
    }

    navigator.geolocation.getCurrentPosition(
      (position) => {
        const { latitude, longitude } = position.coords;
        setLocationPermissionStatus('granted');
        if (!hasMovedMeaningfully(solarCoordsRef.current, latitude, longitude)) {
          return;
        }
        const nextCoords = { latitude, longitude };
        solarCoordsRef.current = nextCoords;
        setSolarCoords(nextCoords);
        setSettings((prevSettings) => ({
          ...prevSettings,
          solarLastLatitude: latitude,
          solarLastLongitude: longitude
        }));
      },
      (error) => {
        if (error.code === error.PERMISSION_DENIED) {
          setLocationPermissionStatus('denied');
        }
      },
      {
        enableHighAccuracy: false,
        timeout: 10000,
        maximumAge: 15 * 60 * 1000
      }
    );
  }, []);

  // Track browser geolocation permission state and fetch one-shot coordinates only if already granted
  useEffect(() => {
    if (typeof navigator === 'undefined' || !('geolocation' in navigator)) {
      setLocationPermissionStatus('unavailable');
      return;
    }

    let isCancelled = false;
    let permissionStatusObj: PermissionStatus | null = null;

    const handlePermissionChange = () => {
      if (!permissionStatusObj || isCancelled) return;
      const state = permissionStatusObj.state;
      if (state === 'granted' || state === 'prompt' || state === 'denied') {
        setLocationPermissionStatus(state);
        if (state === 'granted' && solarCoordsRef.current === null) {
          requestLocationForSolar();
        }
      }
    };

    if ('permissions' in navigator && typeof navigator.permissions.query === 'function') {
      navigator.permissions
        .query({ name: 'geolocation' as PermissionName })
        .then((status) => {
          if (isCancelled) return;
          permissionStatusObj = status;
          if (status.state === 'granted' || status.state === 'prompt' || status.state === 'denied') {
            setLocationPermissionStatus(status.state);
            if (status.state === 'granted' && solarCoordsRef.current === null) {
              requestLocationForSolar();
            }
          }
          status.addEventListener('change', handlePermissionChange);
        })
        .catch(() => {
          // Permissions API not supported for geolocation in this browser
        });
    }

    return () => {
      isCancelled = true;
      if (permissionStatusObj) {
        permissionStatusObj.removeEventListener('change', handlePermissionChange);
      }
    };
  }, [requestLocationForSolar]);

  // Evaluate effective Day/Night state from sunrise/sunset (or local 06:00/18:00 fallback until first coord arrives)
  const dayNightState = useMemo(
    () =>
      evaluateDayNightState({
        preference: settings.nightModePreference || 'AUTO',
        coords: solarCoords,
        permissionStatus: locationPermissionStatus
      }),
    [settings.nightModePreference, solarCoords, locationPermissionStatus, clockTick]
  );

  const isNightModeEffective = dayNightState.isNightMode;

  // Schedule a single transition timer at the next sunrise/sunset or local midnight (capped at 6 hours)
  useEffect(() => {
    const MAX_TIMEOUT_MS = 6 * 60 * 60 * 1000;
    const MIN_TIMEOUT_MS = 5000;

    let timeoutId: ReturnType<typeof setTimeout> | null = null;
    if (settings.nightModePreference === 'AUTO' && dayNightState.nextTransitionMillis !== null) {
      const rawDelay = dayNightState.nextTransitionMillis - Date.now() + 1000;
      const delay = Math.min(MAX_TIMEOUT_MS, Math.max(MIN_TIMEOUT_MS, rawDelay));
      timeoutId = setTimeout(() => {
        setClockTick((tick) => tick + 1);
      }, delay);
    }

    const handleVisibilityChange = () => {
      if (document.visibilityState === 'visible') {
        setClockTick((tick) => tick + 1);
      }
    };

    document.addEventListener('visibilitychange', handleVisibilityChange);

    return () => {
      if (timeoutId !== null) clearTimeout(timeoutId);
      document.removeEventListener('visibilitychange', handleVisibilityChange);
    };
  }, [settings.nightModePreference, dayNightState.nextTransitionMillis]);

  // Read real browser Battery API if supported on device
  useEffect(() => {
    let batteryObj: any = null;

    const updateBatteryStatus = () => {
      if (batteryObj) {
        setBatteryLevel(Math.round(batteryObj.level * 100));
        setIsCharging(batteryObj.charging);
      }
    };

    if (typeof navigator !== 'undefined' && 'getBattery' in navigator) {
      (navigator as any).getBattery().then((battery: any) => {
        batteryObj = battery;
        updateBatteryStatus();
        battery.addEventListener('chargingchange', updateBatteryStatus);
        battery.addEventListener('levelchange', updateBatteryStatus);
      }).catch(() => {
        // Fall back to automotive 12V power state
      });
    }

    return () => {
      if (batteryObj) {
        batteryObj.removeEventListener('chargingchange', updateBatteryStatus);
        batteryObj.removeEventListener('levelchange', updateBatteryStatus);
      }
    };
  }, []);

  // Battery drain / charge simulation ticker
  useEffect(() => {
    const batteryTimer = setInterval(() => {
      setBatteryLevel(prev => {
        if (isCharging) {
          return Math.min(100, prev + (prev < 100 ? 1 : 0));
        } else {
          return Math.max(5, prev - 1);
        }
      });
    }, 20000);

    return () => clearInterval(batteryTimer);
  }, [isCharging]);

  // GPS Telemetry with persistent trip distance
  const [telemetry, setTelemetry] = useState<TelemetryData>(() => {
    const initialTripKm = getSavedTripDistance();
    return {
      speedKmh: 68.4,
      speedMph: 42.5,
      tripDistanceKm: initialTripKm,
      tripDistanceMiles: initialTripKm * 0.621371,
      latitude: 37.7749,
      longitude: -122.4194,
      altitudeMeters: 24,
      bearingDegrees: 48,
      accuracyMeters: 4.2,
      isGpsLocked: true,
      isSignalStale: false,
      lastUpdateTimestamp: Date.now()
    };
  });

  // Navigation placeholder banner state (displays "Coming soon" for 3 seconds)
  const [showNavComingSoon, setShowNavComingSoon] = useState(false);
  const navComingSoonTimerRef = useRef<ReturnType<typeof setTimeout> | null>(null);

  useEffect(() => {
    return () => {
      if (navComingSoonTimerRef.current) {
        clearTimeout(navComingSoonTimerRef.current);
      }
    };
  }, []);

  // Modals state
  const [showGallery, setShowGallery] = useState(false);
  const [showSettings, setShowSettings] = useState(false);
  const [showPaywall, setShowPaywall] = useState(false);
  const [showProjectExplorer, setShowProjectExplorer] = useState(false);
  const [showTestRunner, setShowTestRunner] = useState(false);
  const [showAbout, setShowAbout] = useState(false);

  // Persist settings changes so speed unit, quotas, and preferences survive restart
  useEffect(() => {
    try {
      localStorage.setItem(SETTINGS_KEY, JSON.stringify(settings));
    } catch (e) {
      console.warn('Could not persist settings', e);
    }
  }, [settings]);

  // Sync quota changes with webStorage
  useEffect(() => {
    webStorage.setQuotaGb(settings.storageQuotaGb);
    setStorageStats(webStorage.getStorageStats());
    setClips(webStorage.getClips());
  }, [settings.storageQuotaGb]);

  const telemetryRef = useRef(telemetry);
  telemetryRef.current = telemetry;
  const settingsRef = useRef(settings);
  settingsRef.current = settings;

  // Writes a completed or stopped recording segment to storage (matching Android SegmentedRecorder)
  const finalizeSegment = useCallback((durationSec?: number) => {
    const now = Date.now();
    const curSettings = settingsRef.current;
    const curTelemetry = telemetryRef.current;
    const is4k = curSettings.videoResolution === '4K';
    const duration = Math.max(1, Math.round(durationSec ?? RYDECAM_CONFIG.segmentLengthMinutes * 60));
    const fileBytes = duration * (is4k ? 6_000_000 : 2_500_000);
    const distanceCoveredKm = parseFloat(((duration * curTelemetry.speedKmh) / 3600).toFixed(2));

    const newClip: DashcamClip = {
      id: 'clip_' + now,
      fileName: `RYDECAM_${new Date(now).toISOString().replace(/[-:T]/g, '').slice(0, 14)}_${curSettings.videoResolution}.mp4`,
      startTimeMillis: now - duration * 1000,
      endTimeMillis: now,
      durationSeconds: duration,
      fileSizeBytes: fileBytes,
      resolution: curSettings.videoResolution,
      cameraLens: curSettings.frontCameraEnabled ? 'DUAL' : 'BACK',
      isProtected: false,
      averageSpeedKmh: curTelemetry.speedKmh,
      maxSpeedKmh: curTelemetry.speedKmh + 4.5,
      distanceCoveredKm,
      latitude: curTelemetry.latitude,
      longitude: curTelemetry.longitude,
      hasAudio: curSettings.audioRecordingEnabled,
      thumbnailColor: '#1e293b'
    };

    const saved = webStorage.addClip(newClip);
    setClips(webStorage.getClips());
    setStorageStats(webStorage.getStorageStats());
    if (!saved) {
      // Failsafe: do not attempt further writes when available space is exhausted.
      currentSegmentElapsedRef.current = 0;
      setIsRecording(false);
      const check = webStorage.checkQuotaAllocation();
      setStorageWarning(check);
    }
  }, []);

  // Adds a full test segment (used by Archive "Add Test Segment" button)
  const rotateSegment = useCallback(() => {
    finalizeSegment(RYDECAM_CONFIG.segmentLengthMinutes * 60);
  }, [finalizeSegment]);

  // Starts/stops recording matching Android's SegmentedRecorder behavior
  const handleToggleRecording = useCallback(() => {
    if (isRecording) {
      const elapsed = currentSegmentElapsedRef.current;
      if (elapsed >= 1) {
        finalizeSegment(elapsed);
      }
      currentSegmentElapsedRef.current = 0;
      setIsRecording(false);
    } else {
      const curSettings = settingsRef.current;
      const estimatedSegBytes =
        RYDECAM_CONFIG.segmentLengthMinutes * 60 * (curSettings.videoResolution === '4K' ? 6_000_000 : 2_500_000);
      const space = webStorage.ensureSpaceForNextSegment(estimatedSegBytes);
      setClips(webStorage.getClips());
      setStorageStats(webStorage.getStorageStats());
      if (!space.allowed) {
        setStorageWarning(webStorage.checkQuotaAllocation());
        return;
      }
      currentSegmentElapsedRef.current = 0;
      setRecordingElapsedSec(0);
      setIsRecording(true);
    }
  }, [isRecording, finalizeSegment]);

  // Continuous recording ticker & segment rotation (does not reset on telemetry ticks)
  useEffect(() => {
    if (!isRecording) return;

    const interval = setInterval(() => {
      setRecordingElapsedSec((prev) => prev + 1);
      const nextSegElapsed = currentSegmentElapsedRef.current + 1;
      const segmentLimitSec = RYDECAM_CONFIG.segmentLengthMinutes * 60;

      if (nextSegElapsed >= segmentLimitSec) {
        finalizeSegment(nextSegElapsed);
        currentSegmentElapsedRef.current = 0;
      } else {
        currentSegmentElapsedRef.current = nextSegElapsed;
      }
    }, 1000);

    return () => clearInterval(interval);
  }, [isRecording, finalizeSegment]);

  // Speedometer driving simulation loop & trip odometer accumulation
  useEffect(() => {
    const speedInterval = setInterval(() => {
      setTelemetry(prev => {
        const noise = (Math.random() - 0.49) * 2.2;
        const targetKmh = Math.min(88, Math.max(48, prev.speedKmh + noise));
        const targetMph = targetKmh * 0.621371;

        // Subtle G-force wobble from normal road surface
        const roadG = 1.0 + (Math.random() - 0.5) * 0.08;
        setCurrentGForce(roadG);

        // Distance accumulated in this 1.2s tick
        const dtHours = 1.2 / 3600;
        const deltaKm = targetKmh * dtHours;
        const nextTripKm = prev.tripDistanceKm + deltaKm;
        const nextTripMiles = nextTripKm * 0.621371;

        // Persist odometer periodically
        try {
          localStorage.setItem(TRIP_ODOMETER_KEY, nextTripKm.toFixed(3));
        } catch {
          // ignore quota storage issues
        }

        return {
          ...prev,
          speedKmh: targetKmh,
          speedMph: targetMph,
          tripDistanceKm: nextTripKm,
          tripDistanceMiles: nextTripMiles,
          latitude: prev.latitude + 0.00008,
          longitude: prev.longitude + 0.00005,
          lastUpdateTimestamp: Date.now()
        };
      });
    }, 1200);

    return () => clearInterval(speedInterval);
  }, []);

  // Real device accelerometer listener for physical mobile devices
  useEffect(() => {
    const handleDeviceMotion = (event: DeviceMotionEvent) => {
      if (!settings.accidentDetectionEnabled || !event.accelerationIncludingGravity) return;
      const acc = event.accelerationIncludingGravity;
      const x = acc.x || 0;
      const y = acc.y || 0;
      const z = acc.z || 9.81;
      const totalG = Math.sqrt(x * x + y * y + z * z) / 9.80665;
      setCurrentGForce(totalG);

      const threshold = settings.accidentSensitivity === 'LOW' ? 3.2 : settings.accidentSensitivity === 'HIGH' ? 1.5 : 2.4;
      if (totalG >= threshold) {
        handleShockDetected(totalG, formatText(strings.messages.realDeviceImpact, { g: totalG.toFixed(1) }));
      }
    };

    if (window.DeviceMotionEvent) {
      window.addEventListener('devicemotion', handleDeviceMotion);
    }
    return () => {
      if (window.DeviceMotionEvent) {
        window.removeEventListener('devicemotion', handleDeviceMotion);
      }
    };
  }, [settings.accidentDetectionEnabled, settings.accidentSensitivity]);

  // Handle shock / incident detected
  const handleShockDetected = (gForce: number, label: string) => {
    const now = Date.now();
    setCurrentGForce(gForce);
    setActiveIncidentMessage(formatText(strings.messages.incidentBufferLocked, { label }));

    // Lock all clips in preceding 60 seconds
    webStorage.handleIncidentTrigger(
      now,
      'G_SENSOR',
      gForce,
      telemetry.speedKmh,
      telemetry.latitude,
      telemetry.longitude,
      60,
      settings.postEventSeconds
    );

    setClips(webStorage.getClips());
    setStorageStats(webStorage.getStorageStats());

    // Clear alert toast after 6 seconds
    setTimeout(() => {
      setActiveIncidentMessage(null);
    }, 6000);
  };

  // Manual incident lock trigger (Lock button on HUD)
  const handleTriggerManualLock = () => {
    const now = Date.now();
    setActiveIncidentMessage(strings.messages.manualLockTriggered);
    webStorage.handleIncidentTrigger(
      now,
      'MANUAL',
      currentGForce,
      telemetry.speedKmh,
      telemetry.latitude,
      telemetry.longitude,
      60,
      settings.postEventSeconds
    );
    setClips(webStorage.getClips());
    setStorageStats(webStorage.getStorageStats());

    setTimeout(() => {
      setActiveIncidentMessage(null);
    }, 5000);
  };

  // Google Play Billing Actions
  const handlePurchasePro = (plan: 'ANNUAL' | 'MONTHLY') => {
    setEntitlements({
      isProUnlocked: true,
      canUse64GbQuota: true,
      canUse4kResolution: true,
      canUseFrontCamera: true,
      activePlan: plan
    });
    // Auto-upgrade quota to 64GB
    setSettings(prev => ({ ...prev, storageQuotaGb: 64 }));
  };

  const handleToggleSandboxPro = () => {
    const newState = !entitlements.isProUnlocked;
    setEntitlements({
      isProUnlocked: newState,
      canUse64GbQuota: newState,
      canUse4kResolution: newState,
      canUseFrontCamera: newState,
      activePlan: newState ? 'ANNUAL' : 'NONE'
    });
    if (!newState && settings.storageQuotaGb === 64) {
      setSettings(prev => ({ ...prev, storageQuotaGb: 16 }));
    }
  };

  // Traffic Sign Recognition & Overspeed calculations
  const isMph = settings.speedUnit === 'MPH';
  const currentSpeed = isMph ? telemetry.speedMph : telemetry.speedKmh;
  const activeLimit = isMph ? detectedSpeedLimit.limitMph : detectedSpeedLimit.limitKmh;
  const tolerance = settings.speedLimitTolerance || 0;
  const isOverSpeed = settings.speedLimitAlertEnabled && (currentSpeed > activeLimit + tolerance);
  const overspeedAmount = Math.max(0, Math.round(currentSpeed - activeLimit));

  // Play acoustic warning beeps above speed limit
  useEffect(() => {
    if (isOverSpeed && settings.speedLimitBeepEnabled) {
      soundAlert.playOverspeedBeep();
    }
  }, [isOverSpeed, settings.speedLimitBeepEnabled, telemetry.speedKmh]);

  // Handle speed limit sign recognized from front camera or road simulation
  const handleSignRecognized = (limitKmh: number, limitMph: number) => {
    if (detectedSpeedLimit.limitKmh === limitKmh) return;

    setDetectedSpeedLimit({
      limitKmh,
      limitMph,
      detectedAtMillis: Date.now(),
      confidencePercent: 98,
      signType: 'STANDARD',
      source: 'OPTICAL_TSR'
    });

    soundAlert.playSignDetectedChime();
    const signLimit = isMph ? limitMph : limitKmh;
    const signUnit = isMph ? strings.common.mph : strings.common.kmh;
    setTsrDetectionNotice(formatText(strings.messages.tsrSignDetected, { limit: signLimit, unit: signUnit }));
    setTimeout(() => setTsrDetectionNotice(null), 3500);
  };

  // Cycle speed limit on HUD sign click
  const handleCycleSpeedLimit = () => {
    const kmhCycle = [30, 40, 50, 60, 70, 80, 90, 100, 110];
    const mphCycle = [20, 25, 30, 35, 45, 50, 55, 65, 70];

    if (isMph) {
      const curIdx = mphCycle.indexOf(detectedSpeedLimit.limitMph);
      const nextIdx = (curIdx + 1) % mphCycle.length;
      const nextMph = mphCycle[nextIdx];
      const nextKmh = Math.round(nextMph / 0.621371);
      setDetectedSpeedLimit({
        limitKmh: nextKmh,
        limitMph: nextMph,
        detectedAtMillis: Date.now(),
        confidencePercent: 100,
        signType: 'STANDARD',
        source: 'MANUAL'
      });
      setTsrDetectionNotice(formatText(strings.messages.speedLimitSet, { limit: nextMph, unit: strings.common.mph }));
    } else {
      const curIdx = kmhCycle.indexOf(detectedSpeedLimit.limitKmh);
      const nextIdx = (curIdx + 1) % kmhCycle.length;
      const nextKmh = kmhCycle[nextIdx];
      const nextMph = Math.round(nextKmh * 0.621371);
      setDetectedSpeedLimit({
        limitKmh: nextKmh,
        limitMph: nextMph,
        detectedAtMillis: Date.now(),
        confidencePercent: 100,
        signType: 'STANDARD',
        source: 'MANUAL'
      });
      setTsrDetectionNotice(formatText(strings.messages.speedLimitSet, { limit: nextKmh, unit: strings.common.kmh }));
    }
    soundAlert.playSignDetectedChime();
    setTimeout(() => setTsrDetectionNotice(null), 3000);
  };

  // Toggle speed limit acoustic alert chime
  const handleToggleBeepSound = () => {
    setSettings(prev => ({
      ...prev,
      speedLimitBeepEnabled: !prev.speedLimitBeepEnabled
    }));
  };

  // Toggle speed & distance unit between km/hr (km) and m/hr (miles)
  const handleToggleSpeedUnit = () => {
    setSettings(prev => ({
      ...prev,
      speedUnit: prev.speedUnit === 'KMH' ? 'MPH' : 'KMH'
    }));
  };

  // Reset trip odometer counter to zero
  const handleResetTrip = () => {
    setTelemetry(prev => ({
      ...prev,
      tripDistanceKm: 0,
      tripDistanceMiles: 0
    }));
    try {
      localStorage.setItem(TRIP_ODOMETER_KEY, '0');
    } catch (e) {
      console.warn('Could not reset trip odometer in storage', e);
    }
  };

  // Synchronize effective night mode state into settings
  useEffect(() => {
    if (settings.nightModeEnabled !== isNightModeEffective) {
      setSettings(prev => ({ ...prev, nightModeEnabled: isNightModeEffective }));
    }
  }, [isNightModeEffective, settings.nightModeEnabled]);

  // Toggle night mode policy: cycles AUTO -> ALWAYS_ON -> ALWAYS_OFF -> AUTO
  const handleToggleNightMode = () => {
    setSettings(prev => {
      const currentPref = prev.nightModePreference || 'AUTO';
      let nextPref: NightModePreference;
      if (currentPref === 'AUTO') {
        nextPref = isNightModeEffective ? 'ALWAYS_OFF' : 'ALWAYS_ON';
      } else if (currentPref === 'ALWAYS_ON') {
        nextPref = 'ALWAYS_OFF';
      } else {
        nextPref = 'AUTO';
      }

      const nextNight =
        nextPref === 'ALWAYS_ON'
          ? true
          : nextPref === 'ALWAYS_OFF'
            ? false
            : evaluateDayNightState({
                preference: 'AUTO',
                coords: solarCoords,
                permissionStatus: locationPermissionStatus
              }).isNightMode;

      return {
        ...prev,
        nightModePreference: nextPref,
        nightModeEnabled: nextNight
      };
    });
  };

  // Toggle 12V automotive charging power state
  const handleToggleCharging = () => {
    setIsCharging(prev => !prev);
  };

  // Toggle Left-Hand Drive (LHD) vs Right-Hand Drive (RHD) car steering side
  const handleToggleDriveSide = () => {
    setSettings(prev => ({
      ...prev,
      driveSide: prev.driveSide === 'RHD' ? 'LHD' : 'RHD'
    }));
  };

  // Toggle Drive-on-the-Right vs Drive-on-the-Left road traffic rule
  const handleToggleTrafficSide = () => {
    setSettings(prev => ({
      ...prev,
      trafficSide: prev.trafficSide === 'LEFT' ? 'RIGHT' : 'LEFT'
    }));
  };

  // Show "Coming soon" notice for 3 seconds when navigation button is pressed
  const handleOpenNavComingSoon = () => {
    if (navComingSoonTimerRef.current) {
      clearTimeout(navComingSoonTimerRef.current);
    }
    setShowNavComingSoon(true);
    navComingSoonTimerRef.current = setTimeout(() => {
      setShowNavComingSoon(false);
      navComingSoonTimerRef.current = null;
    }, 3000);
  };

  return (
    <div
      key={activeLocale}
      className={`relative w-screen h-screen overflow-hidden font-sans flex flex-col transition-colors duration-500 ${
        isNightModeEffective ? 'bg-black' : 'bg-neutral-950'
      }`}
    >
      {/* Primary Dashcam Road View & HUD Container */}
      <div className="relative flex-1 w-full h-full overflow-hidden">
        {/* 1. Live Road Canvas / Camera Preview */}
        <RoadCanvas
          speedKmh={telemetry.speedKmh}
          speedUnit={settings.speedUnit}
          driveSide={settings.driveSide || 'RHD'}
          trafficSide={settings.trafficSide || 'LEFT'}
          tripDistanceKm={telemetry.tripDistanceKm}
          activeSpeedLimitKmh={detectedSpeedLimit.limitKmh}
          batteryLevel={batteryLevel}
          isCharging={isCharging}
          nightModeEnabled={isNightModeEffective}
          onSignRecognized={handleSignRecognized}
          isRecording={isRecording}
          isDualCameraActive={settings.frontCameraEnabled && entitlements.canUseFrontCamera}
        />

        {/* 2. Automotive HUD Overlay & Cockpit Controls */}
        <DashcamHUD
          isRecording={isRecording}
          recordingElapsedSec={recordingElapsedSec}
          telemetry={telemetry}
          storageStats={storageStats}
          resolution={settings.videoResolution}
          isAudioEnabled={settings.audioRecordingEnabled}
          speedUnit={settings.speedUnit}
          driveSide={settings.driveSide || 'RHD'}
          trafficSide={settings.trafficSide || 'LEFT'}
          currentGForce={currentGForce}
          activeIncidentMessage={activeIncidentMessage}
          detectedSpeedLimit={detectedSpeedLimit}
          isOverSpeed={isOverSpeed}
          overspeedAmount={overspeedAmount}
          speedLimitBeepEnabled={settings.speedLimitBeepEnabled}
          tsrDetectionNotice={tsrDetectionNotice}
          batteryLevel={batteryLevel}
          isCharging={isCharging}
          nightModeEnabled={isNightModeEffective}
          nightModePreference={settings.nightModePreference || 'AUTO'}
          dayNightState={dayNightState}
          onToggleNightMode={handleToggleNightMode}
          onToggleDriveSide={handleToggleDriveSide}
          onToggleTrafficSide={handleToggleTrafficSide}
          onToggleCharging={handleToggleCharging}
          onToggleRecording={handleToggleRecording}
          onToggleSpeedUnit={handleToggleSpeedUnit}
          onResetTrip={handleResetTrip}
          onToggleBeepSound={handleToggleBeepSound}
          onCycleSpeedLimit={handleCycleSpeedLimit}
          onTriggerManualLock={handleTriggerManualLock}
          onSimulateShock={(g, label) => handleShockDetected(g, label)}
          onOpenLibrary={() => setShowGallery(true)}
          onOpenSettings={() => setShowSettings(true)}
          onOpenNavComingSoon={handleOpenNavComingSoon}
          isNavComingSoonVisible={showNavComingSoon}
          onOpenProjectExplorer={() => setShowProjectExplorer(true)}
          onOpenTestRunner={() => setShowTestRunner(true)}
        />
      </div>

      {/* Secondary Modals (Code-split via React.lazy for minimal initial bundle size) */}
      <Suspense fallback={null}>
        {/* 3. Recording Archive / Library Modal */}
        {showGallery && (
          <GalleryModal
            isOpen={showGallery}
            onClose={() => setShowGallery(false)}
            clips={clips}
            storageStats={storageStats}
            speedUnit={settings.speedUnit}
            onToggleProtection={(id) => {
              webStorage.toggleProtection(id);
              setClips(webStorage.getClips());
              setStorageStats(webStorage.getStorageStats());
            }}
            onDeleteClip={(id) => {
              webStorage.deleteClip(id);
              setClips(webStorage.getClips());
              setStorageStats(webStorage.getStorageStats());
            }}
            onAddSimulatedClip={rotateSegment}
          />
        )}

        {/* 4. Configuration & Settings Modal */}
        {showSettings && (
          <SettingsModal
            isOpen={showSettings}
            onClose={() => setShowSettings(false)}
            settings={settings}
            dayNightState={dayNightState}
            onRequestLocationAccess={requestLocationForSolar}
            entitlements={entitlements}
            onUpdateSettings={(newSettings) => setSettings(prev => ({ ...prev, ...newSettings }))}
            onTriggerPaywall={() => setShowPaywall(true)}
            onToggleSandboxPro={handleToggleSandboxPro}
            onOpenAbout={() => setShowAbout(true)}
          />
        )}

        {/* 4b. Dedicated About & Open-source Licences Modal */}
        {showAbout && (
          <AboutModal
            isOpen={showAbout}
            onClose={() => setShowAbout(false)}
          />
        )}

        {/* 5. Google Play Billing Modal */}
        {showPaywall && (
          <PaywallModal
            isOpen={showPaywall}
            onClose={() => setShowPaywall(false)}
            entitlements={entitlements}
            onPurchasePro={handlePurchasePro}
            onRestorePurchases={() => handlePurchasePro('ANNUAL')}
          />
        )}

        {/* 6. Android Project Explorer & Code Exporter (.ZIP) */}
        {showProjectExplorer && (
          <AndroidProjectExplorer
            isOpen={showProjectExplorer}
            onClose={() => setShowProjectExplorer(false)}
          />
        )}

        {/* 8. Automated Verification Test Suite Runner */}
        {showTestRunner && (
          <TestRunnerModal
            isOpen={showTestRunner}
            onClose={() => setShowTestRunner(false)}
          />
        )}

        {/* 9. Launch Storage Allocation Warning */}
        {storageWarning && (
          <StorageWarningModal
            isOpen={true}
            checkResult={storageWarning}
            onClose={() => setStorageWarning(null)}
            onOpenSettings={() => setShowSettings(true)}
            onOpenClips={() => setShowGallery(true)}
          />
        )}
      </Suspense>
    </div>
  );
}
