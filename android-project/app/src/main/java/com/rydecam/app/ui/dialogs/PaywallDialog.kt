package com.rydecam.app.ui.dialogs

import android.app.Activity
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.CameraFront
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Hd
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.SdCard
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rydecam.app.R
import com.rydecam.app.RydeCamApplication
import com.rydecam.app.billing.BillingConstants
import com.rydecam.app.billing.ResolvedPricing
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

// Colors matched to the Node/Web PaywallModal & Android SettingsScreen Tailwind palette
private val PaywallPanelBg = Color(0xFF171717) // neutral-900
private val PaywallHeaderBg = Color(0xB30A0A0A) // neutral-950/70
private val PaywallCardBg = Color(0xFF0A0A0A) // neutral-950
private val PaywallCardSoftBg = Color(0xCC0A0A0A) // neutral-950/80
private val PaywallNeutralBorder = Color(0xFF262626) // neutral-800
private val PaywallNeutralButtonBg = Color(0xFF262626) // neutral-800
private val PaywallNeutralText = Color(0xFFD4D4D4) // neutral-300
private val PaywallNeutralMuted = Color(0xFFA3A3A3) // neutral-400

private val PaywallAmber500 = Color(0xFFF59E0B)
private val PaywallAmber400 = Color(0xFFFBBF24)
private val PaywallAmber300 = Color(0xFFFCD34D)
private val PaywallAmberBorder = Color(0x66F59E0B) // amber-500/40
private val PaywallAmberSelectedBg = Color(0x80451A03) // amber-950/50

private val PaywallCyan300 = Color(0xFF67E8F9)
private val PaywallCyan400 = Color(0xFF22D3EE)
private val PaywallCyan700Border = Color(0x990E7490) // cyan-700/60
private val PaywallCyan950 = Color(0xCC083344) // cyan-950/80

private val PaywallEmerald300 = Color(0xFF6EE7B7)
private val PaywallEmerald950 = Color(0x99022C22)
private val PaywallEmeraldBorder = Color(0x99059669)

