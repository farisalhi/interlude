package com.farisalhi.interlude

import android.content.Context
import android.os.SystemClock
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.tween
import androidx.compose.ui.layout.layout
import androidx.compose.animation.core.updateTransition
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.staggeredgrid.items
import androidx.compose.foundation.lazy.staggeredgrid.itemsIndexed
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.automirrored.rounded.ViewList
import androidx.compose.material.icons.automirrored.rounded.HelpOutline
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material3.HorizontalFloatingToolbar
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.FloatingToolbarDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import kotlinx.coroutines.launch
import androidx.graphics.shapes.Morph
import kotlin.math.abs

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun DictionaryScreen(
    repository: DictionaryRepository,
    recentStore: RecentSearchStore,
    onOpenDefinition: (Entry) -> Unit,
    onOpenList: (WordList) -> Unit,
    onOpenReview: () -> Unit
) {
    var selectedTab by rememberSaveable { mutableStateOf(MainTab.Home) }
    val contentInset = contentHorizontalInset()
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val collections = rememberWordCollections()
    var showCreateList by rememberSaveable { mutableStateOf(false) }
    var editingListId by rememberSaveable { mutableStateOf<String?>(null) }
    var deletingListId by rememberSaveable { mutableStateOf<String?>(null) }
    // Search opens from the FAB like an app from its icon (see FabOverlay.kt).
    val searchOverlay = rememberFabOverlayState()

    val appHaptics = rememberAppHaptics()
    val listsPreferences = LocalContext.current.let { context ->
        remember { context.getSharedPreferences("lists_layout", Context.MODE_PRIVATE) }
    }
    // Lists as a grid of tiles or a list of rows; remembered.
    var listsAsRows by remember { mutableStateOf(listsPreferences.getBoolean("rows", false)) }
    fun selectTab(tab: MainTab) {
        if (selectedTab == tab) return
        selectedTab = tab
        appHaptics(Haptic.Tick)
    }

    val homeListState = rememberLazyListState()
    val listsGridState = androidx.compose.foundation.lazy.grid.rememberLazyGridState()
    val edgeHaptics = rememberEdgeHaptics()
    var rootCoordinates by remember { mutableStateOf<LayoutCoordinates?>(null) }
    var tabBarBounds by remember { mutableStateOf<Rect?>(null) }
    val progressiveBlurSupported = android.os.Build.VERSION.SDK_INT >= 33
    val statusBarHeight = with(LocalDensity.current) { WindowInsets.statusBars.getTop(this).toDp() }
    val pageColor = DictionarySurfaces.page
    val statusBarBlur = if (progressiveBlurSupported) {
        Modifier.underBarBlur(top = { statusBarHeight + PageTopBarHeight })
    } else Modifier
    var showLicenses by rememberSaveable { mutableStateOf(false) }
    val snackbarHostState = remember { SnackbarHostState() }
    var recentEntries by remember { mutableStateOf<List<Entry>>(emptyList()) }
    var recentWords by remember { mutableStateOf(recentStore.load()) }
    val savedWords = collections.savedWords

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        recentWords = recentStore.load()
    }

    // Backups (Backup.kt), from the sheet behind the cog on Lists: export to a file
    // the user names, or import one they pick, which merges into Lists.
    var showBackup by rememberSaveable { mutableStateOf(false) }
    val importContext = androidx.compose.ui.platform.LocalContext.current
    val exportBackup = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        val savedSnapshot = collections.savedWords
        val listsSnapshot = collections.lists
        val reviewSnapshot = collections.reviewRecords
        scope.launch {
            val written = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                writeBackup(importContext, uri, savedSnapshot, listsSnapshot, reviewSnapshot)
            }
            val message = if (written) exportSummaryMessage(listsSnapshot.size, savedSnapshot.size) else "Couldn't save the backup"
            snackbarHostState.currentSnackbarData?.dismiss()
            snackbarHostState.showSnackbar(message)
        }
    }
    val importBackup = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val backup = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { readBackup(importContext, uri) }
            val message = if (backup == null) {
                "That file isn't an Interlude backup"
            } else {
                importSummaryMessage(collections.importBackup(backup))
            }
            snackbarHostState.currentSnackbarData?.dismiss()
            snackbarHostState.showSnackbar(message)
        }
    }

    // Removing recents always offers Undo, so a stray swipe costs nothing.
    fun removeRecent(word: String) {
        val index = recentWords.indexOfFirst { it.equals(word, ignoreCase = true) }
        if (index < 0) return
        recentStore.remove(word)
        recentWords = recentStore.load()
        scope.launch {
            snackbarHostState.currentSnackbarData?.dismiss()
            val result = snackbarHostState.showSnackbar("Removed “$word”", actionLabel = "Undo", duration = androidx.compose.material3.SnackbarDuration.Short)
            if (result == androidx.compose.material3.SnackbarResult.ActionPerformed) {
                recentStore.restore(word, index)
                recentWords = recentStore.load()
            }
        }
    }

    fun clearRecents() {
        val cleared = recentWords
        if (cleared.isEmpty()) return
        appHaptics(Haptic.Remove)
        recentStore.replaceAll(emptyList())
        recentWords = emptyList()
        scope.launch {
            snackbarHostState.currentSnackbarData?.dismiss()
            val result = snackbarHostState.showSnackbar("Cleared recent searches", actionLabel = "Undo", duration = androidx.compose.material3.SnackbarDuration.Short)
            if (result == androidx.compose.material3.SnackbarResult.ActionPerformed) {
                recentStore.replaceAll(cleared)
                recentWords = recentStore.load()
            }
        }
    }
    LaunchedEffect(recentWords) {
        recentEntries = repository.lookupWords(recentWords)
    }
    Scaffold(
        // Home sinks back as search grows over it, like the home screen behind an app.
        modifier = Modifier.fabOverlayBackdrop(searchOverlay, DictionarySurfaces.page),
        snackbarHost = {
            SnackbarHost(snackbarHostState, modifier = Modifier.padding(bottom = FloatingControlHeight + FloatingToolbarDefaults.ScreenOffset)) { data ->
                RoundedSnackbar(data)
            }
        },
        containerColor = DictionarySurfaces.page
    ) { padding ->
        Box(
            Modifier.fillMaxSize()
                .onGloballyPositioned { rootCoordinates = it }
                .pointerInput(selectedTab) {
                awaitEachGesture {
                    val down = awaitFirstDown(pass = PointerEventPass.Initial)
                    val downInRoot = rootCoordinates?.takeIf { it.isAttached }?.localToRoot(down.position)
                    if (downInRoot != null && tabBarBounds?.contains(downInRoot) == true) {
                        return@awaitEachGesture
                    }
                    var horizontalDrag = false
                    var totalX = 0f
                    var totalY = 0f
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        if (!change.pressed) break
                        val delta = change.positionChange()
                        if (!horizontalDrag) {
                            totalX += delta.x
                            totalY += delta.y
                            if (maxOf(abs(totalX), abs(totalY)) <= viewConfiguration.touchSlop) continue
                            if (abs(totalY) > abs(totalX)) break
                            if (abs(totalX) <= viewConfiguration.touchSlop) continue
                            // Only a swipe toward the other tab switches; the other
                            // direction is left to the page (on Home, swiping a
                            // recent search right removes it).
                            val towardOtherTab = if (selectedTab == MainTab.Home) totalX < 0f else totalX > 0f
                            if (!towardOtherTab) break
                            horizontalDrag = true
                        }
                        change.consume()
                        selectTab(if (totalX < 0f) MainTab.Lists else MainTab.Home)
                    }
                }
            }
        ) {
            val tabTransition = updateTransition(
                targetState = selectedTab,
                label = "Home and lists transition"
            )
            AnimatedContent(
                targetState = selectedTab,
                transitionSpec = {
                    if (targetState == MainTab.Lists) {
                    (slideInHorizontally(tween(280)) { it / 24 } + fadeIn(tween(220))) togetherWith
                            (slideOutHorizontally(tween(280)) { -it / 24 } + fadeOut(tween(220)))
                    } else {
                        (slideInHorizontally(tween(280)) { -it / 24 } + fadeIn(tween(220))) togetherWith
                            (slideOutHorizontally(tween(280)) { it / 24 } + fadeOut(tween(220)))
                    }
                },
                label = "Home and lists transition"
            ) { tab ->
            if (tab == MainTab.Home) {
                var headlineHeight by remember { mutableIntStateOf(1) }
                val headlineGone = posterProgress(homeListState) { headlineHeight }
                Box(Modifier.fillMaxSize()) {
                LazyColumn(
                    state = homeListState,
                    modifier = Modifier.fillMaxSize().then(edgeHaptics)
                        .consumeWindowInsets(padding)
                        .then(statusBarBlur),
                    contentPadding = PaddingValues(
                        start = contentInset, end = contentInset, top = PageHeadlineTop + padding.calculateTopPadding(),
                        bottom = 24.dp + padding.calculateBottomPadding() + FloatingControlHeight + FloatingToolbarDefaults.ScreenOffset * 2
                    ),
                    verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap)
                ) {
                    item(key = "title") {
                        PageHeadline("Dictionary", headlineGone, Modifier.onSizeChanged { headlineHeight = it.height.coerceAtLeast(1) })
                    }
                    item {
                        SectionHeader("Recent searches") {
                            if (recentWords.isNotEmpty()) {
                                @OptIn(ExperimentalMaterial3ExpressiveApi::class)
                                TextButton(onClick = { clearRecents() }, shapes = androidx.compose.material3.ButtonDefaults.shapes()) {
                                    Text("Clear")
                                }
                            }
                        }
                    }
                    if (recentEntries.isEmpty()) {
                        item { Box(Modifier.fillMaxWidth().height(180.dp), contentAlignment = Alignment.Center) { Text("Your recent searches\nwill appear here.", color = MaterialTheme.colorScheme.onSurfaceVariant) } }
                    } else {
                        itemsIndexed(recentEntries, key = { _, entry -> entry.word }) { index, entry ->
                            val shapes = ListItemDefaults.segmentedShapes(index = index, count = recentEntries.size)
                            SwipeToRemove(
                                onRemove = { removeRecent(entry.word) },
                                modifier = Modifier.animateItem()
                            ) {
                                DictionaryEntryRow(
                                    entry = entry,
                                    collections = collections,
                                    shapes = shapes,
                                    onClick = { onOpenDefinition(entry) }
                                )
                            }
                        }
                    }
                    // A short page still scrolls far enough to collapse its headline.
                    collapseRoom(homeListState) { headlineHeight }
                }
                PageTopBar(
                    title = "Dictionary",
                    collapsedTitleAlpha = { collapsedTitleAlpha(headlineGone()) }
                ) {
                    IconButton(onClick = { showLicenses = true }) {
                        Icon(Icons.AutoMirrored.Rounded.HelpOutline, contentDescription = "Licenses and attribution")
                    }
                }
                }
            } else {
                var headlineHeight by remember { mutableIntStateOf(1) }
                // Set while grid and list swap with the title collapsed (see below).
                // Each tap bumps the count, restarting the hold, so quick repeated
                // taps stay held until the last swap has settled.
                var holdCollapse by remember { mutableStateOf(false) }
                var holdTaps by remember { mutableIntStateOf(0) }
                LaunchedEffect(holdTaps) {
                    if (holdTaps > 0) {
                        // Until the tiles have slid into their new places.
                        kotlinx.coroutines.delay(700)
                        holdCollapse = false
                    }
                }
                val headlineGone = {
                    if (listsGridState.firstVisibleItemIndex > 0) 1f
                    else (listsGridState.firstVisibleItemScrollOffset / headlineHeight.toFloat()).coerceIn(0f, 1f)
                }
                Box(Modifier.fillMaxSize()) {
                val wordLists = collections.lists
                val tileGap = ListItemDefaults.SegmentedGap
                // As many 144dp-or-wider columns as fit (what Adaptive does), worked
                // out here so each tile knows where it sits for its corners.
                val gridWidth = androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp.dp - contentInset * 2
                val gridColumns = ((gridWidth + tileGap) / (ListTileMinWidth + tileGap)).toInt().coerceAtLeast(1)
                // Shown as a list it is one column; tiles slide into place and
                // reshape as rows.
                val columns = if (listsAsRows) 1 else gridColumns
                val tileCount = wordLists.size + 1
                // A regular grid of equal tiles, with Saved words pinned first.
                androidx.compose.foundation.lazy.grid.LazyVerticalGrid(
                    columns = androidx.compose.foundation.lazy.grid.GridCells.Fixed(columns),
                    state = listsGridState,
                    modifier = Modifier.fillMaxSize().then(edgeHaptics).consumeWindowInsets(padding).then(statusBarBlur),
                    contentPadding = PaddingValues(
                        start = contentInset, end = contentInset, top = PageHeadlineTop + padding.calculateTopPadding(),
                        bottom = 24.dp + padding.calculateBottomPadding() + FloatingControlHeight + FloatingToolbarDefaults.ScreenOffset * 2
                    ),
                    verticalArrangement = Arrangement.spacedBy(tileGap),
                    horizontalArrangement = Arrangement.spacedBy(tileGap)
                ) {
                    val fullLine: androidx.compose.foundation.lazy.grid.LazyGridItemSpanScope.() -> androidx.compose.foundation.lazy.grid.GridItemSpan =
                        { androidx.compose.foundation.lazy.grid.GridItemSpan(maxLineSpan) }
                    item(key = "title", span = fullLine) {
                        PageHeadline("Lists", headlineGone, Modifier.onSizeChanged { headlineHeight = it.height.coerceAtLeast(1) })
                    }
                    if (savedWords.isEmpty() && wordLists.isEmpty()) {
                        item(key = "empty", span = fullLine) {
                            ListsEmptyState(onCreateList = { showCreateList = true }, modifier = Modifier.animateItem())
                        }
                    } else {
                        // Only there when words are due: nothing to review, nothing to see.
                        val reviewCount = collections.reviewDueCount()
                        if (reviewCount > 0) {
                            item(key = "review", span = fullLine) {
                                ReviewTile(
                                    count = reviewCount,
                                    onClick = {
                                        appHaptics(Haptic.Tick)
                                        onOpenReview()
                                    },
                                    // Clear of the collapsed bar as Saved lists' heading is (its 12dp),
                                    // and that heading's own padding makes up the gap below.
                                    modifier = Modifier.animateItem().padding(top = 12.dp, bottom = 4.dp)
                                )
                            }
                        }
                        item(key = "lists-heading", span = fullLine) {
                            // Where Clear sits on Home: switches grid and list.
                            SectionHeader("Saved lists") {
                                IconButton(onClick = {
                                    appHaptics(Haptic.Tick)
                                    // With the title collapsed near the top, keep it collapsed
                                    // through the swap: pin the page to just past the headline
                                    // and hold enough room that the new layout can't pull it
                                    // back open. Scrolled further down, the grid keeps its place.
                                    val collapsedNearTop = headlineGone() >= 1f &&
                                        listsGridState.layoutInfo.visibleItemsInfo.any { it.key == "lists-heading" }
                                    if (collapsedNearTop) {
                                        holdCollapse = true
                                        holdTaps++
                                        listsGridState.requestScrollToItem(0, headlineHeight)
                                    }
                                    listsAsRows = !listsAsRows
                                    listsPreferences.edit().putBoolean("rows", listsAsRows).apply()
                                }) {
                                    androidx.compose.animation.Crossfade(listsAsRows, label = "Lists layout icon") { rows ->
                                        Icon(
                                            if (rows) Icons.Rounded.GridView else Icons.AutoMirrored.Rounded.ViewList,
                                            contentDescription = if (rows) "Show as grid" else "Show as list"
                                        )
                                    }
                                }
                            }
                        }
                        item(key = "saved") {
                            SavedWordsTile(
                                count = savedWords.size,
                                modifier = Modifier.animateItem(),
                                corners = tileCorners(0, tileCount, columns),
                                asRow = listsAsRows,
                                onClick = {
                                    onOpenList(WordList(SavedWordsListId, "Saved words", "", savedWords))
                                }
                            )
                        }
                        items(wordLists.size, key = { "list:${wordLists[it].id}" }) { index ->
                            val list = wordLists[index]
                            WordListTile(
                                list = list,
                                modifier = Modifier.animateItem(),
                                corners = tileCorners(index + 1, tileCount, columns),
                                asRow = listsAsRows,
                                onClick = { onOpenList(list) },
                                onEdit = { editingListId = list.id },
                                onDelete = { deletingListId = list.id }
                            )
                        }
                    }
                    collapseRoom(listsGridState, hold = { holdCollapse }) { headlineHeight }
                }
                PageTopBar(
                    title = "Lists",
                    collapsedTitleAlpha = { collapsedTitleAlpha(headlineGone()) }
                ) {
                    IconButton(onClick = { showBackup = true }) {
                        Icon(Icons.Rounded.Settings, contentDescription = "Backup")
                    }
                }
                }
            }
            }
            val fabGap = 8.dp
            val toolbarTones = rememberToolbarTones()
            val listsProgress by tabTransition.animateFloat(
                transitionSpec = { spring(dampingRatio = 0.62f, stiffness = 520f) },
                label = "Toolbar tab selection"
            ) { tab -> if (tab == MainTab.Lists) 1f else 0f }
            Row(
                modifier = Modifier.align(Alignment.BottomCenter)
                    .navigationBarsPadding().padding(FloatingToolbarDefaults.ScreenOffset)
                    .onGloballyPositioned { tabBarBounds = it.boundsInRoot() },
                verticalAlignment = Alignment.CenterVertically
            ) {
                HorizontalFloatingToolbar(
                    expanded = true,
                    modifier = Modifier.floatingControlShadow(CircleShape),
                    contentPadding = PaddingValues(8.dp),
                    expandedShadowElevation = 0.dp,
                    collapsedShadowElevation = 0.dp,
                    // A neutral toolbar, so the selected pill is clearly lighter than it
                    // in dark theme and darker in light; the FAB beside it keeps the
                    // vibrant tertiary colour as the one accent.
                    colors = FloatingToolbarDefaults.standardFloatingToolbarColors(
                        toolbarContainerColor = toolbarTones.container,
                        toolbarContentColor = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                ) {
                    val textMeasurer = rememberTextMeasurer()
                    val density = LocalDensity.current
                    val tabCoordinates = remember { mutableMapOf<MainTab, LayoutCoordinates>() }
                    MainTab.entries.forEach { tab ->
                        val selected = selectedTab == tab
                        ToggleButton(
                            checked = selected,
                            onCheckedChange = { selectTab(tab) },
                            modifier = Modifier.height(ToolbarButtonHeight)
                                .onGloballyPositioned { tabCoordinates[tab] = it }
                                .pointerInput(tab, haptics) {
                                    awaitEachGesture {
                                        val down = awaitFirstDown(pass = PointerEventPass.Initial)
                                        val origin = tabCoordinates[tab]?.takeIf { it.isAttached }
                                            ?.localToRoot(down.position) ?: return@awaitEachGesture
                                        var dragging = false
                                        var holdFeedbackPlayed = false
                                        val holdDeadline = down.uptimeMillis + viewConfiguration.longPressTimeoutMillis
                                        while (true) {
                                            val event = if (dragging || holdFeedbackPlayed) {
                                                awaitPointerEvent(PointerEventPass.Initial)
                                            } else {
                                                withTimeoutOrNull((holdDeadline - SystemClock.uptimeMillis()).coerceAtLeast(1L)) {
                                                    awaitPointerEvent(PointerEventPass.Initial)
                                                }
                                            }
                                            if (event == null) {
                                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                                holdFeedbackPlayed = true
                                                continue
                                            }
                                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                            if (!change.pressed) {
                                                if (dragging) change.consume()
                                                break
                                            }
                                            val position = tabCoordinates[tab]?.takeIf { it.isAttached }
                                                ?.localToRoot(change.position) ?: break
                                            val delta = position - origin
                                            if (!dragging) {
                                                if (change.isConsumed) break
                                                if (abs(delta.y) > viewConfiguration.touchSlop && abs(delta.y) > abs(delta.x)) break
                                                if (abs(delta.x) <= viewConfiguration.touchSlop) continue
                                                dragging = true
                                            }
                                            // Claim drags before the button handles them as taps.
                                            change.consume()
                                            tabCoordinates.entries.firstOrNull { (_, coordinates) ->
                                                coordinates.isAttached && coordinates.boundsInRoot().contains(position)
                                            }?.let { selectTab(it.key) }
                                        }
                                    }
                                }
                                // Announced as tabs, not as checked toggles.
                                .clearAndSetSemantics {
                                    role = androidx.compose.ui.semantics.Role.Tab
                                    this.selected = selected
                                    contentDescription = tab.name
                                    onClick { selectTab(tab); true }
                                },
                            contentPadding = PaddingValues(horizontal = 12.dp),
                            shapes = ToggleButtonDefaults.shapesFor(ToggleButtonDefaults.size).copy(
                                pressedShape = CircleShape,
                                checkedShape = CircleShape
                            ),
                            colors = ToggleButtonDefaults.colors(
                                containerColor = Color.Transparent,
                                contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                checkedContainerColor = toolbarTones.selected,
                                checkedContentColor = toolbarTones.onSelected
                            )
                        ) {
                            TabIcon(tab, selected)
                            val labelStyle = LocalTextStyle.current
                            val labelWidthPx = MainTab.entries.maxOf {
                                textMeasurer.measure(it.name, style = labelStyle, maxLines = 1).size.width
                            } + with(density) { 8.dp.roundToPx() }
                            val layoutProgress = listsProgress.coerceIn(-0.06f, 1.06f)
                            val visibleWidth = (
                                labelWidthPx * if (tab == MainTab.Lists) layoutProgress else 1f - layoutProgress
                            ).coerceAtLeast(0f).toInt()
                            val labelProgress = if (tab == MainTab.Lists) listsProgress else 1f - listsProgress
                            Box(
                                modifier = Modifier.width(with(density) { visibleWidth.toDp() })
                                    .clipToBounds().clearAndSetSemantics {},
                                contentAlignment = Alignment.CenterStart
                            ) {
                                Text(
                                    tab.name,
                                    maxLines = 1,
                                    softWrap = false,
                                    modifier = Modifier.wrapContentWidth(Alignment.Start, unbounded = true)
                                        .padding(start = 8.dp)
                                        .graphicsLayer {
                                            alpha = labelProgress.coerceIn(0f, 1f)
                                            val scale = 0.75f + 0.25f * labelProgress.coerceIn(0f, 1.25f)
                                            scaleX = scale
                                            scaleY = scale
                                        }
                                )
                            }
                        }
                    }
                }
                // Reserve the slot so the button can appear in place while the pill recenters.
                HomeListsFab(
                    listsProgress = listsProgress,
                    modifier = Modifier.padding(start = fabGap).size(FloatingControlHeight)
                        .fabOverlayAnchor(searchOverlay),
                    onSearch = { searchOverlay.open() },
                    onCreateList = { showCreateList = true }
                )
            }
        }
    }

    if (showLicenses) {
        LicenseBottomSheet(onDismiss = { showLicenses = false })
    }
    if (showBackup) {
        BackupSheet(
            onDismiss = { showBackup = false },
            onExport = {
                showBackup = false
                exportBackup.launch(backupFileName())
            },
            onImport = {
                showBackup = false
                // Some file managers don't label .json files, so accept any file.
                importBackup.launch(arrayOf("application/json", "text/plain", "application/octet-stream", "*/*"))
            }
        )
    }

    if (showCreateList) {
        WordListEditorSheet(onDismiss = { showCreateList = false }) { name, subtitle, description, font, theme ->
            collections.createList(name, subtitle, description, font, theme)
        }
    }
    editingListId?.let { id -> collections.lists.firstOrNull { it.id == id } }?.let { list ->
        WordListEditorSheet(list = list, onDismiss = { editingListId = null }) { name, subtitle, description, font, theme ->
            collections.editList(list.id, name, subtitle, description, font, theme)
        }
    }
    deletingListId?.let { id -> collections.lists.firstOrNull { it.id == id } }?.let { list ->
        DeleteWordListDialog(list = list, onDismiss = { deletingListId = null }) {
            deletingListId = null
            appHaptics(Haptic.Remove)
            collections.deleteList(list.id)
        }
    }
    // Leaving Home mid-close takes the search FAB away (Lists has the add button
    // there), so the window fades out instead of landing.
    FabOverlay(searchOverlay, icon = Icons.Rounded.Search, sourceGone = selectedTab != MainTab.Home) { page ->
        val collections = rememberWordCollections()
        SearchScreen(
            repository = repository,
            recentStore = recentStore,
            initialRecents = recentEntries,
            // Reading mode's card, minus the saving: its bookmark is Saved words',
            // used by hand, and opening a word saves nothing.
            bestMatch = { entry, open ->
                QuickDefinitionCard(
                    entry = entry,
                    saved = entry.word in collections.savedWords,
                    wordFont = null,
                    collections = collections,
                    onSavedChange = { collections.setSaved(entry.word, it) },
                    onOpen = open
                )
            },
            modifier = page.modifier,
            contentBlur = page.contentBlur,
            onBack = page.onBack,
            onOpenDefinition = onOpenDefinition
        )
    }

}

