package com.cardscan.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import com.cardscan.app.data.prefs.AppThemeMode

val LocalCardScanSemanticColors = staticCompositionLocalOf { LightSemanticColors }

object CardScanThemeTokens {
    val semantic: CardScanSemanticColors
        @Composable
        get() = LocalCardScanSemanticColors.current
}

@Composable
fun CardScanTheme(
    themeMode: AppThemeMode = AppThemeMode.SYSTEM,
    content: @Composable () -> Unit,
) {
    val darkTheme = when (themeMode) {
        AppThemeMode.SYSTEM -> isSystemInDarkTheme()
        AppThemeMode.LIGHT -> false
        AppThemeMode.DARK -> true
    }
    val colorScheme = if (darkTheme) CardScanDarkColorScheme else CardScanLightColorScheme
    val semanticColors = if (darkTheme) DarkSemanticColors else LightSemanticColors

    CompositionLocalProvider(LocalCardScanSemanticColors provides semanticColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = CardScanTypography,
            shapes = CardScanShapes,
            content = content,
        )
    }
}
