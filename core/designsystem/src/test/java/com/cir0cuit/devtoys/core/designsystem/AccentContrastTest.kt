package com.cir0cuit.devtoys.core.designsystem

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.pow

class AccentContrastTest {
    // Written from the WCAG 2.1 definitions of relative luminance and contrast ratio, independent of the theme's own code.
    private fun luminance(color: Color): Double {
        val argb = color.toArgb()
        fun channel(shift: Int): Double {
            val c = (argb shr shift and 0xFF) / 255.0
            return if (c <= 0.03928) c / 12.92 else ((c + 0.055) / 1.055).pow(2.4)
        }
        return 0.2126 * channel(16) + 0.7152 * channel(8) + 0.0722 * channel(0)
    }

    private fun contrast(a: Color, b: Color): Double {
        val (dark, light) = listOf(luminance(a), luminance(b)).sorted()
        return (light + 0.05) / (dark + 0.05)
    }

    private fun hue(color: Color): Double {
        val argb = color.toArgb()
        val (r, g, b) = listOf(16, 8, 0).map { (argb shr it and 0xFF) / 255.0 }
        val max = maxOf(r, g, b)
        val d = max - minOf(r, g, b)
        val sector = when (max) {
            r -> (g - b) / d
            g -> 2 + (b - r) / d
            else -> 4 + (r - g) / d
        }
        return (sector * 60 + 360) % 360
    }

    private fun forEveryTheme(check: (name: String, accent: Color, scheme: ColorScheme, highContrast: Boolean) -> Unit) {
        for (dark in listOf(false, true)) for (amoled in listOf(false, true)) for (highContrast in listOf(false, true)) {
            AccentPresets.forEachIndexed { i, (_, accent) ->
                val label = "accent $i dark=$dark amoled=$amoled highContrast=$highContrast"
                check(label, accent, adjustScheme(presetScheme(i, dark), dark, amoled, highContrast), highContrast)
            }
        }
    }

    @Test
    fun formulaMatchesPublishedValues() {
        assertEquals(21.0, contrast(Color.Black, Color.White), 0.001)
        assertEquals(4.54, contrast(Color(0xFF767676), Color.White), 0.005)
    }

    @Test
    fun everyPresetIsReadableAsTextAndAsButton() = forEveryTheme { name, _, scheme, highContrast ->
        val needed = if (highContrast) 7.0 else 4.5
        fun assertReadable(what: String, text: Color, background: Color) {
            val ratio = contrast(text, background)
            assertTrue("$name: $what has $ratio", ratio >= needed - 0.005)
        }
        for (accent in listOf(scheme.primary, scheme.secondary, scheme.tertiary)) {
            assertReadable("text on the page", accent, scheme.background)
            assertReadable("text on a card", accent, scheme.surfaceContainer)
            assertReadable("text on a code pane", accent, scheme.surfaceContainerLowest)
            assertReadable("text on a raised surface", accent, scheme.surfaceContainerHigh)
        }
        assertReadable("button label", scheme.onPrimary, scheme.primary)
        assertReadable("secondary button label", scheme.onSecondary, scheme.secondary)
        assertReadable("tertiary button label", scheme.onTertiary, scheme.tertiary)
        assertReadable("label on a tinted container", scheme.onPrimaryContainer, scheme.primaryContainer)
    }

    @Test
    fun everyPresetKeepsItsHue() = forEveryTheme { name, accent, scheme, _ ->
        if (accent != Color.Unspecified) {
            val difference = abs(hue(accent) - hue(scheme.primary)).let { minOf(it, 360 - it) }
            assertTrue("$name: hue moved by $difference degrees", difference <= 15)
        }
    }

    @Test
    fun elevatedSurfacesGetNoTint() = forEveryTheme { name, _, scheme, _ -> assertEquals(name, scheme.surface, scheme.surfaceTint) }
}
