package com.example.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

private val AppDarkColorScheme = darkColorScheme(
    primary = DarkTealPrimary,
    onPrimary = DarkBg,
    primaryContainer = DeepTealDark,
    onPrimaryContainer = SoftMint,
    secondary = DarkTerracotta,
    onSecondary = DarkBg,
    secondaryContainer = Color(0xFF5A2A18),
    onSecondaryContainer = SoftPeach,
    background = DarkBg,
    onBackground = DarkInk,
    surface = DarkSurface,
    onSurface = DarkInk,
    surfaceVariant = DarkCard,
    onSurfaceVariant = DarkMuted,
    outline = Color(0xFF3E4F4C),
    error = Color(0xFFFF8989),
    onError = DarkBg
)

private val AppLightColorScheme = lightColorScheme(
    primary = DeepTeal,
    onPrimary = Color.White,
    primaryContainer = SoftMint,
    onPrimaryContainer = DeepTealDark,
    secondary = WarmTerracotta,
    onSecondary = Color.White,
    secondaryContainer = SoftPeach,
    onSecondaryContainer = Color(0xFF5B220E),
    tertiary = SageSuccess,
    onTertiary = Color.White,
    tertiaryContainer = SageSuccessBg,
    onTertiaryContainer = Color(0xFF0E4427),
    background = WarmIvory,
    onBackground = CharcoalInk,
    surface = CardWhite,
    onSurface = CharcoalInk,
    surfaceVariant = WarmCream,
    onSurfaceVariant = SlateMuted,
    outline = OutlineWarm,
    error = RoseAlert,
    onError = Color.White,
    errorContainer = RoseAlertBg,
    onErrorContainer = Color(0xFF6B1414)
)

val AppShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(28.dp),
    extraLarge = RoundedCornerShape(32.dp)
)

@Composable
fun VoiceMedTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = false,
    largeTextMode: Boolean = false,
    content: @Composable () -> Unit
) {
    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        darkTheme -> AppDarkColorScheme
        else -> AppLightColorScheme
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = buildAppTypography(largeTextMode = largeTextMode),
        shapes = AppShapes,
        content = content
    )
}
