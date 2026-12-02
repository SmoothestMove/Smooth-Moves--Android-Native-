package com.smoothmoves.app.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

class ThemeTokensTest {

    @Test
    fun U_THM_01_colorTokenPairsMeetContrastTargetsInLightAndDark() {
        assertSchemeContrast("Light", LightColorScheme, LightExtendedColors)
        assertSchemeContrast("Dark", DarkColorScheme, DarkExtendedColors)

        val styles = listOf(
            SmoothMovesTypography.displayLarge,
            SmoothMovesTypography.displayMedium,
            SmoothMovesTypography.displaySmall,
            SmoothMovesTypography.headlineLarge,
            SmoothMovesTypography.headlineMedium,
            SmoothMovesTypography.headlineSmall,
            SmoothMovesTypography.titleLarge,
            SmoothMovesTypography.titleMedium,
            SmoothMovesTypography.titleSmall,
            SmoothMovesTypography.bodyLarge,
            SmoothMovesTypography.bodyMedium,
            SmoothMovesTypography.bodySmall,
            SmoothMovesTypography.labelLarge,
            SmoothMovesTypography.labelMedium,
            SmoothMovesTypography.labelSmall,
        )
        styles.forEach { style ->
            assertTrue(
                "Typography fontSize ${style.fontSize.value}sp must be >= 12sp (G26)",
                style.fontSize.value >= 12f,
            )
        }
    }

    @Test
    fun U_THM_02_statusRampMeetsTextContrastAndMonotonicLightnessInBothThemes() {
        val lightPipeline = LightStatusColors.orderedPipeline()
        val darkPipeline = DarkStatusColors.orderedPipeline()

        lightPipeline.forEachIndexed { index, pair ->
            val ratio = contrastRatio(pair.content, pair.container)
            assertTrue(
                "Light status[$index] text contrast $ratio must be >= 4.5",
                ratio >= 4.5,
            )
        }
        darkPipeline.forEachIndexed { index, pair ->
            val ratio = contrastRatio(pair.content, pair.container)
            assertTrue(
                "Dark status[$index] text contrast $ratio must be >= 4.5",
                ratio >= 4.5,
            )
        }

        val lightLStar = lightPipeline.map { cieLStar(it.container) }
        for (i in 0 until lightLStar.lastIndex) {
            assertTrue(
                "Light status container L* must step monotonically (${lightLStar[i]} > ${lightLStar[i + 1]})",
                lightLStar[i] > lightLStar[i + 1],
            )
        }

        val darkLStar = darkPipeline.map { cieLStar(it.container) }
        for (i in 0 until darkLStar.lastIndex) {
            assertTrue(
                "Dark status container L* must increase monotonically (${darkLStar[i]} < ${darkLStar[i + 1]})",
                darkLStar[i] < darkLStar[i + 1],
            )
        }

        val lightSurfaceL = cieLStar(LightColorScheme.surface)
        val lightDeltaFromSurface = lightLStar.map { abs(it - lightSurfaceL) }
        for (i in 0 until lightDeltaFromSurface.lastIndex) {
            assertTrue(
                "Light status container distance from surface L* must increase monotonically",
                lightDeltaFromSurface[i] < lightDeltaFromSurface[i + 1],
            )
        }
    }

    @Test
    fun U_THM_03_paletteSwatchesMeetContrastWithWhiteAndMatchDefaultOrder() {
        PaletteSwatch.entries.forEach { swatch ->
            assertEquals(Color.White, swatch.onFill)
            val ratio = contrastRatio(swatch.onFill, swatch.fill)
            assertTrue(
                "Swatch ${swatch.name} white-on-fill contrast $ratio must be >= 4.5",
                ratio >= 4.5,
            )
        }

        val expectedOrder = listOf(
            PaletteSwatch.ORANGE,
            PaletteSwatch.BLUE,
            PaletteSwatch.PURPLE,
            PaletteSwatch.SLATE,
            PaletteSwatch.GREEN,
            PaletteSwatch.RED,
            PaletteSwatch.TEAL,
            PaletteSwatch.PINK,
        )
        assertEquals(expectedOrder, PaletteSwatch.DEFAULT_ASSIGNMENT_ORDER)
    }