/**
 * A toolbar tab's icon, which gives a small springy pop as its tab is selected:
 * the house hops up, the folder tips back like its lid opening. Not on first
 * show, only when the tab changes.
 */
@Composable
private fun TabIcon(tab: MainTab, selected: Boolean) {
    val pop = remember { Animatable(0f) }
    var shown by remember { mutableStateOf(false) }
    LaunchedEffect(selected) {
        if (shown && selected) {
            // A kick from rest: the spring overshoots once and settles back.
            pop.animateTo(0f, spring(dampingRatio = 0.42f, stiffness = 420f), initialVelocity = TabPopKick)
        }
        shown = true
    }
    Icon(
        if (tab == MainTab.Home) Icons.Rounded.Home else Icons.Rounded.Folder,
        contentDescription = null,
        modifier = Modifier.graphicsLayer {
            val p = pop.value
            val scale = 1f + 0.14f * p
            scaleX = scale
            scaleY = scale
            if (tab == MainTab.Home) {
                translationY = -4.dp.toPx() * p
            } else {
                // Pivot at the folder's back corner, where the lid hinges.
                transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0.15f, 0.85f)
                rotationZ = -12f * p
            }
        }
    )
}

// Initial velocity of a tab icon's pop; sets how far it goes (about its full
// hop or tilt) before the spring brings it back.
private const val TabPopKick = 26f

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun HomeListsFab(
    listsProgress: Float,
    modifier: Modifier,
    onSearch: () -> Unit,
    onCreateList: () -> Unit
) {
    val morph = remember { Morph(MaterialShapes.Circle, MaterialShapes.Square) }
    val shape = remember(morph, listsProgress) { MorphFabShape(morph, listsProgress) }
    val fabColors = FloatingToolbarDefaults.vibrantFloatingToolbarColors()
    FloatingActionButton(
        onClick = { if (listsProgress < 0.5f) onSearch() else onCreateList() },
        modifier = modifier
            .floatingControlShadow(shape),
        shape = shape,
        containerColor = fabColors.fabContainerColor,
        contentColor = fabColors.fabContentColor,
        elevation = FloatingActionButtonDefaults.elevation(0.dp, 0.dp, 0.dp, 0.dp)
    ) {
        androidx.compose.animation.AnimatedContent(
            targetState = listsProgress >= 0.5f,
            transitionSpec = {
                (fadeIn(tween(180)) + androidx.compose.animation.scaleIn(
                    initialScale = 0.82f,
                    animationSpec = tween(220)
                )) togetherWith fadeOut(tween(120))
            },
            label = "FAB action icon"
        ) { isLists ->
            Icon(
                if (isLists) Icons.Rounded.Add else Icons.Rounded.Search,
                contentDescription = if (isLists) "Create list" else "Search dictionary",
                modifier = Modifier.size(if (isLists) FabAddIconSize else FabIconSize)
            )
        }
    }
}

