package com.pdfallrounder.app.presentation.ui.paywall

import com.pdfallrounder.app.R

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
private fun premiumFeatures(): List<String> = listOf(
    stringResource(R.string.feature_edit_text_images),
    stringResource(R.string.feature_signatures_forms),
    stringResource(R.string.feature_merge_split_compress),
    stringResource(R.string.feature_word_ppt_conversion),
    stringResource(R.string.feature_translation_ai),
    stringResource(R.string.feature_every_format),
    stringResource(R.string.feature_no_ads),
    stringResource(R.string.feature_priority_support)
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PaywallScreen(
    onBack: () -> Unit,
    onSubscribeMonthly: () -> Unit,
    onSubscribeYearly: () -> Unit,
    onStartTrial: () -> Unit,
    onRestore: () -> Unit,
    trialAlreadyStarted: Boolean,
    yearly: PlanPricing,
    monthly: PlanPricing,
    modifier: Modifier = Modifier
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.premium), fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back))
                    }
                },
                colors = androidx.compose.material3.TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    titleContentColor = MaterialTheme.colorScheme.onPrimaryContainer
                )
            )
        },
        modifier = modifier
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Hero
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.primaryContainer
            ) {
                Column(
                    modifier = Modifier.padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(
                        Icons.Default.Star,
                        contentDescription = null,
                        modifier = Modifier.size(48.dp),
                        tint = Color(0xFFFFB300)
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        stringResource(R.string.premium_title),
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        stringResource(R.string.premium_subtitle),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                }
            }

            Spacer(Modifier.height(16.dp))

            // Trial banner
            if (!trialAlreadyStarted) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = Color(0xFFFFF3D6),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.Star, null, tint = Color(0xFFE8A000))
                        Spacer(Modifier.width(10.dp))
                        Column {
                            Text(
                                "3-day FREE trial",
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF5C4300)
                            )
                            Text(
                                stringResource(R.string.full_access),
                                style = MaterialTheme.typography.bodySmall,
                                color = Color(0xFF5C4300)
                            )
                        }
                    }
                }
                Spacer(Modifier.height(16.dp))
            }

            // Feature list
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                premiumFeatures().forEach { feature ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Default.Check,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(feature, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }

            Spacer(Modifier.height(24.dp))

            // Price cards. Every price and percentage shown here comes from Google Play
            // (localised currency, real base-plan price). Nothing is shown if Play has not
            // provided it, so the screen can never display an invented price or discount.
            PlanCard(
                title = stringResource(R.string.yearly),
                highlighted = true,
                price = yearly.price,
                regularPrice = yearly.regularPrice,
                badge = yearly.badge(),
                subtitle = when {
                    yearly.percentOff != null -> stringResource(R.string.intro_price_new_subscribers)
                    yearly.savingsVsMonthly != null -> stringResource(R.string.best_value_yearly_pct, yearly.savingsVsMonthly)
                    else -> stringResource(R.string.best_value_yearly)
                },
                buttonText = if (trialAlreadyStarted) stringResource(R.string.subscribe_yearly) else stringResource(R.string.start_free_trial),
                onClick = { if (trialAlreadyStarted) onSubscribeYearly() else onStartTrial() }
            )

            Spacer(Modifier.height(12.dp))

            PlanCard(
                title = stringResource(R.string.monthly),
                highlighted = false,
                price = monthly.price,
                regularPrice = monthly.regularPrice,
                badge = monthly.badge(),
                subtitle = if (monthly.percentOff != null) stringResource(R.string.intro_price_new_subscribers)
                           else stringResource(R.string.flexible_monthly),
                buttonText = stringResource(R.string.subscribe_monthly),
                onClick = onSubscribeMonthly
            )

            Spacer(Modifier.height(8.dp))

            TextButton(onClick = onRestore) {
                Text(stringResource(R.string.restore_purchases))
            }

            // 2026 Google Play Policy: in-app subscription management
            // Opens Play Store subscription page (≤2 taps to cancel)
            val manageSubContext = androidx.compose.ui.platform.LocalContext.current
            TextButton(
                onClick = {
                    val intent = android.content.Intent(
                        android.content.Intent.ACTION_VIEW,
                        android.net.Uri.parse("https://play.google.com/store/account/subscriptions")
                    )
                    manageSubContext.startActivity(intent)
                }
            ) {
                Text(
                    stringResource(R.string.manage_subscription),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Text(
                stringResource(R.string.subscription_terms),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                fontSize = 11.sp
            )
        }
    }
}


/**
 * What the paywall may say about one plan. Built only from Google Play product details:
 * [price]/[regularPrice] are Play's formatted strings and the percentages are computed from
 * Play's micro-unit amounts in the same currency.
 */
data class PlanPricing(
    /** The Play product the purchase button buys — always the one whose price is displayed. */
    val productId: String = "",
    val price: String? = null,
    /** Shown struck through, only when this is a genuine introductory price below the regular plan. */
    val regularPrice: String? = null,
    val percentOff: Int? = null,
    val savingsVsMonthly: Int? = null
) {
    @Composable
    fun badge(): String? = when {
        percentOff != null -> stringResource(R.string.percent_off, percentOff)
        savingsVsMonthly != null -> stringResource(R.string.save_percent, savingsVsMonthly)
        else -> null
    }

    companion object {
        /** Percentage saved by [offerMicros] vs [regularMicros]; null unless both are real and comparable. */
        fun percent(offerMicros: Long?, regularMicros: Long?, sameCurrency: Boolean): Int? {
            if (!sameCurrency || offerMicros == null || regularMicros == null) return null
            if (offerMicros <= 0L || regularMicros <= 0L || offerMicros >= regularMicros) return null
            val pct = ((regularMicros - offerMicros) * 100 / regularMicros).toInt()
            return pct.takeIf { it in 1..99 }
        }
    }
}

@Composable
private fun PlanCard(
    title: String,
    highlighted: Boolean,
    price: String?,
    regularPrice: String?,
    badge: String?,
    subtitle: String,
    buttonText: String,
    onClick: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (highlighted) Modifier.border(2.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(16.dp)) else Modifier),
        shape = RoundedCornerShape(16.dp),
        colors = if (highlighted) CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f))
                 else CardDefaults.cardColors()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                if (badge != null) {
                    Surface(shape = RoundedCornerShape(8.dp), color = Color(0xFF2E7D32)) {
                        Text(
                            badge,
                            color = Color.White,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }
            }
            Spacer(Modifier.height(4.dp))
            Text(
                price ?: stringResource(R.string.price_shown_in_play),
                style = if (price != null) MaterialTheme.typography.titleLarge else MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Bold
            )
            if (regularPrice != null) {
                Text(
                    stringResource(R.string.regular_price, regularPrice),
                    style = MaterialTheme.typography.bodySmall.copy(textDecoration = androidx.compose.ui.text.style.TextDecoration.LineThrough),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(10.dp))
            if (highlighted) {
                Button(onClick = onClick, modifier = Modifier.fillMaxWidth()) { Text(buttonText, fontWeight = FontWeight.Bold) }
            } else {
                OutlinedButton(onClick = onClick, modifier = Modifier.fillMaxWidth()) { Text(buttonText, fontWeight = FontWeight.Bold) }
            }
            if (price != null) {
                Text(
                    stringResource(R.string.renews_at_price, price),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 6.dp)
                )
            }
        }
    }
}
