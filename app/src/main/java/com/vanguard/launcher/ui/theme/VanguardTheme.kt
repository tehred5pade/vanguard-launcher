package com.vanguard.launcher.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import com.vanguard.launcher.data.model.LauncherSettings
import com.vanguard.launcher.data.model.ThemeMode
import com.vanguard.launcher.domain.fonts.FontManager

private val VanguardDarkColors = darkColorScheme(
    primary = Color(0xFFB3C5FF),
    onPrimary = Color(0xFF142D69),
    primaryContainer = Color(0xFF2B4381),
    onPrimaryContainer = Color(0xFFDAE2FF),
    secondary = Color(0xFFC1C6DD),
    onSecondary = Color(0xFF2B3042),
    secondaryContainer = Color(0xFF414659),
    onSecondaryContainer = Color(0xFFDDE2F9),
    tertiary = Color(0xFFE5505C),
    onTertiary = Color(0xFFFFFFFF),
    background = Color(0xFF111318),
    onBackground = Color(0xFFE2E2E9),
    surface = Color(0xFF111318),
    onSurface = Color(0xFFE2E2E9),
    surfaceVariant = Color(0xFF1C1F26),
    onSurfaceVariant = Color(0xFFC4C6D0),
    surfaceContainer = Color(0xFF1B1D24),
    surfaceContainerHigh = Color(0xFF242730),
    surfaceContainerHighest = Color(0xFF2E313B),
    outline = Color(0xFF444752),
    outlineVariant = Color(0xFF2C2F39)
)

private val VanguardLightColors = lightColorScheme(
    primary = Color(0xFF3E5AA9),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFDAE2FF),
    onPrimaryContainer = Color(0xFF001849),
    secondary = Color(0xFF585E72),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFDDE2F9),
    onSecondaryContainer = Color(0xFF151B2C),
    tertiary = Color(0xFFD63E4A),
    onTertiary = Color(0xFFFFFFFF),
    background = Color(0xFFF7F8FC),
    onBackground = Color(0xFF191C22),
    surface = Color(0xFFF7F8FC),
    onSurface = Color(0xFF191C22),
    surfaceVariant = Color(0xFFE4E6F0),
    onSurfaceVariant = Color(0xFF444752),
    surfaceContainer = Color(0xFFECEEF6),
    surfaceContainerHigh = Color(0xFFE5E8F2),
    surfaceContainerHighest = Color(0xFFDFE2EC),
    outline = Color(0xFF747783),
    outlineVariant = Color(0xFFC4C6D0)
)

fun Typography.withFontFamily(family: FontFamily): Typography {
    return Typography(
        displayLarge = displayLarge.copy(fontFamily = family),
        displayMedium = displayMedium.copy(fontFamily = family),
        displaySmall = displaySmall.copy(fontFamily = family),
        headlineLarge = headlineLarge.copy(fontFamily = family),
        headlineMedium = headlineMedium.copy(fontFamily = family),
        headlineSmall = headlineSmall.copy(fontFamily = family),
        titleLarge = titleLarge.copy(fontFamily = family),
        titleMedium = titleMedium.copy(fontFamily = family),
        titleSmall = titleSmall.copy(fontFamily = family),
        bodyLarge = bodyLarge.copy(fontFamily = family),
        bodyMedium = bodyMedium.copy(fontFamily = family),
        bodySmall = bodySmall.copy(fontFamily = family),
        labelLarge = labelLarge.copy(fontFamily = family),
        labelMedium = labelMedium.copy(fontFamily = family),
        labelSmall = labelSmall.copy(fontFamily = family)
    )
}

@Composable
fun VanguardTheme(
    settings: LauncherSettings,
    fontManager: FontManager,
    content: @Composable () -> Unit
) {
    val systemDark = isSystemInDarkTheme()
    val useDark = when (settings.themeMode) {
        ThemeMode.SYSTEM -> systemDark
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }

    val context = LocalContext.current
    val colorScheme = when {
        settings.useDynamicColors && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            if (useDark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        useDark -> VanguardDarkColors
        else -> VanguardLightColors
    }

    val fontFamily = remember(settings.fontPreset, settings.customFontFileName) {
        fontManager.resolveFontFamily(settings.fontPreset, settings.customFontFileName)
    }
    val typography = remember(fontFamily) {
        Typography().withFontFamily(fontFamily)
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = typography,
        content = content
    )
}
