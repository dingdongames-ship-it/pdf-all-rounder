package com.pdfallrounder.app.presentation.ui.ad

import android.view.ViewGroup
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.AdSize
import com.google.android.gms.ads.AdView

/**
 * Adaptive AdMob banner for the free tier. Uses the official Google TEST ad
 * unit so the banner renders safely without a live AdMob account. Replace
 * [TEST_BANNER_AD_UNIT] (and the manifest APPLICATION_ID) with real IDs
 * before production release.
 */
@Composable
fun AdBanner(modifier: Modifier = Modifier) {
    AndroidView(
        factory = { ctx ->
            AdView(ctx).apply {
                setAdUnitId(TEST_BANNER_AD_UNIT)
                setAdSize(AdSize.BANNER)
                layoutParams = ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                )
                loadAd(AdRequest.Builder().build())
            }
        },
        modifier = modifier
    )
}

private const val TEST_BANNER_AD_UNIT = "ca-app-pub-3940256099942544/6300978111"
