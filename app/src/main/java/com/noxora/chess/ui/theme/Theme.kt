package com.noxora.chess.ui.theme

import android.os.Build
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.core.graphics.ColorUtils
import com.noxora.chess.R

enum class AppThemeId(
    val key: String,
    val labelRes: Int,
    val swatch: Color,
    val accentHex: Int
) {
    RUBY("ruby", R.string.theme_ruby, Color(0xFFE11D48), 0xFFE11D48.toInt()),
    OCEAN("ocean", R.string.theme_ocean, Color(0xFF0A84FF), 0xFF0A84FF.toInt()),
    EMERALD("emerald", R.string.theme_emerald, Color(0xFF10B981), 0xFF10B981.toInt()),
    AMBER("amber", R.string.theme_amber, Color(0xFFF59E0B), 0xFFF59E0B.toInt()),
    VIOLET("violet", R.string.theme_violet, Color(0xFF8B5CF6), 0xFF8B5CF6.toInt()),
    DYNAMIC("dynamic", R.string.theme_dynamic, Color(0xFFE11D48), 0xFFE11D48.toInt()),
    CUSTOM("custom", R.string.theme_custom, Color(0xFFFF2D55), 0xFFFF2D55.toInt());

    fun effectiveAccent(customColorArgb: Int): Int =
        if (this == CUSTOM) (customColorArgb or 0xFF000000.toInt()) else accentHex

    companion object {
        const val DEFAULT_CUSTOM_COLOR = 0xFFFF2D55.toInt()
        fun fromKey(key: String?): AppThemeId =
            entries.firstOrNull { it.key == key } ?: RUBY
    }
}

object ChessStatusColors {
    val OkDark = Color(0xFF34D399)
    val OkContainerDark = Color(0xFF064E3B)
    val OkLight = Color(0xFF047857)
    val OkContainerLight = Color(0xFFD1FAE5)

    val WarnDark = Color(0xFFFBBF24)
    val WarnContainerDark = Color(0xFF78350F)
    val WarnLight = Color(0xFFB45309)
    val WarnContainerLight = Color(0xFFFEF3C7)

    val BoardLight = Color(0xFFEBECD0)
    val BoardDark = Color(0xFF739552)
    val BoardHighlightLight = Color(0xFFBACF52)
    val BoardHighlightDark = Color(0xFF8AA836)
}

val RubyFontFamily = FontFamily(
    Font(R.font.noxora_medium, FontWeight.Medium),
    Font(R.font.noxora_semibold, FontWeight.SemiBold)
)

private fun rubyDarkScheme() = darkColorScheme(
    primary = Color(0xFFFF8A9B),
    onPrimary = Color(0xFF670022),
    primaryContainer = Color(0xFF910033),
    onPrimaryContainer = Color(0xFFFFD9DD),
    secondary = Color(0xFFE6BDC2),
    onSecondary = Color(0xFF44292E),
    secondaryContainer = Color(0xFF5D3F44),
    onSecondaryContainer = Color(0xFFFFD9DD),
    tertiary = Color(0xFFF0BE82),
    background = Color(0xFF1A1113),
    onBackground = Color(0xFFF0DEE0),
    surface = Color(0xFF1A1113),
    onSurface = Color(0xFFF0DEE0),
    surfaceVariant = Color(0xFF524345),
    onSurfaceVariant = Color(0xFFD7C1C4),
    surfaceContainerLowest = Color(0xFF140C0E),
    surfaceContainerLow = Color(0xFF22191B),
    surfaceContainer = Color(0xFF271D1F),
    surfaceContainerHigh = Color(0xFF322729),
    surfaceContainerHighest = Color(0xFF3D3234),
    outline = Color(0xFF9F8C8E),
    outlineVariant = Color(0xFF524345),
    error = Color(0xFFFFB4AB),
    errorContainer = Color(0xFF93000A),
    onErrorContainer = Color(0xFFFFDAD6)
)

