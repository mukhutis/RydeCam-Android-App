import { DayNightBasis, NightModePreference, SolarCycleStatus, SolarDayNightState } from '../types/dashcam';

const OFFICIAL_ZENITH_DEG = 90.833;
const MIN_LOCATION_DELTA_DEG = 0.05; // ~5.5 km

export interface SolarSchedule {
  localDate: string;
  zoneId: string;
  sunriseMillis: number | null;
  sunsetMillis: number | null;
  status: SolarCycleStatus;
}

interface UtcSolarDayResult {
  sunriseMillis: number | null;
  sunsetMillis: number | null;
  polarStatus: SolarCycleStatus;
}

interface SolarAngles {
  eqTimeMinutes: number;
  declinationDeg: number;
}

function toRadians(deg: number): number {
  return (deg * Math.PI) / 180;
}

function toDegrees(rad: number): number {
  return (rad * 180) / Math.PI;
}

function normalize360(deg: number): number {
  const mod = deg % 360;
  return mod < 0 ? mod + 360 : mod;
}

function normalizeLongitude(lon: number): number {
  let normalized = (lon + 180) % 360;
  if (normalized < 0) normalized += 360;
  return normalized - 180;
}

function formatLocalDateKey(date: Date): string {
  const y = date.getFullYear();
  const m = String(date.getMonth() + 1).padStart(2, '0');
  const d = String(date.getDate()).padStart(2, '0');
  return `${y}-${m}-${d}`;
}

function getTimeZoneId(): string {
  try {
    return Intl.DateTimeFormat().resolvedOptions().timeZone || 'UTC';
  } catch {
    return 'UTC';
  }
}

function computeSolarAngles(julianDay: number): SolarAngles {
  const t = (julianDay - 2451545.0) / 36525.0;

  const meanLongDeg = normalize360(280.46646 + t * (36000.76983 + t * 0.0003032));
  const meanAnomalyDeg = 357.52911 + t * (35999.05029 - 0.0001537 * t);
  const meanAnomalyRad = toRadians(meanAnomalyDeg);
  const eccentricity = 0.016708634 - t * (0.000042037 + 0.0000001267 * t);

  const eqOfCenter =
    Math.sin(meanAnomalyRad) * (1.914602 - t * (0.004817 + 0.000014 * t)) +
    Math.sin(2 * meanAnomalyRad) * (0.019993 - 0.000101 * t) +
    Math.sin(3 * meanAnomalyRad) * 0.000289;

  const trueLongDeg = meanLongDeg + eqOfCenter;
  const omega = 125.04 - 1934.136 * t;
  const apparentLongDeg = trueLongDeg - 0.00569 - 0.00478 * Math.sin(toRadians(omega));

  const meanObliqDeg =
    23.0 + (26.0 + (21.448 - t * (46.815 + t * (0.00059 - t * 0.001813))) / 60.0) / 60.0;
  const correctedObliqDeg = meanObliqDeg + 0.00256 * Math.cos(toRadians(omega));

  const meanLongRad = toRadians(meanLongDeg);
  const obliqRad = toRadians(correctedObliqDeg);
  const apparentLongRad = toRadians(apparentLongDeg);

  const declinationRad = Math.asin(Math.sin(obliqRad) * Math.sin(apparentLongRad));
  const halfObliqTan = Math.tan(obliqRad / 2.0);
  const y = halfObliqTan * halfObliqTan;

  const eqTimeMinutes =
    4.0 *
    toDegrees(
      y * Math.sin(2 * meanLongRad) -
        2 * eccentricity * Math.sin(meanAnomalyRad) +
        4 * eccentricity * y * Math.sin(meanAnomalyRad) * Math.cos(2 * meanLongRad) -
        0.5 * y * y * Math.sin(4 * meanLongRad) -
        1.25 * eccentricity * eccentricity * Math.sin(2 * meanAnomalyRad)
    );

  return {
    eqTimeMinutes,
    declinationDeg: toDegrees(declinationRad)
  };
}

function cosHourAngle(latitudeDeg: number, declinationDeg: number): number {
  const latRad = toRadians(latitudeDeg);
  const declRad = toRadians(declinationDeg);
  const zenithRad = toRadians(OFFICIAL_ZENITH_DEG);
  return (
    Math.cos(zenithRad) / (Math.cos(latRad) * Math.cos(declRad)) -
    Math.tan(latRad) * Math.tan(declRad)
  );
}

function isDeclinationSameHemisphere(latitudeDeg: number, declinationDeg: number): boolean {
  return (latitudeDeg >= 0 && declinationDeg >= 0) || (latitudeDeg < 0 && declinationDeg < 0);
}