@Composable
fun PaywallDialog(
    activity: Activity,
    onDismiss: () -> Unit
) {
    val app = RydeCamApplication.instance
    val billingRepo = app.billingRepository
    val entitlements by billingRepo.entitlements.collectAsState()
    val availableProducts by billingRepo.availableProducts.collectAsState()
    val resolvedPricing by billingRepo.resolvedPricing.collectAsState()
    val scope = rememberCoroutineScope()

    var selectedPlan by remember { mutableStateOf("ANNUAL") }
    var statusMessage by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(statusMessage) {
        if (statusMessage != null) {
            delay(3000L)
            statusMessage = null
        }
    }

    // Intercept system back button so back dismisses the paywall overlay first
    BackHandler(onBack = onDismiss)

    val onStartSubscription: () -> Unit = {
        val product = availableProducts.firstOrNull {
            if (selectedPlan == "ANNUAL") it.productId == BillingConstants.PRODUCT_PRO_ANNUAL
            else it.productId == BillingConstants.PRODUCT_PRO_MONTHLY
        }
        if (product != null) {
            billingRepo.launchBillingFlow(activity, product)
        } else {
            billingRepo.setSandboxProUnlocked(true)
            scope.launch { app.preferencesRepository.updatePremiumPurchased(true) }
            onDismiss()
        }
    }

    val onRestorePurchases: () -> Unit = {
        billingRepo.refreshEntitlements()
        statusMessage = activity.getString(R.string.paywall_status_restored)
    }

    val onToggleTestPro: () -> Unit = {
        val newState = !entitlements.isProUnlocked
        billingRepo.setSandboxProUnlocked(newState)
        scope.launch { app.preferencesRepository.updatePremiumPurchased(newState) }
        statusMessage = activity.getString(
            if (newState) R.string.paywall_status_test_unlocked else R.string.paywall_status_test_disabled
        )
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.90f))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onDismiss
            )
            .safeDrawingPadding()
            .padding(horizontal = 12.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center
    ) {
        val containerMaxWidth = maxWidth
        val containerMaxHeight = maxHeight
        val isWideScreen = containerMaxWidth >= 560.dp
        val panelMaxWidth = if (isWideScreen) 768.dp else 460.dp

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = panelMaxWidth)
                .heightIn(max = containerMaxHeight)
                .clip(RoundedCornerShape(16.dp))
                .background(PaywallPanelBg)
                .border(1.dp, PaywallAmberBorder, RoundedCornerShape(16.dp))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {}
                )
        ) {
            // Golden top accent stripe
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(3.dp)
                    .background(
                        Brush.horizontalGradient(
                            colors = listOf(PaywallAmber500, PaywallAmber300, PaywallAmber500)
                        )
                    )
            )

            // Pinned Header (stays visible while content scrolls in portrait or landscape)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(PaywallHeaderBg)
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Box(modifier = Modifier.size(44.dp)) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(RoundedCornerShape(11.dp))
                                .background(Color.Black)
                                .border(1.dp, PaywallAmber500.copy(alpha = 0.65f), RoundedCornerShape(11.dp)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.CameraAlt,
                                contentDescription = stringResource(R.string.paywall_icon_desc),
                                tint = PaywallAmber400,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                        Box(
                            modifier = Modifier
                                .size(18.dp)
                                .align(Alignment.BottomEnd)
                                .offset(x = 3.dp, y = 3.dp)
                                .clip(CircleShape)
                                .background(PaywallAmber500)
                                .border(1.5.dp, PaywallHeaderBg, CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Star,
                                contentDescription = null,
                                tint = Color.Black,
                                modifier = Modifier.size(11.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.width(12.dp))

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.paywall_title),
                            color = Color.White,
                            fontWeight = FontWeight.Black,
                            fontSize = 17.sp,
                            letterSpacing = 0.8.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = stringResource(R.string.paywall_subtitle),
                            color = PaywallAmber300,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 11.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Spacer(modifier = Modifier.width(10.dp))

                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(PaywallNeutralButtonBg)
                        .clickable(onClick = onDismiss),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = stringResource(R.string.common_close),
                        tint = PaywallNeutralText,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            HorizontalDivider(color = PaywallNeutralBorder)

            // Scrollable, responsive body
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
            ) {
                val bodyWidth = maxWidth
                val useTwoColumns = bodyWidth >= 560.dp
                val horizontalPadding = if (useTwoColumns) 20.dp else 16.dp
                val verticalPadding = if (useTwoColumns) 16.dp else 16.dp

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = horizontalPadding, vertical = verticalPadding),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    if (useTwoColumns) {
                        // Landscape phones & tablets: side-by-side features and billing
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(20.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Text(
                                    text = stringResource(R.string.paywall_description),
                                    color = PaywallNeutralMuted,
                                    fontSize = 12.sp,
                                    lineHeight = 17.sp
                                )

                                ProFeaturesList()

                                if (entitlements.isProUnlocked) {
                                    ProActiveBadge()
                                }
                            }

                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                PlanSelectorSection(
                                    selectedPlan = selectedPlan,
                                    pricing = resolvedPricing,
                                    onSelectPlan = { selectedPlan = it },
                                    stackVertically = bodyWidth < 680.dp
                                )

                                AutoRenewNotice()

                                SubscribeCtaSection(
                                    isProUnlocked = entitlements.isProUnlocked,
                                    selectedPlan = selectedPlan,
                                    pricing = resolvedPricing,
                                    statusMessage = statusMessage,
                                    stackFooterVertically = bodyWidth < 640.dp,
                                    onStartSubscription = onStartSubscription,
                                    onRestorePurchases = onRestorePurchases,
                                    onToggleTestPro = onToggleTestPro
                                )
                            }
                        }
                    } else {
                        // Portrait phones: single-column flow matching web PaywallModal
                        if (entitlements.isProUnlocked) {
                            ProActiveBadge()
                        }

                        ProFeaturesList()

                        PlanSelectorSection(
                            selectedPlan = selectedPlan,
                            pricing = resolvedPricing,
                            onSelectPlan = { selectedPlan = it },
                            stackVertically = bodyWidth < 300.dp
                        )

                        AutoRenewNotice()

                        SubscribeCtaSection(
                            isProUnlocked = entitlements.isProUnlocked,
                            selectedPlan = selectedPlan,
                            pricing = resolvedPricing,
                            statusMessage = statusMessage,
                            stackFooterVertically = bodyWidth < 320.dp,
                            onStartSubscription = onStartSubscription,
                            onRestorePurchases = onRestorePurchases,
                            onToggleTestPro = onToggleTestPro
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ProActiveBadge() {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(PaywallEmerald950)
            .border(1.dp, PaywallEmeraldBorder, RoundedCornerShape(10.dp))
            .padding(horizontal = 12.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Icon(
            imageVector = Icons.Default.CheckCircle,
            contentDescription = null,
            tint = PaywallEmerald300,
            modifier = Modifier.size(16.dp)
        )
        Text(
            text = stringResource(R.string.paywall_active_badge),
            color = PaywallEmerald300,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            lineHeight = 15.sp
        )
    }
}

@Composable
private fun ProFeaturesList() {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        ProFeatureRow(
            icon = Icons.Default.SdCard,
            title = stringResource(R.string.paywall_feature_quota_title),
            desc = stringResource(R.string.paywall_feature_quota_desc)
        )
        ProFeatureRow(
            icon = Icons.Default.Hd,
            title = stringResource(R.string.paywall_feature_4k_title),
            desc = stringResource(R.string.paywall_feature_4k_desc)
        )
        ProFeatureRow(
            icon = Icons.Default.CameraFront,
            title = stringResource(R.string.paywall_feature_dual_title),
            desc = stringResource(R.string.paywall_feature_dual_desc)
        )
    }
}

@Composable
private fun PlanSelectorSection(
    selectedPlan: String,
    pricing: ResolvedPricing,
    onSelectPlan: (String) -> Unit,
    stackVertically: Boolean
) {
    val annualBadge = if (pricing.savingsPercent > 0) {
        stringResource(R.string.paywall_plan_save_badge, pricing.savingsPercent)
    } else {
        stringResource(R.string.paywall_plan_annual_badge)
    }
    val annualSubtitle = stringResource(R.string.paywall_plan_annual_subtitle, pricing.annualMonthlyEquivalentFormatted)
    val annualPeriod = stringResource(R.string.paywall_plan_annual_period)
    val monthlyBadge = stringResource(R.string.paywall_plan_monthly_badge)
    val monthlyPeriod = stringResource(R.string.paywall_plan_monthly_period)
    val monthlySubtitle = stringResource(R.string.paywall_plan_monthly_subtitle)

    if (stackVertically) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            PlanSelectorCard(
                badge = annualBadge,
                price = pricing.annualFormatted,
                period = annualPeriod,
                subtitle = annualSubtitle,
                isSelected = selectedPlan == "ANNUAL",
                isHighlightedBadge = true,
                modifier = Modifier.fillMaxWidth(),
                onClick = { onSelectPlan("ANNUAL") }
            )
            PlanSelectorCard(
                badge = monthlyBadge,
                price = pricing.monthlyFormatted,
                period = monthlyPeriod,
                subtitle = monthlySubtitle,
                isSelected = selectedPlan == "MONTHLY",
                isHighlightedBadge = false,
                modifier = Modifier.fillMaxWidth(),
                onClick = { onSelectPlan("MONTHLY") }
            )
        }
    } else {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            PlanSelectorCard(
                badge = annualBadge,
                price = pricing.annualFormatted,
                period = annualPeriod,
                subtitle = annualSubtitle,
                isSelected = selectedPlan == "ANNUAL",
                isHighlightedBadge = true,
                modifier = Modifier.weight(1f),
                onClick = { onSelectPlan("ANNUAL") }
            )
            PlanSelectorCard(
                badge = monthlyBadge,
                price = pricing.monthlyFormatted,
                period = monthlyPeriod,
                subtitle = monthlySubtitle,
                isSelected = selectedPlan == "MONTHLY",
                isHighlightedBadge = false,
                modifier = Modifier.weight(1f),
                onClick = { onSelectPlan("MONTHLY") }
            )
        }
    }
}