private fun rubyLightScheme() = lightColorScheme(
    primary = Color(0xFFBE123C),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFFFD9DD),
    onPrimaryContainer = Color(0xFF400012),
    secondary = Color(0xFF76565B),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFFFD9DD),
    onSecondaryContainer = Color(0xFF2C1519),
    tertiary = Color(0xFF7A5900),
    background = Color(0xFFFFF8F7),
    onBackground = Color(0xFF22191B),
    surface = Color(0xFFFFF8F7),
    onSurface = Color(0xFF22191B),
    surfaceVariant = Color(0xFFF3DDE0),
    onSurfaceVariant = Color(0xFF524345),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFFFF0F1),
    surfaceContainer = Color(0xFFF9EAEC),
    surfaceContainerHigh = Color(0xFFF3E4E6),
    surfaceContainerHighest = Color(0xFFEDDEE0),
    outline = Color(0xFF847375),
    outlineVariant = Color(0xFFD7C1C4),
    error = Color(0xFFBA1A1A),
    errorContainer = Color(0xFFFFDAD6),
    onErrorContainer = Color(0xFF410002)
)

private fun oceanDarkScheme() = darkColorScheme(
    primary = Color(0xFF8CC2FF),
    onPrimary = Color(0xFF00315F),
    primaryContainer = Color(0xFF004885),
    onPrimaryContainer = Color(0xFFD3E4FF),
    secondary = Color(0xFFBAC8DC),
    secondaryContainer = Color(0xFF3B4858),
    onSecondaryContainer = Color(0xFFD6E4F8),
    background = Color(0xFF101318),
    onBackground = Color(0xFFE0E2E9),
    surface = Color(0xFF101318),
    onSurface = Color(0xFFE0E2E9),
    surfaceVariant = Color(0xFF43474E),
    onSurfaceVariant = Color(0xFFC3C6CF),
    surfaceContainerLow = Color(0xFF181C21),
    surfaceContainer = Color(0xFF1C2025),
    surfaceContainerHigh = Color(0xFF262A30),
    surfaceContainerHighest = Color(0xFF31353B),
    outlineVariant = Color(0xFF43474E)
)

private fun oceanLightScheme() = lightColorScheme(
    primary = Color(0xFF0B5CAD),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFD3E4FF),
    onPrimaryContainer = Color(0xFF001C39),
    secondary = Color(0xFF535F70),
    secondaryContainer = Color(0xFFD6E4F8),
    onSecondaryContainer = Color(0xFF101C2B),
    background = Color(0xFFF8F9FF),
    onBackground = Color(0xFF191C20),
    surface = Color(0xFFF8F9FF),
    onSurface = Color(0xFF191C20),
    surfaceContainerLow = Color(0xFFF2F3FA),
    surfaceContainer = Color(0xFFECEDF4),
    surfaceContainerHigh = Color(0xFFE6E8EE),
    surfaceContainerHighest = Color(0xFFE0E2E9),
    outlineVariant = Color(0xFFC3C6CF)
)

private fun emeraldDarkScheme() = darkColorScheme(
    primary = Color(0xFF6DDAB0),
    onPrimary = Color(0xFF003825),
    primaryContainer = Color(0xFF005138),
    onPrimaryContainer = Color(0xFF8BF7CB),
    secondary = Color(0xFFB3CCC0),
    secondaryContainer = Color(0xFF364B41),
    onSecondaryContainer = Color(0xFFCFE8DB),
    background = Color(0xFF0E1512),
    onBackground = Color(0xFFDDE4DF),
    surface = Color(0xFF0E1512),
    onSurface = Color(0xFFDDE4DF),
    surfaceContainerLow = Color(0xFF161D1A),
    surfaceContainer = Color(0xFF1A211E),
    surfaceContainerHigh = Color(0xFF252B28),
    surfaceContainerHighest = Color(0xFF303633),
    outlineVariant = Color(0xFF404944)
)

