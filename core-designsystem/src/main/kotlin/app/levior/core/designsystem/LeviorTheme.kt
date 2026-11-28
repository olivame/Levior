package app.levior.core.designsystem

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

object LeviorPalette {
    val CeramicWhite = Color(0xFFFAFBFC)
    val PureWhite = Color(0xFFFFFFFF)
    val HairlineLight = Color(0xFFE2E8F0)
    val Graphite = Color(0xFF14171D)
    val DeepInk = Color(0xFF1D232E)
    val SlateSecondary = Color(0xFF475569)
    val GlassSecondaryLight = Color(0xFF3E4857)
    val RingGray = Color(0xFF94A3B8)

    // Refined Apple Cobalt Blue accent (replaces green-teal across all controls)
    val CobaltLight = Color(0xFF007AFF)
    val CobaltSoftLight = Color(0xFFEAF3FF)
    val ErrorLight = Color(0xFFDC2626)

    val DarkSurface = Color(0xFF14161B)
    val DarkContainer = Color(0xFF1C2028)
    val HairlineDark = Color(0xFF2A2F3A)
    val DarkOnSurface = Color(0xFFF4F6FA)
    val DarkSecondary = Color(0xFFD6DEE8)
    val CobaltDark = Color(0xFF3B9EFF)
    val CobaltSoftDark = Color(0xFF132944)
    val ErrorDark = Color(0xFFEF4444)
}

@Immutable
data class LeviorExtendedColors(
    val hairline: Color,
    val secondaryText: Color,
    val accent: Color,
    val accentSoft: Color,
    val ctaContainer: Color,
    val ctaContent: Color,
    val stopContainer: Color,
    val stopContent: Color,
    val glassChromeTint: Color,
    val glassSheetTint: Color,
    val glassHighlightBorder: Color,
    val glassOuterBorder: Color,
    val glassTextShadow: Shadow,
    val isDark: Boolean,
    val isGlassHud: Boolean,
)

private val DarkTextShadow = Shadow(
    color = Color.Black.copy(alpha = 0.55f),
    offset = Offset(0f, 1f),
    blurRadius = 4f,
)

private fun buildExtendedColors(darkTheme: Boolean, glassHud: Boolean): LeviorExtendedColors {
    return if (darkTheme) {
        LeviorExtendedColors(
            hairline = Color.White.copy(alpha = if (glassHud) 0.22f else 0.14f),
            secondaryText = LeviorPalette.DarkSecondary,
            accent = LeviorPalette.CobaltDark,
            accentSoft = LeviorPalette.CobaltSoftDark,
            ctaContainer = Color(0xFFF8FAFC),
            ctaContent = LeviorPalette.Graphite,
            stopContainer = LeviorPalette.ErrorDark,
            stopContent = Color.White,
            glassChromeTint = Color(0xFF090C12).copy(alpha = 0.02f),
            glassSheetTint = Color(0xFF0B0F17).copy(alpha = 0.03f),
            glassHighlightBorder = Color.White.copy(alpha = 0.40f),
            glassOuterBorder = Color.White.copy(alpha = 0.14f),
            glassTextShadow = if (glassHud) DarkTextShadow else Shadow.None,
            isDark = true,
            isGlassHud = glassHud,
        )
    } else {
        LeviorExtendedColors(
            hairline = if (glassHud) Color(0xFF1D232E).copy(alpha = 0.12f) else LeviorPalette.HairlineLight,
            secondaryText = if (glassHud) LeviorPalette.GlassSecondaryLight else LeviorPalette.SlateSecondary,
            accent = LeviorPalette.CobaltLight,
            accentSoft = LeviorPalette.CobaltSoftLight,
            ctaContainer = LeviorPalette.Graphite,
            ctaContent = Color.White,
            stopContainer = LeviorPalette.ErrorLight,
            stopContent = Color.White,
            glassChromeTint = LeviorPalette.PureWhite.copy(alpha = 0.02f),
            glassSheetTint = LeviorPalette.CeramicWhite.copy(alpha = 0.03f),
            glassHighlightBorder = Color.White.copy(alpha = 0.82f),
            glassOuterBorder = Color(0xFF1D232E).copy(alpha = 0.12f),
            // No white glow halo on light mode: crisp, calm editorial matte ink over smooth Gaussian blur
            glassTextShadow = Shadow.None,
            isDark = false,
            isGlassHud = glassHud,
        )
    }
}

