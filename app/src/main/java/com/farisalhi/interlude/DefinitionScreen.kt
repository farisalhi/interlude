package com.farisalhi.interlude

import android.graphics.Typeface
import androidx.compose.ui.geometry.Offset
import kotlin.math.roundToInt
import androidx.compose.ui.layout.layout
import kotlinx.coroutines.flow.first
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.staggeredgrid.itemsIndexed
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.produceState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.text.drawText
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.em
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withLink
import org.json.JSONArray

internal fun partOfSpeechLabel(part: String): String = part.split("·").joinToString(" · ") {
    when (val code = it.trim().lowercase()) {
        "n" -> "Noun"
        "v" -> "Verb"
        "a", "s" -> "Adjective"
        "r" -> "Adverb"
        else -> code.replaceFirstChar { character -> character.titlecase() }
    }
}

@Composable
internal fun DefinitionScreen(
    selected: Entry,
    history: List<String> = emptyList(),
    historyOrigin: String? = null,
    onJumpBack: (steps: Int) -> Unit = {},
    // Which words in the definitions have entries (see DictionaryRepository.resolveWords).
    resolveWords: suspend (Collection<String>) -> Map<String, String> = { emptyMap() },
    bookmarkAction: @Composable () -> Unit,
    onBack: () -> Unit,
    onOpenWord: (String) -> Unit,
    modifier: Modifier = Modifier,
    // A small line above the word, such as Review's label and progress.
    eyebrow: (@Composable () -> Unit)? = null,
    // A line under the pronunciation on where the word was saved ("From Middlemarch").
    source: String? = null,
    // When set, the meaning (definitions, thesaurus and examples) is hidden and this
    // shows in its place: Review asks for the meaning before showing it.
    hiddenMeaningPrompt: String? = null,
    // A bar floating over the bottom of the page (Review's answer buttons), as
    // DictionaryDetailScaffold takes it.
    bottomBar: Dp = 0.dp,
    // Moves everything about the word, but not the bars or the eyebrow, which stay
    // put as Review turns from one card to the next.
    contentMotion: Modifier = Modifier
) {
    val sections = remember(selected) { selected.definitionSections() }
    // When a hidden meaning is shown, the moment it was, so its parts can rise in
    // one after another. Only then: on a page opened as usual, and on parts that
    // come into view later by scrolling, they're simply there.
    var revealedAt by remember { mutableStateOf<Long?>(null) }
    var wasHidden by remember { mutableStateOf(hiddenMeaningPrompt != null) }
    if (wasHidden && hiddenMeaningPrompt == null) {
        wasHidden = false
        revealedAt = android.os.SystemClock.uptimeMillis()
    }
    val revealing = { revealedAt?.let { android.os.SystemClock.uptimeMillis() - it < MeaningRevealWindowMillis } == true }
    // Words are only links once they're known to have an entry; until then (a
    // moment) the definitions show as plain text.
    val headwords by produceState(emptyMap<String, String>(), sections) {
        val words = sections.flatMap { section ->
            section.definition.lines().flatMap { line -> DefinitionWordPattern.findAll(line).map { it.value } }
        }.distinctBy { it.lowercase() }
        value = resolveWords(words)
    }
    val examples = remember(sections) { sections.flatMap { it.examples }.distinct() }
    val exampleFont = remember {
        FontFamily(Typeface.create("variable-body-large", Typeface.ITALIC))
    }
    val listState = rememberLazyListState()
    var posterHeight by remember { mutableIntStateOf(1) }
    // 0 while the poster word is fully on screen, 1 once it has scrolled away.
    val posterGone = posterProgress(listState) { posterHeight }
    DictionaryDetailScaffold(
        title = selected.word,
        onBack = onBack,
        modifier = modifier,
        actions = bookmarkAction,
        history = history,
        historyOrigin = historyOrigin,
        onJumpBack = onJumpBack,
        contentTopPadding = 0.dp,
        listState = listState,
        collapsedTitleAlpha = { collapsedTitleAlpha(posterGone()) },
        bottomBar = bottomBar
    ) {
        item(key = "poster") {
            // Tap the word to copy it.
            val context = LocalContext.current
            val haptics = rememberAppHaptics()
            // The eyebrow is measured with the word, in the same item: the collapse
            // follows the first item, so as an item of its own it would snap shut.
            Column(Modifier.onSizeChanged { posterHeight = it.height.coerceAtLeast(1) }) {
                if (eyebrow != null) {
                    Box(Modifier.padding(start = 8.dp, end = 8.dp, top = 8.dp)) { eyebrow() }
                }
                PosterWord(
                    word = selected.word,
                    gone = posterGone,
                    modifier = contentMotion
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClickLabel = "Copy"
                        ) {
                            haptics(Haptic.Tick)
                            copyWord(context, selected.word)
                        }
                )
            }
        }
        item(key = "pronunciation") {
            // Just how to say it, and a button to hear it (offline speech); the
            // definitions below are the point of the page.
            Row(
                contentMotion.fillMaxWidth().padding(start = 8.dp, end = 4.dp, top = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        selected.pronunciation,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (source != null) {
                        Text(
                            source,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                SpeakButton(selected.word)
            }
            Spacer(Modifier.height(16.dp))
        }
        if (hiddenMeaningPrompt != null) {
            item(key = "hidden-meaning") {
                Text(
                    hiddenMeaningPrompt,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    // Gone at once: fading, it would sit over the meaning rising in.
                    modifier = contentMotion.padding(horizontal = 8.dp, vertical = 8.dp)
                )
            }
        } else meaningItems(sections, examples, exampleFont, headwords, onOpenWord, contentMotion, revealing)
        collapseRoom(listState) { posterHeight }
    }
}

/** A word's meaning: definitions by part of speech, each with its thesaurus, then examples. */
private fun LazyListScope.meaningItems(
    sections: List<DefinitionPart>,
    examples: List<String>,
    exampleFont: FontFamily,
    headwords: Map<String, String>,
    onOpenWord: (String) -> Unit,
    motion: Modifier,
    // True just after a hidden meaning is shown: each part rises in, in turn.
    revealing: () -> Boolean = { false }
) {
    var order = 0
    sections.forEachIndexed { sectionIndex, section ->
        val headingOrder = order++
        item(key = "definition-heading-$sectionIndex") {
            Text(
                partOfSpeechLabel(section.part),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.primary,
                modifier = motion.riseIn(headingOrder, revealing)
                    .padding(start = 8.dp, top = if (sectionIndex > 0) 24.dp else 0.dp, bottom = 8.dp).semantics { heading() }
            )
        }
        val definitions = section.definition.lines().filter { it.isNotBlank() }
            .map { it.replaceFirst(Regex("^\\d+\\.\\s*"), "") }
        val firstSenseOrder = order
        order += definitions.size
        itemsIndexed(definitions, key = { index, _ -> "sense-$sectionIndex-$index" }) { index, definition ->
            DefinitionListItem(
                modifier = motion.riseIn(firstSenseOrder + index, revealing),
                body = definition,
                index = index,
                count = definitions.size,
                synonyms = section.synonyms.getOrNull(index).orEmpty(),
                antonyms = section.antonyms.getOrNull(index).orEmpty(),
                headwords = headwords,
                onWordTap = onOpenWord
            )
        }
    }
    if (examples.isNotEmpty()) {
        val examplesOrder = order++
        item(key = "examples-heading") {
            Text(
                "Examples",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.primary,
                modifier = motion.riseIn(examplesOrder, revealing).padding(start = 8.dp, top = 24.dp, bottom = 8.dp).semantics { heading() }
            )
        }
        itemsIndexed(examples, key = { index, _ -> "example-$index" }) { index, example ->
            SegmentedListItem(
                modifier = motion.riseIn(examplesOrder + 1 + index, revealing),
                shapes = ListItemDefaults.segmentedShapes(index = index, count = examples.size),
                colors = ListItemDefaults.segmentedColors(containerColor = DictionarySurfaces.card),
                content = {
                    Text(
                        example,
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontFamily = exampleFont,
                        fontStyle = FontStyle.Italic
                    )
                }
            )
        }
    }
}

/** How long after a meaning is shown its parts still rise in as they first appear. */
private const val MeaningRevealWindowMillis = 600L

/** The gap between one part of a meaning rising in and the next. */
private const val MeaningRevealStaggerMillis = 45L

/**
 * One part of a meaning rising into place, [order] parts after the first, while
 * [revealing] (the moment just after it's shown). Otherwise it's simply there.
 */
@Composable
private fun Modifier.riseIn(order: Int, revealing: () -> Boolean): Modifier {
    val animate = remember { revealing() }
    if (!animate) return this
    val progress = remember { androidx.compose.animation.core.Animatable(0f) }
    androidx.compose.runtime.LaunchedEffect(Unit) {
        kotlinx.coroutines.delay(order.coerceAtMost(8) * MeaningRevealStaggerMillis)
        progress.animateTo(1f, androidx.compose.animation.core.spring(dampingRatio = 0.8f, stiffness = 300f))
    }
    return graphicsLayer {
        alpha = progress.value
        translationY = (1f - progress.value) * 24.dp.toPx()
    }
}

/**
 * The word as a poster: set at whatever size makes it fill the page's width
 * (short words go huge, long ones wrap at a floor), in a serif voice of its own
 * (PosterFonts). On opening it types itself out (Typewriter); as it scrolls away it shrinks toward the header, where the bar's own title takes
 * over. It is laid out once, and typing and scrolling only redraw it.
 */
@Composable
internal fun PosterWord(
    word: String,
    gone: () -> Float,
    modifier: Modifier = Modifier,
    voice: PosterFonts.Voice? = remember(word) { PosterFonts.voiceFor(word) },
    // True when more text types on after this (a list's subtitle): the caret
    // leaves as soon as the word is done, to carry on in the next line.
    handsOffCaret: Boolean = false
) {
    val base = MaterialTheme.typography.displayLarge
    val color = MaterialTheme.colorScheme.onSurface
    val measurer = rememberTextMeasurer()
    // Normally warmed at startup; built here only if the app was opened straight
    // onto a definition.
    val ladder = remember(voice) { voice?.let { PosterFonts.ready(it) ?: PosterFonts.load(it) } }
    val caretColor = TypewriterDefaults.caretColor()
    val typewriter = rememberTypewriter(word, handsOffCaret = handsOffCaret)
    androidx.compose.foundation.layout.BoxWithConstraints(
        modifier.fillMaxWidth().padding(horizontal = 8.dp).padding(top = 8.dp)
    ) {
        val maxWidthPx = constraints.maxWidth
        val layouts = remember(word, maxWidthPx, ladder) {
            val families = ladder ?: listOf(null)
            fun style(family: FontFamily?, size: androidx.compose.ui.unit.TextUnit) = base.copy(
                fontFamily = family ?: base.fontFamily,
                fontWeight = if (family == null) FontWeight.Bold else FontWeight.Normal,
                fontSize = size,
                lineHeight = size * 1.0f,
                letterSpacing = voice?.tracking ?: (-0.03).em
            )
            // Fit the widest step to the width, so no step overflows it.
            val widest = families.maxOf { family ->
                measurer.measure(word, style(family, 100.sp), softWrap = false).size.width
            }.coerceAtLeast(1)
            val size = (100f * maxWidthPx / widest * 0.98f).coerceIn(PosterMinSp, voice?.maxSp ?: 168f).sp
            families.map { family ->
                measurer.measure(
                    word, style(family, size),
                    constraints = androidx.compose.ui.unit.Constraints(maxWidth = maxWidthPx)
                )
            }
        }
        // How far each step's ink reaches left of the text's start (an italic J's
        // tail, say); the word is nudged right by that much so it stays on screen.
        val overhangs = remember(layouts) {
            layouts.map { (-it.getPathForRange(0, word.length).getBounds().left).coerceAtLeast(0f) }
        }
        val height = with(LocalDensity.current) { layouts.first().size.height.toDp() }
        Spacer(
            Modifier.fillMaxWidth().height(height)
                .semantics { heading(); contentDescription = word }
                .drawBehind {
                    val progress = gone()
                    // The type finishes its shift by the time the poster is
                    // halfway gone, while it is still easy to see.
                    val step = ((progress / 0.5f).coerceIn(0f, 1f) * layouts.lastIndex).roundToInt()
                    val layout = layouts[step]
                    val scale = 1f - 0.3f * progress
                    withTransform({
                        scale(scale, scale, pivot = Offset(0f, size.height))
                        translate(left = overhangs[step])
                    }) {
                        val alpha = 1f - progress * progress
                        drawTyped(layout, typewriter, caretColor, alpha = alpha) {
                            drawText(layout, color = color, alpha = alpha)
                        }
                    }
                }
        )
    }
}

private const val PosterMinSp = 44f

private const val CollapseRoomKey = "collapse-room"

/** 0 while a page's poster title is fully on screen, 1 once it has scrolled away. */
internal fun posterProgress(
    listState: androidx.compose.foundation.lazy.LazyListState,
    posterHeight: () -> Int
): () -> Float = {
    if (listState.firstVisibleItemIndex > 0) 1f
    else (listState.firstVisibleItemScrollOffset / posterHeight().coerceAtLeast(1).toFloat()).coerceIn(0f, 1f)
}

/**
 * Room to scroll at the end of a poster page: a short page still collapses its
 * poster into the header. Adds only what's missing, so long pages get none.
 */
internal fun LazyListScope.collapseRoom(
    listState: androidx.compose.foundation.lazy.LazyListState,
    posterHeight: () -> Int
) {
    item(key = CollapseRoomKey) {
        val density = LocalDensity.current
        val room by remember {
            var last = 0
            androidx.compose.runtime.derivedStateOf {
                val info = listState.layoutInfo
                val filler = info.visibleItemsInfo.firstOrNull { it.key == CollapseRoomKey }
                if (filler != null && listState.firstVisibleItemIndex == 0) {
                    val top = filler.offset + listState.firstVisibleItemScrollOffset
                    last = (info.viewportEndOffset - info.afterContentPadding + posterHeight() - top).coerceAtLeast(0)
                }
                last
            }
        }
        Spacer(Modifier.height(with(density) { room.toDp() }))
    }
}

/**
 * [collapseRoom] for a grid page (Lists): a full-width filler at the end. While
 * [hold] is true it adds a screen's worth more, so a relayout that shortens the
 * page (grid and list swapping) can't pull a collapsed title back open before
 * the room has caught up.
 */
internal fun androidx.compose.foundation.lazy.grid.LazyGridScope.collapseRoom(
    gridState: androidx.compose.foundation.lazy.grid.LazyGridState,
    hold: () -> Boolean = { false },
    posterHeight: () -> Int
) {
    item(key = CollapseRoomKey, span = { androidx.compose.foundation.lazy.grid.GridItemSpan(maxLineSpan) }) {
        val density = LocalDensity.current
        val room by remember {
            var last = 0
            androidx.compose.runtime.derivedStateOf {
                val info = gridState.layoutInfo
                val filler = info.visibleItemsInfo.firstOrNull { it.key == CollapseRoomKey }
                if (filler != null && gridState.firstVisibleItemIndex == 0) {
                    val top = filler.offset.y + gridState.firstVisibleItemScrollOffset
                    last = (info.viewportEndOffset - info.afterContentPadding + posterHeight() - top).coerceAtLeast(0)
                }
                last + if (hold()) info.viewportSize.height else 0
            }
        }
        Spacer(Modifier.height(with(density) { room.toDp() }))
    }
}

@Composable
private fun DefinitionListItem(
    modifier: Modifier = Modifier,
    body: String,
    index: Int,
    count: Int,
    synonyms: List<String>,
    antonyms: List<String>,
    headwords: Map<String, String>,
    onWordTap: (String) -> Unit
) {
    val textColor = MaterialTheme.colorScheme.onSurface
    val secondaryColor = MaterialTheme.colorScheme.onSurfaceVariant
    val linkColor = MaterialTheme.colorScheme.primary
    val currentOnWordTap = rememberUpdatedState(onWordTap)
    val annotated = remember(body, textColor, secondaryColor, linkColor, headwords) {
        tappableWords(body, textColor, secondaryColor, linkColor, { headwords[it.lowercase()] }) {
            currentOnWordTap.value(it)
        }
    }
    val text = remember(annotated, index, secondaryColor) {
        buildAnnotatedString {
            pushStyle(SpanStyle(color = secondaryColor, fontWeight = FontWeight.Bold))
            append("${index + 1}.")
            pop()
            append("  ")
            append(annotated)
        }
    }
    // Every word is a link to its own entry. A faint hairline under each one says
    // so without the weight of a real underline, which can't be tinted lighter.
    val linkUnderline = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f)
    var layout by remember { mutableStateOf<androidx.compose.ui.text.TextLayoutResult?>(null) }
    SegmentedListItem(
        modifier = modifier,
        shapes = ListItemDefaults.segmentedShapes(index = index, count = count),
        colors = ListItemDefaults.segmentedColors(containerColor = DictionarySurfaces.card),
        content = {
          Column {
            Text(
                text = text,
                style = MaterialTheme.typography.bodyLarge,
                color = textColor,
                onTextLayout = { layout = it },
                modifier = Modifier.drawBehind {
                    val result = layout ?: return@drawBehind
                    val stroke = 1.dp.toPx()
                    val gap = 2.dp.toPx()
                    text.getLinkAnnotations(0, text.length).forEach { link ->
                        if (link.start >= link.end) return@forEach
                        val line = result.getLineForOffset(link.start)
                        // Words never break across lines, so one stroke per word.
                        if (result.getLineForOffset(link.end - 1) != line) return@forEach
                        val y = result.getLineBaseline(line) + gap
                        val startX = result.getHorizontalPosition(link.start, usePrimaryDirection = true)
                        val endX = result.getHorizontalPosition(link.end, usePrimaryDirection = true)
                        // A gentle wave rather than a rule, echoing the wavy
                        // progress indicators: playful, still quiet.
                        val wave = Path().apply {
                            val amplitude = 1.1.dp.toPx()
                            val wavelength = 6.dp.toPx()
                            var x = startX
                            moveTo(x, y)
                            while (x < endX) {
                                val next = (x + wavelength / 2f).coerceAtMost(endX)
                                val crest = if (((x - startX) / (wavelength / 2f)).roundToInt() % 2 == 0) -amplitude else amplitude
                                quadraticTo((x + next) / 2f, y + crest * 2f, next, y)
                                x = next
                            }
                        }
                        drawPath(wave, linkUnderline, style = androidx.compose.ui.graphics.drawscope.Stroke(width = stroke))
                    }
                }
            )
            // The meaning's thesaurus: other words for it, and its opposites,
            // each opening that word's own entry.
            if (synonyms.isNotEmpty() || antonyms.isNotEmpty()) {
                Column(
                    modifier = Modifier.padding(top = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if (synonyms.isNotEmpty()) RelatedWords("Synonyms", synonyms, onWordTap)
                    if (antonyms.isNotEmpty()) RelatedWords("Antonyms", antonyms, onWordTap)
                }
            }
          }
        }
    )
}

/** The words in a definition, as [tappableWords] splits them. */
private val DefinitionWordPattern = Regex("[A-Za-zÀ-ÖØ-öø-ÿ]+(?:['’][A-Za-zÀ-ÖØ-öø-ÿ]+)?")

/**
 * A definition with its words as links, but only the words that have an entry:
 * [headwordFor] gives the entry a word opens (or null, and it stays plain text,
 * so nothing looks tappable that isn't).
 */
private fun tappableWords(
    text: String,
    textColor: Color,
    secondaryColor: Color,
    linkColor: Color,
    headwordFor: (String) -> String?,
    onWordTap: (String) -> Unit
): androidx.compose.ui.text.AnnotatedString {
    val tokenPattern = Regex("(?m)^\\s*\\d+\\.|[A-Za-zÀ-ÖØ-öø-ÿ]+(?:['’][A-Za-zÀ-ÖØ-öø-ÿ]+)?")
    return buildAnnotatedString {
        var cursor = 0
        tokenPattern.findAll(text).forEach { match ->
            append(text.substring(cursor, match.range.first))
            val token = match.value.trim()
            if (token.matches(Regex("\\d+\\."))) {
                append(match.value.takeWhile { it.isWhitespace() })
                pushStyle(SpanStyle(color = secondaryColor, fontWeight = FontWeight.Medium))
                append(token)
                pop()
            } else if (headwordFor(token) == null) {
                append(match.value)
            } else {
                val headword = headwordFor(token)!!
                // Pressed, the word just takes the link colour over its wavy
                // underline; no second, straight underline.
                val activeStyle = SpanStyle(color = linkColor)
                val link = LinkAnnotation.Clickable(
                    tag = "dictionary-word",
                    styles = TextLinkStyles(
                        style = SpanStyle(color = textColor),
                        focusedStyle = activeStyle,
                        hoveredStyle = activeStyle,
                        pressedStyle = activeStyle
                    ),
                    linkInteractionListener = { onWordTap(headword) }
                )
                withLink(link) { append(match.value) }
            }
            cursor = match.range.last + 1
        }
        append(text.substring(cursor))
    }
}

/**
 * A row of related words under a meaning: a quiet label, then one chip per word
 * that opens its entry.
 */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class, ExperimentalMaterial3ExpressiveApi::class)
/**
 * Concentric with the definition card the chips sit in: its rounder (outside)
 * corners are 28dp (the theme's large shape) and its content is inset 16dp, so
 * 28 - 16 = 12dp.
 */
private val RelatedWordChipShape = androidx.compose.foundation.shape.RoundedCornerShape(12.dp)

@Composable
internal fun RelatedWords(label: String, words: List<String>, onWordTap: (String) -> Unit) {
    val haptics = rememberAppHaptics()
    androidx.compose.foundation.layout.FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        itemVerticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            label,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(end = 4.dp)
        )
        words.forEach { word ->
            androidx.compose.material3.SuggestionChip(
                onClick = {
                    haptics(Haptic.Tick)
                    onWordTap(word)
                },
                label = { Text(word) },
                shape = RelatedWordChipShape,
                colors = androidx.compose.material3.SuggestionChipDefaults.suggestionChipColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
                ),
                border = null
            )
        }
    }
}

