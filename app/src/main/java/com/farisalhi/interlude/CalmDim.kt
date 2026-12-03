package com.farisalhi.interlude

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import kotlinx.coroutines.delay

private const val CalmAfterMillis = 60_000L
private const val CalmFadeMillis = 1_500
private const val WakeFadeMillis = 150
private const val CalmScrimAlpha = 0.5f

/**
 * Dims [content] after a minute untouched, for a page kept awake beside a book,
 * and lifts it at the next touch, [wakeKey] change (typing) or return to the
 * page. The touch still goes through: waking never costs a tap.
 */
@Composable
internal fun CalmDim(wakeKey: Any?, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val dim = remember { Animatable(0f) }
    var activity by remember { mutableIntStateOf(0) }
    fun wake() {
        activity++
    }
    LaunchedEffect(wakeKey) { wake() }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { wake() }
    LaunchedEffect(activity) {
        if (dim.value > 0f) dim.animateTo(0f, tween(WakeFadeMillis))
        delay(CalmAfterMillis)
        dim.animateTo(1f, tween(CalmFadeMillis, easing = LinearEasing))
    }
    Box(
        modifier.fillMaxSize()
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    wake()
                }
            }
            .drawWithContent {
                drawContent()
                if (dim.value > 0f) drawRect(Color.Black, alpha = dim.value * CalmScrimAlpha)
            }
    ) {
        content()
    }
}
