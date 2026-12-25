import { en, TranslationDictionary } from './en';

/**
 * Australian English (en-AU) overrides for the RydeCam web companion app.
 *
 * Inherits all unchanged strings directly from `en.ts` so `en.ts` remains the
 * single structural baseline. Keep `{token}` placeholders identical to `en.ts`.
 */
export const enAU: TranslationDictionary = {
  ...en,

  common: {
    ...en.common,
    kmh: 'km/h',
    kmhUpper: 'KM/H'
  },

  hud: {
    ...en.hud,
    // {unit}: current active speed unit label ("km/h" or "m/hr")
    toggleSpeedUnitTitle: 'Click to switch between km/h and m/hr (Currently {unit})',
    unitButtonTitle: 'Toggle between km/h and m/hr'
  },

  settings: {
    ...en.settings,
    res4kDesc: 'Crisp number-plate detail; queries device camera HAL for hardware encoder support.',
    trafficLeftDesc: 'Keep Left · Signs on Left (AU, UK, JP, IN)'
  },

  paywall: {
    ...en.paywall,
    feature4kDesc: 'High-bitrate sensor resolution for crisp number-plate readability.',
    // Matches AU entry in regional_pricing.json (AUD / A$20 annual, A$2 monthly)
    annualPrice: 'A$20',
    annualSub: 'A$1.67/mo • auto-renews yearly',
    monthlyPrice: 'A$2',
    autoRenewNotice: 'Renewed automatically until cancelled in Google Play Store.',
    annualPriceTag: 'A$20/YEAR',
    monthlyPriceTag: 'A$2/MONTH'
  },

  about: {
    ...en.about,
    privacyPolicyUrl: '/legal/privacy-policy.en-AU.html',
    privacyPolicySubtitle: 'Bundled offline document · English (Australia)',
    openSourceLicences: 'Open-source Licences',
    licencesTitle: 'OPEN-SOURCE LICENCES',
    licenceNames: {
      ...en.about.licenceNames,
      mit: 'MIT Licence',
      isc: 'ISC Licence',
      apache2: 'Apache Licence 2.0'
    }
  }
};
