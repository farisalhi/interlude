package com.farisalhi.interlude

import android.content.Context
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.CheckableDropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp

/*
 * A word list's tools, in the heading over its words: the order they're shown in,
 * and a filter to find one. Both only change what the page shows. The list itself
 * keeps the order its words were added in, so Undo, backups and Review don't care.
 */

/** The order a list's page shows its words in. */
internal enum class WordSort(val label: String) {
    Newest("Newest first"),
    Oldest("Oldest first"),
    Alphabetical("A to Z")
}

/** Below this many words a list is taken in at a glance, and a filter is clutter. */
private const val FilterMinWords = 10

/** [words] (stored newest first) as the page shows them: those containing [filter], in [sort]'s order. */
internal fun arrangeWords(words: List<String>, sort: WordSort, filter: String = ""): List<String> {
    val wanted = filter.trim()
    val kept = if (wanted.isEmpty()) words else words.filter { it.contains(wanted, ignoreCase = true) }
    return when (sort) {
        WordSort.Newest -> kept
        WordSort.Oldest -> kept.asReversed()
        WordSort.Alphabetical -> kept.sortedWith(String.CASE_INSENSITIVE_ORDER)
    }
}

/** Each list's chosen order, on this device: a way of looking at it, so not part of a backup. */
internal class WordSortStore(context: Context) {
    private val preferences = context.getSharedPreferences("word_sort", Context.MODE_PRIVATE)

    fun load(listId: String): WordSort =
        WordSort.entries.firstOrNull { it.name == preferences.getString(listId, null) } ?: WordSort.Newest

    fun save(listId: String, sort: WordSort) = preferences.edit().putString(listId, sort.name).apply()
}

/** The heading over a list's words: how many (or how many the filter found), Filter and Sort. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun WordListHeading(
    count: Int,
    shown: Int,
    sort: WordSort,
    onSort: (WordSort) -> Unit,
    filtering: Boolean,
    onFilteringChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val haptics = rememberAppHaptics()
    var choosingSort by rememberSaveable { mutableStateOf(false) }
    Row(
        modifier.fillMaxWidth().padding(start = 8.dp, top = 4.dp, bottom = 4.dp).heightIn(min = 48.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            "Words",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.semantics { heading() }
        )
        Text(
            if (shown == count) "$count" else "$shown of $count",
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 12.dp, end = 8.dp).semantics {
                contentDescription = if (shown == count) "$count ${if (count == 1) "word" else "words"}" else "Showing $shown of $count words"
            }
        )
        Spacer(Modifier.weight(1f))
        // Stays while in use, even if removing words takes the list under the minimum.
        if (count >= FilterMinWords || filtering) {
            IconButton(onClick = {
                haptics(Haptic.Tick)
                onFilteringChange(!filtering)
            }) {
                Icon(
                    if (filtering) Icons.Rounded.Close else Icons.Rounded.Search,
                    contentDescription = if (filtering) "Close filter" else "Filter words"
                )
            }
        }
        if (count > 1) androidx.compose.foundation.layout.Box {
            IconButton(onClick = {
                haptics(Haptic.Tick)
                choosingSort = true
            }) {
                Icon(Icons.AutoMirrored.Rounded.Sort, contentDescription = "Sort words, ${sort.label}")
            }
            WordListDropdownMenu(expanded = choosingSort, onDismiss = { choosingSort = false }) {
                WordSort.entries.forEachIndexed { index, option ->
                    CheckableDropdownMenuItem(
                        checked = option == sort,
                        onCheckedChange = {
                            haptics(Haptic.Tick)
                            choosingSort = false
                            onSort(option)
                        },
                        text = { Text(option.label) },
                        shapes = MenuDefaults.itemShape(index = index, count = WordSort.entries.size),
                        checkedLeadingIcon = { Icon(Icons.Rounded.Check, contentDescription = null) }
                    )
                }
            }
        }
    }
}

/** The filter's field, under the heading while it's open. Takes the keyboard as it opens. */
@Composable
internal fun WordFilterField(filter: String, onFilterChange: (String) -> Unit, modifier: Modifier = Modifier) {
    val focus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    // Once only: scrolled away and back, or returned to, the keyboard stays down.
    var focused by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        if (!focused) {
            focused = true
            focus.requestFocus()
        }
    }
    TextField(
        value = filter,
        onValueChange = onFilterChange,
        modifier = modifier.fillMaxWidth().padding(bottom = 12.dp).focusRequester(focus),
        textStyle = MaterialTheme.typography.bodyLarge,
        singleLine = true,
        shape = CircleShape,
        placeholder = { Text("Filter words", style = MaterialTheme.typography.bodyLarge) },
        leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
        colors = TextFieldDefaults.colors(
            focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
            focusedIndicatorColor = Color.Transparent,
            unfocusedIndicatorColor = Color.Transparent
        ),
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.None, imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = { keyboard?.hide() })
    )
}

@Composable
internal fun rememberWordSortStore(): WordSortStore {
    val context = LocalContext.current.applicationContext
    return remember(context) { WordSortStore(context) }
}
