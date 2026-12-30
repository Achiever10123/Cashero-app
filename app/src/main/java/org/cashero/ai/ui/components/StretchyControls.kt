package org.cashero.ai.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import org.cashero.ai.data.FeedbackEffect
import org.cashero.ai.ui.theme.CasheroTheme

/**
 * Animated stretchy checkmark control used across Cashero instead of plain Checkbox/Switch widgets.
 * Draws the check stroke with spring overshoot and a brief elastic squash-and-stretch impulse.
 */
@Composable
fun StretchyCheckmark(
    checked: Boolean,
    onCheckedChange: ((Boolean) -> Unit)?,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    boxSize: Dp = 24.dp,
    cornerRadius: Dp = 8.dp,
    checkedContainerColor: Color = CasheroTheme.colors.accent,
    uncheckedBorderColor: Color = CasheroTheme.colors.borderStrong,
    checkmarkColor: Color = if (CasheroTheme.colors.isDark && !CasheroTheme.colors.isHighContrast) {
        Color(0xFF05210F)
    } else if (CasheroTheme.colors.isHighContrast) {
        Color.Black
    } else {
        Color.White
    },
    description: String? = null,
) {
    val c = CasheroTheme.colors
    val feedback = LocalFeedback.current
    val interactionSource = remember { MutableInteractionSource() }

    val progress by animateFloatAsState(
        targetValue = if (checked) 1f else 0f,
        animationSpec = if (checked) {
            spring(dampingRatio = 0.56f, stiffness = 420f)
        } else {
            tween(durationMillis = 120)
        },
        label = "stretchy_check_progress",
    )

    val stretchX = remember { Animatable(1f) }
    val stretchY = remember { Animatable(1f) }
    val isFirstComposition = remember { booleanArrayOf(true) }

    LaunchedEffect(checked) {
        if (isFirstComposition[0]) {
            isFirstComposition[0] = false
            return@LaunchedEffect
        }
        if (checked) {
            launch {
                stretchX.snapTo(1.18f)
                stretchX.animateTo(1f, spring(dampingRatio = 0.42f, stiffness = Spring.StiffnessMedium))
            }
            launch {
                stretchY.snapTo(0.84f)
                stretchY.animateTo(1f, spring(dampingRatio = 0.42f, stiffness = Spring.StiffnessMedium))
            }
        } else {
            launch {
                stretchX.snapTo(0.90f)
                stretchX.animateTo(1f, spring(dampingRatio = 0.65f, stiffness = Spring.StiffnessMedium))
            }
            launch {
                stretchY.snapTo(0.90f)
                stretchY.animateTo(1f, spring(dampingRatio = 0.65f, stiffness = Spring.StiffnessMedium))
            }
        }
    }

    val containerColor by animateColorAsState(
        targetValue = when {
            checked && enabled -> checkedContainerColor
            checked -> checkedContainerColor.copy(alpha = 0.42f)
            else -> Color.Transparent
        },
        animationSpec = tween(durationMillis = 140),
        label = "stretchy_check_bg",
    )

    val borderColor by animateColorAsState(
        targetValue = when {
            checked && enabled -> checkedContainerColor
            checked -> checkedContainerColor.copy(alpha = 0.42f)
            !enabled -> c.border
            else -> uncheckedBorderColor
        },
        animationSpec = tween(durationMillis = 140),
        label = "stretchy_check_border",
    )

    val fullPath = remember { Path() }
    val drawnPath = remember { Path() }
    val pathMeasure = remember { PathMeasure() }
    val shape = remember(cornerRadius) { RoundedCornerShape(cornerRadius) }

    val clickModifier = if (onCheckedChange != null) {
        Modifier.clickable(
            enabled = enabled,
            role = Role.Checkbox,
            interactionSource = interactionSource,
            indication = ripple(bounded = false, radius = 22.dp),
            onClick = {
                feedback.play(FeedbackEffect.TAP)
                onCheckedChange(!checked)
            },
        )
    } else {
        Modifier
    }

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(48.dp)
            .semantics {
                toggleableState = if (checked) ToggleableState.On else ToggleableState.Off
                if (!description.isNullOrBlank()) contentDescription = description
            }
            .then(clickModifier),
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(boxSize)
                .graphicsLayer {
                    scaleX = stretchX.value
                    scaleY = stretchY.value
                    alpha = if (enabled) 1f else 0.5f
                }
                .clip(shape)
                .background(containerColor)
                .border(
                    width = if (checked) 0.dp else 1.75.dp,
                    color = borderColor,
                    shape = shape,
                ),
        ) {
            if (progress > 0.01f) {
                Canvas(modifier = Modifier.size(boxSize)) {
                    val w = size.width
                    val h = size.height
                    fullPath.reset()
                    fullPath.moveTo(w * 0.24f, h * 0.53f)
                    fullPath.lineTo(w * 0.43f, h * 0.72f)
                    fullPath.lineTo(w * 0.78f, h * 0.31f)

                    pathMeasure.setPath(fullPath, false)
                    drawnPath.reset()
                    val clampedEnd = (progress.coerceIn(0f, 1.0f)) * pathMeasure.length
                    // Small overshoot stretches the tail smoothly without leaving the box bounds.
                    val tailOvershoot = ((progress - 1f).coerceAtLeast(0f)) * 0.08f * pathMeasure.length
                    pathMeasure.getSegment(
                        startDistance = 0f,
                        stopDistance = (clampedEnd + tailOvershoot).coerceAtMost(pathMeasure.length),
                        destination = drawnPath,
                        startWithMoveTo = true,
                    )
                    drawPath(
                        path = drawnPath,
                        color = checkmarkColor,
                        style = Stroke(
                            width = (w * 0.125f).coerceAtLeast(2.dp.toPx()),
                            cap = StrokeCap.Round,
                            join = StrokeJoin.Round,
                        ),
                    )
                }
            }
        }
    }
}
