package com.pdfallrounder.app.ui.theme

import androidx.compose.animation.core.*
import androidx.compose.ui.unit.IntOffset
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Phase 4.1: Material 3 Expressive motion physics.
 * Spring-based animations for fluid, natural-feeling transitions.
 */
object Motion {
    /** Fast transition — sheet expansion, toolbar show/hide. */
    val fastSpring = spring<Float>(
        dampingRatio = Spring.DampingRatioNoBouncy,
        stiffness = Spring.StiffnessHigh
    )

    /** Fast spring for IntOffset animations (slideIn/slideOut). */
    val fastSpringInt = spring<IntOffset>(
        dampingRatio = Spring.DampingRatioNoBouncy,
        stiffness = Spring.StiffnessHigh
    )

    /** Medium transition — screen content changes. */
    val mediumSpring = spring<Float>(
        dampingRatio = Spring.DampingRatioMediumBouncy,
        stiffness = Spring.StiffnessMedium
    )

    /** Medium spring for IntOffset animations. */
    val mediumSpringInt = spring<IntOffset>(
        dampingRatio = Spring.DampingRatioMediumBouncy,
        stiffness = Spring.StiffnessMedium
    )

    /** Slow/bouncy transition — FAB morph, playful elements. */
    val slowSpring = spring<Float>(
        dampingRatio = Spring.DampingRatioLowBouncy,
        stiffness = Spring.StiffnessLow
    )

    /** Page transition spec. */
    val pageTransition = tween<Float>(
        durationMillis = 300,
        easing = FastOutSlowInEasing
    )

    /** Bottom sheet expansion spec. */
    val sheetExpand = spring<Float>(
        dampingRatio = Spring.DampingRatioMediumBouncy,
        stiffness = Spring.StiffnessMediumLow
    )
}

/**
 * Phase 4.1: Glassmorphism effect modifier.
 * Applies subtle blur + translucent gradient background for premium feel.
 */
fun Modifier.glassEffect(
    cornerRadius: Dp = 16.dp,
    blurRadius: Dp = 0.dp,
    alpha: Float = 0.85f
): Modifier = this
    .then(
        if (blurRadius > 0.dp) {
            Modifier.blur(blurRadius)
        } else Modifier
    )
    .clip(RoundedCornerShape(cornerRadius))
    .background(
        Brush.verticalGradient(
            colors = listOf(
                Color.White.copy(alpha = alpha * 0.15f),
                Color.White.copy(alpha = alpha * 0.05f),
            )
        )
    )

/**
 * Phase 4.1: Immersive mode toggle modifier.
 * Fades content in/out for toolbar visibility animations.
 */
@Composable
fun Modifier.immersiveAlpha(visible: Boolean): Modifier {
    val alpha by animateFloatAsState(
        targetValue = if (visible) 1f else 0f,
        animationSpec = Motion.fastSpring,
        label = "immersive_alpha"
    )
    return this.graphicsLayer { this.alpha = alpha }
}

/**
 * Phase 4.1: Scale-in animation for FAB and floating elements.
 */
@Composable
fun Modifier.scaleInAnimation(trigger: Boolean): Modifier {
    val scale by animateFloatAsState(
        targetValue = if (trigger) 1f else 0f,
        animationSpec = Motion.slowSpring,
        label = "scale_in"
    )
    return this.graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}
