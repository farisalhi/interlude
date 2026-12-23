package com.farisalhi.interlude

import android.content.Context
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import kotlinx.coroutines.flow.first
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.ui.Alignment
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.staggeredgrid.itemsIndexed
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.History
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.ListItemShapes
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.draw.blur
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.blur.BlurRadiusSpec
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import kotlinx.coroutines.launch

@Composable
@OptIn(ExperimentalMaterial3Api::class)
internal fun SearchScreen(
    repository: DictionaryRepository,
    recentStore: RecentSearchStore,
    // Home's already-loaded recents, so the list is built in the first frame,
    // hidden behind the FAB, rather than mid-animation when a fresh lookup lands.
    initialRecents: List<Entry> = emptyList(),
    // Told when a recent search is removed here (or put back), for Home's own list.
    onRecentsChange: () -> Unit = {},
    modifier: Modifier = Modifier,
    contentBlur: () -> Float = { 0f },
    // Overrides the field's hint (reading mode names the list words go to).
    placeholder: String? = null,
    // Reading mode's hooks; plain search leaves them unset.
    // Told of every edit to the field.
    onQueryChange: (String) -> Unit = {},
    // Stands in for the best match at the top of the results, as a card; open
    // shows its definition the way a result row does.
    bestMatch: (@Composable (entry: Entry, open: () -> Unit) -> Unit)? = null,
    // Replaces Recent searches while the field is empty.
    idleContent: (LazyListScope.() -> Unit)? = null,
    // The keyboard's action key hands over the best match (instead of opening
    // it) and the field clears for the next word.
    onSubmit: ((Entry) -> Unit)? = null,
    // How long the opened word stays in the field after returning from its
    // definition, before its card eases out and the field clears.
    returnSettleMillis: Long = ReturnTransitionMillis,
    onBack: () -> Unit,
    onOpenDefinition: (Entry) -> Unit
) {
    var query by rememberSaveable { mutableStateOf("") }
    val contentInset = contentHorizontalInset()
    val focusRequester = remember { FocusRequester() }
    val keyboardController = LocalSoftwareKeyboardController.current
    val scope = rememberCoroutineScope()
    var recentWords by remember { mutableStateOf(recentStore.load()) }
    var recentEntries by remember { mutableStateOf(initialRecents) }
    var searchResult by remember { mutableStateOf(SearchResultsState("", SearchResults())) }
    val context = LocalContext.current
    val searchPreferences = remember { context.getSharedPreferences("search", Context.MODE_PRIVATE) }
    // The last tab used is where search opens next time.
    // Thesaurus tab (off; see Thesaurus.kt): search is always the dictionary. To
    // bring the tab back, restore the remembered mode below and the toggle, swipe
    // and header height marked "Thesaurus tab" further down.
    var mode by remember { mutableStateOf(SearchMode.Dictionary) }
    // var mode by remember {
    //     mutableStateOf(SearchMode.entries.firstOrNull { it.name == searchPreferences.getString("mode", null) } ?: SearchMode.Dictionary)
    // }
    fun selectMode(selected: SearchMode) {
        mode = selected
        searchPreferences.edit().putString("mode", selected.name).apply()
    }
    var thesaurusResult by remember { mutableStateOf(ThesaurusResultsState("", emptyList())) }
    val listState = rememberLazyListState()
    val edgeHaptics = rememberEdgeHaptics()
    val appHaptics = rememberAppHaptics()
    val searching = searchResult.query != query
    // While the next query's results load, the last ones stay up rather than
    // the rows blinking out on every keystroke.
    val suggestions = if (query.isBlank()) emptyList() else searchResult.results.entries
    val entries = if (query.isBlank()) recentEntries else suggestions
    // Nothing matched: these are words spelled like it, offered under "Did you mean".
    val guessing = query.isNotBlank() && searchResult.results.guesses
    LaunchedEffect(Unit) {
        // Focus as soon as the search field has had its first frame. The keyboard
        // opens alongside the circular reveal instead of waiting for it to end.
        androidx.compose.runtime.withFrameNanos { }
        focusRequester.requestFocus()
        keyboardController?.show()
    }
    // New recents join the list once it's back on screen (see WordHistory.kt).
    val shownRecents = rememberArrivals(recentWords, ready = query.isBlank())
    val recentKeys = rememberRecentKeys(recentEntries.map { it.word })
    val snackbarHostState = remember { androidx.compose.material3.SnackbarHostState() }
    // Swiping a recent search away works as it does on Home, with Undo.
    fun removeRecent(word: String) {
        val index = recentWords.indexOfFirst { it.equals(word, ignoreCase = true) }
        if (index < 0) return
        recentStore.remove(word)
        recentWords = recentStore.load()
        onRecentsChange()
        scope.launch {
            snackbarHostState.currentSnackbarData?.dismiss()
            val result = snackbarHostState.showSnackbar(
                "Removed “$word”", actionLabel = "Undo", duration = androidx.compose.material3.SnackbarDuration.Short
            )
            if (result == androidx.compose.material3.SnackbarResult.ActionPerformed) {
                recentStore.restore(word, index)
                recentWords = recentStore.load()
                onRecentsChange()
            }
        }
    }
    LaunchedEffect(shownRecents) {
        val newest = recentEntries.firstOrNull()?.word
        recentEntries = repository.lookupWords(shownRecents)
        // A word just added (or moved) to the front glides into view by the search
        // bar if the list was scrolled away from it.
        if (recentEntries.firstOrNull()?.word != newest && query.isBlank() && listState.canScrollBackward) {
            listState.animateScrollToItem(0)
        }
    }
    LaunchedEffect(query) {
        searchResult = SearchResultsState(
            query,
            if (query.isBlank()) SearchResults() else repository.search(query)
        )
    }
    LaunchedEffect(searchResult, mode) {
        if (mode != SearchMode.Thesaurus || thesaurusResult.query == searchResult.query) return@LaunchedEffect
        val result = searchResult
        thesaurusResult = ThesaurusResultsState(
            result.query,
            kotlinx.coroutines.withContext(Dispatchers.Default) { thesaurusEntries(result.query, result.results.entries) }
        )
    }
    // In the thesaurus, tapping a word looks it up in place; start it at the top.
    // Thesaurus hops (a chip, a row or a recent) are a trail: Back retraces it,
    // returning to each word where it was scrolled. Typing starts a new trail.
    val hopTrail = remember { androidx.compose.runtime.mutableStateListOf<ThesaurusHop>() }
    val hopShift = remember { Animatable(0f) }
    val hopAlpha = remember { Animatable(1f) }
    var hopJob by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    val density = LocalDensity.current

    // M3 shared axis X: the current word fades out drifting away, then the next
    // slides in 30dp from the side it is coming from (forward from the end, back
    // from the start) once its results are ready, so nothing pops in.
    fun hopTo(word: String, forward: Boolean, scrollIndex: Int = 0, scrollOffset: Int = 0) {
        hopJob?.cancel()
        hopJob = scope.launch {
            keyboardController?.hide()
            val direction = if (forward) 1f else -1f
            kotlinx.coroutines.coroutineScope {
                launch { hopAlpha.animateTo(0f, tween(ThesaurusHopOutMillis, easing = LinearEasing)) }
                hopShift.animateTo(-direction, tween(ThesaurusHopOutMillis, easing = FastOutLinearInEasing))
            }
            query = word
            kotlinx.coroutines.withTimeoutOrNull(1000) {
                androidx.compose.runtime.snapshotFlow { thesaurusResult.query }.first { it == word }
            }
            // Let the new results lay out before scrolling to where they were left.
            androidx.compose.runtime.withFrameNanos { }
            listState.scrollToItem(scrollIndex, scrollOffset)
            hopShift.snapTo(direction)
            kotlinx.coroutines.coroutineScope {
                launch { hopAlpha.animateTo(1f, tween(ThesaurusHopInMillis, easing = LinearOutSlowInEasing)) }
                hopShift.animateTo(0f, tween(ThesaurusHopInMillis, easing = ThesaurusHopInEasing))
            }
        }
    }

    fun lookUpInThesaurus(word: String) {
        if (word == query) return
        hopTrail.add(ThesaurusHop(query, listState.firstVisibleItemIndex, listState.firstVisibleItemScrollOffset))
        hopTo(word, forward = true)
    }

    // A trail belongs to the thesaurus; switching tabs ends it.
    LaunchedEffect(mode) { hopTrail.clear() }
    val canHopBack = mode == SearchMode.Thesaurus && hopTrail.isNotEmpty()
    fun hopBack() {
        appHaptics(Haptic.LowTick)
        val previous = hopTrail.removeAt(hopTrail.lastIndex)
        hopTo(previous.query, forward = false, previous.scrollIndex, previous.scrollOffset)
    }
    androidx.activity.compose.BackHandler(enabled = canHopBack) { hopBack() }

    // Clearing for the next word: the card (and the rows under it) ease out
    // rather than vanishing with the query.
    val resultsExit = remember { Animatable(0f) }

    fun editQuery(text: String) {
        hopJob?.cancel()
        hopTrail.clear()
        query = text
        onQueryChange(text)
        scope.launch {
            hopShift.snapTo(0f)
            hopAlpha.snapTo(1f)
            // Results that eased out stay hidden while they leave; new ones show.
            if (text.isNotEmpty()) resultsExit.snapTo(0f)
        }
    }

    // The idle list starts fading in halfway through the results' exit, so the
    // two crossfade instead of leaving a blank beat between them. The leaving
    // rows keep reading resultsExit while they animate out, so it is left at 1
    // until the next query brings results back.
    suspend fun clearForNextWord() {
        if (bestMatch != null) kotlinx.coroutines.coroutineScope {
            launch { resultsExit.animateTo(1f, tween(ResultsExitMillis, easing = FastOutLinearInEasing)) }
            kotlinx.coroutines.delay(ResultsExitMillis / 2L)
            editQuery("")
            listState.scrollToItem(0)
        } else {
            editQuery("")
            listState.scrollToItem(0)
        }
    }

    // Coming back from a definition opened here starts a fresh search: the field
    // is cleared (and ready to type in) rather than holding the last word.
    var clearOnReturn by remember { mutableStateOf(false) }
    fun openDefinition(entry: Entry) {
        clearOnReturn = true
        onOpenDefinition(entry)
    }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        if (clearOnReturn) {
            clearOnReturn = false
            // The definition just opened added itself to recents; show it there.
            recentWords = recentStore.load()
            focusRequester.requestFocus()
            keyboardController?.show()
            val returnedTo = query
            scope.launch {
                kotlinx.coroutines.delay(returnSettleMillis)
                // Typing in the meantime keeps what was typed.
                if (query != returnedTo) return@launch
                clearForNextWord()
            }
        }
    }

    // Switching tabs (the toggle or a swipe) slides the results across like the
    // Home and Lists tabs: out toward the side being left, in from the other,
    // once the new tab's results are ready.
    fun switchMode(selected: SearchMode) {
        if (selected == mode) return
        hopJob?.cancel()
        hopJob = scope.launch {
            val direction = if (selected == SearchMode.Thesaurus) 1f else -1f
            kotlinx.coroutines.coroutineScope {
                launch { hopAlpha.animateTo(0f, tween(ThesaurusHopOutMillis, easing = LinearEasing)) }
                hopShift.animateTo(-direction, tween(ThesaurusHopOutMillis, easing = FastOutLinearInEasing))
            }
            selectMode(selected)
            if (selected == SearchMode.Thesaurus && query.isNotBlank()) {
                kotlinx.coroutines.withTimeoutOrNull(1000) {
                    androidx.compose.runtime.snapshotFlow { thesaurusResult.query }.first { it == query }
                }
            }
            androidx.compose.runtime.withFrameNanos { }
            listState.scrollToItem(0)
            hopShift.snapTo(direction)
            kotlinx.coroutines.coroutineScope {
                launch { hopAlpha.animateTo(1f, tween(ThesaurusHopInMillis, easing = LinearOutSlowInEasing)) }
                hopShift.animateTo(0f, tween(ThesaurusHopInMillis, easing = ThesaurusHopInEasing))
            }
        }
    }
    var searchFieldBounds by remember { mutableStateOf<Rect?>(null) }
    var screenCoordinates by remember { mutableStateOf<LayoutCoordinates?>(null) }

    fun submitSearch(submittedQuery: String) {
        // Thesaurus results are already on screen; Search just puts the keyboard away.
        if (mode == SearchMode.Thesaurus) {
            keyboardController?.hide()
            return
        }
        scope.launch {
            // A guess is never opened (or, while reading, saved) without being chosen.
            val results = if (searching) repository.search(submittedQuery) else searchResult.results
            val result = results.entries.firstOrNull().takeIf { !results.guesses }
            if (query != submittedQuery || result == null) return@launch
            if (onSubmit != null) {
                onSubmit(result)
                // Long enough to watch the save land before the field clears.
                kotlinx.coroutines.delay(SubmitSettleMillis)
                if (query != submittedQuery) return@launch
                clearForNextWord()
            } else openDefinition(result)
        }
    }

    // Same recessed page / bright card pairing as Home, so results read as the same rows.
    val searchPageColor = DictionarySurfaces.page
    val progressiveBlurSupported = android.os.Build.VERSION.SDK_INT >= 33
    Box(
        modifier.fillMaxSize()
            .onGloballyPositioned { screenCoordinates = it }
            // Thesaurus tab: swipe between Dictionary and Thesaurus.
            // // Swipe between Dictionary and Thesaurus, as Home swipes between its
            // // tabs: only a swipe toward the other tab is claimed, and never one
            // // that starts in the search field (that drags the cursor).
            // .pointerInput(mode) {
            //     awaitEachGesture {
            //         val down = awaitFirstDown(pass = PointerEventPass.Initial)
            //         val downInRoot = screenCoordinates?.takeIf { it.isAttached }?.localToRoot(down.position)
            //         if (downInRoot != null && searchFieldBounds?.contains(downInRoot) == true) return@awaitEachGesture
            //         var claimed = false
            //         var totalX = 0f
            //         var totalY = 0f
            //         while (true) {
            //             val event = awaitPointerEvent(PointerEventPass.Initial)
            //             val change = event.changes.firstOrNull { it.id == down.id } ?: break
            //             if (!change.pressed) break
            //             val delta = change.positionChange()
            //             if (!claimed) {
            //                 totalX += delta.x
            //                 totalY += delta.y
            //                 if (maxOf(abs(totalX), abs(totalY)) <= viewConfiguration.touchSlop) continue
            //                 if (abs(totalY) > abs(totalX)) break
            //                 if (abs(totalX) <= viewConfiguration.touchSlop) continue
            //                 val towardOtherTab = if (mode == SearchMode.Dictionary) totalX < 0f else totalX > 0f
            //                 if (!towardOtherTab) break
            //                 claimed = true
            //                 appHaptics(Haptic.Tick)
            //                 switchMode(if (totalX < 0f) SearchMode.Thesaurus else SearchMode.Dictionary)
            //             }
            //             change.consume()
            //         }
            //     }
            // }
    ) {
        val transitionBlurSupported = android.os.Build.VERSION.SDK_INT >= 31
        Box(Modifier.fillMaxSize().then(if (transitionBlurSupported) Modifier.blur {
            blurRadiusSpec = BlurRadiusSpec.uniform(10.dp * contentBlur().coerceIn(0f, 1f))
        } else Modifier)) {
        // Keep the Search surface edge-to-edge beneath the transparent gesture bar.
        Box(Modifier.fillMaxSize().background(searchPageColor))
        // The search bar is docked at the bottom, within thumb reach, and rides on
        // top of the keyboard.
        val footerContentHeight = SearchBarDockHeight
        val statusBarPadding = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
        // The list is padded for the keyboard itself, so from its bottom edge the bar
        // only adds whatever of the gesture bar the keyboard is not already covering.
        val footerInsets = WindowInsets.ime.union(WindowInsets.navigationBars)
        val footerInset = footerInsets.asPaddingValues().calculateBottomPadding() -
            WindowInsets.ime.asPaddingValues().calculateBottomPadding()
        val footerHeight = footerContentHeight + footerInset.coerceAtLeast(0.dp)
        // Reversed so results grow up from the search bar: item 0 (the best match,
        // or the newest recent) sits right above it, and whatever is emitted next
        // stacks on top. Segment shapes below are flipped to match.
        LazyColumn(
            state = listState,
            reverseLayout = true,
            modifier = Modifier.fillMaxSize()
                .then(edgeHaptics)
                .graphicsLayer {
                    translationX = hopShift.value * with(density) { ThesaurusHopDistance.toPx() }
                    alpha = hopAlpha.value
                }
                .imePadding()
                // The status bar above and the search bar below, like every page.
                .then(if (progressiveBlurSupported) Modifier.underBarBlur(
                    top = { statusBarPadding },
                    bottom = { footerHeight }
                ) else Modifier),
            contentPadding = PaddingValues(
                start = contentInset,
                end = contentInset,
                top = statusBarPadding + 8.dp,
                bottom = footerHeight + 8.dp
            ),
            // Bottom-aligned, so a short list still sits on the search bar.
            verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap, Alignment.Bottom)
        ) {
            if (query.isBlank() && idleContent != null) {
                idleContent()
            } else if (query.isBlank()) {
                wordHistoryItems(
                    key = "recent",
                    title = "Recent searches",
                    emptyText = "Your recent searches will appear here.",
                    entries = recentEntries,
                    historyIcon = true,
                    fromBottom = true,
                    itemKey = recentKeys,
                    onOpen = { entry ->
                        if (mode == SearchMode.Thesaurus) lookUpInThesaurus(entry.word) else openDefinition(entry)
                    },
                    onRemove = { entry -> removeRecent(entry.word) }
                )
            } else if (mode == SearchMode.Thesaurus) {
                val results = thesaurusResult.takeIf { it.query == query }?.entries
                if (results != null && results.isEmpty()) {
                    item(key = "no-thesaurus-results") {
                        SegmentedListItem(
                            shapes = ListItemDefaults.segmentedShapes(index = 0, count = 1),
                            content = { Text("No similar words") },
                            supportingContent = { Text("Try another word or spelling") },
                            colors = ListItemDefaults.segmentedColors(containerColor = DictionarySurfaces.card)
                        )
                    }
                } else if (results != null) {
                    itemsIndexed(results, key = { _, result -> "thesaurus:${result.entry.word}" }) { index, result ->
                        val position = results.size - 1 - index
                        if (result.exact) {
                            ThesaurusCard(
                                result, position, results.size,
                                onOpenDefinition = { openDefinition(result.entry) },
                                onWordTap = ::lookUpInThesaurus
                            )
                        } else {
                            ThesaurusRow(result, position, results.size) { lookUpInThesaurus(result.entry.word) }
                        }
                    }
                }
            } else if (!searching && suggestions.isEmpty()) {
                item(key = "no-results") {
                    SegmentedListItem(
                        shapes = ListItemDefaults.segmentedShapes(index = 0, count = 1),
                        content = { Text("No matches") },
                        supportingContent = { Text("Try another spelling") },
                        colors = ListItemDefaults.segmentedColors(containerColor = DictionarySurfaces.card)
                    )
                }
            } else {
                // Emitted first, so in this bottom-up list it sits by the search bar, as
                // Recent searches does, with the best guess just above it.
                if (guessing) item(key = "did-you-mean") {
                    Text(
                        "Did you mean",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.animateItem()
                            .graphicsLayer { alpha = 1f - resultsExit.value }
                            .padding(horizontal = 8.dp, vertical = 8.dp)
                            .semantics { heading() }
                    )
                }
                val best = entries.firstOrNull()?.takeIf { bestMatch != null && !guessing }
                if (best != null) {
                    item(key = "best:${best.word}") {
                        Box(
                            Modifier.animateItem().padding(top = 8.dp).graphicsLayer {
                                // Shrinks back, lifting away as it fades.
                                val exit = resultsExit.value
                                alpha = 1f - exit
                                scaleX = 1f - 0.06f * exit
                                scaleY = 1f - 0.06f * exit
                                translationY = -12.dp.toPx() * exit
                            }
                        ) { bestMatch?.invoke(best) { openDefinition(best) } }
                    }
                }
                val rest = if (best != null) entries.filterNot { it.word == best.word } else entries
                itemsIndexed(rest, key = { _, entry -> "result:${entry.word}:${entry.part}" }) { index, entry ->
                    Box(Modifier.animateItem().graphicsLayer { alpha = 1f - resultsExit.value }) {
                        SearchResultRow(entry, rest.size - 1 - index, rest.size, recent = false) {
                            openDefinition(entry)
                        }
                    }
                }
            }
        }
        // Keeps the status bar legible over results scrolling up beneath it.
        Spacer(
            Modifier.fillMaxWidth().height(statusBarPadding).align(Alignment.TopCenter)
                .then(if (progressiveBlurSupported) Modifier.underBarTint(searchPageColor, BarEdge.Top)
                else Modifier.background(searchPageColor))
        )
        Column(
            modifier = Modifier.fillMaxWidth().align(Alignment.BottomCenter).then(
                // Drawn down to the screen's bottom edge so the treatment continues
                // behind the gesture bar (or keyboard) without a seam.
                if (progressiveBlurSupported) Modifier.underBarTint(searchPageColor, BarEdge.Bottom)
                else Modifier.background(searchPageColor)
            )
        ) {
            // M3 full-screen search view, docked at the bottom: the search bar carries
            // Back as its leading icon, and sits on top of the keyboard when it is up.
            Column(Modifier.windowInsetsPadding(footerInsets)) {
                Spacer(Modifier.height(8.dp))
                TextField(
                    value = query,
                    onValueChange = ::editQuery,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = contentInset, vertical = 8.dp)
                        .height(SearchBarHeight)
                        .onGloballyPositioned { searchFieldBounds = it.boundsInRoot() }
                        .focusRequester(focusRequester),
                    textStyle = MaterialTheme.typography.bodyLarge,
                    singleLine = true,
                    shape = CircleShape,
                    placeholder = {
                        Text(
                            placeholder ?: if (mode == SearchMode.Thesaurus) "Search thesaurus" else "Search dictionary",
                            style = MaterialTheme.typography.bodyLarge,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    leadingIcon = {
                        IconButton(onClick = { if (canHopBack) hopBack() else onBack() }, modifier = Modifier.padding(start = 4.dp)) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                        }
                    },
                    trailingIcon = {
                        if (query.isNotEmpty()) {
                            IconButton(onClick = { editQuery("") }) {
                                Icon(Icons.Rounded.Clear, contentDescription = "Clear search")
                            }
                        }
                    },
                    colors = TextFieldDefaults.colors(
                        focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                        focusedIndicatorColor = Color.Transparent,
                        unfocusedIndicatorColor = Color.Transparent
                    ),
                    keyboardOptions = KeyboardOptions(imeAction = if (onSubmit != null) ImeAction.Done else ImeAction.Search),
                    keyboardActions = KeyboardActions(
                        onSearch = { submitSearch(query) },
                        onDone = { submitSearch(query) }
                    )
                )
                // Thesaurus tab: the Dictionary | Thesaurus toggle.
                // SearchModeToggle(
                //     mode = mode,
                //     onSelect = ::switchMode,
                //     modifier = Modifier.padding(horizontal = contentInset).padding(bottom = 8.dp)
                // )
            }
        }
        // Above the search bar, and the keyboard under it.
        androidx.compose.material3.SnackbarHost(
            snackbarHostState,
            modifier = Modifier.align(Alignment.BottomCenter).windowInsetsPadding(footerInsets)
                .padding(bottom = SearchBarDockHeight)
        ) { RoundedSnackbar(it) }
        }
    }
}

