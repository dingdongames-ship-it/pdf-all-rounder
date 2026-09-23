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
import com.pdfallrounder.app.data.premium.PremiumRepository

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
    onClaimFirst500: () -> Unit,
    onRestore: () -> Unit,
    trialAlreadyStarted: Boolean,
    isEligibleForDiscount: Boolean,
    first500PromoAvailable: Boolean,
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

            // First-500 launch promo banner (100% OFF for first-time installs)
            if (first500PromoAvailable) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = Color(0xFFE1F5FE),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.Star, null, tint = Color(0xFF0277BD))
                        Spacer(Modifier.width(10.dp))
                        Column {
                            Text(
                                "100% OFF - First 500 users",
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF01579B)
                            )
                            Text(
                                "Claim free access for the first 500 installations.",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color(0xFF01579B)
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

            // Yearly card (highlighted)
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .border(2.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(16.dp)),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f)
                )
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            stringResource(R.string.yearly),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = if (first500PromoAvailable) Color(0xFF0277BD)
                                    else if (isEligibleForDiscount) Color(0xFF4CAF50)
                                    else MaterialTheme.colorScheme.primary
                        ) {
                            Text(
                                if (first500PromoAvailable) PremiumRepository.FIRST_500_DISCOUNT
                                else if (isEligibleForDiscount) PremiumRepository.YEARLY_DISCOUNT
                                else PremiumRepository.YEARLY_PRICE_FULL_DISCOUNT,
                                color = MaterialTheme.colorScheme.onPrimary,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(
                        if (first500PromoAvailable) PremiumRepository.FIRST_500_PRICE
                        else if (isEligibleForDiscount) PremiumRepository.YEARLY_PRICE_DISCOUNTED
                        else PremiumRepository.YEARLY_PRICE,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        if (first500PromoAvailable) "Limited launch offer - first 500 installs"
                        else if (isEligibleForDiscount) "Introductory offer for first-time users"
                        else stringResource(R.string.best_value_yearly),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(10.dp))
                    Button(
                        onClick = {
                            when {
                                first500PromoAvailable -> onClaimFirst500()
                                trialAlreadyStarted -> onSubscribeYearly()
                                else -> onStartTrial()
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            when {
                                first500PromoAvailable -> "Claim 100% OFF - Free"
                                trialAlreadyStarted -> stringResource(R.string.subscribe_yearly)
                                else -> stringResource(R.string.start_free_trial)
                            },
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            Spacer(Modifier.height(12.dp))

            // Monthly card
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            stringResource(R.string.monthly),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        if (first500PromoAvailable || isEligibleForDiscount) {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = if (first500PromoAvailable) Color(0xFF0277BD) else Color(0xFF4CAF50)
                            ) {
                                Text(
                                    if (first500PromoAvailable) PremiumRepository.FIRST_500_DISCOUNT
                                    else PremiumRepository.MONTHLY_DISCOUNT,
                                    color = MaterialTheme.colorScheme.onPrimary,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(
                        if (first500PromoAvailable) PremiumRepository.FIRST_500_PRICE
                        else if (isEligibleForDiscount) PremiumRepository.MONTHLY_PRICE_DISCOUNTED
                        else PremiumRepository.MONTHLY_PRICE,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        if (first500PromoAvailable) "Limited launch offer - first 500 installs"
                        else if (isEligibleForDiscount) "Introductory offer for first-time users"
                        else stringResource(R.string.flexible_monthly),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(10.dp))
                    OutlinedButton(
                        onClick = { if (first500PromoAvailable) onClaimFirst500() else onSubscribeMonthly() },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            if (first500PromoAvailable) "Claim 100% OFF - Free"
                            else stringResource(R.string.subscribe_monthly),
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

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