private fun emeraldLightScheme() = lightColorScheme(
    primary = Color(0xFF047857),
    onPrimary = Color.White,
    primaryContainer = Color(0xFF8BF7CB),
    onPrimaryContainer = Color(0xFF002114),
    secondary = Color(0xFF4C6358),
    secondaryContainer = Color(0xFFCFE8DB),
    onSecondaryContainer = Color(0xFF092017),
    background = Color(0xFFF5FBF7),
    onBackground = Color(0xFF171D1A),
    surface = Color(0xFFF5FBF7),
    onSurface = Color(0xFF171D1A),
    surfaceContainerLow = Color(0xFFEFF5F1),
    surfaceContainer = Color(0xFFE9EFEB),
    surfaceContainerHigh = Color(0xFFE3EAE6),
    surfaceContainerHighest = Color(0xFFDDE4E0),
    outlineVariant = Color(0xFFBFC9C2)
)

private fun amberDarkScheme() = darkColorScheme(
    primary = Color(0xFFF8BE4B),
    onPrimary = Color(0xFF422C00),
    primaryContainer = Color(0xFF5F4100),
    onPrimaryContainer = Color(0xFFFFDEA0),
    secondary = Color(0xFFDCC39A),
    secondaryContainer = Color(0xFF554424),
    onSecondaryContainer = Color(0xFFF9DFB5),
    background = Color(0xFF17130C),
    onBackground = Color(0xFFEAE1D5),
    surface = Color(0xFF17130C),
    onSurface = Color(0xFFEAE1D5),
    surfaceContainerLow = Color(0xFF1F1B14),
    surfaceContainer = Color(0xFF231F18),
    surfaceContainerHigh = Color(0xFF2E2921),
    surfaceContainerHighest = Color(0xFF39342C),
    outlineVariant = Color(0xFF4E4639)
)

private fun amberLightScheme() = lightColorScheme(
    primary = Color(0xFF9A5B00),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFFFDEA0),
    onPrimaryContainer = Color(0xFF271900),
    secondary = Color(0xFF6F5B3B),
    secondaryContainer = Color(0xFFF9DFB5),
    onSecondaryContainer = Color(0xFF271902),
    background = Color(0xFFFFF8F2),
    onBackground = Color(0xFF211B13),
    surface = Color(0xFFFFF8F2),
    onSurface = Color(0xFF211B13),
    surfaceContainerLow = Color(0xFFFAF2E8),
    surfaceContainer = Color(0xFFF4ECE2),
    surfaceContainerHigh = Color(0xFFEEE6DC),
    surfaceContainerHighest = Color(0xFFE9E1D6),
    outlineVariant = Color(0xFFD3C5B4)
)

private fun violetDarkScheme() = darkColorScheme(
    primary = Color(0xFFCBB6FF),
    onPrimary = Color(0xFF371184),
    primaryContainer = Color(0xFF4F2B9B),
    onPrimaryContainer = Color(0xFFE8DDFF),
    secondary = Color(0xFFCCC2DB),
    secondaryContainer = Color(0xFF4A4358),
    onSecondaryContainer = Color(0xFFE8DEF8),
    background = Color(0xFF14121A),
    onBackground = Color(0xFFE6E0EC),
    surface = Color(0xFF14121A),
    onSurface = Color(0xFFE6E0EC),
    surfaceContainerLow = Color(0xFF1C1A22),
    surfaceContainer = Color(0xFF201E26),
    surfaceContainerHigh = Color(0xFF2B2831),
    surfaceContainerHighest = Color(0xFF36333C),
    outlineVariant = Color(0xFF48454F)
)

private fun violetLightScheme() = lightColorScheme(
    primary = Color(0xFF6743B5),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFE8DDFF),
    onPrimaryContainer = Color(0xFF21005E),
    secondary = Color(0xFF625B71),
    secondaryContainer = Color(0xFFE8DEF8),
    onSecondaryContainer = Color(0xFF1D192B),
    background = Color(0xFFFCF7FF),
    onBackground = Color(0xFF1D1A22),
    surface = Color(0xFFFCF7FF),
    onSurface = Color(0xFF1D1A22),
    surfaceContainerLow = Color(0xFFF6F1FA),
    surfaceContainer = Color(0xFFF0EBF4),
    surfaceContainerHigh = Color(0xFFEBE6EE),
    surfaceContainerHighest = Color(0xFFE5E0E9),
    outlineVariant = Color(0xFFCAC4D0)
)