function refineEventUtcMinutes(
  jdUtcMidnight: number,
  approxMinutes: number,
  latitudeDeg: number,
  longitudeDeg: number,
  isSunrise: boolean
): number | null {
  const refined = computeSolarAngles(jdUtcMidnight + approxMinutes / 1440.0);
  const c = cosHourAngle(latitudeDeg, refined.declinationDeg);
  if (c < -1 || c > 1 || Number.isNaN(c)) return null;
  const haDeg = toDegrees(Math.acos(c));
  return isSunrise
    ? 720.0 - 4.0 * (longitudeDeg + haDeg) - refined.eqTimeMinutes
    : 720.0 - 4.0 * (longitudeDeg - haDeg) - refined.eqTimeMinutes;
}

function computeUtcEventsForDay(
  utcMidnightMillis: number,
  latitudeDeg: number,
  longitudeDeg: number
): UtcSolarDayResult {
  const jdUtcMidnight = utcMidnightMillis / 86_400_000 + 2440587.5;
  const noonAngles = computeSolarAngles(jdUtcMidnight + 0.5);
  const initialCosHA = cosHourAngle(latitudeDeg, noonAngles.declinationDeg);

  if (initialCosHA < -1) {
    return { sunriseMillis: null, sunsetMillis: null, polarStatus: 'POLAR_DAY' };
  }
  if (initialCosHA > 1) {
    return { sunriseMillis: null, sunsetMillis: null, polarStatus: 'POLAR_NIGHT' };
  }

  const initialHA = toDegrees(Math.acos(initialCosHA));
  const approxRise = 720.0 - 4.0 * (longitudeDeg + initialHA) - noonAngles.eqTimeMinutes;
  const approxSet = 720.0 - 4.0 * (longitudeDeg - initialHA) - noonAngles.eqTimeMinutes;

  const riseMin = refineEventUtcMinutes(jdUtcMidnight, approxRise, latitudeDeg, longitudeDeg, true);
  const setMin = refineEventUtcMinutes(jdUtcMidnight, approxSet, latitudeDeg, longitudeDeg, false);

  const sunriseMillis = riseMin !== null ? utcMidnightMillis + Math.round(riseMin * 60) * 1000 : null;
  const sunsetMillis = setMin !== null ? utcMidnightMillis + Math.round(setMin * 60) * 1000 : null;

  const polarStatus: SolarCycleStatus =
    sunriseMillis !== null || sunsetMillis !== null
      ? 'NORMAL'
      : isDeclinationSameHemisphere(latitudeDeg, noonAngles.declinationDeg)
        ? 'POLAR_DAY'
        : 'POLAR_NIGHT';

  return { sunriseMillis, sunsetMillis, polarStatus };
}

export function calculateSolarSchedule(
  nowDate: Date,
  latitude: number,
  longitude: number
): SolarSchedule {
  const zoneId = getTimeZoneId();
  const localDate = formatLocalDateKey(nowDate);
  const clampedLat = Math.max(-89.99, Math.min(89.99, latitude));
  const clampedLon = normalizeLongitude(longitude);

  const baseUtcMidnight = Date.UTC(nowDate.getFullYear(), nowDate.getMonth(), nowDate.getDate());
  const events = [-1, 0, 1].map((offset) =>
    computeUtcEventsForDay(baseUtcMidnight + offset * 86_400_000, clampedLat, clampedLon)
  );

  const sunriseMillis =
    events
      .map((e) => e.sunriseMillis)
      .find((ms) => ms !== null && formatLocalDateKey(new Date(ms)) === localDate) ?? null;
  const sunsetMillis =
    events
      .map((e) => e.sunsetMillis)
      .find((ms) => ms !== null && formatLocalDateKey(new Date(ms)) === localDate) ?? null;

  let status: SolarCycleStatus;
  if (sunriseMillis !== null || sunsetMillis !== null) {
    status = 'NORMAL';
  } else if (events[1].polarStatus === 'POLAR_DAY' || events[1].polarStatus === 'POLAR_NIGHT') {
    status = events[1].polarStatus;
  } else {
    const noonMs = new Date(nowDate.getFullYear(), nowDate.getMonth(), nowDate.getDate(), 12, 0, 0).getTime();
    const angles = computeSolarAngles(noonMs / 86_400_000 + 2440587.5);
    status =
      isDeclinationSameHemisphere(clampedLat, angles.declinationDeg) ||
      cosHourAngle(clampedLat, angles.declinationDeg) < 0
        ? 'POLAR_DAY'
        : 'POLAR_NIGHT';
  }

  return {
    localDate,
    zoneId,
    sunriseMillis,
    sunsetMillis,
    status
  };
}

/**
 * Local 06:00 sunrise / 18:00 sunset fallback schedule used temporarily until the
 * first geographic coordinate arrives (or when location permission is unavailable).
 */
export function calculateFallbackSchedule(nowDate: Date): SolarSchedule {
  const zoneId = getTimeZoneId();
  const localDate = formatLocalDateKey(nowDate);
  const sunriseMillis = new Date(
    nowDate.getFullYear(),
    nowDate.getMonth(),
    nowDate.getDate(),
    6,
    0,
    0,
    0
  ).getTime();
  const sunsetMillis = new Date(
    nowDate.getFullYear(),
    nowDate.getMonth(),
    nowDate.getDate(),
    18,
    0,
    0,
    0
  ).getTime();

  return {
    localDate,
    zoneId,
    sunriseMillis,
    sunsetMillis,
    status: 'FALLBACK_SCHEDULE'
  };
}