private enum class MainTab { Home, Lists }

/** "Imported 3 lists and 7 saved words", or why nothing changed. */
private fun importSummaryMessage(summary: ImportSummary): String {
    if (summary.changedNothing) return "Everything in that backup is already here"
    fun count(n: Int, one: String, many: String) = if (n == 1) "1 $one" else "$n $many"
    val parts = buildList {
        if (summary.newLists > 0) add(count(summary.newLists, "list", "lists"))
        if (summary.newSavedWords > 0) add(count(summary.newSavedWords, "saved word", "saved words"))
    }
    val added = when (parts.size) {
        0 -> null
        1 -> "Imported ${parts[0]}"
        else -> "Imported ${parts[0]} and ${parts[1]}"
    }
    val updated = summary.updatedLists.takeIf { it > 0 }?.let { "added words to ${count(it, "list", "lists")}" }
    // Said only when it's all that changed: alongside new words, it goes without saying.
    if (added == null && updated == null) {
        return "Restored review progress for ${count(summary.reviewProgress, "word", "words")}"
    }
    return listOfNotNull(added, updated).joinToString(", ").replaceFirstChar { it.uppercase() }
}

/** "Backed up 5 lists and 7 saved words". */
private fun exportSummaryMessage(lists: Int, savedWords: Int): String {
    fun count(n: Int, one: String, many: String) = if (n == 1) "1 $one" else "$n $many"
    return "Backed up ${count(lists, "list", "lists")} and ${count(savedWords, "saved word", "saved words")}"
}
