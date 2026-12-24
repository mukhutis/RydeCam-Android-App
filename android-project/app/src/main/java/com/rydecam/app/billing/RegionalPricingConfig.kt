package com.rydecam.app.billing

import android.content.Context
import android.util.Log
import com.android.billingclient.api.ProductDetails
import com.rydecam.app.R
import org.json.JSONObject
import java.text.NumberFormat
import java.util.Currency
import java.util.Locale
import kotlin.math.roundToInt
import kotlin.math.roundToLong

/**
 * Authority source that determined the active country code for subscription pricing display.
 *
 * Google Play billing country is always authoritative. GPS is strictly a secondary signal
 * and can never override a valid Google Play billing country.
 */
enum class CountryAuthority {
    GOOGLE_PLAY,
    GPS_FALLBACK,
    DEFAULT_US
}

/**
 * Single country pricing entry loaded from `res/raw/regional_pricing.json`.
 *
 * [annualPrice] and [monthlyPrice] are used directly as configured (manual edits are always
 * respected verbatim). [pppFactor] is optional reference metadata only and never modifies a
 * listed country's configured prices.
 */
data class CountryPriceConfig(
    val countryCode: String,
    val currencyCode: String,
    val currencySymbol: String,
    val annualPrice: Double,
    val monthlyPrice: Double,
    val pppFactor: Double? = null,
    val fractionDigits: Int = 0,
    val isFailsafe: Boolean = false
)

private data class FallbackPolicy(
    val defaultPppFactor: Double = 0.75,
    val minPppFactor: Double = 0.35,
    val maxPppFactor: Double = 1.05,
    val annualDiscountFactor: Double = 20.0 / 24.0,
    val usdExchangeRates: Map<String, Double> = emptyMap()
)

/**
 * Effective localized pricing exposed to the subscription UI.
 *
 * When Google Play returns ProductDetails pricing phases, Play's exact `formattedPrice` and
 * `priceAmountMicros` are always used so displayed prices match the Play checkout sheet.
 */
data class ResolvedPricing(
    val countryCode: String,
    val countryAuthority: CountryAuthority,
    val playCountryCode: String? = null,
    val gpsCountryCode: String? = null,
    val hasCountryMismatch: Boolean = false,
    val currencyCode: String,
    val annualFormatted: String,
    val monthlyFormatted: String,
    val annualMonthlyEquivalentFormatted: String,
    val savingsPercent: Int,
    val isAnnualFromGooglePlay: Boolean = false,
    val isMonthlyFromGooglePlay: Boolean = false,
    val pppConfig: CountryPriceConfig
) {
    val isFromGooglePlay: Boolean
        get() = isAnnualFromGooglePlay && isMonthlyFromGooglePlay
}

private data class PlayRecurringPrice(
    val formattedPrice: String,
    val priceAmountMicros: Long,
    val currencyCode: String
)

/**
 * Loads regional moderated-PPP pricing definitions strictly from the Android raw resource
 * `res/raw/regional_pricing.json` so prices can be updated or extended without modifying code.
 *
 * Compatible with Android minSdk 24 through targetSdk 36.
 */
class RegionalPricingRepository(private val context: Context) {

    private val tag = "RydeCamPricing"

    @Volatile
    private var loaded: Boolean = false
    private var referenceMarket: String = "US"
    private var baseAnnualPrice: Long = 20L
    private var baseMonthlyPrice: Long = 2L
    private var fallbackPolicy: FallbackPolicy = FallbackPolicy()
    private var countryMap: Map<String, CountryPriceConfig> = emptyMap()

    // Emergency structural fallback only if the resource stream cannot be read at runtime
    private val structuralFallback = CountryPriceConfig(
        countryCode = "US",
        currencyCode = "USD",
        currencySymbol = "$",
        annualPrice = 20.0,
        monthlyPrice = 2.0,
        pppFactor = 1.0,
        fractionDigits = 0
    )

