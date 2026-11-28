package app.levior.core.designsystem

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.dp
import dev.chrisbanes.haze.HazeInput
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.blur.HazeBlurStyle
import dev.chrisbanes.haze.blur.hazeBlur
import dev.chrisbanes.haze.hazeSource

enum class LeviorGlassTier {
    /** Floating pills & map tool controls: 95% crystal-clear liquid frosted glass. */
    CHROME,

    /** Floating anchor card, search panel & 2/3 sidebar: 94-95% transparent liquid frosted glass. */
    SHEET,
}

@Composable
fun rememberLeviorHazeState(): HazeState = remember { HazeState() }

fun Modifier.leviorGlassSource(hazeState: HazeState): Modifier = this.hazeSource(state = hazeState)

/**
 * 95% transparent liquid frosted-glass surface powered by Haze 2.1.0,
 * paired with crisp refractive borders and adaptive optical text shadow for legibility over any map.
 * When glassEnabled is false, cleanly degrades to a solid matte Ceramic/Graphite surface with zero flicker.
 */
@Composable
fun LeviorGlassSurface(
    hazeState: HazeState?,
    shape: Shape,
    modifier: Modifier = Modifier,
    tier: LeviorGlassTier = LeviorGlassTier.CHROME,
    glassEnabled: Boolean = true,
    solidBlendFraction: Float = 0f,
    content: @Composable BoxScope.() -> Unit,
) {
    val leviorColors = LocalLeviorColors.current
    val blend = solidBlendFraction.coerceIn(0f, 1f)
    val supportsHardwareBlur = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    val useRealBlur = glassEnabled && supportsHardwareBlur && hazeState != null && blend < 0.96f

    val baseTint = when (tier) {
        LeviorGlassTier.CHROME -> leviorColors.glassChromeTint
        LeviorGlassTier.SHEET -> leviorColors.glassSheetTint
    }
    val solidSurface = if (leviorColors.isDark) LeviorPalette.DarkSurface else LeviorPalette.PureWhite
    val fallbackAlpha = if (!glassEnabled) {
        0.97f
    } else if (tier == LeviorGlassTier.CHROME) {
        0.82f
    } else {
        0.88f
    }

    val centerAlpha = if (useRealBlur) {
        (baseTint.alpha + (1f - baseTint.alpha) * blend).coerceIn(0f, 1f)
    } else {
        (fallbackAlpha + (1f - fallbackAlpha) * blend).coerceIn(0f, 1f)
    }

    // Ultra-crystal ~97-98% transparent liquid glass fill with whisper-thin specular top sheen
    val glassFillBrush = if (useRealBlur) {
        Brush.verticalGradient(
            colors = listOf(
                solidSurface.copy(alpha = (centerAlpha + 0.02f).coerceAtMost(1f)),
                solidSurface.copy(alpha = centerAlpha.coerceAtLeast(0.015f)),
            )
        )
    } else {
        Brush.verticalGradient(
            colors = listOf(
                solidSurface.copy(alpha = centerAlpha),
                solidSurface.copy(alpha = centerAlpha),
            )
        )
    }

    val blurRadius = if (tier == LeviorGlassTier.CHROME) 12.dp else 15.dp
    val blurStyle = remember(blurRadius) {
        HazeBlurStyle {
            blurRadius(blurRadius)
        }
    }

    val borderBrush = if (useRealBlur) {
        Brush.verticalGradient(
            colors = listOf(
                leviorColors.glassHighlightBorder,
                leviorColors.glassOuterBorder,
            )
        )
    } else {
        Brush.verticalGradient(
            colors = listOf(leviorColors.hairline, leviorColors.hairline)
        )
    }

    val blurModifier = if (useRealBlur && hazeState != null) {
        Modifier.hazeBlur(
            input = HazeInput.Sources(hazeState),
            style = blurStyle,
        )
    } else {
        Modifier
    }

    Box(
        modifier = modifier
            .clip(shape)
            .then(blurModifier)
            .background(glassFillBrush)
            .border(width = 1.dp, brush = borderBrush, shape = shape),
    ) {
        CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onSurface) {
            content()
        }
    }
}
