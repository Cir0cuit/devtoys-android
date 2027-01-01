package com.cir0cuit.devtoys.core.designsystem

import android.os.Build
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

val PlexSans = FontFamily(
    Font(R.font.plex_sans_regular, FontWeight.Normal),
    Font(R.font.plex_sans_medium, FontWeight.Medium),
    Font(R.font.plex_sans_semibold, FontWeight.SemiBold),
)

val PlexMono = FontFamily(
    Font(R.font.plex_mono_regular, FontWeight.Normal),
    Font(R.font.plex_mono_medium, FontWeight.Medium),
)

/** Code and data text: inputs, outputs, hashes, tables. */
val CodeTextStyle = TextStyle(fontFamily = PlexMono, fontSize = 14.sp, lineHeight = 21.sp)

/** Recessed surface for code panes, darker than the page in both themes. */
val LocalSlabColor = staticCompositionLocalOf { Color.Unspecified }

private fun style(size: Int, line: Int, weight: FontWeight, tracking: Double = 0.0) = TextStyle(
    fontFamily = PlexSans, fontWeight = weight, fontSize = size.sp, lineHeight = line.sp, letterSpacing = tracking.sp
)

private val DevToysTypography = Typography(
    displaySmall = style(34, 40, FontWeight.SemiBold, -0.6),
    headlineSmall = style(24, 30, FontWeight.SemiBold, -0.3),
    titleLarge = style(20, 26, FontWeight.Medium, -0.2),
    titleMedium = style(16, 22, FontWeight.Medium),
    titleSmall = style(14, 20, FontWeight.Medium),
    bodyLarge = style(16, 24, FontWeight.Normal),
    bodyMedium = style(14, 20, FontWeight.Normal),
    bodySmall = style(12, 16, FontWeight.Normal),
    labelLarge = style(14, 20, FontWeight.Medium),
    labelMedium = style(12, 16, FontWeight.Medium),
    labelSmall = style(11, 16, FontWeight.Medium),
)