    private fun ensureLoaded() {
        if (loaded) return
        synchronized(this) {
            if (loaded) return
            try {
                val jsonText = context.resources.openRawResource(R.raw.regional_pricing)
                    .bufferedReader(Charsets.UTF_8)
                    .use { it.readText() }

                val root = JSONObject(jsonText)
                referenceMarket = root.optString("referenceMarket", "US").uppercase(Locale.US)
                baseAnnualPrice = root.optLong("baseAnnualPrice", 20L).coerceAtLeast(1L)
                baseMonthlyPrice = root.optLong("baseMonthlyPrice", 2L).coerceAtLeast(1L)

                val policyObj = root.optJSONObject("fallbackPolicy")
                if (policyObj != null) {
                    val minFactor = policyObj.optDouble("minPppFactor", 0.35).coerceIn(0.1, 1.0)
                    val maxFactor = policyObj.optDouble("maxPppFactor", 1.05).coerceAtLeast(minFactor)
                    val defaultFactor = policyObj.optDouble("defaultPppFactor", 0.75)
                        .coerceIn(minFactor, maxFactor)
                    val discountFactor = policyObj.optDouble("annualDiscountFactor", 20.0 / 24.0)
                        .coerceIn(0.5, 0.99)
                    val parsedRates = mutableMapOf<String, Double>()
                    val ratesObj = policyObj.optJSONObject("usdExchangeRates")
                    if (ratesObj != null) {
                        val rateKeys = ratesObj.keys()
                        while (rateKeys.hasNext()) {
                            val curr = rateKeys.next().uppercase(Locale.US)
                            val rate = ratesObj.optDouble(curr, 0.0)
                            if (rate > 0.0 && rate.isFinite()) {
                                parsedRates[curr] = rate
                            }
                        }
                    }
                    fallbackPolicy = FallbackPolicy(
                        defaultPppFactor = defaultFactor,
                        minPppFactor = minFactor,
                        maxPppFactor = maxFactor,
                        annualDiscountFactor = discountFactor,
                        usdExchangeRates = parsedRates
                    )
                }

                val countriesObj = root.optJSONObject("countries")
                val parsed = mutableMapOf<String, CountryPriceConfig>()
                if (countriesObj != null) {
                    val keys = countriesObj.keys()
                    while (keys.hasNext()) {
                        val rawKey = keys.next()
                        val code = rawKey.uppercase(Locale.US)
                        val item = countriesObj.optJSONObject(rawKey) ?: continue
                        val currencyCode = item.optString("currencyCode", "USD").uppercase(Locale.US)
                        val symbol = item.optString("currencySymbol", "$")
                        val annual = item.optDouble("annualPrice", 0.0)
                        val monthly = item.optDouble("monthlyPrice", 0.0)
                        // pppFactor is optional reference metadata only; never applied to listed prices
                        val factor = if (item.has("pppFactor") && !item.isNull("pppFactor")) {
                            item.optDouble("pppFactor").takeIf { it.isFinite() }
                        } else {
                            null
                        }
                        val fractionDigits = item.optInt("fractionDigits", 0).coerceIn(0, 3)
                        if (annual > 0.0 && annual.isFinite() && monthly > 0.0 && monthly.isFinite()) {
                            parsed[code] = CountryPriceConfig(
                                countryCode = code,
                                currencyCode = currencyCode,
                                currencySymbol = symbol,
                                annualPrice = annual,
                                monthlyPrice = monthly,
                                pppFactor = factor,
                                fractionDigits = fractionDigits
                            )
                        }
                    }
                }
                countryMap = parsed
                Log.d(tag, "Loaded ${parsed.size} regional pricing configs (reference=$referenceMarket).")
            } catch (e: Exception) {
                Log.e(tag, "Failed to load res/raw/regional_pricing.json", e)
            } finally {
                loaded = true
            }
        }
    }

    fun getReferenceMarket(): String {
        ensureLoaded()
        return referenceMarket
    }

    fun getCountryConfig(countryCode: String?): CountryPriceConfig {
        ensureLoaded()
        val normalized = normalizeCountryCode(countryCode)
        if (normalized != null) {
            // Direct match in regional_pricing.json always wins; failsafe is skipped
            countryMap[normalized]?.let { return it }
            // Failsafe: derive a consistent moderated-PPP local price for unlisted countries
            return buildFailsafeConfig(normalized)
        }
        return countryMap[referenceMarket] ?: structuralFallback
    }