@Composable
internal fun SearchResultRow(
    entry: Entry,
    index: Int,
    count: Int,
    recent: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    SegmentedListItem(
        onClick = onClick,
        shapes = ListItemDefaults.segmentedShapes(index = index, count = count),
        // Styled like DictionaryEntryRow so a word looks the same here and on Home.
        content = { Text(entry.word, style = MaterialTheme.typography.titleMedium) },
        supportingContent = {
            Text(
                entry.definition.lines().firstOrNull().orEmpty().replaceFirst(Regex("^\\d+\\.\\s*"), ""),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        },
        // Only recents get an icon; on every result a magnifier would be noise.
        leadingContent = if (recent) {
            { Icon(Icons.Rounded.History, contentDescription = null) }
        } else null,
        modifier = modifier.fillMaxWidth(),
        colors = ListItemDefaults.segmentedColors(containerColor = DictionarySurfaces.card)
    )
}

private val SearchBarHeight = 56.dp

/** The docked search bar's footprint: an 8dp gap above it, then the bar with 8dp above and below. */
internal val SearchBarDockHeight = SearchBarHeight + 8.dp * 3

private const val SubmitSettleMillis = 650L

// Roughly a definition's close transition; anything shown on return waits it out.
internal const val ReturnTransitionMillis = 350L

private const val ResultsExitMillis = 200

private data class SearchResultsState(val query: String, val results: SearchResults)

@Composable
internal fun DictionaryEntryRow(
    entry: Entry,
    collections: WordCollections,
    shapes: ListItemShapes,
    modifier: Modifier = Modifier,
    // For the row itself, inside the box its lists menu opens from.
    rowModifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    WordListMenu(entry.word, collections, modifier) { openMenu ->
        SegmentedListItem(
            onClick = onClick,
            onLongClick = openMenu,
            onLongClickLabel = "Choose lists",
            shapes = shapes,
            content = { Text(entry.word, style = MaterialTheme.typography.titleMedium) },
            supportingContent = {
                Text(
                    entry.definition.lines().firstOrNull().orEmpty().replaceFirst(Regex("^\\d+\\.\\s*"), ""),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis
                )
            },
            colors = ListItemDefaults.segmentedColors(containerColor = DictionarySurfaces.card),
            modifier = rowModifier.fillMaxWidth()
        )
    }
}
