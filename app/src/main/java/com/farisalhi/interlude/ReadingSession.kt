package com.farisalhi.interlude

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.graphics.shapes.Morph
import kotlinx.coroutines.launch

/** One sitting in reading mode: the words looked up (newest first) and when it began. */
internal class ReadingSession(val startedAt: Long, words: List<String> = emptyList()) {
    val words = mutableStateListOf<String>().apply { addAll(words) }

    /** Puts [word] at the top of the session. */
    fun add(word: String) {
        words.remove(word)
        words.add(0, word)
    }

    fun remove(word: String) {
        words.remove(word)
    }

    /** Puts a removed [word] back where it was. */
    fun restore(word: String, index: Int) {
        if (word in words) return
        words.add(index.coerceIn(0, words.size), word)
    }

    val minutes: Long get() = (System.currentTimeMillis() - startedAt) / 60_000

    companion object {
        val Saver = Saver<ReadingSession, ArrayList<String>>(
            save = { ArrayList(listOf(it.startedAt.toString()) + it.words) },
            restore = { ReadingSession(it.first().toLong(), it.drop(1)) }
        )
    }
}

@Composable
internal fun rememberReadingSession(): ReadingSession =
    rememberSaveable(saver = ReadingSession.Saver) { ReadingSession(System.currentTimeMillis()) }

/** A word count in a badge that turns and changes shape as words arrive. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun WordCount(count: Int) {
    val morph = remember { Morph(MaterialShapes.Cookie9Sided, MaterialShapes.Cookie12Sided) }
    val shapeProgress = remember { Animatable(0f) }
    val turn = remember { Animatable(0f) }
    var last by remember { mutableStateOf(count) }
    LaunchedEffect(count) {
        if (count <= last) {
            last = count
            return@LaunchedEffect
        }
        last = count
        val settle = spring<Float>(dampingRatio = 0.8f, stiffness = 300f)
        launch { turn.animateTo(turn.value + 40f, settle) }
        shapeProgress.animateTo(if (shapeProgress.targetValue < 0.5f) 1f else 0f, settle)
    }
    val colors = MaterialTheme.colorScheme
    Box(Modifier.size(40.dp), contentAlignment = Alignment.Center) {
        Spacer(
            Modifier.size(40.dp)
                .graphicsLayer { rotationZ = turn.value }
                .clip(MorphFabShape(morph, shapeProgress.value))
                .background(colors.secondaryContainer)
        )
        Text(
            count.toString().padStart(2, '0'),
            style = MaterialTheme.typography.labelLarge.copy(fontFamily = FontFamily.Monospace),
            color = colors.onSecondaryContainer
        )
    }
}
