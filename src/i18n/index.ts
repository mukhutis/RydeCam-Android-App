import { en, TranslationDictionary } from './en';
import { enAU } from './en-AU';

export const translations = {
  en,
  'en-AU': enAU
} as const satisfies Record<string, TranslationDictionary>;

export type SupportedLocale = keyof typeof translations;

export const DEFAULT_LOCALE: SupportedLocale = 'en';

const AUSTRALIA_TIMEZONES = new Set<string>(['Antarctica/Macquarie']);

function isAustralianLocaleTag(tag: string | undefined | null): boolean {
  if (!tag) return false;
  const normalized = tag.trim().toLowerCase().replace(/_/g, '-');
  return normalized === 'en-au' || normalized.endsWith('-au') || normalized.includes('-au-');
}

function isAustralianTimezone(timeZone: string | undefined | null): boolean {
  if (!timeZone) return false;
  return timeZone.startsWith('Australia/') || AUSTRALIA_TIMEZONES.has(timeZone);
}

/**
 * Rough geographic bounding box covering mainland Australia, Tasmania,
 * and coastal islands (excludes New Zealand, PNG, and Indonesia).
 */
export function isCoordinatesInAustralia(latitude: number, longitude: number): boolean {
  if (!Number.isFinite(latitude) || !Number.isFinite(longitude)) return false;
  return latitude >= -44.0 && latitude <= -10.5 && longitude >= 112.9 && longitude <= 154.0;
}

/**
 * Detects the best supported locale from browser language preferences and timezone.
 * Defaults strictly to `'en'` when no supported regional locale is matched.
 */
export function detectLocaleFromBrowser(): SupportedLocale {
  if (typeof navigator !== 'undefined') {
    const candidates = [
      ...(Array.isArray(navigator.languages) ? navigator.languages : []),
      navigator.language
    ];
    if (candidates.some(isAustralianLocaleTag)) {
      return 'en-AU';
    }
  }

  try {
    const timeZone = Intl.DateTimeFormat().resolvedOptions().timeZone;
    if (isAustralianTimezone(timeZone)) {
      return 'en-AU';
    }
  } catch {
    // Ignore Intl lookup failures and fall back to default locale.
  }

  return DEFAULT_LOCALE;
}

/**
 * Detects a supported regional locale from GPS coordinates, falling back to `null`
 * when coordinates do not specifically map to a non-default locale.
 */
export function detectLocaleFromCoordinates(
  latitude: number,
  longitude: number
): SupportedLocale | null {
  if (isCoordinatesInAustralia(latitude, longitude)) {
    return 'en-AU';
  }
  return null;
}

let activeLocale: SupportedLocale = detectLocaleFromBrowser();

/**
 * Live ESM binding holding the active locale's translation catalog.
 * Updated whenever `setActiveLocale()` is called.
 */
export let strings: TranslationDictionary = translations[activeLocale];

export function getActiveLocale(): SupportedLocale {
  return activeLocale;
}

export function setActiveLocale(locale: SupportedLocale): SupportedLocale {
  const resolved: SupportedLocale = Object.prototype.hasOwnProperty.call(translations, locale)
    ? locale
    : DEFAULT_LOCALE;
  activeLocale = resolved;
  strings = translations[resolved];
  return resolved;
}

/**
 * Replaces `{key}` placeholders in an i18n template string.
 */
export function formatText(
  template: string,
  params: Record<string, string | number>
): string {
  return template.replace(/\{(\w+)\}/g, (_, key: string) =>
    Object.prototype.hasOwnProperty.call(params, key) ? String(params[key]) : `{${key}}`
  );
}