@Composable
private fun AutoRenewNotice() {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(PaywallCardSoftBg)
            .border(1.dp, PaywallNeutralBorder.copy(alpha = 0.9f), RoundedCornerShape(10.dp))
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Icon(
            imageVector = Icons.Default.Repeat,
            contentDescription = null,
            tint = PaywallAmber400,
            modifier = Modifier.size(15.dp)
        )
        Text(
            text = stringResource(R.string.paywall_auto_renew_notice),
            color = PaywallNeutralMuted,
            fontSize = 11.sp,
            lineHeight = 14.sp
        )
    }
}

@Composable
private fun SubscribeCtaSection(
    isProUnlocked: Boolean,
    selectedPlan: String,
    pricing: ResolvedPricing,
    statusMessage: String?,
    stackFooterVertically: Boolean,
    onStartSubscription: () -> Unit,
    onRestorePurchases: () -> Unit,
    onToggleTestPro: () -> Unit
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Button(
            onClick = onStartSubscription,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = PaywallAmber500,
                contentColor = Color(0xFF0A0A0A)
            ),
            shape = RoundedCornerShape(12.dp)
        ) {
            Icon(
                imageVector = if (isProUnlocked) Icons.Default.CheckCircle else Icons.Default.Bolt,
                contentDescription = null,
                modifier = Modifier.size(17.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = if (isProUnlocked) {
                    stringResource(R.string.paywall_cta_active)
                } else {
                    val priceLabel = if (selectedPlan == "ANNUAL") {
                        stringResource(R.string.paywall_cta_price_year, pricing.annualFormatted)
                    } else {
                        stringResource(R.string.paywall_cta_price_month, pricing.monthlyFormatted)
                    }
                    stringResource(R.string.paywall_cta_start, priceLabel)
                },
                fontWeight = FontWeight.Black,
                fontSize = 12.sp,
                letterSpacing = 0.6.sp,
                maxLines = 2
            )
        }

        if (statusMessage != null) {
            Text(
                text = statusMessage,
                color = PaywallCyan300,
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.padding(horizontal = 4.dp)
            )
        }

        val restoreLabel = stringResource(R.string.paywall_restore_purchases)
        val toggleTestProLabel = stringResource(
            if (isProUnlocked) R.string.paywall_disable_test_pro else R.string.paywall_enable_test_pro
        )

        if (stackFooterVertically) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                TextButton(onClick = onRestorePurchases) {
                    Text(restoreLabel, color = PaywallCyan400, fontSize = 12.sp)
                }
                TextButton(onClick = onToggleTestPro) {
                    Text(
                        text = toggleTestProLabel,
                        color = PaywallNeutralMuted,
                        fontSize = 11.sp
                    )
                }
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(onClick = onRestorePurchases) {
                    Text(restoreLabel, color = PaywallCyan400, fontSize = 12.sp)
                }
                TextButton(onClick = onToggleTestPro) {
                    Text(
                        text = toggleTestProLabel,
                        color = PaywallNeutralMuted,
                        fontSize = 11.sp
                    )
                }
            }
        }
    }
}

