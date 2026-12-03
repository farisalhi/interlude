package com.farisalhi.interlude

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

/**
 * Reading mode's best match, answered in place: the word, how to say it and
 * its first meaning, so most lookups never leave search. Nothing is saved
 * until asked: the bookmark (or the keyboard's action key) saves, and opening
 * the full definition counts as asking.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun QuickDefinitionCard(
    entry: Entry,
    saved: Boolean,
    // The list's poster face, so the card reads as that list's.
    wordFont: FontFamily?,
    // For the bookmark's touch-and-hold lists menu.
    collections: WordCollections,
    onSavedChange: (Boolean) -> Unit,
    onOpen: () -> Unit
) {
    val first = remember(entry) {
        entry.definitionSections().firstOrNull()?.let { section ->
            section.part to section.definition.lines().firstOrNull { it.isNotBlank() }
                .orEmpty().replaceFirst(Regex("^\\d+\\.\\s*"), "")
        }
    }
    Surface(
        onClick = onOpen,
        shape = MaterialTheme.shapes.large,
        color = DictionarySurfaces.card,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(Modifier.padding(start = 20.dp, end = 12.dp, top = 16.dp, bottom = 20.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        entry.word,
                        style = MaterialTheme.typography.headlineLarge.copy(
                            fontFamily = wordFont ?: MaterialTheme.typography.headlineLarge.fontFamily,
                            fontWeight = if (wordFont == null) FontWeight.Medium else FontWeight.Normal
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (entry.pronunciation.isNotBlank()) {
                        Text(
                            entry.pronunciation,
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                // Keeps the keyboard up while the menu is open (see takesFocus).
                WordListMenu(entry.word, collections, takesFocus = false) { openMenu ->
                    CollectButton(saved = saved, onSavedChange = onSavedChange, onLongClick = openMenu)
                }
            }
            first?.let { (part, meaning) ->
                Text(
                    partOfSpeechLabel(part),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(top = 12.dp, end = 8.dp)
                )
                Text(
                    meaning,
                    style = MaterialTheme.typography.bodyLarge,
                    maxLines = 4,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 2.dp, end = 8.dp)
                )
            }
        }
    }
}