private fun hslColor(h: Float, s: Float, l: Float): Color =
    Color(ColorUtils.HSLToColor(floatArrayOf(((h % 360f) + 360f) % 360f, s.coerceIn(0f, 1f), l.coerceIn(0f, 1f))))

private fun onColorFor(bg: Color): Color =
    if (ColorUtils.calculateLuminance(bg.toArgb()) > 0.42) Color(0xFF111111) else Color.White

private fun customDarkScheme(seedArgb: Int): ColorScheme {
    val hsl = FloatArray(3)
    ColorUtils.colorToHSL(seedArgb or 0xFF000000.toInt(), hsl)
    val h = hsl[0]
    val s = hsl[1].coerceIn(0.15f, 1f)
    val primary = hslColor(h, (s * 0.92f).coerceIn(0.35f, 0.95f), 0.72f)
    val primaryContainer = hslColor(h, (s * 0.75f).coerceIn(0.20f, 0.85f), 0.27f)
    val onPrimaryContainer = hslColor(h, (s * 0.80f).coerceIn(0.25f, 0.95f), 0.90f)
    val secondary = hslColor(h, (s * 0.30f).coerceIn(0.08f, 0.45f), 0.78f)
    val secondaryContainer = hslColor(h, (s * 0.25f).coerceIn(0.08f, 0.40f), 0.26f)
    val tertiary = hslColor(h + 42f, (s * 0.65f).coerceIn(0.25f, 0.80f), 0.76f)
    val bg = hslColor(h, (s * 0.22f).coerceIn(0.05f, 0.24f), 0.08f)
    return darkColorScheme(
        primary = primary,
        onPrimary = onColorFor(primary),
        primaryContainer = primaryContainer,
        onPrimaryContainer = onPrimaryContainer,
        secondary = secondary,
        onSecondary = onColorFor(secondary),
        secondaryContainer = secondaryContainer,
        onSecondaryContainer = hslColor(h, (s * 0.40f).coerceIn(0.10f, 0.50f), 0.90f),
        tertiary = tertiary,
        background = bg,
        onBackground = hslColor(h, 0.14f, 0.92f),
        surface = bg,
        onSurface = hslColor(h, 0.14f, 0.92f),
        surfaceVariant = hslColor(h, 0.14f, 0.28f),
        onSurfaceVariant = hslColor(h, 0.16f, 0.78f),
        surfaceContainerLowest = hslColor(h, (s * 0.22f).coerceIn(0.04f, 0.22f), 0.06f),
        surfaceContainerLow = hslColor(h, (s * 0.20f).coerceIn(0.05f, 0.22f), 0.11f),
        surfaceContainer = hslColor(h, (s * 0.19f).coerceIn(0.05f, 0.21f), 0.13f),
        surfaceContainerHigh = hslColor(h, (s * 0.18f).coerceIn(0.05f, 0.20f), 0.17f),
        surfaceContainerHighest = hslColor(h, (s * 0.16f).coerceIn(0.05f, 0.19f), 0.21f),
        outline = hslColor(h, 0.14f, 0.56f),
        outlineVariant = hslColor(h, 0.14f, 0.28f)
    )
}

