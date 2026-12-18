package com.pdfallrounder.app.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext

// ── Brand Palette ──
private val BrandRed = Color(0xFFDD202A)
private val BrandRedDark = Color(0xFFBB1722)

// ── Light Theme ──
private val LightPrimary = BrandRed
private val LightOnPrimary = Color.White
private val LightPrimaryContainer = Color(0xFFFBC6C4)
private val LightOnPrimaryContainer = Color(0xFF410002)
private val LightSecondary = Color(0xFF03DAC6)
private val LightOnSecondary = Color.White
private val LightBackground = Color(0xFFFAFAFA)
private val LightSurface = Color.White
private val LightSurfaceVariant = Color(0xFFF5F5F5)
private val LightError = Color(0xFFB00020)

// ── Dark Theme ──
private val DarkPrimary = BrandRedDark
private val DarkOnPrimary = Color.White
private val DarkPrimaryContainer = Color(0xFF410002)
private val DarkOnPrimaryContainer = Color(0xFFFBC6C4)
private val DarkSecondary = Color(0xFF03DAC6)
private val DarkOnSecondary = Color.Black
private val DarkBackground = Color(0xFF1C1B1F)
private val DarkSurface = Color(0xFF2D2D30)
private val DarkSurfaceVariant = Color(0xFF3A3A3D)
private val DarkError = Color(0xFFCF6679)

// ── AMOLED Theme ──
private val AmoledPrimary = BrandRedDark
private val AmoledOnPrimary = Color.White
private val AmoledPrimaryContainer = Color(0xFF410002)
private val AmoledOnPrimaryContainer = Color(0xFFFBC6C4)
private val AmoledBackground = Color.Black
private val AmoledSurface = Color.Black
private val AmoledSurfaceVariant = Color(0xFF1C1C1E)

private val LightColorScheme = lightColorScheme(
    primary = LightPrimary,
    onPrimary = LightOnPrimary,
    primaryContainer = LightPrimaryContainer,
    onPrimaryContainer = LightOnPrimaryContainer,
    secondary = LightSecondary,
    onSecondary = LightOnSecondary,
    background = LightBackground,
    surface = LightSurface,
    surfaceVariant = LightSurfaceVariant,
    error = LightError,
)

private val DarkColorScheme = darkColorScheme(
    primary = DarkPrimary,
    onPrimary = DarkOnPrimary,
    primaryContainer = DarkPrimaryContainer,
    onPrimaryContainer = DarkOnPrimaryContainer,
    secondary = DarkSecondary,
    onSecondary = DarkOnSecondary,
    background = DarkBackground,
    surface = DarkSurface,
    surfaceVariant = DarkSurfaceVariant,
    error = DarkError,
)

private val AmoledColorScheme = darkColorScheme(
    primary = AmoledPrimary,
    onPrimary = AmoledOnPrimary,
    primaryContainer = AmoledPrimaryContainer,
    onPrimaryContainer = AmoledOnPrimaryContainer,
    secondary = DarkSecondary,
    onSecondary = DarkOnSecondary,
    background = AmoledBackground,
    surface = AmoledSurface,
    surfaceVariant = AmoledSurfaceVariant,
    onBackground = Color(0xFFE1E1E1),
    onSurface = Color(0xFFE1E1E1),
    error = DarkError,
)

/**
 * Phase 4.1: PDFAllRounder Material 3 theme.
 *
 * - Dynamic Color (Monet) on Android 12+ with brand fallback
 * - Dark/AMOLED mode via ThemePreferences
 * - Edge-to-edge ready with transparent system bars
 */
@Composable
fun PDFAllRounderTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    amoledMode: Boolean = false,
    content: @Composable () -> Unit
) {
    val colorScheme = when {
        // Android 12+ Dynamic Color with brand color as seed
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            if (darkTheme || amoledMode) {
                dynamicDarkColorScheme(context)
            } else {
                dynamicLightColorScheme(context)
            }
        }
        amoledMode -> AmoledColorScheme
        darkTheme -> DarkColorScheme
        else -> LightColorScheme
    }

    // Override Dynamic Color primary to maintain brand identity
    val finalScheme = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        colorScheme.copy(
            primary = BrandRed,
            onPrimary = Color.White,
            primaryContainer = if (darkTheme || amoledMode) Color(0xFF410002) else Color(0xFFFBC6C4),
            onPrimaryContainer = if (darkTheme || amoledMode) Color(0xFFFBC6C4) else Color(0xFF410002),
        )
    } else {
        colorScheme
    }

    MaterialTheme(
        colorScheme = finalScheme,
        typography = PDFAllRounderTypography,
        content = content
    )
}
