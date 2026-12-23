package com.farisalhi.interlude

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.enableEdgeToEdge
import androidx.activity.compose.setContent
import kotlinx.coroutines.flow.first
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.windowInsetsBottomHeight
import androidx.compose.foundation.lazy.staggeredgrid.itemsIndexed
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.FloatingToolbarDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.produceState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.layout.onSizeChanged
import androidx.lifecycle.Lifecycle

class WordListActivity : ComponentActivity() {
    override fun onResume() {
        super.onResume()
        DefinitionTrail.arrived(0)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        lockPortraitOnPhones()
        val listId = intent.getStringExtra("listId") ?: run {
            finish()
            return
        }
        enableEdgeToEdge()
        if (android.os.Build.VERSION.SDK_INT >= 29) {
            window.isNavigationBarContrastEnforced = false
        }
        setContent {
            DictionaryTheme(insetStatusBar = android.os.Build.VERSION.SDK_INT < 33) {
                val repository = remember { DictionaryRepository(applicationContext) }
                val collections = rememberWordCollections()
                // Saved words opens here too, as a list that can't be edited.
                val list = if (listId == SavedWordsListId) {
                    WordList(SavedWordsListId, "Saved words", "", collections.savedWords)
                } else collections.lists.firstOrNull { it.id == listId }
                if (list == null) {
                    LaunchedEffect(Unit) { finish() }
                    return@DictionaryTheme
                }
                val lookedUp by produceState(repository.prefetchedList(list.words), list.words) {
                    value = repository.lookupWords(list.words, matchCase = true)
                }
                // Filtered here too, so a swiped-away word leaves without waiting on the lookup.
                val sortStore = rememberWordSortStore()
                var sort by remember(list.id) { mutableStateOf(sortStore.load(list.id)) }
                // What the filter says while it's open; null when it's closed.
                var filter by rememberSaveable { mutableStateOf<String?>(null) }
                val shownWords = remember(list.words, sort, filter) { arrangeWords(list.words, sort, filter.orEmpty()) }
                val entries = remember(lookedUp, shownWords) {
                    val byWord = lookedUp.associateBy { it.word }
                    shownWords.mapNotNull { byWord[it] }
                }
                val snackbarHostState = remember { SnackbarHostState() }
                val removeWord = rememberListWordRemover(list.id, collections, snackbarHostState)
                val listState = rememberLazyListState()
                val hasDescription = list.description.isNotBlank()
                // Opening the filter brings the words' heading up under the bar, so what
                // it finds shows above the keyboard.
                LaunchedEffect(filter != null) {
                    if (filter != null) listState.animateScrollToItem(if (hasDescription) 2 else 1)
                }
                androidx.activity.compose.BackHandler(enabled = filter != null) { filter = null }
                var posterHeight by remember { mutableIntStateOf(1) }
                val posterGone = posterProgress(listState) { posterHeight }
                val voice = remember(list.id, list.font) {
                    if (list.id == SavedWordsListId) PosterFonts.savedWords
                    else PosterFonts.forList(list.font, list.id)
                }
                // The page wears the list's own theme, if it has one.
                ListTheme(list.theme) {
                // Reading mode opens out of the page's FAB, as search does on Home.
                val readingOverlay = rememberFabOverlayState()
                Box(Modifier.fillMaxSize()) {
                DictionaryDetailScaffold(
                    title = list.name,
                    onBack = { onBackPressedDispatcher.onBackPressed() },
                    // The list's own page colour fills in around it as it recedes.
                    modifier = Modifier.fabOverlayBackdrop(readingOverlay, DictionarySurfaces.page),
                    actions = {
                        // Saved words is the bookmarks, not a list of its own: nothing to edit.
                        if (list.id != SavedWordsListId) EditListButton(list, collections, Modifier.padding(end = 16.dp))
                    },
                    contentTopPadding = 0.dp,
                    listState = listState,
                    collapsedTitleAlpha = { collapsedTitleAlpha(posterGone()) }
                ) {
                    item(key = "poster") {
                        Column(Modifier.onSizeChanged { posterHeight = it.height.coerceAtLeast(1) }.padding(bottom = 8.dp)) {
                            PosterWord(
                                word = list.name, gone = posterGone, voice = voice,
                                handsOffCaret = list.subtitle.isNotBlank()
                            )
                            if (list.subtitle.isNotBlank()) {
                                // The subtitle (an author, say) in the title's own face,
                                // set close under it like a book's title page, fading as
                                // the poster scrolls away.
                                val family = remember(voice) { voice?.let { (PosterFonts.ready(it) ?: PosterFonts.load(it))?.first() } }
                                TypewriterText(
                                    list.subtitle,
                                    millisPerLetter = TypewriterDefaults.SubtitleMillisPerLetter,
                                    maxMillis = TypewriterDefaults.SubtitleMaxMillis,
                                    // Starts as the title finishes, taking over its caret.
                                    delayMillis = typewriterMillis(list.name, TypewriterDefaults.MillisPerLetter, TypewriterDefaults.MaxMillis),
                                    style = MaterialTheme.typography.headlineSmall.copy(
                                        fontFamily = family ?: MaterialTheme.typography.headlineSmall.fontFamily,
                                        fontWeight = if (family == null) FontWeight.Medium else FontWeight.Normal,
                                        fontSize = 26.sp,
                                        lineHeight = 32.sp
                                    ),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(start = 8.dp, end = 8.dp, top = 4.dp)
                                        .graphicsLayer { alpha = 1f - posterGone().let { it * it } }
                                )
                            }
                        }
                    }
                    if (hasDescription) {
                        item(key = "description") {
                            Text(
                                list.description,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 12.dp),
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    item(key = "words-heading") {
                        WordListHeading(
                            count = list.words.size,
                            shown = shownWords.size,
                            sort = sort,
                            onSort = {
                                sort = it
                                sortStore.save(list.id, it)
                            },
                            filtering = filter != null,
                            onFilteringChange = { filter = if (it) "" else null }
                        )
                    }
                    filter?.let { typed ->
                        item(key = "filter") {
                            WordFilterField(typed, onFilterChange = { filter = it }, modifier = Modifier.animateItem())
                        }
                        if (shownWords.isEmpty() && list.words.isNotEmpty()) {
                            item(key = "no-matches") {
                                Text(
                                    "No words here match “${typed.trim()}”.",
                                    modifier = Modifier.animateItem().padding(8.dp),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                    if (list.words.isEmpty()) {
                        item(key = "empty") {
                            Text(
                                if (list.id == SavedWordsListId) "Bookmark a word from its definition to save it here."
                                else "Touch and hold a word or its bookmark to add it to this list.",
                                modifier = Modifier.animateItem().padding(8.dp),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    itemsIndexed(entries, key = { _, entry -> "word:${entry.word}" }) { index, entry ->
                        // Swipe right to take the word out of this list only; touch
                        // and hold still opens the lists menu. Removing a word
                        // closes the gap rather than snapping shut.
                        SwipeToRemove(onRemove = { removeWord(entry.word) }, modifier = Modifier.animateItem()) { rowModifier ->
                            DictionaryEntryRow(
                                rowModifier = rowModifier,
                                entry = entry,
                                collections = collections,
                                shapes = ListItemDefaults.segmentedShapes(index = index, count = entries.size),
                                onClick = {
                                    if (lifecycle.currentState == Lifecycle.State.RESUMED) {
                                        startActivity(definitionIntent(this@WordListActivity, entry, origin = list.name, theme = list.theme))
                                    }
                                }
                            )
                        }
                    }
                    // Room to scroll the last word clear of the FAB.
                    item(key = "fab-room") {
                        Spacer(Modifier.height(FloatingControlHeight + FloatingToolbarDefaults.ScreenOffset))
                        // And clear of the filter's keyboard.
                        if (filter != null) Spacer(Modifier.windowInsetsBottomHeight(WindowInsets.ime))
                    }
                    collapseRoom(listState) { posterHeight }
                }
                ReadingModeFab(
                    list = list,
                    overlay = readingOverlay,
                    modifier = Modifier.align(Alignment.BottomEnd).navigationBarsPadding()
                        .padding(FloatingToolbarDefaults.ScreenOffset)
                )
                SnackbarHost(
                    snackbarHostState,
                    modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding()
                        .padding(bottom = FloatingControlHeight + FloatingToolbarDefaults.ScreenOffset)
                ) { RoundedSnackbar(it) }
                ReadingModeOverlay(
                    overlay = readingOverlay,
                    list = list,
                    collections = collections,
                    repository = repository,
                    recentStore = remember { RecentSearchStore(applicationContext) },
                    onOpenDefinition = { entry ->
                        if (lifecycle.currentState == Lifecycle.State.RESUMED) {
                            // The definition keeps the screen on too while reading.
                            startActivity(
                                definitionIntent(this@WordListActivity, entry, origin = list.name, theme = list.theme)
                                    .putExtra(ReadingModeExtra, true)
                            )
                        }
                    }
                )
                }
                }
            }
        }
    }
}
