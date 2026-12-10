package com.farisalhi.interlude

import android.app.Activity
import android.content.Intent
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.produceState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.ui.Alignment
import kotlinx.coroutines.launch
import androidx.compose.runtime.mutableIntStateOf
import androidx.lifecycle.compose.LifecycleEventEffect
import kotlinx.coroutines.delay
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.FloatingToolbarDefaults
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.platform.LocalView
import androidx.lifecycle.Lifecycle

/*
 * Reading mode: a search page opened from a list's FAB, meant to sit beside a
 * book. It opens out of the FAB and closes back into it like search on Home
 * (FabOverlay). The screen stays on (dimming when left alone), the best match
 * is answered in place, and words are saved to the list when opened or
 * bookmarked. Back asks "End reading?"; ending shrinks it back into the FAB.
 */

// Time to watch a save land on the card before the field clears.
private const val SaveSettleMillis = 650L

/** Set on definitions opened while reading, so the screen stays on there too. */
internal const val ReadingModeExtra = "readingMode"

/** Keeps the screen awake while reading, in reading mode and the definitions it opens. */
internal fun Activity.keepScreenOnWhileReading() {
    if (intent.getBooleanExtra(ReadingModeExtra, false)) {
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }
}

/** Carries reading mode from the definition [from] on to this one, opened from it. */
internal fun Intent.continueReading(from: Intent): Intent =
    if (from.getBooleanExtra(ReadingModeExtra, false)) putExtra(ReadingModeExtra, true) else this

/**
 * A list page's reading-mode FAB: "Start reading?" first, then the overlay
 * opens out of it. Tapped while reading is closing, it turns the close around.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun ReadingModeFab(list: WordList, overlay: FabOverlayState, modifier: Modifier = Modifier) {
    val haptics = rememberAppHaptics()
    var confirmingStart by rememberSaveable { mutableStateOf(false) }
    val fabColors = FloatingToolbarDefaults.vibrantFloatingToolbarColors()
    FloatingActionButton(
        onClick = {
            if (overlay.isShown) overlay.open() else {
                haptics(Haptic.Tick)
                confirmingStart = true
            }
        },
        // Round, like Home's search FAB: the window opens out of (and lands back
        // in) a circle, so any other shape would give way to one as it grows.
        modifier = modifier.size(FloatingControlHeight)
            .floatingControlShadow(CircleShape)
            .fabOverlayAnchor(overlay),
        shape = CircleShape,
        containerColor = fabColors.fabContainerColor,
        contentColor = fabColors.fabContentColor,
        elevation = FloatingActionButtonDefaults.elevation(0.dp, 0.dp, 0.dp, 0.dp)
    ) {
        Icon(Icons.Rounded.AutoStories, contentDescription = "Start reading mode", modifier = Modifier.size(FabIconSize))
    }
    if (confirmingStart) {
        StartReadingDialog(
            listName = list.name,
            onCancel = { confirmingStart = false },
            onStart = {
                confirmingStart = false
                overlay.open()
            }
        )
    }
}

/** Reading mode itself, opening out of [ReadingModeFab]; draws nothing until started. */
@Composable
internal fun ReadingModeOverlay(
    overlay: FabOverlayState,
    list: WordList,
    collections: WordCollections,
    repository: DictionaryRepository,
    recentStore: RecentSearchStore,
    onOpenDefinition: (Entry) -> Unit
) {
    FabOverlay(overlay, icon = Icons.Rounded.AutoStories) { page ->
        KeepScreenOn()
        ReadingModeScreen(
            list = list,
            collections = collections,
            repository = repository,
            recentStore = recentStore,
            modifier = page.modifier,
            contentBlur = page.contentBlur,
            onSave = { word -> collections.setInReadingList(list.id, word, true) },
            onUnsave = { word -> collections.setInReadingList(list.id, word, false) },
            onOpenDefinition = onOpenDefinition,
            onEnd = page.close
        )
    }
}

/** Keeps the screen awake while this is on screen. */
@Composable
private fun KeepScreenOn() {
    val view = LocalView.current
    DisposableEffect(view) {
        view.keepScreenOn = true
        onDispose { view.keepScreenOn = false }
    }
}