    /**
     * Builds a consistent moderated-PPP fallback price when an ISO country code is absent from
     * `res/raw/regional_pricing.json`:
     * 1. Same-currency match: uses the median configured entry for that ISO 4217 currency
     *    (e.g., unlisted Eurozone markets such as SK/SI/EE/LV/LT/HR/LU reuse configured EUR tiers).
     * 2. Exchange-rate PPP match: applies `fallbackPolicy.defaultPppFactor` (clamped to
     *    `minPppFactor..maxPppFactor`), rounds to attractive whole numbers, and keeps annual
     *    savings aligned with `fallbackPolicy.annualDiscountFactor` (~17% off vs 12× monthly).
     * 3. Reference market fallback: returns US base pricing when the region/currency is unknown.
     */
    private fun buildFailsafeConfig(countryCode: String): CountryPriceConfig {
        val currency = resolveCurrencyForCountry(countryCode)
        val currencyCode = currency?.currencyCode?.uppercase(Locale.US)

        if (currencyCode != null) {
            // Step 1: Reuse median pricing from existing countries sharing this currency
            val sameCurrencyEntries = countryMap.values.filter { it.currencyCode == currencyCode }
            if (sameCurrencyEntries.isNotEmpty()) {
                val sortedAnnual = sameCurrencyEntries.map { it.annualPrice }.sorted()
                val sortedMonthly = sameCurrencyEntries.map { it.monthlyPrice }.sorted()
                val sortedPpp = sameCurrencyEntries.mapNotNull { it.pppFactor }.sorted()
                val mid = sameCurrencyEntries.size / 2
                val derived = CountryPriceConfig(
                    countryCode = countryCode,
                    currencyCode = currencyCode,
                    currencySymbol = sameCurrencyEntries.first().currencySymbol,
                    annualPrice = sortedAnnual[mid],
                    monthlyPrice = sortedMonthly[mid],
                    pppFactor = if (sortedPpp.isNotEmpty()) sortedPpp[sortedPpp.size / 2] else null,
                    fractionDigits = sameCurrencyEntries.first().fractionDigits,
                    isFailsafe = true
                )
                Log.i(tag, "Failsafe (same-currency $currencyCode) for unlisted country $countryCode: ${derived.annualPrice}/${derived.monthlyPrice}")
                return derived
            }

            // Step 2: Calculate moderated PPP price from fallbackPolicy exchange rate
            val fxRate = fallbackPolicy.usdExchangeRates[currencyCode]
            if (fxRate != null && fxRate > 0.0) {
                val factor = fallbackPolicy.defaultPppFactor
                    .coerceIn(fallbackPolicy.minPppFactor, fallbackPolicy.maxPppFactor)
                val monthly = roundToAttractiveWholePrice(baseMonthlyPrice * factor * fxRate)
                var annual = roundToAttractiveWholePrice(
                    monthly * 12.0 * fallbackPolicy.annualDiscountFactor
                )
                if (annual >= monthly * 12L) {
                    annual = (monthly * 12.0 * fallbackPolicy.annualDiscountFactor)
                        .roundToLong()
                        .coerceAtLeast(1L)
                }
                val symbol = resolveCurrencySymbol(currency, currencyCode)
                val derived = CountryPriceConfig(
                    countryCode = countryCode,
                    currencyCode = currencyCode,
                    currencySymbol = symbol,
                    annualPrice = annual.toDouble(),
                    monthlyPrice = monthly.toDouble(),
                    pppFactor = factor,
                    fractionDigits = 0,
                    isFailsafe = true
                )
                Log.i(tag, "Failsafe (moderated PPP $currencyCode, factor=$factor) for unlisted country $countryCode: ${derived.annualPrice}/${derived.monthlyPrice}")
                return derived
            }
        }

        // Step 3: Unknown region or unsupported currency -> reference US base pricing
        val ref = countryMap[referenceMarket] ?: structuralFallback
        Log.i(tag, "Failsafe (reference $referenceMarket) for unlisted country $countryCode: ${ref.annualPrice}/${ref.monthlyPrice}")
        return ref.copy(countryCode = countryCode, isFailsafe = true)
    }

    private fun resolveCurrencyForCountry(countryCode: String): Currency? {
        return try {
            val regionLocale = Locale.Builder().setRegion(countryCode).build()
            Currency.getInstance(regionLocale)
        } catch (_: Exception) {
            null
        }
    }

