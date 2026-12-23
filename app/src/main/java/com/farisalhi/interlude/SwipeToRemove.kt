package com.farisalhi.interlude

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

/**
 * Swipe right to remove: a reusable row wrapper (recent searches use it). The pull is elastic: the
 * row lags the finger, and a red band stretches between the list's edge and the
 * row, thinning as it stretches, its end at the row rounding off as it nears the
 * threshold while its edge against the list stays squarish. At the
 * threshold it lets go (a firm tick): the band snaps away from the row and
 * springs into a circle around the bin, centred in the gap (and staying there as
 * the row moves on), whose lid pops open, and the row
 * then follows the finger freely. Pulled back, the circle stretches out and
 * reattaches. Like the back gesture's preview, which is squarish while attached
 * to the screen edge and springs round as it commits.
 *
 * Nothing sits under the row at rest, so its press shape never uncovers
 * anything. Right only, so a left swipe stays free for whatever holds the row
 * (on Home, switching to Lists).
 *
 * [color] is the band's and circle's, [contentColor] the bin's; both default to
 * the theme's error pair. [content] is given a modifier for the row itself, which
 * offers the same Remove to screen readers, who can't swipe. Haptics: a firm tick at the threshold, a softer one if
 * pulled back, a thud on removal.
 */
@Composable
internal fun SwipeToRemove(
    onRemove: () -> Unit,
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.error,
    contentColor: Color = MaterialTheme.colorScheme.onError,
    content: @Composable (rowModifier: Modifier) -> Unit
) {
    val haptics = rememberAppHaptics()
    val currentOnRemove = rememberUpdatedState(onRemove)
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    // How far the finger has dragged; the row's own offset is this through the
    // elastic. Not saved: an undone row must come back in place.
    var pull by remember { mutableFloatStateOf(0f) }
    var rowWidth by remember { mutableIntStateOf(1) }
    var settling by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    val width = rowWidth.toFloat()
    // The row reaches the threshold at 30% of its width, after the finger has
    // pulled half of it: heavy while attached, then 1:1 once it lets go.
    val thresholdOffset = width * SwipeRemoveFraction
    val thresholdPull = thresholdOffset / SwipeElasticity
    val offset = if (pull <= thresholdPull) pull * SwipeElasticity else thresholdOffset + (pull - thresholdPull)
    val armed = pull >= thresholdPull
    // Building tension on the way to the threshold: a notch every tenth of the
    // pull, each a little firmer than the last. Only while pulling out, so easing
    // back is quiet.
    val notch = if (thresholdPull > 0f) ((pull / thresholdPull) * SwipeTensionNotches).toInt() else 0
    var lastNotch by remember { mutableIntStateOf(0) }
    LaunchedEffect(notch) {
        if (notch > lastNotch && notch in 1 until SwipeTensionNotches && settling == null) {
            haptics.tension(notch / SwipeTensionNotches.toFloat())
        }
        lastNotch = notch
    }
    var wasArmed by remember { mutableStateOf(false) }
    LaunchedEffect(armed) {
        if (armed != wasArmed && settling == null) haptics(if (armed) Haptic.Threshold else Haptic.LowTick)
        wasArmed = armed
    }
    // 0 while the band is attached to the row, 1 once it has become a circle.
    // Only its 0..1 range shapes the band; the bounce is the sway below, so a
    // long band (a fast swipe) can't overshoot into a squashed sliver.
    val detached by androidx.compose.animation.core.animateFloatAsState(
        if (armed) 1f else 0f,
        spring(dampingRatio = 0.6f, stiffness = 600f),
        label = "Band detaches"
    )
    val lid by androidx.compose.animation.core.animateFloatAsState(
        if (armed) 1f else 0f,
        spring(dampingRatio = 0.5f, stiffness = 800f),
        label = "Bin lid"
    )
    // As it lets go, the circle is flung back toward the row, stretched along the
    // pull, then springs into the middle of the gap, swinging past it a little.
    val sway = remember { Animatable(0f) }
    LaunchedEffect(armed) {
        if (armed) {
            sway.snapTo(with(density) { SwipeSwayDistance.toPx() })
            sway.animateTo(0f, spring(dampingRatio = 0.45f, stiffness = 260f))
        } else {
            sway.snapTo(0f)
        }
    }
    val bandColor = color
    val binColor = contentColor

    fun settle(velocity: Float) {
        settling = scope.launch {
            val remove = armed || velocity > with(density) { SwipeRemoveFlingVelocity.toPx() }
            if (remove) {
                haptics(Haptic.Remove)
                val end = thresholdPull + (width - thresholdOffset)
                androidx.compose.animation.core.animate(pull, end, velocity, tween(180)) { value, _ -> pull = value }
                currentOnRemove.value()
            } else {
                // Snaps back like a released elastic.
                androidx.compose.animation.core.animate(pull, 0f, velocity, spring(dampingRatio = 0.65f, stiffness = 600f)) { value, _ ->
                    pull = value.coerceAtLeast(0f)
                }
            }
            settling = null
        }
    }

    // On the row's own node, not this wrapper's, which a screen reader never lands on.
    val rowModifier = remember(haptics) {
        Modifier.semantics {
            customActions = listOf(CustomAccessibilityAction("Remove") {
                haptics(Haptic.Remove)
                currentOnRemove.value()
                true
            })
        }
    }
    Box(
        modifier.onSizeChanged { rowWidth = it.width.coerceAtLeast(1) }
            .draggable(
                orientation = androidx.compose.foundation.gestures.Orientation.Horizontal,
                state = androidx.compose.foundation.gestures.rememberDraggableState { delta ->
                    pull = (pull + delta).coerceAtLeast(0f)
                },
                onDragStarted = { settling?.cancel(); settling = null },
                onDragStopped = { velocity -> settle(velocity) }
            )
    ) {
        if (offset > 0.5f || detached > 0.01f) {
            androidx.compose.foundation.Canvas(Modifier.matchParentSize()) {
                val gap = SwipeBandGap.toPx()
                val centerY = size.height / 2f
                // Attached: from the list's edge to just short of the row, two
                // thirds of the row's height, thinning a little as it stretches.
                // Its edge against the list stays squarish; the end held by the
                // row rounds off as the pull nears the threshold.
                val stretch = if (thresholdOffset > 0f) (offset / thresholdOffset).coerceIn(0f, 1f) else 0f
                val bandHeight = size.height * SwipeBandHeightFraction * (1f - 0.15f * stretch)
                val bandLeft = gap
                val bandRight = (offset - gap).coerceAtLeast(bandLeft)
                // Detached: a circle around the bin, centred in the gap the row
                // leaves and staying centred as the row moves on.
                val circle = SwipeCircleSize.toPx()
                val circleLeft = offset / 2f - circle / 2f
                val t = detached.coerceIn(0f, 1f)
                // The sway shifts the circle and stretches it along the way it
                // moves, by half the distance it's out.
                val swing = sway.value
                val stretchWidth = kotlin.math.abs(swing) * 0.5f
                val circleCentre = circleLeft + circle / 2f + swing
                val swungLeft = circleCentre - (circle + stretchWidth) / 2f
                val swungRight = circleCentre + (circle + stretchWidth) / 2f
                val left = swipeLerp(bandLeft, swungLeft, t)
                val right = swipeLerp(bandRight, swungRight, t)
                val height = swipeLerp(bandHeight, circle, t)
                val maxRadius = (minOf(right - left, height) / 2f).coerceAtLeast(0f)
                val squarish = SwipeBandCorner.toPx()
                // Both ends become the circle's as it detaches.
                val edgeRadius = swipeLerp(squarish, circle / 2f, t).coerceIn(0f, maxRadius)
                val rowRadius = swipeLerp(swipeLerp(squarish, bandHeight / 2f, stretch), circle / 2f, t).coerceIn(0f, maxRadius)
                if (right - left > 0.5f) {
                    val edge = androidx.compose.ui.geometry.CornerRadius(edgeRadius)
                    val held = androidx.compose.ui.geometry.CornerRadius(rowRadius)
                    drawPath(
                        Path().apply {
                            addRoundRect(
                                androidx.compose.ui.geometry.RoundRect(
                                    left, centerY - height / 2f, right, centerY + height / 2f,
                                    topLeftCornerRadius = edge, topRightCornerRadius = held,
                                    bottomRightCornerRadius = held, bottomLeftCornerRadius = edge
                                )
                            )
                        },
                        bandColor
                    )
                }
                // The bin rides in the middle of the shape at one size throughout,
                // fading in once there's room for it.
                val room = ((right - left) / (SwipeBinSize.toPx() * 1.6f)).coerceIn(0f, 1f)
                val binSize = SwipeBinSize.toPx()
                if (room > 0.01f) {
                    drawBin(
                        center = Offset((left + right) / 2f, centerY),
                        size = binSize,
                        lidOpen = lid,
                        color = binColor.copy(alpha = binColor.alpha * room)
                    )
                }
            }
        }
        Box(Modifier.graphicsLayer { translationX = offset }) { content(rowModifier) }
    }
}