@Composable
private fun ReadingModeScreen(
    list: WordList,
    collections: WordCollections,
    repository: DictionaryRepository,
    recentStore: RecentSearchStore,
    modifier: Modifier,
    contentBlur: () -> Float,
    onSave: (word: String) -> Boolean,
    onUnsave: (word: String) -> Unit,
    onOpenDefinition: (Entry) -> Unit,
    onEnd: () -> Unit
) {
    val haptics = rememberAppHaptics()
    val session = rememberReadingSession()
    val wordFont = remember(list.id, list.font) {
        val voice = if (list.id == SavedWordsListId) PosterFonts.savedWords else PosterFonts.forList(list.font, list.id)
        voice?.let { (PosterFonts.ready(it) ?: PosterFonts.load(it))?.first() }
    }
    var query by remember { mutableStateOf("") }
    val sessionWords = session.words.toList()
    val shownWords = rememberArrivals(sessionWords, ready = query.isBlank())
    val lookedUp by produceState(emptyList<Entry>(), shownWords) {
        value = repository.lookupWords(shownWords, matchCase = true).distinctBy { it.word }
    }
    // Filtered here too, so a removed word leaves without waiting on the lookup.
    val sessionEntries = lookedUp.filter { it.word in shownWords }
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    // Swiping a word out of the session takes it out of the list too, with Undo.
    fun removeFromSession(word: String) {
        val index = session.words.indexOf(word)
        if (index < 0) return
        session.remove(word)
        onUnsave(word)
        scope.launch {
            snackbarHostState.currentSnackbarData?.dismiss()
            val result = snackbarHostState.showSnackbar("Removed “$word”", actionLabel = "Undo", duration = SnackbarDuration.Short)
            if (result == SnackbarResult.ActionPerformed) {
                session.restore(word, index)
                onSave(word)
            }
        }
    }
    var confirmingEnd by rememberSaveable { mutableStateOf(false) }
    var ending by remember { mutableStateOf(false) }
    // A word opened in full is saved once back here, not as the page leaves,
    // so its save (the card's badge and haptic) is seen and felt.
    var pendingSave by rememberSaveable { mutableStateOf<String?>(null) }
    var pendingOnCard by rememberSaveable { mutableStateOf(false) }
    var returns by remember { mutableIntStateOf(0) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { returns++ }

    // Saving is always asked for (the bookmark, the action key, opening the
    // definition), never inferred from typing.
    // The card's own button celebrates its word (see CollectButton); other
    // words, opened from a plain row, get the save haptic here.
    fun save(word: String, onCard: Boolean = false) {
        session.add(word)
        val added = onSave(word)
        if (!onCard || !added) haptics(if (added) Haptic.Save else Haptic.Tick)
    }

    fun saveOnReturn(word: String, onCard: Boolean) {
        pendingSave = word
        pendingOnCard = onCard
    }
    LaunchedEffect(returns) {
        val word = pendingSave ?: return@LaunchedEffect
        // Let the definition's close transition finish first.
        delay(ReturnTransitionMillis)
        pendingSave = null
        save(word, onCard = pendingOnCard)
    }

    // Owns Back (the gesture and the field's arrow): reading only ends on purpose.
    BackHandler(enabled = !confirmingEnd && !ending) { confirmingEnd = true }
    Box(modifier) {
    CalmDim(wakeKey = query) {
        SearchScreen(
            repository = repository,
            recentStore = recentStore,
            placeholder = "Look up a word",
            contentBlur = contentBlur,
            onQueryChange = { query = it },
            bestMatch = { entry, open ->
                QuickDefinitionCard(
                    entry = entry,
                    saved = entry.word in list.words,
                    wordFont = wordFont,
                    collections = collections,
                    onSavedChange = { saved ->
                        if (saved) save(entry.word, onCard = true) else {
                            onUnsave(entry.word)
                            session.remove(entry.word)
                        }
                    },
                    onOpen = {
                        saveOnReturn(entry.word, onCard = true)
                        open()
                    }
                )
            },
            idleContent = {
                // Swipe a word right to take it out of the session (and the list).
                wordHistoryItems(
                    key = "session",
                    title = "This session",
                    emptyText = "Nothing looked up yet.",
                    entries = sessionEntries,
                    counted = true,
                    fromBottom = true,
                    onOpen = { entry -> onOpenDefinition(entry) },
                    onRemove = { entry -> removeFromSession(entry.word) }
                )
            },
            // The action key saves the card's word.
            onSubmit = { entry -> save(entry.word, onCard = true) },
            returnSettleMillis = ReturnTransitionMillis + SaveSettleMillis,
            onBack = { if (!ending) confirmingEnd = true },
            onOpenDefinition = { entry ->
                // The card already queued its own word.
                if (pendingSave != entry.word) saveOnReturn(entry.word, onCard = false)
                onOpenDefinition(entry)
            }
        )
    }
    // Above the keyboard, which is usually up while reading, and the search bar
    // docked on top of it.
    SnackbarHost(
        snackbarHostState,
        modifier = Modifier.align(Alignment.BottomCenter).imePadding().navigationBarsPadding()
            .padding(bottom = SearchBarDockHeight)
    ) { RoundedSnackbar(it) }
    }
    if (confirmingEnd) {
        EndReadingDialog(
            words = sessionWords,
            minutes = session.minutes,
            onKeepReading = { confirmingEnd = false },
            onEnd = {
                confirmingEnd = false
                ending = true
                onEnd()
            }
        )
    }
}

/** Ends reading with the session at a glance: how many words, how long, and which. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun EndReadingDialog(words: List<String>, minutes: Long, onKeepReading: () -> Unit, onEnd: () -> Unit) {
    AlertDialog(
        onDismissRequest = onKeepReading,
        icon = { Icon(Icons.Rounded.AutoStories, contentDescription = null) },
        title = { Text("End reading?") },
        text = {
            Column {
                Text(
                    "${words.size} ${if (words.size == 1) "WORD" else "WORDS"} · ${if (minutes < 1) "<1" else minutes} MIN",
                    style = MaterialTheme.typography.labelLarge.copy(fontFamily = FontFamily.Monospace),
                    color = MaterialTheme.colorScheme.primary
                )
                if (words.isNotEmpty()) {
                    Text(
                        words.joinToString("  ·  "),
                        style = MaterialTheme.typography.bodyLarge,
                        maxLines = 4,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = 12.dp)
                    )
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onKeepReading, shapes = ButtonDefaults.shapes()) { Text("Keep reading") }
        },
        confirmButton = {
            TextButton(onClick = onEnd, shapes = ButtonDefaults.shapes()) { Text("End") }
        }
    )
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun StartReadingDialog(listName: String, onCancel: () -> Unit, onStart: () -> Unit) {
    AlertDialog(
        onDismissRequest = onCancel,
        icon = { Icon(Icons.Rounded.AutoStories, contentDescription = null) },
        title = { Text("Start reading?") },
        text = {
            Text("Look up words as you read. Open or bookmark one to save it to “$listName”. Your screen stays on until you end.")
        },
        dismissButton = {
            TextButton(onClick = onCancel, shapes = ButtonDefaults.shapes()) { Text("Cancel") }
        },
        confirmButton = {
            TextButton(onClick = onStart, shapes = ButtonDefaults.shapes()) { Text("Start") }
        }
    )
}

/** The list being read into; Saved words counts as one. */
private fun WordCollections.readingList(listId: String): WordList? =
    if (listId == SavedWordsListId) WordList(SavedWordsListId, "Saved words", "", savedWords)
    else lists.firstOrNull { it.id == listId }

/** Adds [word] to (or takes it from) the list being read into; true if that changed it. */
private fun WordCollections.setInReadingList(listId: String, word: String, included: Boolean): Boolean {
    val list = readingList(listId) ?: return false
    if (included == (word in list.words)) return false
    if (listId == SavedWordsListId) setSaved(word, included) else setMembership(listId, word, included)
    return true
}
