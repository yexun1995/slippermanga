package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.unit.dp
import com.example.data.model.AppPreferences
import com.example.data.model.ThemeMode

val SlipperShapes = Shapes(
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

fun ColorSchemeFromTokens(tokens: ThemePaletteTokens, darkTheme: Boolean): ColorScheme {
    return if (darkTheme) {
        darkColorScheme(
            primary = tokens.primary,
            onPrimary = tokens.onPrimary,
            primaryContainer = tokens.primaryContainer,
            onPrimaryContainer = tokens.onPrimaryContainer,
            secondary = tokens.secondary,
            onSecondary = tokens.onSecondary,
            secondaryContainer = tokens.secondaryContainer,
            onSecondaryContainer = tokens.onSecondaryContainer,
            tertiary = tokens.tertiary,
            onTertiary = tokens.onTertiary,
            tertiaryContainer = tokens.tertiaryContainer,
            onTertiaryContainer = tokens.onTertiaryContainer,
            background = tokens.background,
            onBackground = tokens.onSurface,
            surface = tokens.surface,
            onSurface = tokens.onSurface,
            surfaceVariant = tokens.surfaceContainer,
            onSurfaceVariant = tokens.onSurfaceVariant,
            surfaceContainerLowest = tokens.surfaceContainerLowest,
            surfaceContainerLow = tokens.surfaceContainerLow,
            surfaceContainer = tokens.surfaceContainer,
            surfaceContainerHigh = tokens.surfaceContainerHigh,
            surfaceContainerHighest = tokens.surfaceContainerHighest,
            outline = tokens.outline,
            outlineVariant = tokens.outlineVariant
        )
    } else {
        lightColorScheme(
            primary = tokens.primary,
            onPrimary = tokens.onPrimary,
            primaryContainer = tokens.primaryContainer,
            onPrimaryContainer = tokens.onPrimaryContainer,
            secondary = tokens.secondary,
            onSecondary = tokens.onSecondary,
            secondaryContainer = tokens.secondaryContainer,
            onSecondaryContainer = tokens.onSecondaryContainer,
            tertiary = tokens.tertiary,
            onTertiary = tokens.onTertiary,
            tertiaryContainer = tokens.tertiaryContainer,
            onTertiaryContainer = tokens.onTertiaryContainer,
            background = tokens.background,
            onBackground = tokens.onSurface,
            surface = tokens.surface,
            onSurface = tokens.onSurface,
            surfaceVariant = tokens.surfaceContainer,
            onSurfaceVariant = tokens.onSurfaceVariant,
            surfaceContainerLowest = tokens.surfaceContainerLowest,
            surfaceContainerLow = tokens.surfaceContainerLow,
            surfaceContainer = tokens.surfaceContainer,
            surfaceContainerHigh = tokens.surfaceContainerHigh,
            surfaceContainerHighest = tokens.surfaceContainerHighest,
            outline = tokens.outline,
            outlineVariant = tokens.outlineVariant
        )
    }
}

fun buildSlipperColorScheme(
    appPreferences: AppPreferences,
    systemInDarkTheme: Boolean
): ColorScheme {
    return when (appPreferences.themeMode) {
        ThemeMode.LIGHT -> ColorSchemeFromTokens(
            tokensForPreset(appPreferences.themePreset, darkTheme = false, oledPureBlack = false),
            darkTheme = false
        )
        ThemeMode.DARK -> ColorSchemeFromTokens(
            tokensForPreset(
                appPreferences.themePreset,
                darkTheme = true,
                oledPureBlack = appPreferences.oledPureBlack
            ),
            darkTheme = true
        )
        ThemeMode.AMOLED -> ColorSchemeFromTokens(
            tokensForPreset(appPreferences.themePreset, darkTheme = true, oledPureBlack = true),
            darkTheme = true
        )
        ThemeMode.SYSTEM -> {
            val isDark = systemInDarkTheme
            ColorSchemeFromTokens(
                tokensForPreset(
                    appPreferences.themePreset,
                    darkTheme = isDark,
                    oledPureBlack = isDark && appPreferences.oledPureBlack
                ),
                darkTheme = isDark
            )
        }
    }
}

@Composable
fun SlipperMangaTheme(
    appPreferences: AppPreferences = AppPreferences(),
    systemInDarkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = buildSlipperColorScheme(
        appPreferences = appPreferences,
        systemInDarkTheme = systemInDarkTheme
    )

    val appStrings = appStringsFor(appPreferences.appLanguage)

    CompositionLocalProvider(
        LocalAppStrings provides appStrings,
        LocalConciseMode provides appPreferences.conciseMode
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = AppTypography,
            shapes = SlipperShapes,
            content = content
        )
    }
}

