package com.farisalhi.interlude

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * The definition trail as a press-hold-drag menu, like a held browser Back
 * button: hold Back, slide onto a word, let go to jump there. Letting go
 * without sliding leaves it open to tap; sliding off and letting go closes it.
 *
 * Android has no such menu natively (View popups had drag-to-open for overflow
 * menus, but nothing in Compose), so the gesture is tracked on the Back button
 * itself and the menu is drawn in the same window, where item bounds and the
 * finger share coordinates.
 */
internal class TrailMenuState {
    var open by mutableStateOf(false)
        private set
    var hovered by mutableStateOf<Int?>(null)
        private set
    var anchor by mutableStateOf(Rect.Zero)
        private set
    internal val itemBounds = mutableStateMapOf<Int, Rect>()
    private var dragged = false

    fun show(anchor: Rect) {
        this.anchor = anchor
        hovered = null
        dragged = false
        open = true
    }

    fun close() {
        open = false
        hovered = null
    }

    /** Returns true if the hovered item changed. */
    fun drag(position: Offset, moved: Boolean): Boolean {
        if (moved) dragged = true
        val next = itemBounds.entries.firstOrNull { it.value.contains(position) }?.key
        if (next == hovered) return false
        hovered = next
        return true
    }

    /** The item released on, or null; closes unless it was a plain hold. */
    fun release(): Int? {
        val chosen = hovered
        if (chosen != null || dragged) close()
        hovered = null
        return chosen
    }
}

/**
 * The page's Back button: a tap goes back one page, and when there are words
 * behind this one a hold opens [state]'s trail menu and follows the finger.
 */
