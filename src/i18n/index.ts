import { en, TranslationDictionary } from './en';

export const translations = {
  en
} as const;

export type SupportedLocale = keyof typeof translations;

const DEFAULT_LOCALE: SupportedLocale = 'en';

export const strings: TranslationDictionary = translations[DEFAULT_LOCALE];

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