internal data class DefinitionPart(
    val part: String,
    val definition: String,
    val examples: List<String>,
    // Per definition, in the same order.
    val synonyms: List<List<String>> = emptyList(),
    val antonyms: List<List<String>> = emptyList()
)

internal fun org.json.JSONObject.wordLists(key: String): List<List<String>> {
    val lists = optJSONArray(key) ?: return emptyList()
    return List(lists.length()) { index ->
        val words = lists.optJSONArray(index) ?: return@List emptyList()
        List(words.length()) { words.getString(it) }
    }
}

internal fun Entry.definitionSections(): List<DefinitionPart> {
    if (sections.isBlank()) {
        return listOf(DefinitionPart(part, definition, example.lines().filter { it.isNotBlank() }))
    }
    val data = JSONArray(sections)
    return List(data.length()) { index ->
        val section = data.getJSONObject(index)
        val definitions = section.getJSONArray("definitions")
        val examples = section.getJSONArray("examples")
        DefinitionPart(
            part = section.getString("part"),
            definition = (0 until definitions.length()).joinToString("\n") { "${it + 1}. ${definitions.getString(it)}" },
            examples = List(examples.length()) { examples.getString(it) },
            synonyms = section.wordLists("synonyms"),
            antonyms = section.wordLists("antonyms")
        )
    }
}