@Composable
internal fun TrailBackButton(
    onBack: () -> Unit,
    hasHistory: Boolean,
    state: TrailMenuState,
    onSelect: (index: Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val haptics = rememberAppHaptics()
    val interactions = remember { MutableInteractionSource() }
    var coordinates by remember { mutableStateOf<LayoutCoordinates?>(null) }
    val scope = rememberCoroutineScope()
    Box(
        modifier.minimumInteractiveComponentSize().size(40.dp).clip(CircleShape)
            .background(MaterialTheme.colorScheme.surfaceContainerHighest)
            .onGloballyPositioned { coordinates = it }
            .indication(interactions, ripple())
            .semantics {
                role = Role.Button
                onClick(label = "Back") { onBack(); true }
                if (hasHistory) {
                    onLongClick(label = "Show previous words") {
                        coordinates?.let { state.show(it.boundsInRoot()) }
                        true
                    }
                }
            }
            .pointerInput(hasHistory) {
                awaitEachGesture {
                    val down = awaitFirstDown()
                    val press = PressInteraction.Press(down.position)
                    scope.launch { interactions.emit(press) }
                    var released = false
                    val beforeHold = withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
                        released = waitForUpOrCancellation() != null
                        true
                    }
                    if (beforeHold != null || !hasHistory) {
                        if (beforeHold == null) waitForUpOrCancellation()?.let { released = true }
                        scope.launch { interactions.emit(PressInteraction.Release(press)) }
                        if (released) onBack()
                        return@awaitEachGesture
                    }
                    // Held: open the menu and track the finger until it lifts.
                    val origin = coordinates ?: return@awaitEachGesture
                    haptics(Haptic.Threshold)
                    state.show(origin.boundsInRoot())
                    scope.launch { interactions.emit(PressInteraction.Release(press)) }
                    var travelled = 0f
                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        travelled += change.positionChange().getDistance()
                        val position = origin.localToRoot(change.position)
                        if (state.drag(position, moved = travelled > viewConfiguration.touchSlop) &&
                            state.hovered != null
                        ) {
                            haptics(Haptic.Tick)
                        }
                        change.consume()
                        if (!change.pressed) {
                            state.release()?.let { chosen ->
                                haptics(Haptic.LowTick)
                                onSelect(chosen)
                            }
                            break
                        }
                    }
                }
            },
        contentAlignment = Alignment.Center
    ) {
        Icon(
            Icons.AutoMirrored.Rounded.ArrowBack,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

/**
 * The trail menu, drawn over the page below the Back button: the words behind
 * this one (nearest first), then where the trail began. It uses the same
 * container and elevation shadow as the Save to lists menu; the item under the
 * finger takes the tab bar's selected colours.
 */
@Composable
internal fun TrailMenu(
    state: TrailMenuState,
    words: List<String>,
    origin: String?,
    onSelect: (index: Int) -> Unit
) {
    val appear = remember { Animatable(0f) }
    LaunchedEffect(state.open) {
        if (state.open) {
            appear.snapTo(0f)
            appear.animateTo(1f, spring(dampingRatio = 0.8f, stiffness = 900f))
        } else {
            appear.animateTo(0f, tween(120))
        }
    }
    if (!state.open && appear.value == 0f) return
    BackHandler(enabled = state.open) { state.close() }
    val haptics = rememberAppHaptics()
    val tones = rememberToolbarTones()
    val density = LocalDensity.current
    val entries = words + listOfNotNull(origin)
    // Concentric corners: the menu's radius is the item pill's radius plus the
    // padding between them, so the two curves run parallel.
    val shape = androidx.compose.foundation.shape.RoundedCornerShape(TrailItemHeight / 2 + TrailMenuPadding)
    Box(Modifier.fillMaxSize()) {
        // Tapping anywhere else closes it.
        Box(
            Modifier.fillMaxSize().clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                enabled = state.open
            ) { state.close() }
        )
        Column(
            Modifier
                .offset {
                    IntOffset(
                        state.anchor.left.roundToInt(),
                        (state.anchor.bottom + with(density) { 8.dp.toPx() }).roundToInt()
                    )
                }
                .graphicsLayer {
                    val value = appear.value
                    alpha = value.coerceIn(0f, 1f)
                    val scale = 0.85f + 0.15f * value
                    scaleX = scale
                    scaleY = scale
                    transformOrigin = TransformOrigin(0f, 0f)
                }
                // The same surface and elevation shadow as the app's other menus
                // (Save to lists), so the two read as one family.
                .shadow(androidx.compose.material3.MenuDefaults.ShadowElevation, shape)
                .clip(shape)
                .background(androidx.compose.material3.MenuDefaults.groupStandardContainerColor)
                // As wide as the longest word needs, within limits.
                .width(androidx.compose.foundation.layout.IntrinsicSize.Max)
                .widthIn(min = 160.dp, max = 240.dp)
                .padding(TrailMenuPadding)
        ) {
            entries.forEachIndexed { index, label ->
                val isOrigin = origin != null && index == entries.lastIndex
                val hovered = state.hovered == index
                Row(
                    Modifier
                        .fillMaxWidth()
                        // One line is the standard 48dp pill; a long title wraps to a
                        // second line and the row grows, keeping the pill's corners.
                        .heightIn(min = TrailItemHeight)
                        .clip(androidx.compose.foundation.shape.RoundedCornerShape(TrailItemHeight / 2))
                        .background(if (hovered) tones.selected else androidx.compose.ui.graphics.Color.Transparent)
                        .onGloballyPositioned { state.itemBounds[index] = it.boundsInRoot() }
                        .clickable {
                            haptics(Haptic.LowTick)
                            state.close()
                            onSelect(index)
                        }
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val content = if (hovered) tones.onSelected else MaterialTheme.colorScheme.onSurface
                    // Only where the trail began gets an icon; the words speak for themselves.
                    if (isOrigin) {
                        Icon(
                            Icons.Rounded.Home,
                            contentDescription = null,
                            tint = if (hovered) content else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.width(16.dp))
                    }
                    Text(
                        label,
                        style = if (isOrigin) MaterialTheme.typography.bodyLarge else MaterialTheme.typography.titleMedium,
                        color = content,
                        maxLines = 2,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

private val TrailItemHeight = 48.dp
private val TrailMenuPadding = 8.dp