private fun customLightScheme(seedArgb: Int): ColorScheme {
    val hsl = FloatArray(3)
    ColorUtils.colorToHSL(seedArgb or 0xFF000000.toInt(), hsl)
    val h = hsl[0]
    val s = hsl[1].coerceIn(0.18f, 1f)
    val primary = hslColor(h, (s * 0.90f).coerceIn(0.35f, 0.95f), 0.39f)
    val primaryContainer = hslColor(h, (s * 0.80f).coerceIn(0.28f, 0.92f), 0.90f)
    val onPrimaryContainer = hslColor(h, (s * 0.80f).coerceIn(0.25f, 0.95f), 0.14f)
    val secondary = hslColor(h, (s * 0.28f).coerceIn(0.10f, 0.42f), 0.38f)
    val secondaryContainer = hslColor(h, (s * 0.36f).coerceIn(0.12f, 0.55f), 0.90f)
    val tertiary = hslColor(h + 42f, (s * 0.65f).coerceIn(0.25f, 0.80f), 0.38f)
    val bg = hslColor(h, (s * 0.28f).coerceIn(0.06f, 0.30f), 0.98f)
    return lightColorScheme(
        primary = primary,
        onPrimary = onColorFor(primary),
        primaryContainer = primaryContainer,
        onPrimaryContainer = onPrimaryContainer,
        secondary = secondary,
        onSecondary = onColorFor(secondary),
        secondaryContainer = secondaryContainer,
        onSecondaryContainer = hslColor(h, 0.30f, 0.15f),
        tertiary = tertiary,
        background = bg,
        onBackground = hslColor(h, 0.18f, 0.12f),
        surface = bg,
        onSurface = hslColor(h, 0.18f, 0.12f),
        surfaceVariant = hslColor(h, 0.20f, 0.90f),
        onSurfaceVariant = hslColor(h, 0.16f, 0.30f),
        surfaceContainerLowest = Color.White,
        surfaceContainerLow = hslColor(h, (s * 0.26f).coerceIn(0.06f, 0.28f), 0.96f),
        surfaceContainer = hslColor(h, (s * 0.24f).coerceIn(0.06f, 0.26f), 0.94f),
        surfaceContainerHigh = hslColor(h, (s * 0.22f).coerceIn(0.06f, 0.24f), 0.91f),
        surfaceContainerHighest = hslColor(h, (s * 0.20f).coerceIn(0.05f, 0.22f), 0.89f),
        outline = hslColor(h, 0.14f, 0.48f),
        outlineVariant = hslColor(h, 0.18f, 0.80f)
    )
}

private val RubyTypography = Typography(
    headlineLarge = TextStyle(
        fontFamily = RubyFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 28.sp,
        lineHeight = 34.sp
    ),
    headlineMedium = TextStyle(
        fontFamily = RubyFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 22.sp,
        lineHeight = 28.sp
    ),
    titleMedium = TextStyle(
        fontFamily = RubyFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 15.sp,
        lineHeight = 21.sp
    ),
    titleSmall = TextStyle(
        fontFamily = RubyFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 13.sp,
        lineHeight = 18.sp
    ),
    bodyMedium = TextStyle(
        fontFamily = RubyFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 14.sp,
        lineHeight = 20.sp
    ),
    bodySmall = TextStyle(
        fontFamily = RubyFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 16.sp
    ),
    labelLarge = TextStyle(
        fontFamily = RubyFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp,
        lineHeight = 20.sp
    ),
    labelMedium = TextStyle(
        fontFamily = RubyFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 12.sp,
        lineHeight = 16.sp
    ),
    labelSmall = TextStyle(
        fontFamily = RubyFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 11.sp,
        letterSpacing = 1.1.sp,
        lineHeight = 14.sp
    )
)

@Composable
fun ChessBlossomTheme(
    themeId: AppThemeId = AppThemeId.RUBY,
    customColorArgb: Int = AppThemeId.DEFAULT_CUSTOM_COLOR,
    darkMode: Boolean = true,
    content: @Composable () -> Unit
) {
    val context = LocalContext.current
    val scheme: ColorScheme = when (themeId) {
        AppThemeId.DYNAMIC -> {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                if (darkMode) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
            } else {
                if (darkMode) rubyDarkScheme() else rubyLightScheme()
            }
        }
        AppThemeId.CUSTOM -> if (darkMode) customDarkScheme(customColorArgb) else customLightScheme(customColorArgb)
        AppThemeId.RUBY -> if (darkMode) rubyDarkScheme() else rubyLightScheme()
        AppThemeId.OCEAN -> if (darkMode) oceanDarkScheme() else oceanLightScheme()
        AppThemeId.EMERALD -> if (darkMode) emeraldDarkScheme() else emeraldLightScheme()
        AppThemeId.AMBER -> if (darkMode) amberDarkScheme() else amberLightScheme()
        AppThemeId.VIOLET -> if (darkMode) violetDarkScheme() else violetLightScheme()
    }
    MaterialTheme(
        colorScheme = scheme,
        typography = RubyTypography,
        content = content
    )
}
