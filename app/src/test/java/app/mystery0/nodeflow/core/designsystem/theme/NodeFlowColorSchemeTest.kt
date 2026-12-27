package app.mystery0.nodeflow.core.designsystem.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import app.mystery0.nodeflow.core.model.ThemeMode
import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import kotlin.math.pow
import org.junit.Test

class NodeFlowColorSchemeTest {
    @Test
    fun bothSchemesMeetNormalTextContrast() {
        checkContrast("浅色", LightColors)
        checkContrast("深色", DarkColors)
    }

    private fun checkContrast(mode: String, colors: ColorScheme) = with(colors) {
        fun checkPair(roles: String, foreground: Color, background: Color) {
            val a = foreground.relativeLuminance()
            val b = background.relativeLuminance()
            val ratio = (maxOf(a, b) + 0.05) / (minOf(a, b) + 0.05)
            assertWithMessage("$mode $roles 对比度").that(ratio).isAtLeast(4.5)
        }

        checkPair("onPrimary/primary", onPrimary, primary)
        checkPair("primary/surface", primary, surface)
        checkPair("onPrimaryContainer/primaryContainer", onPrimaryContainer, primaryContainer)
        checkPair("onSecondary/secondary", onSecondary, secondary)
        checkPair("onSecondaryContainer/secondaryContainer", onSecondaryContainer, secondaryContainer)
        checkPair("onTertiary/tertiary", onTertiary, tertiary)
        checkPair("onTertiaryContainer/tertiaryContainer", onTertiaryContainer, tertiaryContainer)
        checkPair("onBackground/background", onBackground, background)
        checkPair("onSurface/surface", onSurface, surface)
        checkPair("onSurfaceVariant/surface", onSurfaceVariant, surface)
        checkPair("onSurfaceVariant/surfaceVariant", onSurfaceVariant, surfaceVariant)
        checkPair("onError/error", onError, error)
        checkPair("onErrorContainer/errorContainer", onErrorContainer, errorContainer)
        checkPair("inverseOnSurface/inverseSurface", inverseOnSurface, inverseSurface)
        checkPair("inversePrimary/inverseSurface", inversePrimary, inverseSurface)
    }

    private fun Color.relativeLuminance(): Double {
        fun linear(channel: Float): Double {
            val c = channel.toDouble()
            return if (c <= 0.04045) c / 12.92 else ((c + 0.055) / 1.055).pow(2.4)
        }
        return 0.2126 * linear(red) + 0.7152 * linear(green) + 0.0722 * linear(blue)
    }

    @Test
    fun brandColorsReplaceBaselinePurpleInBothSchemes() {
        assertThat(DarkColors.primary).isNotEqualTo(LightColors.primary)
        val baseline = listOf(
            Color(0xFF6750A4), Color(0xFFEADDFF), Color(0xFF21005D), Color(0xFFD0BCFF),
            Color(0xFF381E72), Color(0xFF4F378B), Color(0xFFE8DEF8), Color(0xFF1D192B),
            Color(0xFFCCC2DC), Color(0xFF332D41), Color(0xFF4A4458), Color(0xFF625B71),
        )
        for (scheme in listOf(LightColors, DarkColors)) {
            with(scheme) {
                val roles = listOf(
                    primary, onPrimary, primaryContainer, onPrimaryContainer, inversePrimary,
                    secondary, onSecondary, secondaryContainer, onSecondaryContainer,
                    tertiary, onTertiary, tertiaryContainer, onTertiaryContainer,
                    primaryFixed, primaryFixedDim, onPrimaryFixed, onPrimaryFixedVariant,
                    secondaryFixed, secondaryFixedDim, onSecondaryFixed, onSecondaryFixedVariant,
                    tertiaryFixed, tertiaryFixedDim, onTertiaryFixed, onTertiaryFixedVariant,
                    surface, onSurface, surfaceVariant, onSurfaceVariant, surfaceTint,
                    surfaceContainerLowest, surfaceContainerLow, surfaceContainer,
                    surfaceContainerHigh, surfaceContainerHighest, surfaceBright, surfaceDim,
                    background, onBackground, inverseSurface, inverseOnSurface, outline, outlineVariant,
                )
                assertThat(roles).containsNoneIn(baseline)
            }
        }
    }

    @Test
    fun onlySystemModeFollowsSystemTheme() {
        for (systemDark in listOf(false, true)) {
            assertThat(resolveDarkTheme(ThemeMode.System, systemDark)).isEqualTo(systemDark)
            assertThat(resolveDarkTheme(ThemeMode.Light, systemDark)).isFalse()
            assertThat(resolveDarkTheme(ThemeMode.Dark, systemDark)).isTrue()
        }
    }
}
