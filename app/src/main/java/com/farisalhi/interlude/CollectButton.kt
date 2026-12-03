package com.farisalhi.interlude

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.combinedClickable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.graphics.shapes.Morph
import kotlinx.coroutines.launch

/**
 * Reading mode's save button. Saving turns its circle into the Saved words
 * badge's ribbed cookie with the same quick grow and spin as the definition
 * page's bookmark, and the Collect haptic; unsaving melts it back. A word saved before the card
 * appeared just shows the badge, without the flourish.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun CollectButton(
    saved: Boolean,
    onSavedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    // Touch and hold, as on the definition page's bookmark: the lists menu.
    onLongClick: (() -> Unit)? = null
) {
    val morph = remember { Morph(MaterialShapes.Circle, MaterialShapes.Cookie12Sided) }
    val fill by animateFloatAsState(
        if (saved) 1f else 0f,
        spring(dampingRatio = 0.8f, stiffness = 380f),
        label = "Collect fill"
    )
    val spin = remember { Animatable(0f) }
    val pop = remember { Animatable(1f) }
    val haptics = rememberAppHaptics()
    var firstValue by remember { mutableStateOf(true) }
    LaunchedEffect(saved) {
        if (firstValue) {
            firstValue = false
            return@LaunchedEffect
        }
        if (!saved) {
            haptics(Haptic.Unsave)
            return@LaunchedEffect
        }
        haptics(Haptic.Collect)
        // Matches BookmarkListMenu's save.
        launch {
            pop.snapTo(0.78f)
            pop.animateTo(1f, spring(dampingRatio = 0.4f, stiffness = 500f))
        }
        spin.snapTo(0f)
        spin.animateTo(1f, spring(dampingRatio = 0.75f, stiffness = 160f))
    }
    val colors = MaterialTheme.colorScheme
    Box(
        modifier.minimumInteractiveComponentSize().size(48.dp)
            .graphicsLayer {
                rotationZ = spin.value * 120f
                scaleX = pop.value
                scaleY = pop.value
            }
            .clip(MorphFabShape(morph, fill))
            .background(lerp(colors.secondaryContainer, colors.primary, fill.coerceIn(0f, 1f)))
            .combinedClickable(
                role = Role.Checkbox,
                onLongClickLabel = if (onLongClick != null) "Choose lists" else null,
                onLongClick = onLongClick,
                onClick = { onSavedChange(!saved) }
            ),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            if (saved) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
            contentDescription = if (saved) "Remove from list" else "Save to list",
            tint = lerp(colors.onSecondaryContainer, colors.onPrimary, fill.coerceIn(0f, 1f)),
            // The glyph stays upright while its badge spins.
            modifier = Modifier.graphicsLayer { rotationZ = -spin.value * 120f }
        )
    }
}
