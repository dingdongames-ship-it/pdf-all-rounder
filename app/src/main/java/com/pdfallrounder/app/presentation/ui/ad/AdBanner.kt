package com.pdfallrounder.app.presentation.ui.ad

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.AdSize
import com.google.android.gms.ads.AdView
import com.pdfallrounder.app.presentation.ConsentManager

/**
 * Anchored adaptive AdMob banner for the free tier.
 *
 * Renders nothing until consent allows ads, so there is never an empty ad bar. The space is
 * reserved at the banner's exact height before the ad loads, so content does not jump. The
 * AdView is paused, resumed and destroyed with the screen to avoid background work and leaks.
 */
@Composable
fun AdBanner(modifier: Modifier = Modifier) {
    val canRequestAds by ConsentManager.canRequestAdsFlow.collectAsState()
    if (!canRequestAds) return

    BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
        val context = LocalContext.current
        val widthDp = maxWidth.value.toInt().coerceAtLeast(320)
        val adSize = remember(widthDp) {
            AdSize.getCurrentOrientationAnchoredAdaptiveBannerAdSize(context, widthDp)
        }
        val adView = remember(adSize) {
            AdView(context).apply {
                adUnitId = AdIds.BANNER_AD_UNIT
                setAdSize(adSize)
                loadAd(AdRequest.Builder().build())
            }
        }

        val lifecycleOwner = LocalLifecycleOwner.current
        DisposableEffect(adView, lifecycleOwner) {
            val observer = LifecycleEventObserver { _, event ->
                when (event) {
                    Lifecycle.Event.ON_PAUSE -> adView.pause()
                    Lifecycle.Event.ON_RESUME -> adView.resume()
                    else -> Unit
                }
            }
            lifecycleOwner.lifecycle.addObserver(observer)
            onDispose {
                lifecycleOwner.lifecycle.removeObserver(observer)
                adView.destroy()
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(adSize.height.dp),
            contentAlignment = Alignment.Center
        ) {
            AndroidView(factory = { adView })
        }
    }
}

/**
 * Banner anchored to the bottom of a screen, above the system navigation bar and on its own
 * surface, so it never overlaps buttons, text fields or the drawing canvas.
 */
@Composable
fun AnchoredBottomBanner(modifier: Modifier = Modifier) {
    val canRequestAds by ConsentManager.canRequestAdsFlow.collectAsState()
    if (!canRequestAds) return

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding(),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 2.dp,
        shadowElevation = 4.dp
    ) {
        AdBanner()
    }
}
