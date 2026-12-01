package com.mistdream.mistnote.ui.theme

import android.app.Activity
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import com.mistdream.mistnote.data.AppThemeMode
import kotlin.math.abs

private val MistLightColorScheme = lightColorScheme(
    primary = Color(0xFF335CA8),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFD9E2FF),
    onPrimaryContainer = Color(0xFF001945),
    secondary = Color(0xFF565E71),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFDAE2F9),
    onSecondaryContainer = Color(0xFF131B2C),
    tertiary = Color(0xFF705574),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFFAD8FD),
    onTertiaryContainer = Color(0xFF29132E),
    background = Color(0xFFFAFBFD),
    onBackground = Color(0xFF1A1C20),
    surface = Color(0xFFFAFBFD),
    onSurface = Color(0xFF1A1C20),
    surfaceVariant = Color(0xFFE1E6F0),
    onSurfaceVariant = Color(0xFF44474F),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF3F5FA),
    surfaceContainer = Color(0xFFEDF0F7),
    surfaceContainerHigh = Color(0xFFE6EAF2),
    surfaceContainerHighest = Color(0xFFDFE4ED),
    outline = Color(0xFF757983),
    outlineVariant = Color(0xFFC5C9D4)
)

private val MistDarkColorScheme = darkColorScheme(
    primary = Color(0xFFAFC6FF),
    onPrimary = Color(0xFF002D6D),
    primaryContainer = Color(0xFF16438F),
    onPrimaryContainer = Color(0xFFD9E2FF),
    secondary = Color(0xFFBEC6DC),
    onSecondary = Color(0xFF283041),
    secondaryContainer = Color(0xFF3E4759),
    onSecondaryContainer = Color(0xFFDAE2F9),
    tertiary = Color(0xFFDDBCE0),
    onTertiary = Color(0xFF3F2844),
    tertiaryContainer = Color(0xFF573E5B),
    onTertiaryContainer = Color(0xFFFAD8FD),
    background = Color(0xFF111318),
    onBackground = Color(0xFFE2E5EC),
    surface = Color(0xFF111318),
    onSurface = Color(0xFFE2E5EC),
    surfaceVariant = Color(0xFF44474F),
    onSurfaceVariant = Color(0xFFC4C6D0),
    surfaceContainerLowest = Color(0xFF0C0E13),
    surfaceContainerLow = Color(0xFF191C22),
    surfaceContainer = Color(0xFF1E2229),
    surfaceContainerHigh = Color(0xFF272C35),
    surfaceContainerHighest = Color(0xFF323843),
    outline = Color(0xFF8E9099),
    outlineVariant = Color(0xFF44474F)
)

private val MistWarmPaperColorScheme = lightColorScheme(
    primary = Color(0xFF6F5228),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFFFDDB4),
    onPrimaryContainer = Color(0xFF271900),
    secondary = Color(0xFF665D4F),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFEEE1CF),
    onSecondaryContainer = Color(0xFF211A10),
    tertiary = Color(0xFF48654E),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFCAEBC9),
    onTertiaryContainer = Color(0xFF05210F),
    background = Color(0xFFFBF7EE),
    onBackground = Color(0xFF231F18),
    surface = Color(0xFFFBF7EE),
    onSurface = Color(0xFF231F18),
    surfaceVariant = Color(0xFFEBE2D3),
    onSurfaceVariant = Color(0xFF50483B),
    surfaceContainerLowest = Color(0xFFFFFCF6),
    surfaceContainerLow = Color(0xFFF5EFE3),
    surfaceContainer = Color(0xFFEFE8DA),
    surfaceContainerHigh = Color(0xFFE9E1D1),
    surfaceContainerHighest = Color(0xFFE2D9C7),
    outline = Color(0xFF817767),
    outlineVariant = Color(0xFFD2C6B4)
)

val MistTypography = Typography(
    headlineLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 30.sp,
        lineHeight = 38.sp
    ),
    headlineMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 24.sp,
        lineHeight = 32.sp
    ),
    titleLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 20.sp,
        lineHeight = 28.sp
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp,
        lineHeight = 24.sp
    ),
    bodyLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 16.sp,
        lineHeight = 26.sp
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 21.sp
    ),
    labelLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 14.sp,
        lineHeight = 20.sp
    )
)