val LocalLeviorColors = staticCompositionLocalOf { buildExtendedColors(darkTheme = false, glassHud = false) }

private val LightScheme = lightColorScheme(
    primary = LeviorPalette.CobaltLight,
    onPrimary = Color.White,
    primaryContainer = LeviorPalette.CobaltSoftLight,
    onPrimaryContainer = Color(0xFF004999),
    secondary = LeviorPalette.Graphite,
    onSecondary = Color.White,
    background = LeviorPalette.CeramicWhite,
    onBackground = LeviorPalette.DeepInk,
    surface = LeviorPalette.CeramicWhite,
    onSurface = LeviorPalette.DeepInk,
    surfaceVariant = LeviorPalette.PureWhite,
    onSurfaceVariant = LeviorPalette.SlateSecondary,
    surfaceContainerHighest = LeviorPalette.HairlineLight,
    outline = LeviorPalette.HairlineLight,
    error = LeviorPalette.ErrorLight,
)

private val DarkScheme = darkColorScheme(
    primary = LeviorPalette.CobaltDark,
    onPrimary = Color.White,
    primaryContainer = LeviorPalette.CobaltSoftDark,
    onPrimaryContainer = Color(0xFFBFDBFE),
    secondary = Color(0xFFF8FAFC),
    onSecondary = LeviorPalette.Graphite,
    background = LeviorPalette.DarkSurface,
    onBackground = LeviorPalette.DarkOnSurface,
    surface = LeviorPalette.DarkSurface,
    onSurface = LeviorPalette.DarkOnSurface,
    surfaceVariant = LeviorPalette.DarkContainer,
    onSurfaceVariant = LeviorPalette.DarkSecondary,
    surfaceContainerHighest = LeviorPalette.HairlineDark,
    outline = LeviorPalette.HairlineDark,
    error = LeviorPalette.ErrorDark,
)

object LeviorTypography {
    val CoordinateMono = TextStyle(
        fontFamily = FontFamily.Monospace,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        letterSpacing = (-0.2).sp,
        fontFeatureSettings = "tnum",
    )

    val CoordinateLarge = TextStyle(
        fontFamily = FontFamily.Monospace,
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp,
        lineHeight = 19.sp,
        letterSpacing = (-0.3).sp,
        fontFeatureSettings = "tnum",
    )

    fun build(shadow: Shadow = Shadow.None): Typography = Typography(
        headlineSmall = TextStyle(
            fontWeight = FontWeight.SemiBold,
            fontSize = 20.sp,
            lineHeight = 26.sp,
            letterSpacing = (-0.4).sp,
            shadow = shadow,
        ),
        titleMedium = TextStyle(
            fontWeight = FontWeight.SemiBold,
            fontSize = 16.sp,
            lineHeight = 22.sp,
            letterSpacing = (-0.2).sp,
            shadow = shadow,
        ),
        titleSmall = TextStyle(
            fontWeight = FontWeight.Medium,
            fontSize = 14.sp,
            lineHeight = 20.sp,
            shadow = shadow,
        ),
        bodyMedium = TextStyle(
            fontWeight = FontWeight.Normal,
            fontSize = 14.sp,
            lineHeight = 20.sp,
            shadow = shadow,
        ),
        bodySmall = TextStyle(
            fontWeight = FontWeight.Normal,
            fontSize = 12.sp,
            lineHeight = 16.sp,
            shadow = shadow,
        ),
        labelMedium = TextStyle(
            fontWeight = FontWeight.Medium,
            fontSize = 12.sp,
            lineHeight = 16.sp,
            letterSpacing = 0.2.sp,
            shadow = shadow,
        ),
    )

    val Default = build(Shadow.None)
}

@Composable
fun LeviorTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    glassHud: Boolean = false,
    content: @Composable () -> Unit,
) {
    val colorScheme = if (darkTheme) DarkScheme else LightScheme
    val extended = remember(darkTheme, glassHud) { buildExtendedColors(darkTheme, glassHud) }
    val typography = remember(extended.glassTextShadow) { LeviorTypography.build(extended.glassTextShadow) }

    CompositionLocalProvider(LocalLeviorColors provides extended) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = typography,
        ) {
            CompositionLocalProvider(
                LocalContentColor provides colorScheme.onSurface,
                content = content,
            )
        }
    }
}
