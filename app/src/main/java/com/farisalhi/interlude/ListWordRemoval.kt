package com.farisalhi.interlude

import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import kotlinx.coroutines.launch

/**
 * Takes a word out of one list (or Saved words) from its page, leaving it in
 * any other list, and offers Undo, which puts it back where it was.
 */
@Composable
internal fun rememberListWordRemover(
    listId: String,
    collections: WordCollections,
    snackbarHostState: SnackbarHostState
): (word: String) -> Unit {
    val scope = rememberCoroutineScope()
    val currentListId = rememberUpdatedState(listId)
    return remember@{ word ->
        val id = currentListId.value
        val words = if (id == SavedWordsListId) collections.savedWords
            else collections.lists.firstOrNull { it.id == id }?.words.orEmpty()
        val index = words.indexOf(word)
        if (index < 0) return@remember
        if (id == SavedWordsListId) collections.setSaved(word, false) else collections.setMembership(id, word, false)
        scope.launch {
            snackbarHostState.currentSnackbarData?.dismiss()
            val result = snackbarHostState.showSnackbar("Removed “$word”", actionLabel = "Undo", duration = SnackbarDuration.Short)
            if (result == SnackbarResult.ActionPerformed) collections.restoreWord(id, word, index)
        }
    }
}