/**
 * Generates an accessible Material 3 Light or Dark ColorScheme seeded from any user-selected
 * ARGB color (Hex / RGB). Uses HSL hue preservation + tonal contrast clamping so text remains
 * crisp and readable regardless of how bright or dark the input seed is.
 */
fun buildCustomSeedColorScheme(seedArgb: Long, darkTheme: Boolean): ColorScheme {
    val r = ((seedArgb ushr 16) and 0xFF) / 255f
    val g = ((seedArgb ushr 8) and 0xFF) / 255f
    val b = (seedArgb and 0xFF) / 255f
    val maxC = maxOf(r, g, b)
    val minC = minOf(r, g, b)
    val delta = maxC - minC
    val lInit = (maxC + minC) * 0.5f
    val sInit = if (delta == 0f) 0f else delta / (1f - abs(2f * lInit - 1f))
    val hInit = when {
        delta == 0f -> 0f
        maxC == r -> 60f * (((g - b) / delta) % 6f)
        maxC == g -> 60f * (((b - r) / delta) + 2f)
        else -> 60f * (((r - g) / delta) + 4f)
    }
    val hue = ((hInit % 360f) + 360f) % 360f
    val sat = sInit.coerceIn(0.18f, 0.85f)

    fun hslColor(h: Float, s: Float, l: Float): Color {
        val wrappedHue = ((h % 360f) + 360f) % 360f
        return Color.hsl(wrappedHue, s.coerceIn(0f, 1f), l.coerceIn(0f, 1f))
    }

    return if (darkTheme) {
        val primary = hslColor(hue, (sat * 0.88f).coerceIn(0.35f, 0.85f), 0.78f)
        val onPrimary = hslColor(hue, sat, 0.16f)
        val primaryContainer = hslColor(hue, (sat * 0.82f).coerceIn(0.28f, 0.75f), 0.30f)
        val onPrimaryContainer = hslColor(hue, 0.85f, 0.91f)
        val secondary = hslColor(hue, (sat * 0.42f).coerceIn(0.14f, 0.42f), 0.76f)
        val onSecondary = hslColor(hue, 0.28f, 0.18f)
        val secondaryContainer = hslColor(hue, 0.28f, 0.28f)
        val onSecondaryContainer = hslColor(hue, 0.55f, 0.90f)
        val tertiary = hslColor(hue + 48f, (sat * 0.52f).coerceIn(0.20f, 0.55f), 0.78f)
        val onTertiary = hslColor(hue + 48f, 0.35f, 0.18f)
        val tertiaryContainer = hslColor(hue + 48f, 0.34f, 0.29f)
        val onTertiaryContainer = hslColor(hue + 48f, 0.65f, 0.91f)
        val neutralTint = hslColor(hue, (sat * 0.22f).coerceAtMost(0.20f), 0.12f)
        val bg = lerp(Color(0xFF111318), neutralTint, 0.36f)
        val onBg = Color(0xFFE5E8F0)

        darkColorScheme(
            primary = primary,
            onPrimary = onPrimary,
            primaryContainer = primaryContainer,
            onPrimaryContainer = onPrimaryContainer,
            secondary = secondary,
            onSecondary = onSecondary,
            secondaryContainer = secondaryContainer,
            onSecondaryContainer = onSecondaryContainer,
            tertiary = tertiary,
            onTertiary = onTertiary,
            tertiaryContainer = tertiaryContainer,
            onTertiaryContainer = onTertiaryContainer,
            background = bg,
            onBackground = onBg,
            surface = bg,
            onSurface = onBg,
            surfaceVariant = lerp(Color(0xFF44474F), primaryContainer, 0.22f),
            onSurfaceVariant = Color(0xFFC5C8D3),
            surfaceContainerLowest = lerp(Color(0xFF0C0E13), neutralTint, 0.25f),
            surfaceContainerLow = lerp(Color(0xFF191C22), neutralTint, 0.38f),
            surfaceContainer = lerp(Color(0xFF1E2229), primaryContainer, 0.14f),
            surfaceContainerHigh = lerp(Color(0xFF272C35), primaryContainer, 0.18f),
            surfaceContainerHighest = lerp(Color(0xFF323843), primaryContainer, 0.22f),
            outline = Color(0xFF8E929E),
            outlineVariant = Color(0xFF444854)
        )
    } else {
        val primary = hslColor(hue, sat, 0.42f)
        val onPrimary = if (primary.luminance() > 0.45f) Color(0xFF14161B) else Color.White
        val primaryContainer = hslColor(hue, (sat * 0.90f).coerceIn(0.32f, 0.90f), 0.90f)
        val onPrimaryContainer = hslColor(hue, sat, 0.16f)
        val secondary = hslColor(hue, (sat * 0.36f).coerceIn(0.14f, 0.42f), 0.40f)
        val onSecondary = Color.White
        val secondaryContainer = hslColor(hue, 0.36f, 0.90f)
        val onSecondaryContainer = hslColor(hue, 0.36f, 0.16f)
        val tertiary = hslColor(hue + 48f, (sat * 0.45f).coerceIn(0.18f, 0.55f), 0.42f)
        val onTertiary = Color.White
        val tertiaryContainer = hslColor(hue + 48f, 0.42f, 0.90f)
        val onTertiaryContainer = hslColor(hue + 48f, 0.40f, 0.16f)
        val neutralLight = hslColor(hue, (sat * 0.20f).coerceAtMost(0.18f), 0.97f)
        val bg = lerp(Color(0xFFFAFBFD), neutralLight, 0.38f)
        val onBg = Color(0xFF1A1C20)

        lightColorScheme(
            primary = primary,
            onPrimary = onPrimary,
            primaryContainer = primaryContainer,
            onPrimaryContainer = onPrimaryContainer,
            secondary = secondary,
            onSecondary = onSecondary,
            secondaryContainer = secondaryContainer,
            onSecondaryContainer = onSecondaryContainer,
            tertiary = tertiary,
            onTertiary = onTertiary,
            tertiaryContainer = tertiaryContainer,
            onTertiaryContainer = onTertiaryContainer,
            background = bg,
            onBackground = onBg,
            surface = bg,
            onSurface = onBg,
            surfaceVariant = lerp(Color(0xFFE1E6F0), primaryContainer, 0.28f),
            onSurfaceVariant = Color(0xFF44474F),
            surfaceContainerLowest = Color.White,
            surfaceContainerLow = lerp(Color(0xFFF3F5FA), primaryContainer, 0.16f),
            surfaceContainer = lerp(Color(0xFFEDF0F7), primaryContainer, 0.22f),
            surfaceContainerHigh = lerp(Color(0xFFE6EAF2), primaryContainer, 0.26f),
            surfaceContainerHighest = lerp(Color(0xFFDFE4ED), primaryContainer, 0.30f),
            outline = Color(0xFF757983),
            outlineVariant = Color(0xFFC5C9D4)
        )
    }
}

@Composable
fun MistNoteTheme(
    themeMode: AppThemeMode = AppThemeMode.SYSTEM,
    dynamicColor: Boolean = true,
    customThemeColorArgb: Long? = null,
    content: @Composable () -> Unit
) {
    val systemDark = isSystemInDarkTheme()
    val context = LocalContext.current
    val view = LocalView.current

    val useDark = when (themeMode) {
        AppThemeMode.DARK -> true
        AppThemeMode.LIGHT, AppThemeMode.WARM_PAPER -> false
        AppThemeMode.SYSTEM -> systemDark
    }

    val colorScheme = when {
        themeMode == AppThemeMode.WARM_PAPER -> MistWarmPaperColorScheme
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            if (useDark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        customThemeColorArgb != null -> {
            buildCustomSeedColorScheme(customThemeColorArgb, useDark)
        }
        else -> {
            if (useDark) MistDarkColorScheme else MistLightColorScheme
        }
    }

    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window
            if (window != null) {
                val controller = WindowCompat.getInsetsController(window, view)
                controller.isAppearanceLightStatusBars = !useDark
                controller.isAppearanceLightNavigationBars = !useDark
            }
        }
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = MistTypography,
        content = content
    )
}
