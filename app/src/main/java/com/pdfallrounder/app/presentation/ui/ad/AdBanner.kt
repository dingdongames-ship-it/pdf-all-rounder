package com.pdfallrounder.app.presentation.ui.ad

import android.view.ViewGroup
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.AdSize
import com.google.android.gms.ads.AdView

/**
 * AdMob banner for the free tier. The ad unit id lives in [AdIds] — it is
 * currently Google's official TEST unit so the banner renders safely without
 * a live AdMob account. Swap [AdIds.BANNER_AD_UNIT] (and the manifest
 * APPLICATION_ID) for real IDs before production release.
 */
@Composable
fun AdBanner(modifier: Modifier = Modifier) {
    AndroidView(
        factory = { ctx ->
            AdView(ctx).apply {
                setAdUnitId(AdIds.BANNER_AD_UNIT)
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
