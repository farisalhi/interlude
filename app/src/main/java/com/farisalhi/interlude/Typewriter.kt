package com.farisalhi.interlude

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.currentCompositeKeyHash
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * The typewriter: text that types itself out behind a caret, then lets the
 * caret hold a beat and fade. Used by the poster titles (words, lists) and the
 * subtitles under them.
 *
 * Text is always laid out whole and only revealed, so typing never moves the
 * page. Two ways in: [TypewriterText] for an ordinary line of text, or
 * [rememberTypewriter] with [drawTyped] for text drawn by hand (the poster word
 * draws its own, scaled as it scrolls).
 */
internal class TypewriterState internal constructor(
    val text: String,
    internal val typed: Animatable<Float, *>,
    internal val caret: Animatable<Float, *>
) {
    /** How many characters are showing. */
    val shown: Int get() = typed.value.toInt().coerceIn(0, text.length)
    val done: Boolean get() = shown >= text.length
}

/**
 * The page's record of what has already typed, kept by its activity: it lasts
 * as long as the page does (and through Android restoring it), however its
 * items come and go. Keys are a place in the page plus the text typed there.
 */
internal class TypewriterMemory(private val handle: androidx.lifecycle.SavedStateHandle) : androidx.lifecycle.ViewModel() {
    private val typed = handle.get<ArrayList<String>>("typed") ?: arrayListOf()

    fun hasTyped(slot: String) = slot in typed

    fun typed(slot: String) {
        if (slot in typed) return
        typed += slot
        handle["typed"] = typed
    }
}

/** The current page's [TypewriterMemory]; null outside an activity (previews). */
@Composable
private fun rememberTypewriterMemory(): TypewriterMemory? {
    val context = androidx.compose.ui.platform.LocalContext.current
    return remember(context) {
        var current: android.content.Context? = context
        while (current is android.content.ContextWrapper && current !is androidx.lifecycle.ViewModelStoreOwner) {
            current = current.baseContext
        }
        (current as? androidx.lifecycle.ViewModelStoreOwner)?.let {
            androidx.lifecycle.ViewModelProvider(it)[TypewriterMemory::class.java]
        }
    }
}

/** How long [text] takes to type at [millisPerLetter], never longer than [maxMillis]. */
internal fun typewriterMillis(text: String, millisPerLetter: Int, maxMillis: Int): Int =
    (text.length * millisPerLetter).coerceAtMost(maxMillis)

/**
 * Starts typing [text] after [delayMillis], at [millisPerLetter] (capped at
 * [maxMillis] for the whole line). [handsOffCaret] drops the caret the moment
 * it finishes, for a line that hands it on to the next; otherwise it holds and
 * fades.
 */
@Composable
internal fun rememberTypewriter(
    text: String,
    millisPerLetter: Int = TypewriterDefaults.MillisPerLetter,
    maxMillis: Int = TypewriterDefaults.MaxMillis,
    delayMillis: Int = 0,
    handsOffCaret: Boolean = false
): TypewriterState {
    // Types once per page. What has typed is remembered by the page itself, not
    // the text's own place on it: a lazy list forgets the saved state of items
    // scrolled off screen when the page goes to the background, so a poster
    // scrolled away before opening a word would otherwise type again on return.
    val memory = rememberTypewriterMemory()
    val slot = "${currentCompositeKeyHash}:$text"
    var played by rememberSaveable(text) { mutableStateOf(memory?.hasTyped(slot) == true) }
    val haptics = rememberAppHaptics()
    val state = remember(text) {
        when {
            played -> TypewriterState(text, Animatable(text.length.toFloat()), Animatable(0f))
            // Waiting to start: no caret yet. Starting at once: the caret is already there.
            else -> TypewriterState(text, Animatable(0f), Animatable(if (delayMillis > 0) 0f else 1f))
        }
    }
    LaunchedEffect(state) {
        if (played) return@LaunchedEffect
        played = true
        memory?.typed(slot)
        if (delayMillis > 0) {
            kotlinx.coroutines.delay(delayMillis.toLong())
            state.caret.snapTo(1f)
        }
        // A soft keystroke as each letter lands, spaced out so fast typing
        // reads as a patter rather than a buzz.
        var lastShown = 0
        var lastKeystroke = 0L
        state.typed.animateTo(
            text.length.toFloat(),
            tween(typewriterMillis(text, millisPerLetter, maxMillis), easing = LinearEasing)
        ) {
            val shown = value.toInt().coerceIn(0, text.length)
            if (shown > lastShown) {
                val letter = text[shown - 1]
                lastShown = shown
                val now = android.os.SystemClock.uptimeMillis()
                if (!letter.isWhitespace() && now - lastKeystroke >= TypewriterDefaults.MinMillisBetweenKeystrokes) {
                    lastKeystroke = now
                    haptics.keystroke()
                }
            }
        }
        if (handsOffCaret) {
            state.caret.snapTo(0f)
        } else {
            state.caret.animateTo(0f, tween(TypewriterDefaults.CaretFadeMillis, delayMillis = TypewriterDefaults.CaretHoldMillis))
        }
    }
    return state
}