    private fun assertSchemeContrast(
        themeName: String,
        scheme: ColorScheme,
        extended: ExtendedColors,
    ) {
        val checks = listOf(
            Triple("onSurface on surface", contrastRatio(scheme.onSurface, scheme.surface), 7.0),
            Triple("onSurface on background", contrastRatio(scheme.onSurface, scheme.background), 7.0),
            Triple("onSurfaceVariant on surface", contrastRatio(scheme.onSurfaceVariant, scheme.surface), 7.0),
            Triple("onSurfaceVariant on surfaceVariant", contrastRatio(scheme.onSurfaceVariant, scheme.surfaceVariant), 4.5),
            Triple("primary on surface", contrastRatio(scheme.primary, scheme.surface), 7.0),
            Triple("onPrimary on primary", contrastRatio(scheme.onPrimary, scheme.primary), 7.0),
            Triple("onPrimaryContainer on primaryContainer", contrastRatio(scheme.onPrimaryContainer, scheme.primaryContainer), 7.0),
            Triple("secondary on surface", contrastRatio(scheme.secondary, scheme.surface), 4.5),
            Triple("onSecondary on secondary", contrastRatio(scheme.onSecondary, scheme.secondary), 4.5),
            Triple("error on surface", contrastRatio(scheme.error, scheme.surface), 4.5),
            Triple("onError on error", contrastRatio(scheme.onError, scheme.error), 4.5),
            Triple("onErrorContainer on errorContainer", contrastRatio(scheme.onErrorContainer, scheme.errorContainer), 7.0),
            Triple("success on surface", contrastRatio(extended.success, scheme.surface), 4.5),
            Triple("onSuccessContainer on successContainer", contrastRatio(extended.onSuccessContainer, extended.successContainer), 7.0),
            Triple("warning on surface", contrastRatio(extended.warning, scheme.surface), 4.5),
            Triple("onWarningContainer on warningContainer", contrastRatio(extended.onWarningContainer, extended.warningContainer), 7.0),
            Triple("outline on surface", contrastRatio(scheme.outline, scheme.surface), 3.0),
            Triple("outline on background", contrastRatio(scheme.outline, scheme.background), 3.0),
        )

        checks.forEach { (label, actual, target) ->
            assertTrue(
                "$themeName $label contrast was ${"%.2f".format(actual)}, expected >= $target",
                actual >= target,
            )
        }
    }

    private fun contrastRatio(fg: Color, bg: Color): Double {
        val l1 = wcagRelativeLuminance(fg)
        val l2 = wcagRelativeLuminance(bg)
        val lighter = max(l1, l2)
        val darker = min(l1, l2)
        return (lighter + 0.05) / (darker + 0.05)
    }

    private fun wcagRelativeLuminance(color: Color): Double {
        val r = linearizeSrgb(color.red.toDouble())
        val g = linearizeSrgb(color.green.toDouble())
        val b = linearizeSrgb(color.blue.toDouble())
        return 0.2126 * r + 0.7152 * g + 0.0722 * b
    }

    private fun cieLStar(color: Color): Double {
        val y = wcagRelativeLuminance(color)
        val epsilon = 216.0 / 24389.0
        val kappa = 24389.0 / 27.0
        val fy = if (y > epsilon) y.pow(1.0 / 3.0) else (kappa * y + 16.0) / 116.0
        return 116.0 * fy - 16.0
    }

    private fun linearizeSrgb(channel: Double): Double =
        if (channel <= 0.04045) {
            channel / 12.92
        } else {
            ((channel + 0.055) / 1.055).pow(2.4)
        }
}
