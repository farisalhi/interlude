package com.farisalhi.interlude

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

/*
 * Search's idle list of words (recent searches, or a reading session's words)
 * and how new ones join it: held back until the list is on screen, then let in
 * a beat later, so each is seen arriving rather than already there when the
 * results give way to it.
 */

private const val ArriveDelayMillis = 300L

/**
 * [words] as the idle list should show them: changes wait until [ready] (the
 * list on screen) and arrivals a beat after that; removals go at once.
 */
@Composable
internal fun rememberArrivals(words: List<String>, ready: Boolean): List<String> {
    var shown by remember { mutableStateOf(words) }
    LaunchedEffect(ready, words) {
        if (!ready || shown == words) return@LaunchedEffect
        val onlyRemovals = words == shown.filter { it in words }
        if (!onlyRemovals) delay(ArriveDelayMillis)
        shown = words
    }
    return shown
}

/**
 * The idle list: a heading (with a running count, if [counted]), then the
 * words, animating as they arrive, move and leave. With [onRemove], a word
 * swipes right to remove it.
 */
internal fun LazyListScope.wordHistoryItems(
    key: String,
    title: String,
    emptyText: String,
    entries: List<Entry>,
    counted: Boolean = false,
    historyIcon: Boolean = false,
    onOpen: (Entry) -> Unit,
    onRemove: ((Entry) -> Unit)? = null
) {
    item(key = "$key-heading") {
        Row(
            Modifier.animateItem().fillMaxWidth().heightIn(min = 40.dp)
                .padding(start = 8.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.weight(1f)
            )
            if (counted) WordCount(entries.size)
        }
    }
    if (entries.isEmpty()) {
        item(key = "$key-empty") {
            Text(
                emptyText,
                modifier = Modifier.animateItem().padding(horizontal = 8.dp, vertical = 12.dp),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
    itemsIndexed(entries, key = { _, entry -> "$key:${entry.word}" }) { index, entry ->
        val row = @Composable {
            SearchResultRow(entry, index, entries.size, recent = historyIcon) { onOpen(entry) }
        }
        if (onRemove != null) {
            SwipeToRemove(onRemove = { onRemove(entry) }, modifier = Modifier.animateItem()) { row() }
        } else {
            Box(Modifier.animateItem()) { row() }
        }
    }
}