/**
 * Draws [layout] as far as [state] has typed, with its caret. [draw] paints the
 * text (so the caller chooses colour, alpha and so on); it runs clipped while
 * typing, so whole lines above the caret's line show, and that line up to it.
 */
internal fun DrawScope.drawTyped(
    layout: TextLayoutResult,
    state: TypewriterState,
    caretColor: Color,
    caretWidth: Dp = TypewriterDefaults.CaretWidth,
    caretGap: Dp = TypewriterDefaults.CaretGap,
    alpha: Float = 1f,
    draw: DrawScope.() -> Unit
) {
    val shown = state.shown
    val line = if (shown == 0) 0 else layout.getLineForOffset(shown - 1)
    val x = if (shown == 0) layout.getLineLeft(0) else layout.getBoundingBox(shown - 1).right
    if (state.done) {
        draw()
    } else {
        // Open to the left: glyphs like an italic J or G reach left of the
        // text's start, and a clip at 0 cut them off until typing finished.
        val left = -size.width
        val revealed = Path().apply {
            if (line > 0) addRect(Rect(left, 0f, size.width, layout.getLineTop(line)))
            addRect(Rect(left, layout.getLineTop(line), x, layout.getLineBottom(line)))
        }
        clipPath(revealed) { draw() }
    }
    val caret = state.caret.value
    if (caret > 0f) {
        val top = layout.getLineTop(line)
        val bottom = layout.getLineBottom(line)
        drawRect(
            caretColor,
            topLeft = Offset(x + caretGap.toPx(), top + (bottom - top) * 0.12f),
            size = Size(caretWidth.toPx(), (bottom - top) * 0.76f),
            alpha = caret * alpha
        )
    }
}

/** A [Text] that types itself out; see [rememberTypewriter] for the timing. */
@Composable
internal fun TypewriterText(
    text: String,
    style: TextStyle,
    modifier: Modifier = Modifier,
    color: Color = Color.Unspecified,
    millisPerLetter: Int = TypewriterDefaults.MillisPerLetter,
    maxMillis: Int = TypewriterDefaults.MaxMillis,
    delayMillis: Int = 0,
    handsOffCaret: Boolean = false,
    caretWidth: Dp = TypewriterDefaults.CaretWidth,
    caretGap: Dp = TypewriterDefaults.CaretGap
) {
    val state = rememberTypewriter(text, millisPerLetter, maxMillis, delayMillis, handsOffCaret)
    val caretColor = TypewriterDefaults.caretColor()
    var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
    Text(
        text,
        style = style,
        color = color,
        onTextLayout = { layout = it },
        modifier = modifier.drawWithContent {
            val result = layout
            if (result == null) drawContent()
            else drawTyped(result, state, caretColor, caretWidth, caretGap) { this@drawWithContent.drawContent() }
        }
    )
}

internal object TypewriterDefaults {
    /** Titles: quick, never more than about a third of a second. */
    const val MillisPerLetter = 32
    const val MaxMillis = 320
    /** Subtitles run longer, so a little quicker per letter. */
    const val SubtitleMillisPerLetter = 24
    const val SubtitleMaxMillis = 420
    const val CaretHoldMillis = 140
    const val CaretFadeMillis = 160
    /** Keystroke haptics come no closer together than this, however fast the typing. */
    const val MinMillisBetweenKeystrokes = 45L
    val CaretWidth = 4.dp
    val CaretGap = 3.dp

    /** The fixed pink, the same in light and dark (plain tertiary turns maroon in light). */
    @Composable
    fun caretColor(): Color = MaterialTheme.colorScheme.tertiaryFixedDim
}
