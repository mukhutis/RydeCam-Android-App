package com.rydecam.app.i18n

import android.app.LocaleManager
import android.content.Context
import android.content.res.Configuration
import android.os.Build
import android.os.LocaleList
import android.telephony.TelephonyManager
import java.util.Locale
import java.util.TimeZone

/**
 * Resolves the active Android resource locale from device region/location signals.
 *
 * Resource fallback remains strictly driven by Android's `res/values/strings.xml`
 * (authoritative `en` default) and `res/values-en-rAU/strings.xml` overrides.
 * Defaults to `"en"` whenever Australia is not detected.
 */
object LocaleHelper {

    const val DEFAULT_LOCALE_TAG = "en"
    const val AUSTRALIA_LOCALE_TAG = "en-AU"

    private const val PREFS_NAME = "rydecam_locale_prefs"
    private const val KEY_CACHED_GPS_COUNTRY = "cached_gps_country"
    private const val COUNTRY_AUSTRALIA = "AU"
    private val EXTRA_AUSTRALIA_TIMEZONES = setOf("Antarctica/Macquarie")

    /**
     * Returns true when the user explicitly chose a per-app language in
     * Android 13+ system settings (so automatic region switching must yield).
     */
    fun hasExplicitPerAppLocale(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return false
        return try {
            val localeManager = context.getSystemService(LocaleManager::class.java)
            localeManager != null && !localeManager.applicationLocales.isEmpty
        } catch (_: Throwable) {
            false
        }
    }

    /**
     * Persists the latest GPS-derived ISO 3166-1 alpha-2 country code.
     * Returns true if the stored code changed.
     */
    fun cacheGpsCountryCode(context: Context, countryCode: String?): Boolean {
        val normalized = countryCode
            ?.trim()
            ?.uppercase(Locale.US)
            ?.takeIf { it.length == 2 }
            ?: return false

        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val previous = prefs.getString(KEY_CACHED_GPS_COUNTRY, null)
        if (previous == normalized) return false
        prefs.edit().putString(KEY_CACHED_GPS_COUNTRY, normalized).apply()
        return true
    }

    /**
     * Reads the cached GPS country code, if available.
     */
    fun getCachedGpsCountryCode(context: Context): String? {
        return try {
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .getString(KEY_CACHED_GPS_COUNTRY, null)
                ?.trim()
                ?.uppercase(Locale.US)
                ?.takeIf { it.length == 2 }
        } catch (_: Throwable) {
            null
        }
    }

    /**
     * Detects the supported locale tag (`"en-AU"` or default `"en"`) from:
     * 1. Device system locale country
     * 2. GPS-derived country code (parameter or cached value)
     * 3. Telephony network / SIM ISO country (no runtime permission required)
     * 4. Default device timezone (`Australia/`* or `Antarctica/Macquarie`)
     */
    fun detectSupportedLocaleTag(
        context: Context,
        gpsCountryOverride: String? = null
    ): String {
        val systemCountry = try {
            val locales = context.resources.configuration.locales
            if (!locales.isEmpty) {
                locales[0].country
            } else {
                Locale.getDefault().country
            }
        } catch (_: Throwable) {
            Locale.getDefault().country
        }
        if (isAustraliaCountry(systemCountry)) {
            return AUSTRALIA_LOCALE_TAG
        }

        val gpsCountry = gpsCountryOverride ?: getCachedGpsCountryCode(context)
        if (isAustraliaCountry(gpsCountry)) {
            return AUSTRALIA_LOCALE_TAG
        }

        val telephonyCountry = getTelephonyCountryIso(context)
        if (isAustraliaCountry(telephonyCountry)) {
            return AUSTRALIA_LOCALE_TAG
        }

        val tzId = TimeZone.getDefault().id
        if (isAustraliaTimezone(tzId)) {
            return AUSTRALIA_LOCALE_TAG
        }

        return DEFAULT_LOCALE_TAG
    }

    /**
     * Wraps [base] in a ConfigurationContext using the detected supported locale,
     * unless the user has explicitly selected a per-app language on Android 13+.
     */
    fun wrapContext(base: Context): Context {
        if (hasExplicitPerAppLocale(base)) {
            return base
        }
        val tag = detectSupportedLocaleTag(base)
        return applyLocaleTag(base, tag)
    }

    private fun applyLocaleTag(base: Context, localeTag: String): Context {
        val locale = Locale.forLanguageTag(localeTag)
        val config = Configuration(base.resources.configuration)
        config.setLocale(locale)
        config.setLocales(LocaleList(locale))
        config.setLayoutDirection(locale)
        return base.createConfigurationContext(config)
    }

    private fun isAustraliaCountry(code: String?): Boolean {
        return code?.trim()?.equals(COUNTRY_AUSTRALIA, ignoreCase = true) == true
    }

    private fun isAustraliaTimezone(timeZoneId: String?): Boolean {
        if (timeZoneId.isNullOrBlank()) return false
        return timeZoneId.startsWith("Australia/") || timeZoneId in EXTRA_AUSTRALIA_TIMEZONES
    }

    private fun getTelephonyCountryIso(context: Context): String? {
        return try {
            val tm = context.getSystemService(Context.TELEPHONY_SERVICE) as? TelephonyManager
                ?: return null
            tm.networkCountryIso?.takeIf { it.isNotBlank() }
                ?: tm.simCountryIso?.takeIf { it.isNotBlank() }
        } catch (_: Throwable) {
            null
        }
    }
}
