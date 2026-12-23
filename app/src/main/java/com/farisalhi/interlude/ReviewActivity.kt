package com.farisalhi.interlude

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/*
 * A review session (Review.kt): one card at a time. The word, how to say it and
 * where it was saved; the user thinks of its meaning, shows it, and says whether
 * they knew it. Each answer is kept as it's given, so leaving partway loses
 * nothing: the rest stay due.
 */
class ReviewActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        lockPortraitOnPhones()
        enableEdgeToEdge()
        if (android.os.Build.VERSION.SDK_INT >= 29) {
            window.isNavigationBarContrastEnforced = false
        }
        setContent {
            DictionaryTheme(insetStatusBar = android.os.Build.VERSION.SDK_INT < 33) {
                val repository = remember { DictionaryRepository(applicationContext) }
                val collections = rememberWordCollections()
                // The session's words are fixed when it starts, so answering a card
                // (which changes what's due) never reshuffles the ones still to come.
                var session by rememberSaveable { mutableStateOf(ArrayList(collections.reviewSession())) }
                var index by rememberSaveable { mutableIntStateOf(0) }
                var revealed by rememberSaveable { mutableStateOf(false) }
                // The session's answers, in order, for the end: each word, and whether it was known.
                var answered by rememberSaveable { mutableStateOf(ArrayList<String>()) }
                var known by rememberSaveable { mutableStateOf(ArrayList<String>()) }
                // Words this session brought to well learned (WellLearnedBox).
                var learned by rememberSaveable { mutableStateOf(ArrayList<String>()) }
                val haptics = rememberAppHaptics()
                val scope = rememberCoroutineScope()
                val entries by produceState<Map<String, Entry>?>(null, session) {
                    value = repository.lookupWords(session, matchCase = true)
                        .groupBy { it.word }.mapValues { it.value.first() }
                }
                // The card on screen. It trails [index] for the moment an answered card takes
                // to leave; answers and saved state only ever go by [index].
                var shownIndex by remember { mutableIntStateOf(index) }
                val turning = shownIndex != index
                val word = session.getOrNull(shownIndex)
                // Turning to the next card: 0 at rest, to -1 as one leaves, from 1 as one comes.
                val turn = remember { Animatable(0f) }
                val cardMotion = remember {
                    Modifier.graphicsLayer {
                        translationX = turn.value * CardTurnDistance.toPx()
                        alpha = 1f - kotlin.math.abs(turn.value).coerceAtMost(1f)
                    }
                }
                suspend fun turnIn() {
                    turn.snapTo(1f)
                    turn.animateTo(0f, tween(CardInMillis, easing = LinearOutSlowInEasing))
                }
                LaunchedEffect(index) {
                    if (shownIndex != index) {
                        turn.animateTo(-1f, tween(CardOutMillis, easing = FastOutLinearInEasing))
                        shownIndex = index
                        turnIn()
                    } else if (turn.value != 0f) turnIn()
                }
                // A word the dictionary doesn't have (not one saved from it) is passed over.
                LaunchedEffect(word, entries) {
                    if (word != null && entries != null && entries?.get(word) == null) index++
                }
                // Outside the cards, so it carries on filling from one card to the next.
                val progress by animateFloatAsState(
                    if (session.isEmpty()) 0f else (index + 1f).coerceAtMost(session.size.toFloat()) / session.size,
                    spring(stiffness = 200f),
                    label = "Review progress"
                )
                // Words in a definition open their own page, over the review.
                val openWord: (String) -> Unit = { tapped ->
                    scope.launch {
                        repository.lookupExact(tapped)?.let { next ->
                            if (lifecycle.currentState == Lifecycle.State.RESUMED) {
                                startActivity(definitionIntent(this@ReviewActivity, next, listOf(word.orEmpty()), origin = "Review"))
                            }
                        }
                    }
                }
                val onBack = { onBackPressedDispatcher.onBackPressed() }
                Box(Modifier.fillMaxSize()) {
                    when {
                        session.isEmpty() -> ReviewMessage(
                            heading = "Nothing to review",
                            body = "Words you save, or add to a list, come up for review the day after.",
                            onBack = onBack,
                            primary = "Done" to { finish() }
                        )
                        word == null -> {
                            val moreDue = collections.reviewDueCount()
                            val missed = answered.size - known.size
                            ReviewMessage(
                                heading = "Done for today",
                                body = buildString {
                                    append("You knew ${known.size} of ${answered.size} ${if (answered.size == 1) "word" else "words"}.")
                                    if (missed > 0) append(" ${if (missed == 1) "The one you missed comes" else "The $missed you missed come"} back tomorrow.")
                                    if (moreDue > 0) append("\n\n$moreDue more ${if (moreDue == 1) "is" else "are"} due, if you'd like to keep going.")
                                },
                                results = answered.map { it to (it in known) },
                                learned = learned,
                                contentMotion = cardMotion,
                                onBack = onBack,
                                primary = "Done" to { finish() },
                                secondary = if (moreDue > 0) "Keep going" to {
                                    session = ArrayList(collections.reviewSession())
                                    index = 0
                                    answered = ArrayList()
                                    known = ArrayList()
                                    learned = ArrayList()
                                    revealed = false
                                    shownIndex = 0
                                    scope.launch { turnIn() }
                                } else null
                            )
                        }
                        entries != null -> entries?.get(word)?.let { entry ->
                            // A fresh page, scroll position and poster for every card.
                            key(word) {
                                DefinitionScreen(
                                    selected = entry,
                                    resolveWords = { repository.resolveWords(it) },
                                    bookmarkAction = { DefinitionActions(word, collections) },
                                    onBack = onBack,
                                    onOpenWord = { tapped -> openWord(tapped) },
                                    eyebrow = { ReviewProgress(shownIndex + 1, session.size) { progress } },
                                    source = reviewSource(word, collections)?.let { "From $it" },
                                    contentMotion = cardMotion,
                                    // An answered card leaves with its meaning still showing.
                                    hiddenMeaningPrompt = if (revealed || turning) null
                                        else "What does it mean? Think of it, then show the meaning.",
                                    bottomBar = ReviewBarExtent
                                )
                            }
                        }
                    }
                    if (word != null && entries?.get(word) != null) {
                        ReviewAnswerBar(
                            // After the last card there's no next one to close back up for.
                            revealed = revealed || index >= session.size,
                            onReveal = reveal@{
                                if (turning) return@reveal
                                haptics(Haptic.Rise)
                                revealed = true
                            },
                            onAnswer = answer@{ knewIt ->
                                // A second tap as the card leaves isn't an answer to the next one.
                                if (turning || !revealed) return@answer
                                haptics(if (knewIt) Haptic.Tick else Haptic.LowTick)
                                collections.answerReview(word, knewIt)
                                answered = ArrayList(answered + word)
                                if (knewIt) known = ArrayList(known + word)
                                if (knewIt && collections.reviewRecords[word]?.box == WellLearnedBox) learned = ArrayList(learned + word)
                                revealed = false
                                index++
                            },
                            modifier = Modifier.align(Alignment.BottomCenter)
                        )
                    }
                }
            }
        }
    }
}