    private fun resolveCurrencySymbol(currency: Currency, currencyCode: String): String {
        val rawSymbol = try {
            currency.getSymbol(Locale.US)
        } catch (_: Exception) {
            currencyCode
        }
        return if (rawSymbol.equals(currencyCode, ignoreCase = true)) {
            "$currencyCode "
        } else {
            rawSymbol
        }
    }

    /**
     * Rounds computed regional prices to attractive whole-number amounts consistent with the
     * hand-tuned entries in `res/raw/regional_pricing.json`.
     */
    internal fun roundToAttractiveWholePrice(rawAmount: Double): Long {
        if (!rawAmount.isFinite() || rawAmount <= 1.5) return 1L
        return when {
            rawAmount < 25.0 -> rawAmount.roundToLong().coerceAtLeast(1L)
            rawAmount < 100.0 -> ((rawAmount / 10.0).roundToLong() * 10L - 1L).coerceAtLeast(19L)
            rawAmount < 500.0 -> ((rawAmount / 50.0).roundToLong() * 50L - 1L).coerceAtLeast(99L)
            rawAmount < 1000.0 -> ((rawAmount / 100.0).roundToLong() * 100L - 10L).coerceAtLeast(490L)
            rawAmount < 5000.0 -> ((rawAmount / 100.0).roundToLong() * 100L).coerceAtLeast(1000L)
            rawAmount < 20000.0 -> ((rawAmount / 500.0).roundToLong() * 500L).coerceAtLeast(5000L)
            else -> ((rawAmount / 1000.0).roundToLong() * 1000L).coerceAtLeast(20000L)
        }
    }

    /**
     * Resolves the authoritative country and final display prices.
     *
     * Priority:
     * 1. Google Play billing country (always authoritative when available; GPS never overrides it).
     * 2. GPS country code (secondary fallback only when Google Play billing country is unavailable).
     * 3. Reference market ("US").
     *
     * Price value priority:
     * - Exact localized recurring base-plan price returned by Google Play ProductDetails.
     * - Moderated PPP whole-number price from `res/raw/regional_pricing.json` when Play details
     *   have not loaded yet.
     */
    fun resolvePricing(
        playCountryCode: String?,
        gpsCountryCode: String?,
        availableProducts: List<ProductDetails>
    ): ResolvedPricing {
        ensureLoaded()

        val normalizedPlay = normalizeCountryCode(playCountryCode)
        val normalizedGps = normalizeCountryCode(gpsCountryCode)

        val (effectiveCountry, authority) = when {
            normalizedPlay != null -> normalizedPlay to CountryAuthority.GOOGLE_PLAY
            normalizedGps != null -> normalizedGps to CountryAuthority.GPS_FALLBACK
            else -> referenceMarket to CountryAuthority.DEFAULT_US
        }

        val hasMismatch = normalizedPlay != null &&
            normalizedGps != null &&
            normalizedPlay != normalizedGps

        val config = getCountryConfig(effectiveCountry)

        val annualProduct = availableProducts.firstOrNull {
            it.productId == BillingConstants.PRODUCT_PRO_ANNUAL
        }
        val monthlyProduct = availableProducts.firstOrNull {
            it.productId == BillingConstants.PRODUCT_PRO_MONTHLY
        }

        val playAnnual = extractRecurringPrice(annualProduct)
        val playMonthly = extractRecurringPrice(monthlyProduct)

        val annualFormatted = playAnnual?.formattedPrice ?: formatConfiguredPrice(config.annualPrice, config)
        val monthlyFormatted = playMonthly?.formattedPrice ?: formatConfiguredPrice(config.monthlyPrice, config)

        val effectiveCurrency = playAnnual?.currencyCode
            ?: playMonthly?.currencyCode
            ?: config.currencyCode

        val annualMonthlyEquivalentFormatted = if (playAnnual != null) {
            formatCurrencyAmount(
                amount = (playAnnual.priceAmountMicros / 1_000_000.0) / 12.0,
                currencyCode = playAnnual.currencyCode,
                fallbackSymbol = config.currencySymbol
            )
        } else {
            formatMonthlyEquivalentFromConfig(config)
        }

        val savingsPercent = if (playAnnual != null && playMonthly != null && playMonthly.priceAmountMicros > 0L) {
            val yearlyFromMonthly = playMonthly.priceAmountMicros * 12.0
            (((yearlyFromMonthly - playAnnual.priceAmountMicros) / yearlyFromMonthly) * 100.0)
                .roundToInt()
                .coerceIn(0, 99)
        } else if (config.monthlyPrice > 0.0) {
            val yearlyFromMonthly = config.monthlyPrice * 12.0
            (((yearlyFromMonthly - config.annualPrice) / yearlyFromMonthly) * 100.0)
                .roundToInt()
                .coerceIn(0, 99)
        } else {
            0
        }

        return ResolvedPricing(
            countryCode = effectiveCountry,
            countryAuthority = authority,
            playCountryCode = normalizedPlay,
            gpsCountryCode = normalizedGps,
            hasCountryMismatch = hasMismatch,
            currencyCode = effectiveCurrency,
            annualFormatted = annualFormatted,
            monthlyFormatted = monthlyFormatted,
            annualMonthlyEquivalentFormatted = annualMonthlyEquivalentFormatted,
            savingsPercent = savingsPercent,
            isAnnualFromGooglePlay = playAnnual != null,
            isMonthlyFromGooglePlay = playMonthly != null,
            pppConfig = config
        )
    }