export function isNightAtSchedule(schedule: SolarSchedule, nowMillis: number): boolean {
  if (schedule.status === 'POLAR_DAY') return false;
  if (schedule.status === 'POLAR_NIGHT') return true;

  const { sunriseMillis, sunsetMillis } = schedule;
  if (sunriseMillis !== null && sunsetMillis !== null) {
    if (sunriseMillis <= sunsetMillis) {
      return nowMillis < sunriseMillis || nowMillis >= sunsetMillis;
    }
    return nowMillis >= sunsetMillis && nowMillis < sunriseMillis;
  }
  if (sunriseMillis !== null) return nowMillis < sunriseMillis;
  if (sunsetMillis !== null) return nowMillis >= sunsetMillis;
  return false;
}

function nextTransitionFromSchedule(schedule: SolarSchedule, nowMillis: number): number | null {
  const candidates = [schedule.sunriseMillis, schedule.sunsetMillis]
    .filter((ms): ms is number => ms !== null && ms > nowMillis)
    .sort((a, b) => a - b);
  return candidates[0] ?? null;
}

function formatTime(millis: number | null): string | null {
  if (millis === null) return null;
  try {
    return new Date(millis).toLocaleTimeString(undefined, {
      hour: '2-digit',
      minute: '2-digit'
    });
  } catch {
    const d = new Date(millis);
    return `${String(d.getHours()).padStart(2, '0')}:${String(d.getMinutes()).padStart(2, '0')}`;
  }
}

export function hasMovedMeaningfully(
  prev: { latitude: number; longitude: number } | null,
  nextLat: number,
  nextLon: number
): boolean {
  if (!prev) return true;
  return (
    Math.abs(nextLat - prev.latitude) >= MIN_LOCATION_DELTA_DEG ||
    Math.abs(nextLon - prev.longitude) >= MIN_LOCATION_DELTA_DEG
  );
}

export function evaluateDayNightState(params: {
  preference: NightModePreference;
  coords: { latitude: number; longitude: number } | null;
  permissionStatus: 'granted' | 'prompt' | 'denied' | 'unavailable';
  now?: Date;
}): SolarDayNightState {
  const nowDate = params.now ?? new Date();
  const nowMillis = nowDate.getTime();
  const hasCoords =
    params.coords !== null &&
    Number.isFinite(params.coords.latitude) &&
    Number.isFinite(params.coords.longitude);

  const schedule = hasCoords
    ? calculateSolarSchedule(nowDate, params.coords!.latitude, params.coords!.longitude)
    : calculateFallbackSchedule(nowDate);

  const isNightMode =
    params.preference === 'ALWAYS_ON'
      ? true
      : params.preference === 'ALWAYS_OFF'
        ? false
        : isNightAtSchedule(schedule, nowMillis);

  let basis: DayNightBasis;
  if (params.preference === 'ALWAYS_ON') {
    basis = 'MANUAL_NIGHT';
  } else if (params.preference === 'ALWAYS_OFF') {
    basis = 'MANUAL_DAY';
  } else if (hasCoords) {
    basis = 'SOLAR_LOCATION';
  } else if (params.permissionStatus === 'denied' || params.permissionStatus === 'unavailable') {
    basis = 'FALLBACK_NO_PERMISSION';
  } else {
    basis = 'FALLBACK_NO_LOCATION';
  }

  let nextTransitionMillis: number | null = null;
  if (params.preference === 'AUTO') {
    nextTransitionMillis = nextTransitionFromSchedule(schedule, nowMillis);
    if (nextTransitionMillis === null) {
      const tomorrow = new Date(
        nowDate.getFullYear(),
        nowDate.getMonth(),
        nowDate.getDate() + 1,
        0,
        0,
        1
      );
      const tomorrowSchedule = hasCoords
        ? calculateSolarSchedule(tomorrow, params.coords!.latitude, params.coords!.longitude)
        : calculateFallbackSchedule(tomorrow);
      nextTransitionMillis =
        nextTransitionFromSchedule(tomorrowSchedule, nowMillis) ?? tomorrow.getTime();
    }
  }

  return {
    preference: params.preference,
    isNightMode,
    basis,
    hasLocationPermission: params.permissionStatus === 'granted',
    hasLocationCoordinates: hasCoords,
    localDate: schedule.localDate,
    zoneId: schedule.zoneId,
    sunriseMillis: schedule.sunriseMillis,
    sunsetMillis: schedule.sunsetMillis,
    sunriseFormatted: formatTime(schedule.sunriseMillis),
    sunsetFormatted: formatTime(schedule.sunsetMillis),
    solarStatus: schedule.status,
    nextTransitionMillis,
    isUsingFallbackSchedule:
      basis === 'FALLBACK_NO_PERMISSION' || basis === 'FALLBACK_NO_LOCATION'
  };
}