/** Where the word was saved, for the card: its first list, or Saved words. */
private fun reviewSource(word: String, collections: WordCollections): String? =
    collections.lists.firstOrNull { word in it.words }?.name
        ?: "Saved words".takeIf { word in collections.savedWords }

// One card giving way to the next: a quick step aside, then the next settles in.
private val CardTurnDistance = 32.dp
private const val CardOutMillis = 130
private const val CardInMillis = 260

// The review's buttons: big, and lifted well off the bottom edge so a thumb
// reaches them without stretching down to it.
private val ReviewButtonHeight = 64.dp
private val ReviewBarLift = 40.dp
/**
 * How far up the page the bottom bar reaches, above the navigation bar: the
 * buttons and their lift, then the shared under-bar ramp above them, so the
 * blur and tint are at full strength behind the buttons (Not yet has no fill of
 * its own) and ease out above.
 */
private val ReviewBarExtent = ReviewButtonHeight + ReviewBarLift + UnderBarRamp

/**
 * The bar the review's buttons sit in, over the bottom of the page: the answer
 * buttons on a card, and Done at the end, in the same place, so the last answer
 * and Done are taps in the same spot.
 */
@Composable
private fun ReviewBottomBar(modifier: Modifier = Modifier, content: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit) {
    val page = DictionarySurfaces.page
    // The page under it blurs (DictionaryDetailScaffold's bottomBar); this is the
    // matching tint. Without progressive blur, a plain fade to the page colour
    // over the same ramp, solid behind the buttons.
    val tint = if (android.os.Build.VERSION.SDK_INT >= 33) {
        Modifier.underBarTint(page, BarEdge.Bottom)
    } else {
        Modifier.drawBehind {
            drawRect(Brush.verticalGradient(0f to Color.Transparent, 1f to page, startY = 0f, endY = UnderBarRamp.toPx()))
        }
    }
    Box(
        modifier
            .fillMaxWidth()
            .then(tint)
            .navigationBarsPadding()
            // Lined up with the page's text column, which centres on wide screens.
            .padding(horizontal = contentHorizontalInset())
            .padding(top = UnderBarRamp, bottom = ReviewBarLift)
    ) {
        Row(Modifier.fillMaxWidth().height(ReviewButtonHeight), content = content)
    }
}