    private fun extractRecurringPrice(productDetails: ProductDetails?): PlayRecurringPrice? {
        if (productDetails == null) return null
        val offers = productDetails.subscriptionOfferDetails ?: return null
        // Pick the base plan / ongoing recurring phase (last phase avoids introductory/free-trial $0 phases)
        val recurringPhase = offers.firstOrNull { !it.basePlanId.isNullOrBlank() }
            ?.pricingPhases
            ?.pricingPhaseList
            ?.lastOrNull()
            ?: offers.firstOrNull()
                ?.pricingPhases
                ?.pricingPhaseList
                ?.lastOrNull()
            ?: return null

        val formatted = recurringPhase.formattedPrice
        if (formatted.isBlank()) return null

        return PlayRecurringPrice(
            formattedPrice = formatted,
            priceAmountMicros = recurringPhase.priceAmountMicros,
            currencyCode = recurringPhase.priceCurrencyCode
        )
    }

    private fun formatConfiguredPrice(amount: Double, config: CountryPriceConfig): String {
        val isWhole = kotlin.math.abs(amount - amount.roundToLong().toDouble()) < 0.0001
        return if (isWhole && config.fractionDigits == 0) {
            val intFormat = NumberFormat.getIntegerInstance(Locale.US).apply {
                isGroupingUsed = true
            }
            "${config.currencySymbol}${intFormat.format(amount.roundToLong())}"
        } else {
            val digits = if (config.fractionDigits > 0) config.fractionDigits else 2
            val decimalFormat = NumberFormat.getNumberInstance(Locale.US).apply {
                isGroupingUsed = true
                minimumFractionDigits = digits
                maximumFractionDigits = digits
            }
            "${config.currencySymbol}${decimalFormat.format(amount)}"
        }
    }

    private fun formatMonthlyEquivalentFromConfig(config: CountryPriceConfig): String {
        val monthlyAmount = config.annualPrice / 12.0
        return formatCurrencyAmount(
            amount = monthlyAmount,
            currencyCode = config.currencyCode,
            fallbackSymbol = config.currencySymbol
        )
    }

    private fun formatCurrencyAmount(
        amount: Double,
        currencyCode: String,
        fallbackSymbol: String
    ): String {
        return try {
            val currency = Currency.getInstance(currencyCode.uppercase(Locale.US))
            val formatter = NumberFormat.getCurrencyInstance(Locale.getDefault()).apply {
                this.currency = currency
                val defaultDigits = currency.defaultFractionDigits.coerceAtLeast(0)
                maximumFractionDigits = if (amount >= 100.0 || defaultDigits == 0) 0 else 2
                minimumFractionDigits = if (maximumFractionDigits == 0) 0 else 2
            }
            formatter.format(amount)
        } catch (_: Exception) {
            val formatted = if (amount >= 100.0) {
                NumberFormat.getIntegerInstance(Locale.US).format(amount.roundToInt())
            } else {
                String.format(Locale.US, "%.2f", amount)
            }
            "$fallbackSymbol$formatted"
        }
    }

    private fun normalizeCountryCode(raw: String?): String? {
        val cleaned = raw?.trim()?.uppercase(Locale.US) ?: return null
        return if (cleaned.length == 2 && cleaned.all { it in 'A'..'Z' }) cleaned else null
    }
}