private val DevToysShapes = Shapes(
    extraSmall = RoundedCornerShape(4.dp),
    small = RoundedCornerShape(6.dp),
    medium = RoundedCornerShape(10.dp),
    large = RoundedCornerShape(16.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

private val Steel = object {
    val darkBackground = Color(0xFF15171A)
    val darkSurface = Color(0xFF1C1F23)
    val darkSurfaceHigh = Color(0xFF24282D)
    val darkOutline = Color(0xFF3A3F45)
    val darkInk = Color(0xFFE6E8EB)
    val darkMuted = Color(0xFF9AA1A9)
    val lightBackground = Color(0xFFF4F5F7)
    val lightSurface = Color(0xFFFFFFFF)
    val lightSurfaceHigh = Color(0xFFE9ECEF)
    val lightOutline = Color(0xFFC9CED4)
    val lightInk = Color(0xFF1A1D21)
    val lightMuted = Color(0xFF5F6670)
}

private val baseDark = darkColorScheme(
    background = Steel.darkBackground, onBackground = Steel.darkInk,
    surface = Steel.darkBackground, onSurface = Steel.darkInk,
    surfaceVariant = Steel.darkSurfaceHigh, onSurfaceVariant = Steel.darkMuted,
    surfaceContainerLowest = Color(0xFF0F1113), surfaceContainerLow = Steel.darkSurface,
    surfaceContainer = Steel.darkSurface, surfaceContainerHigh = Steel.darkSurfaceHigh,
    surfaceContainerHighest = Color(0xFF2C3136),
    outline = Steel.darkOutline, outlineVariant = Color(0xFF2C3136),
)

private val baseLight = lightColorScheme(
    background = Steel.lightBackground, onBackground = Steel.lightInk,
    surface = Steel.lightBackground, onSurface = Steel.lightInk,
    surfaceVariant = Steel.lightSurfaceHigh, onSurfaceVariant = Steel.lightMuted,
    surfaceContainerLowest = Steel.lightSurface, surfaceContainerLow = Steel.lightSurface,
    surfaceContainer = Steel.lightSurface, surfaceContainerHigh = Steel.lightSurfaceHigh,
    surfaceContainerHighest = Color(0xFFDDE1E5),
    outline = Steel.lightOutline, outlineVariant = Color(0xFFDDE1E5),
)

/** Accent presets in Settings order, each with its name; index 0 is dynamic color (system default). The theme shows them darker or lighter where text needs it. */
val AccentPresets: List<Pair<Int, Color>> = listOf(
    R.string.accent_dynamic to Color.Unspecified,
    R.string.accent_blue to Color(0xFF2F7DE1),
    R.string.accent_violet to Color(0xFF7C5CD6),
    R.string.accent_green to Color(0xFF2E9E5B),
    R.string.accent_orange to Color(0xFFE08A1E),
    R.string.accent_red to Color(0xFFDB4437),
    R.string.accent_yellow to Color(0xFFD7B21C),
    R.string.accent_teal to Color(0xFF13968A),
    R.string.accent_pink to Color(0xFFD9467F),
    R.string.accent_cyan to Color(0xFF119FB8),
    R.string.accent_indigo to Color(0xFF4A5BC4),
)

private fun ColorScheme.withAccent(accent: Color, dark: Boolean): ColorScheme {
    val onAccent = if (dark) Color(0xFF0F1113) else Color.White
    val container = accent.copy(alpha = if (dark) 0.24f else 0.16f).compositeOver(background)
    val onContainer = if (dark) Color.White else Color(0xFF101215)
    return copy(
        primary = accent, onPrimary = onAccent,
        primaryContainer = container, onPrimaryContainer = onContainer,
        secondary = accent, onSecondary = onAccent,
        secondaryContainer = container, onSecondaryContainer = onContainer,
        tertiary = accent, onTertiary = onAccent,
        tertiaryContainer = container, onTertiaryContainer = onContainer,
    )
}

/** WCAG contrast ratio of two opaque colors, from 1 to 21. */
private fun contrast(a: Color, b: Color): Float {
    val x = a.luminance() + 0.05f
    val y = b.luminance() + 0.05f
    return maxOf(x, y) / minOf(x, y)
}

/** Moves the accent roles toward black (light theme) or white (dark theme) just far enough to be read as text and as a button. */
private fun ColorScheme.readableAccents(dark: Boolean, ratio: Float): ColorScheme {
    val end = if (dark) Color.White else Color.Black
    // The neutral surface closest to the accents; the page and the cards contrast more.
    fun readable(accent: Color) =
        (0..50).asSequence().map { lerp(accent, end, it / 50f) }.firstOrNull { contrast(it, surfaceContainerHigh) >= ratio } ?: end
    fun inkOn(accent: Color, ink: Color) =
        if (contrast(accent, ink) >= ratio) ink else maxOf(Color.Black, Color.White, compareBy { contrast(accent, it) })
    val p = readable(primary)
    val s = readable(secondary)
    val t = readable(tertiary)
    return copy(
        primary = p, onPrimary = inkOn(p, onPrimary),
        secondary = s, onSecondary = inkOn(s, onSecondary),
        tertiary = t, onTertiary = inkOn(t, onTertiary),
    )
}

/** The final colors for [base], whose accent roles come from the wallpaper or from a preset. */
internal fun adjustScheme(base: ColorScheme, dark: Boolean, amoled: Boolean, highContrast: Boolean): ColorScheme {
    var scheme = base
    if (dark && amoled) {
        scheme = scheme.copy(
            background = Color.Black, surface = Color.Black,
            surfaceContainerLow = Color(0xFF0B0C0E), surfaceContainer = Color(0xFF0B0C0E),
            surfaceContainerLowest = Color(0xFF070809),
        )
    }
    if (highContrast) {
        val ink = if (dark) Color.White else Color.Black
        scheme = scheme.copy(
            onBackground = ink, onSurface = ink, onSurfaceVariant = ink,
            outline = ink, outlineVariant = if (dark) Color.LightGray else Color.DarkGray,
        )
    }
    // Without its own value surfaceTint is Material's purple, which colors every elevated surface.
    return scheme.readableAccents(dark, if (highContrast) 7f else 4.5f).copy(surfaceTint = scheme.surface)
}

/** Steel neutrals with the accent roles of preset [accent], or of Material's default for index 0. */
internal fun presetScheme(accent: Int, dark: Boolean): ColorScheme {
    val base = if (dark) baseDark else baseLight
    return if (accent in 1 until AccentPresets.size) base.withAccent(AccentPresets[accent].second, dark) else base
}

@Composable
fun DevToysTheme(
    darkTheme: Boolean,
    accent: Int,
    amoled: Boolean,
    highContrast: Boolean,
    content: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val base = if (accent == 0 && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        val dynamic = if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        // Keep the steel neutrals; take only the accent roles from the wallpaper.
        (if (darkTheme) baseDark else baseLight).copy(
            primary = dynamic.primary, onPrimary = dynamic.onPrimary,
            primaryContainer = dynamic.primaryContainer, onPrimaryContainer = dynamic.onPrimaryContainer,
            secondary = dynamic.secondary, onSecondary = dynamic.onSecondary,
            secondaryContainer = dynamic.secondaryContainer, onSecondaryContainer = dynamic.onSecondaryContainer,
            tertiary = dynamic.tertiary, onTertiary = dynamic.onTertiary,
            tertiaryContainer = dynamic.tertiaryContainer, onTertiaryContainer = dynamic.onTertiaryContainer,
        )
    } else {
        presetScheme(accent, darkTheme)
    }
    val scheme = adjustScheme(base, darkTheme, amoled, highContrast)
    val slab = if (darkTheme) scheme.surfaceContainerLowest else scheme.surfaceContainerHigh

    CompositionLocalProvider(LocalSlabColor provides slab) {
        MaterialTheme(colorScheme = scheme, typography = DevToysTypography, shapes = DevToysShapes, content = content)
    }
}
