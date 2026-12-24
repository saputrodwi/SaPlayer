package com.saplayer.app.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import com.saplayer.app.ui.theme.Sizes
import com.saplayer.app.ui.theme.Spacing

private const val THUMB_DRAG_SCALE = 1.25f
private const val PROGRESS_ANIMATION_MS = 500
private const val PROGRESS_ANIMATION_LABEL = "saSliderProgress"
private const val THUMB_SCALE_ANIMATION_LABEL = "saSliderThumbScale"

/**
 * Custom Material 3 slider with a round thumb and pill track instead of the default vertical
 * bar thumb. Fully controlled: [onValueChange] receives the mapped value while dragging or
 * tapping, and [onValueChangeFinished] fires once the gesture ends. The touch target stays at
 * 48dp even though the visual track is slim.
 */
@Composable
fun SaSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    valueRange: ClosedFloatingPointRange<Float> = 0f..1f,
    enabled: Boolean = true,
    animateChanges: Boolean = false,
    onValueChangeFinished: (() -> Unit)? = null,
    contentDescription: String? = null,
) {
    val rangeWidth = valueRange.endInclusive - valueRange.start
    val coerced = value.coerceIn(valueRange.start, valueRange.endInclusive)
    val fraction = if (rangeWidth > 0f) {
        ((coerced - valueRange.start) / rangeWidth).coerceIn(0f, 1f)
    } else {
        0f
    }
    val animatedFraction by animateFloatAsState(
        targetValue = fraction,
        animationSpec = tween(durationMillis = PROGRESS_ANIMATION_MS, easing = LinearEasing),
        label = PROGRESS_ANIMATION_LABEL,
    )
    val shownFraction = if (animateChanges) animatedFraction else fraction

    val activeColor = MaterialTheme.colorScheme.primary
    val inactiveColor = MaterialTheme.colorScheme.surfaceVariant
    val thumbColor = MaterialTheme.colorScheme.primary
    val disabledActive = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = DISABLED_ALPHA)
    val disabledTrack = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = DISABLED_ALPHA)

    var dragging by remember { mutableStateOf(false) }
    val thumbScale by animateFloatAsState(
        targetValue = if (dragging) THUMB_DRAG_SCALE else 1f,
        label = THUMB_SCALE_ANIMATION_LABEL,
    )
    val currentOnValueChange by rememberUpdatedState(onValueChange)
    val currentOnValueChangeFinished by rememberUpdatedState(onValueChangeFinished)
    val currentEnabled by rememberUpdatedState(enabled)

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(Spacing.touchTarget)
            .semantics {
                if (contentDescription != null) {
                    this.contentDescription = contentDescription
                }
                progressBarRangeInfo = ProgressBarRangeInfo(coerced, valueRange)
                setProgress { requested ->
                    if (!currentEnabled) {
                        false
                    } else {
                        currentOnValueChange(requested.coerceIn(valueRange.start, valueRange.endInclusive))
                        currentOnValueChangeFinished?.invoke()
                        true
                    }
                }
            }
            .pointerInput(enabled, valueRange) {
                if (!enabled) return@pointerInput
                detectTapGestures { offset ->
                    val inset = Sizes.sliderThumb.toPx() / 2f
                    val trackWidth = (size.width - inset * 2f).coerceAtLeast(1f)
                    val tapFraction = ((offset.x - inset) / trackWidth).coerceIn(0f, 1f)
                    currentOnValueChange(valueRange.start + tapFraction * (valueRange.endInclusive - valueRange.start))
                    currentOnValueChangeFinished?.invoke()
                }
            }
            .pointerInput(enabled, valueRange) {
                if (!enabled) return@pointerInput
                fun valueAt(x: Float): Float {
                    val inset = Sizes.sliderThumb.toPx() / 2f
                    val trackWidth = (size.width - inset * 2f).coerceAtLeast(1f)
                    val dragFraction = ((x - inset) / trackWidth).coerceIn(0f, 1f)
                    return valueRange.start + dragFraction * (valueRange.endInclusive - valueRange.start)
                }
                detectDragGestures(
                    onDragStart = { offset ->
                        dragging = true
                        currentOnValueChange(valueAt(offset.x))
                    },
                    onDragEnd = {
                        dragging = false
                        currentOnValueChangeFinished?.invoke()
                    },
                    onDragCancel = {
                        dragging = false
                        currentOnValueChangeFinished?.invoke()
                    },
                    onDrag = { change, _ ->
                        change.consume()
                        currentOnValueChange(valueAt(change.position.x))
                    },
                )
            },
    ) {
        val thumbRadius = Sizes.sliderThumb.toPx() / 2f
        val trackHeight = Sizes.sliderTrackHeight.toPx()
        val trackLeft = thumbRadius
        val trackWidth = (size.width - thumbRadius * 2f).coerceAtLeast(1f)
        val centerY = size.height / 2f
        val corner = CornerRadius(trackHeight / 2f, trackHeight / 2f)
        val trackColor = if (enabled) inactiveColor else disabledTrack
        val fillColor = if (enabled) activeColor else disabledActive
        drawRoundRect(
            color = trackColor,
            topLeft = Offset(trackLeft, centerY - trackHeight / 2f),
            size = Size(trackWidth, trackHeight),
            cornerRadius = corner,
        )
        val fillWidth = trackWidth * shownFraction
        if (fillWidth > 0f) {
            drawRoundRect(
                color = fillColor,
                topLeft = Offset(trackLeft, centerY - trackHeight / 2f),
                size = Size(fillWidth, trackHeight),
                cornerRadius = corner,
            )
        }
        drawCircle(
            color = if (enabled) thumbColor else disabledActive,
            radius = thumbRadius * thumbScale,
            center = Offset(trackLeft + trackWidth * shownFraction, centerY),
        )
    }
}

private const val DISABLED_ALPHA = 0.38f
