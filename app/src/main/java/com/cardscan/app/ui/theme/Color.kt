package com.cardscan.app.ui.theme

import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color

// CardScan Industrial Emerald — Light Palette
val CardScanLightColorScheme = lightColorScheme(
    primary = Color(0xFF005D42),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFF047857),
    onPrimaryContainer = Color(0xFF9FFDD3),
    secondary = Color(0xFF904D00),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFFE932C),
    onSecondaryContainer = Color(0xFF663500),
    tertiary = Color(0xFF863933),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFA45049),
    onTertiaryContainer = Color(0xFFFFE4E0),
    error = Color(0xFFBA1A1A),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFFDAD6),
    onErrorContainer = Color(0xFF93000A),
    background = Color(0xFFF6FBF5),
    onBackground = Color(0xFF181D1A),
    surface = Color(0xFFF6FBF5),
    onSurface = Color(0xFF181D1A),
    surfaceVariant = Color(0xFFD9E5DD),
    onSurfaceVariant = Color(0xFF3E4943),
    surfaceDim = Color(0xFFD7DBD6),
    surfaceBright = Color(0xFFF6FBF5),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF0F5F0),
    surfaceContainer = Color(0xFFEBEFEA),
    surfaceContainerHigh = Color(0xFFE5E9E4),
    surfaceContainerHighest = Color(0xFFDFE4DF),
    outline = Color(0xFF6E7A73),
    outlineVariant = Color(0xFFBDC9C1),
    inverseSurface = Color(0xFF2C322E),
    inverseOnSurface = Color(0xFFEDF2ED),
    inversePrimary = Color(0xFF7BD8B1),
)

// CardScan Industrial Emerald — Night Ops Dark Palette
val CardScanDarkColorScheme = darkColorScheme(
    primary = Color(0xFF7BD8B1),
    onPrimary = Color(0xFF003827),
    primaryContainer = Color(0xFF047857),
    onPrimaryContainer = Color(0xFF9FFDD3),
    secondary = Color(0xFFFFB77D),
    onSecondary = Color(0xFF4D2600),
    secondaryContainer = Color(0xFFD97707),
    onSecondaryContainer = Color(0xFF3C1C00),
    tertiary = Color(0xFFFFB4AC),
    onTertiary = Color(0xFF5B1916),
    tertiaryContainer = Color(0xFFA45049),
    onTertiaryContainer = Color(0xFFFFE4E0),
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF690005),
    errorContainer = Color(0xFF93000A),
    onErrorContainer = Color(0xFFFFDAD6),
    background = Color(0xFF101412),
    onBackground = Color(0xFFDFE4DF),
    surface = Color(0xFF101412),
    onSurface = Color(0xFFDFE4DF),
    surfaceVariant = Color(0xFF3E4943),
    onSurfaceVariant = Color(0xFFBDC9C1),
    surfaceDim = Color(0xFF101412),
    surfaceBright = Color(0xFF353A37),
    surfaceContainerLowest = Color(0xFF0A0F0D),
    surfaceContainerLow = Color(0xFF181D1A),
    surfaceContainer = Color(0xFF1C211E),
    surfaceContainerHigh = Color(0xFF262B28),
    surfaceContainerHighest = Color(0xFF313633),
    outline = Color(0xFF88938C),
    outlineVariant = Color(0xFF3E4943),
    inverseSurface = Color(0xFFDFE4DF),
    inverseOnSurface = Color(0xFF2C322E),
    inversePrimary = Color(0xFF006C4E),
)

@Immutable
data class CardScanSemanticColors(
    val success: Color,
    val onSuccess: Color,
    val successContainer: Color,
    val onSuccessContainer: Color,
    val warning: Color,
    val onWarning: Color,
    val warningContainer: Color,
    val onWarningContainer: Color,
    val scannerViewport: Color,
    val onScannerViewport: Color,
)

val LightSemanticColors = CardScanSemanticColors(
    success = Color(0xFF166534),
    onSuccess = Color(0xFFFFFFFF),
    successContainer = Color(0xFFDCFCE7),
    onSuccessContainer = Color(0xFF14532D),
    warning = Color(0xFFB45309),
    onWarning = Color(0xFFFFFFFF),
    warningContainer = Color(0xFFFEF3C7),
    onWarningContainer = Color(0xFF78350F),
    scannerViewport = Color(0xFF141A17),
    onScannerViewport = Color(0xFFF0F5F0),
)

val DarkSemanticColors = CardScanSemanticColors(
    success = Color(0xFF22C55E),
    onSuccess = Color(0xFF052E16),
    successContainer = Color(0xFF14532D),
    onSuccessContainer = Color(0xFFDCFCE7),
    warning = Color(0xFFF59E0B),
    onWarning = Color(0xFF451A03),
    warningContainer = Color(0xFF78350F),
    onWarningContainer = Color(0xFFFEF3C7),
    scannerViewport = Color(0xFF0A0F0D),
    onScannerViewport = Color(0xFFF0F5F0),
)
