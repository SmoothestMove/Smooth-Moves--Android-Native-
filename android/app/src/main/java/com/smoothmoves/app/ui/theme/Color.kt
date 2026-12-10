package com.smoothmoves.app.ui.theme

import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

internal val LightColorScheme = lightColorScheme(
    background = Color(0xFFF5F7FA),
    onBackground = Color(0xFF11161C),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF11161C),
    surfaceVariant = Color(0xFFE7EBF1),
    onSurfaceVariant = Color(0xFF424B57),
    outline = Color(0xFF5F6B7A),
    outlineVariant = Color(0xFFC5CDD8),
    primary = Color(0xFF1E40AF),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFDBE5FF),
    onPrimaryContainer = Color(0xFF0A1F4D),
    secondary = Color(0xFF3D4F6B),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFDCE4F2),
    onSecondaryContainer = Color(0xFF142033),
    tertiary = Color(0xFF1E40AF),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFDBE5FF),
    onTertiaryContainer = Color(0xFF0A1F4D),
    error = Color(0xFFB3261E),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFF9DEDC),
    onErrorContainer = Color(0xFF410E0B),
    inverseSurface = Color(0xFF151B23),
    inverseOnSurface = Color(0xFFE6EBF2),
    inversePrimary = Color(0xFFAFC6FF),
)

internal val DarkColorScheme = darkColorScheme(
    background = Color(0xFF0D1117),
    onBackground = Color(0xFFE6EBF2),
    surface = Color(0xFF151B23),
    onSurface = Color(0xFFE6EBF2),
    surfaceVariant = Color(0xFF212A35),
    onSurfaceVariant = Color(0xFFB4BECC),
    outline = Color(0xFF8B98A8),
    outlineVariant = Color(0xFF3B4654),
    primary = Color(0xFFAFC6FF),
    onPrimary = Color(0xFF0A2263),
    primaryContainer = Color(0xFF1B3A8C),
    onPrimaryContainer = Color(0xFFDBE5FF),
    secondary = Color(0xFFB9C7E0),
    onSecondary = Color(0xFF1B2A44),
    secondaryContainer = Color(0xFF2A3B59),
    onSecondaryContainer = Color(0xFFE2ECFC),
    tertiary = Color(0xFFAFC6FF),
    onTertiary = Color(0xFF0A2263),
    tertiaryContainer = Color(0xFF1B3A8C),
    onTertiaryContainer = Color(0xFFDBE5FF),
    error = Color(0xFFF2B8B5),
    onError = Color(0xFF601410),
    errorContainer = Color(0xFF8C1D18),
    onErrorContainer = Color(0xFFF9DEDC),
    inverseSurface = Color(0xFFE6EBF2),
    inverseOnSurface = Color(0xFF11161C),
    inversePrimary = Color(0xFF1E40AF),
)

@Immutable
data class ExtendedColors(
    val success: Color,
    val onSuccess: Color,
    val successContainer: Color,
    val onSuccessContainer: Color,
    val warning: Color,
    val onWarning: Color,
    val warningContainer: Color,
    val onWarningContainer: Color,
)

internal val LightExtendedColors = ExtendedColors(
    success = Color(0xFF1B6B2F),
    onSuccess = Color(0xFFFFFFFF),
    successContainer = Color(0xFFD4EED7),
    onSuccessContainer = Color(0xFF0B3A16),
    warning = Color(0xFF8A5300),
    onWarning = Color(0xFFFFFFFF),
    warningContainer = Color(0xFFFFE6BF),
    onWarningContainer = Color(0xFF442A00),
)

internal val DarkExtendedColors = ExtendedColors(
    success = Color(0xFF8FD99B),
    onSuccess = Color(0xFF0B2A12),
    successContainer = Color(0xFF12501F),
    onSuccessContainer = Color(0xFFC9F0CE),
    warning = Color(0xFFF5C36B),
    onWarning = Color(0xFF2E1A00),
    warningContainer = Color(0xFF5C3900),
    onWarningContainer = Color(0xFFFFE6BF),
)

val LocalExtendedColors = staticCompositionLocalOf { LightExtendedColors }
