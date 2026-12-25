package com.rydecam.app.billing

data class PremiumEntitlements(
    val isProUnlocked: Boolean = false,
    /** Unlocks both 32 GB and 64 GB storage quotas. */
    val canUseExtendedQuota: Boolean = false,
    val canUse4kResolution: Boolean = false,
    val activeSubscriptionId: String? = null,
    val isVerifying: Boolean = false,
    val errorMessage: String? = null
)

object BillingConstants {
    // Both products are auto-renewing subscriptions (US reference pricing)
    const val PRODUCT_PRO_MONTHLY = "rydecam_pro_monthly" // $2 / mo auto-renewing
    const val PRODUCT_PRO_ANNUAL = "rydecam_pro_annual"   // $20 / yr auto-renewing (save 17%)
}
