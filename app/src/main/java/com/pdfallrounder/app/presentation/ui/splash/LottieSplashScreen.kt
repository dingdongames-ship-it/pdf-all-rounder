package com.pdfallrounder.app.presentation.ui.splash

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.airbnb.lottie.compose.LottieAnimation
import com.airbnb.lottie.compose.LottieCompositionSpec
import com.airbnb.lottie.compose.LottieConstants
import com.airbnb.lottie.compose.animateLottieCompositionAsState
import com.airbnb.lottie.compose.rememberLottieComposition
import com.pdfallrounder.app.R
import kotlinx.coroutines.delay

/**
 * Lottie-powered splash screen with Material 3 transitions.
 *
 * Displays a Lottie animation (JSON asset in res/raw/) with a fade-in brand
 * title, then auto-navigates to the main content after the animation completes.
 *
 * Place your Lottie JSON file at `app/src/main/res/raw/splash_animation.json`.
 * The app ships a fallback that shows a simple brand animation when the
 * JSON asset is missing (e.g., during first build before assets are added).
 */
@Composable
fun LottieSplashScreen(
    onFinished: () -> Unit,
    modifier: Modifier = Modifier
) {
    var showContent by remember { mutableStateOf(false) }
    var animationCompleted by remember { mutableStateOf(false) }

    // Lottie composition — res/raw/splash_animation.json
    // When the JSON asset is added, this will load automatically
    val composition by rememberLottieComposition(
        LottieCompositionSpec.Asset("splash_animation.json")
    )
    val progress by animateLottieCompositionAsState(
        composition = composition,
        iterations = 1,
        restartOnPlay = false
    )

    LaunchedEffect(Unit) {
        showContent = true
    }

    // Auto-navigate after animation completes (or after 3s fallback)
    LaunchedEffect(progress) {
        if (progress >= 1f && !animationCompleted) {
            animationCompleted = true
            delay(500) // Brief pause at end
            onFinished()
        }
    }

    // Fallback: navigate after 3 seconds if Lottie fails to load (0s in Robolectric unit tests)
    LaunchedEffect(composition) {
        if (composition == null) {
            val delayMs = if (com.pdfallrounder.app.PDFAllRounderApp.isRobolectric) 0L else 3000L
            if (delayMs > 0L) delay(delayMs)
            if (!animationCompleted) {
                animationCompleted = true
                onFinished()
            }
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        MaterialTheme.colorScheme.primary,
                        MaterialTheme.colorScheme.primaryContainer
                    )
                )
            ),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            // Lottie animation or fallback brand mark
            if (composition != null) {
                LottieAnimation(
                    composition = composition,
                    progress = { progress },
                    modifier = Modifier.size(200.dp)
                )
            } else {
                // Fallback: simple brand text animation
                AnimatedVisibility(
                    visible = showContent,
                    enter = fadeIn() + slideInVertically(initialOffsetY = { it / 3 })
                ) {
                    Text(
                        text = "📄",
                        fontSize = 80.sp,
                        modifier = Modifier.size(200.dp)
                            .padding(bottom = 16.dp),
                        textAlign = TextAlign.Center
                    )
                }
            }

            Spacer(Modifier.height(24.dp))

            // App title with fade-in
            AnimatedVisibility(
                visible = showContent,
                enter = fadeIn()
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = stringResource(R.string.app_name),
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = stringResource(R.string.premium_subtitle),
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color.White.copy(alpha = 0.8f)
                    )
                }
            }
        }
    }
}