@Composable
fun ProFeatureRow(icon: ImageVector, title: String, desc: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Top
    ) {
        Box(
            modifier = Modifier
                .size(30.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(PaywallCyan950)
                .border(1.dp, PaywallCyan700Border, RoundedCornerShape(8.dp)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = PaywallCyan300,
                modifier = Modifier.size(16.dp)
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                color = Color.White,
                fontWeight = FontWeight.Bold,
                fontSize = 12.5.sp,
                lineHeight = 16.sp
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = desc,
                color = PaywallNeutralMuted,
                fontSize = 11.sp,
                lineHeight = 15.sp
            )
        }
    }
}

@Composable
fun PlanSelectorCard(
    badge: String,
    price: String,
    period: String,
    subtitle: String,
    isSelected: Boolean,
    isHighlightedBadge: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(if (isSelected) PaywallAmberSelectedBg else PaywallCardBg)
            .border(
                width = if (isSelected) 1.5.dp else 1.dp,
                color = if (isSelected) PaywallAmber500 else PaywallNeutralBorder,
                shape = RoundedCornerShape(12.dp)
            )
            .clickable(onClick = onClick)
            .padding(12.dp)
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = badge,
                    color = if (isHighlightedBadge || isSelected) PaywallAmber300 else PaywallNeutralMuted,
                    fontWeight = FontWeight.Bold,
                    fontSize = 10.sp,
                    letterSpacing = 0.5.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                if (isSelected) {
                    Icon(
                        imageVector = Icons.Default.Check,
                        contentDescription = stringResource(R.string.common_selected),
                        tint = PaywallAmber400,
                        modifier = Modifier.size(14.dp)
                    )
                }
            }

            Row(
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Text(
                    text = price,
                    color = Color.White,
                    fontWeight = FontWeight.Black,
                    fontSize = 18.sp,
                    fontFamily = FontFamily.Monospace
                )
                Text(
                    text = period,
                    color = PaywallNeutralMuted,
                    fontSize = 11.sp,
                    modifier = Modifier.padding(bottom = 2.dp)
                )
            }

            Text(
                text = subtitle,
                color = PaywallNeutralMuted,
                fontSize = 10.sp,
                lineHeight = 13.sp,
                fontWeight = FontWeight.Medium
            )
        }
    }
}
