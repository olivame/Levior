package app.levior.core.designsystem

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Breathing semantic status dot: slate-teal pulse when actively mocking, muted slate when idle.
 */
@Composable
fun LeviorStatusDot(
    active: Boolean,
    paused: Boolean = false,
    modifier: Modifier = Modifier,
    size: Dp = 10.dp,
) {
    val colors = LocalLeviorColors.current
    val baseColor = when {
        active && !paused -> colors.accent
        active && paused -> Color(0xFFF59E0B)
        else -> LeviorPalette.RingGray
    }

    val pulseAlpha = if (active && !paused) {
        val transition = rememberInfiniteTransition(label = "levior_status_pulse")
        val anim by transition.animateFloat(
            initialValue = 0.45f,
            targetValue = 0.0f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1600, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "pulse_alpha",
        )
        anim
    } else {
        0f
    }

    val pulseScale = if (active && !paused) {
        val transition = rememberInfiniteTransition(label = "levior_status_scale")
        val anim by transition.animateFloat(
            initialValue = 0.55f,
            targetValue = 1.0f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1600, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "pulse_scale",
        )
        anim
    } else {
        0.55f
    }

    Box(modifier = modifier.size(size * 2f), contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.size(size * 2f)) {
            if (active && !paused) {
                drawCircle(
                    color = baseColor.copy(alpha = pulseAlpha),
                    radius = (this.size.minDimension / 2f) * pulseScale,
                )
            }
            drawCircle(
                color = baseColor,
                radius = size.toPx() / 2f,
            )
        }
    }
}

@Composable
fun LeviorHairlineCard(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(16.dp),
    containerColor: Color = MaterialTheme.colorScheme.surfaceVariant,
    content: @Composable () -> Unit,
) {
    val leviorColors = LocalLeviorColors.current
    Surface(
        modifier = modifier,
        shape = shape,
        color = containerColor,
        border = BorderStroke(1.dp, leviorColors.hairline),
        content = content,
    )
}

@Composable
fun LeviorPillButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    isActiveDestructive: Boolean = false,
    enabled: Boolean = true,
    content: @Composable RowScope.() -> Unit,
) {
    val leviorColors = LocalLeviorColors.current
    val container = if (isActiveDestructive) {
        leviorColors.stopContainer
    } else {
        leviorColors.ctaContainer
    }
    val onContainer = if (isActiveDestructive) {
        leviorColors.stopContent
    } else {
        leviorColors.ctaContent
    }

    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier,
        shape = CircleShape,
        colors = ButtonDefaults.buttonColors(
            containerColor = container,
            contentColor = onContainer,
        ),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
        elevation = ButtonDefaults.buttonElevation(defaultElevation = 0.dp, pressedElevation = 0.dp),
    ) {
        MaterialTheme(
            colorScheme = MaterialTheme.colorScheme,
            typography = LeviorTypography.Default,
        ) {
            ProvideTextStyle(value = LocalTextStyle.current.copy(shadow = Shadow.None)) {
                content()
            }
        }
    }
}

@Composable
fun LeviorBadge(
    text: String,
    modifier: Modifier = Modifier,
    accent: Boolean = false,
) {
    val leviorColors = LocalLeviorColors.current
    val bg = if (accent) leviorColors.accentSoft else MaterialTheme.colorScheme.surfaceVariant
    val fg = if (accent) leviorColors.accent else leviorColors.secondaryText
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(999.dp))
            .background(bg)
            .border(1.dp, if (accent) leviorColors.accent.copy(alpha = 0.25f) else leviorColors.hairline, RoundedCornerShape(999.dp)),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium,
            color = fg,
            modifier = Modifier.clip(RoundedCornerShape(999.dp)).background(Color.Transparent)
                .let { it },
        )
    }
}
