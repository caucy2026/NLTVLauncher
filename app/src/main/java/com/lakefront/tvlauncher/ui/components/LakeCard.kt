package com.lakefront.tvlauncher.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import androidx.tv.material3.LocalContentColor

/**
 * Lightweight focusable surface.
 *
 * The white focus ring is a sibling overlay with its own graphics layer, so
 * fading/scaling it does not invalidate the card content (image + text).
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun LakeCard(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onLongClick: (() -> Unit)? = null,
    shape: Shape,
    focusedScale: Float = 1.06f,
    restScale: Float = 1f,
    container: Color = Color.Transparent,
    focusedContainer: Color = container,
    enabled: Boolean = true,
    onFocused: () -> Unit = {},
    onFocusChange: (Boolean) -> Unit = {},
    clipContent: Boolean = true,
    ringPad: androidx.compose.ui.unit.Dp = 5.dp,
    content: @Composable ColumnScope.() -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    val pressed by interaction.collectIsPressedAsState()
    val pressScale = animateFloatAsState(
        targetValue = if (pressed) 0.96f else 1f,
        animationSpec = tween(90),
        label = "pressScale",
    )
    val pressLayer = pressed || pressScale.value != 1f
    val scale = if (focusedScale != 1f || restScale != 1f) {
        animateFocusScale(focused, focusedScale, restScale)
    } else {
        null
    }
    val ringAlpha = animateFloatAsState(
        targetValue = if (focused) 1f else 0f,
        animationSpec = tween(if (focused) 50 else 140),
        label = "focusRingAlpha",
    )
    val ringScale = animateFloatAsState(
        targetValue = if (focused) 1f else 0.97f,
        animationSpec = tween(if (focused) 70 else 140),
        label = "focusRingScale",
    )
    val pulse = remember { Animatable(1f) }
    LaunchedEffect(focused) {
        if (!focused) {
            pulse.snapTo(1f)
            return@LaunchedEffect
        }
        pulse.snapTo(1f)
        repeat(2) {
            pulse.animateTo(0.25f, tween(1000, easing = FastOutSlowInEasing))
            pulse.animateTo(1f, tween(1000, easing = FastOutSlowInEasing))
        }
        while (true) {
            pulse.animateTo(0.35f, tween(2400, easing = FastOutSlowInEasing))
            pulse.animateTo(1f, tween(2400, easing = FastOutSlowInEasing))
        }
    }
    Box(
        modifier = modifier
            .onFocusChanged {
                onFocusChange(it.isFocused)
                if (it.isFocused) onFocused()
            }
            .then(
                if (scale != null || pressLayer) {
                    Modifier.graphicsLayer {
                        val base = scale?.value ?: 1f
                        val s = base * pressScale.value
                        scaleX = s
                        scaleY = s
                    }
                } else {
                    Modifier
                },
            )
            .then(if (clipContent) Modifier.clip(shape) else Modifier)
            .background(if (focused) focusedContainer else container, shape)
            .combinedClickable(
                interactionSource = interaction,
                indication = null,
                enabled = enabled,
                onLongClick = onLongClick,
                onClick = onClick,
            ),
    ) {
        CompositionLocalProvider(LocalContentColor provides Color.White) {
            Column { content() }
        }
        Box(
            Modifier.matchParentSize().graphicsLayer {
                alpha = ringAlpha.value * pulse.value
                // GTV floats the ring ~10dp outside the artwork instead of hugging it.
                // Small controls (tabs, status icons) get a proportionally smaller gap.
                val pad = minOf(ringPad.toPx(), size.minDimension * 0.08f)
                scaleX = ringScale.value * (1f + 2f * pad / size.width)
                scaleY = ringScale.value * (1f + 2f * pad / size.height)
            }.border(2.5.dp, Color.White, shape),
        )
    }
}

val LakePanel = Color(0xF0141822)
val LakeMenu = Color(0xF21B202A)
val LakeUninstall = Color(0xFF6E2A30)
val LakeCheck = Color(0xFF2ECC71)
val LakeBlue = Color(0xFF3A74F7)
val LakeGold = Color(0xFFE2A423)
val LakeRed = Color(0xFFE3483D)
val ProgressRed = Color(0xFFFF3B30)
val TilePlate = Color(0x66101820)
val PlaceholderArt = Color(0xFF1A1E26)