// Where letting go removes the row (a share of its width), and how much of the
// finger's pull reaches the row before then.
private const val SwipeRemoveFraction = 0.3f
private const val SwipeElasticity = 0.6f
// How many tension ticks lead up to the threshold.
private const val SwipeTensionNotches = 10
private val SwipeRemoveFlingVelocity = 1200.dp
private const val SwipeBandHeightFraction = 1f
private val SwipeBandGap = 4.dp
private val SwipeBandCorner = 6.dp
private val SwipeCircleSize = 56.dp
// How far the circle is pulled toward the row as it lets go, before it springs back.
private val SwipeSwayDistance = 32.dp
private val SwipeBinSize = 24.dp

private fun swipeLerp(start: Float, stop: Float, fraction: Float) = start + (stop - start) * fraction

/**
 * A bin drawn in two parts so its lid can open: a rounded body, and a lid with
 * its handle that tips back from its left end. [lidOpen] is 0 shut to 1 open,
 * and may overshoot as it springs.
 */
private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawBin(
    center: Offset,
    size: Float,
    lidOpen: Float,
    color: Color
) {
    val u = size / 24f
    val origin = Offset(center.x - size / 2f, center.y - size / 2f)
    fun at(x: Float, y: Float) = Offset(origin.x + x * u, origin.y + y * u)
    drawRoundRect(color, topLeft = at(6f, 8.5f), size = Size(12f * u, 12f * u),
        cornerRadius = androidx.compose.ui.geometry.CornerRadius(2f * u))
    rotate(degrees = -32f * lidOpen, pivot = at(4f, 7.5f)) {
        drawRoundRect(color, topLeft = at(4f, 5.5f), size = Size(16f * u, 2f * u),
            cornerRadius = androidx.compose.ui.geometry.CornerRadius(1f * u))
        drawRoundRect(color, topLeft = at(9f, 3.5f), size = Size(6f * u, 2.5f * u),
            cornerRadius = androidx.compose.ui.geometry.CornerRadius(1f * u))
    }
}