/** "Review" and a wavy line filling as the session goes, above each card's word. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ReviewProgress(position: Int, count: Int, progress: () -> Float) {
    Row(
        // Read out as words; the line itself says nothing a screen reader needs.
        Modifier.clearAndSetSemantics { contentDescription = "Review, word $position of $count" },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("Review", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
        // Its wave echoes the wavy underlines under a definition's links.
        LinearWavyProgressIndicator(progress = progress, modifier = Modifier.weight(1f))
    }
}

/**
 * At the bottom, where a thumb rests: one wide Show meaning, which splits on
 * reveal into Not yet and Knew it. Not yet grows in from the left as Show meaning
 * narrows and turns into Knew it, and they close back up for the next card.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ReviewAnswerBar(
    revealed: Boolean,
    onReveal: () -> Unit,
    onAnswer: (knewIt: Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val split by animateFloatAsState(
        if (revealed) 1f else 0f,
        spring(dampingRatio = 0.7f, stiffness = 380f),
        label = "Answer buttons split"
    )
    // The spring overshoots a little; weights and colours need it in bounds.
    val amount = split.coerceIn(0f, 1f)
    val colors = MaterialTheme.colorScheme
    ReviewBottomBar(modifier) {
        if (amount > 0.01f) {
            OutlinedButton(
                onClick = { onAnswer(false) },
                enabled = revealed,
                shapes = ButtonDefaults.shapes(),
                contentPadding = PaddingValues(0.dp),
                modifier = Modifier.weight(split.coerceAtLeast(0.01f)).fillMaxHeight()
                    .graphicsLayer { alpha = amount }
            ) {
                // Only once the button is wide enough to hold it, or it spills past the edges.
                Text(
                    "Not yet",
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier.graphicsLayer { alpha = ((amount - 0.6f) / 0.4f).coerceIn(0f, 1f) }
                )
            }
            Spacer(Modifier.width(12.dp * amount))
        }
        Button(
            onClick = { if (revealed) onAnswer(true) else onReveal() },
            shapes = ButtonDefaults.shapes(),
            colors = ButtonDefaults.buttonColors(
                containerColor = lerp(colors.secondaryContainer, colors.primary, amount),
                contentColor = lerp(colors.onSecondaryContainer, colors.onPrimary, amount)
            ),
            modifier = Modifier.weight(1f).fillMaxHeight()
        ) {
            // Fade through, quickly: the old label is gone before the new one
            // comes in, and neither spills past the button as it narrows.
            androidx.compose.animation.AnimatedContent(
                revealed,
                transitionSpec = {
                    androidx.compose.animation.fadeIn(androidx.compose.animation.core.tween(150, delayMillis = 90)) togetherWith
                        androidx.compose.animation.fadeOut(androidx.compose.animation.core.tween(90))
                },
                modifier = Modifier.clipToBounds(),
                label = "Answer button label"
            ) { shown ->
                Text(
                    if (shown) "Knew it" else "Show meaning",
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    softWrap = false
                )
            }
        }
    }
}

/**
 * The start and end of a session: its heading as a poster that types itself out,
 * as a word's does, then a line or two, how each word went, and a way out, in the
 * bottom bar where the answer buttons were.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ReviewMessage(
    heading: String,
    body: String,
    onBack: () -> Unit,
    primary: Pair<String, () -> Unit>,
    secondary: Pair<String, () -> Unit>? = null,
    results: List<Pair<String, Boolean>> = emptyList(),
    learned: List<String> = emptyList(),
    contentMotion: Modifier = Modifier
) {
    val listState = rememberLazyListState()
    var posterHeight by remember { mutableIntStateOf(1) }
    val posterGone = posterProgress(listState) { posterHeight }
    Box(Modifier.fillMaxSize()) {
        DictionaryDetailScaffold(
            title = heading,
            onBack = onBack,
            contentTopPadding = 0.dp,
            listState = listState,
            collapsedTitleAlpha = { collapsedTitleAlpha(posterGone()) },
            bottomBar = ReviewBarExtent
        ) {
            item(key = "poster") {
                PosterWord(word = heading, gone = posterGone, modifier = contentMotion.onSizeChanged { posterHeight = it.height.coerceAtLeast(1) })
            }
            item(key = "message") {
                Column(
                    contentMotion.padding(start = 8.dp, end = 8.dp, top = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(24.dp)
                ) {
                    Text(body, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (results.isNotEmpty()) ReviewResults(results)
                    if (learned.isNotEmpty()) {
                        // A word's one celebration: reaching well learned, about two months of
                        // remembering it. It still comes back, just rarely.
                        Text(
                            buildAnnotatedString {
                                learned.forEachIndexed { i, word ->
                                    if (i > 0) append(if (i == learned.lastIndex) " and " else ", ")
                                    withStyle(SpanStyle(fontStyle = FontStyle.Italic)) { append(word) }
                                }
                                val next = reviewGapText(ReviewGapsDays[WellLearnedBox])
                                append(if (learned.size == 1) " is well learned. Next in $next." else " are well learned. Next in $next.")
                            },
                            style = MaterialTheme.typography.bodyLarge
                        )
                    }
                }
            }
            collapseRoom(listState) { posterHeight }
        }
        // Done where Knew it was; Keep going, if there's more, where Not yet was.
        ReviewBottomBar(Modifier.align(Alignment.BottomCenter)) {
            if (secondary != null) {
                OutlinedButton(
                    onClick = secondary.second,
                    shapes = ButtonDefaults.shapes(),
                    modifier = Modifier.weight(1f).fillMaxHeight()
                ) { Text(secondary.first, style = MaterialTheme.typography.titleMedium) }
                Spacer(Modifier.width(12.dp))
            }
            Button(
                onClick = primary.second,
                shapes = ButtonDefaults.shapes(),
                modifier = Modifier.weight(1f).fillMaxHeight()
            ) { Text(primary.first, style = MaterialTheme.typography.titleMedium) }
        }
    }
}

/**
 * How each word went: a filled shape for one known, an outline for one coming
 * back tomorrow. They pop in one by one once the heading has typed itself out.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ReviewResults(results: List<Pair<String, Boolean>>) {
    val colors = MaterialTheme.colorScheme
    val shape = MaterialShapes.Cookie9Sided.toShape()
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        results.forEachIndexed { i, (word, knewIt) ->
            val pop = remember { Animatable(0f) }
            LaunchedEffect(Unit) {
                delay(ResultsStartMillis + i * ResultsStaggerMillis)
                pop.animateTo(1f, spring(dampingRatio = 0.5f, stiffness = 400f))
            }
            Row(
                Modifier.clearAndSetSemantics {
                    contentDescription = if (knewIt) "$word, knew it" else "$word, coming back tomorrow"
                },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    Modifier.size(20.dp)
                        .graphicsLayer { scaleX = pop.value; scaleY = pop.value }
                        .then(
                            if (knewIt) Modifier.background(colors.primary, shape)
                            else Modifier.border(2.dp, colors.outline, shape)
                        )
                )
                Text(
                    word,
                    style = MaterialTheme.typography.bodyLarge,
                    color = if (knewIt) colors.onSurface else colors.onSurfaceVariant,
                    modifier = Modifier.graphicsLayer { alpha = pop.value.coerceIn(0f, 1f) }
                )
            }
        }
    }
}

/** About when the end's heading has finished typing (TypewriterDefaults.MaxMillis, and a breath). */
private const val ResultsStartMillis = 450L
private const val ResultsStaggerMillis = 70L
