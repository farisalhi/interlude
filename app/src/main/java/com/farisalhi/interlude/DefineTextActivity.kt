package com.farisalhi.interlude

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.enableEdgeToEdge
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.produceState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

// Define from any app: text selected elsewhere (the selection menu's "Define") or
// shared to the app opens a compact definition sheet over the app it came from.
class DefineTextActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val text = (intent.getCharSequenceExtra(Intent.EXTRA_PROCESS_TEXT)
            ?: intent.getCharSequenceExtra(Intent.EXTRA_TEXT))?.toString()
        val query = text?.let(::cleanLookupText)
        if (query.isNullOrEmpty()) {
            finish()
            return
        }
        enableEdgeToEdge()
        setContent {
            DictionaryTheme(showPage = false) {
                val repository = remember { DictionaryRepository(applicationContext) }
                val recentStore = remember { RecentSearchStore(applicationContext) }
                DefineTextSheet(
                    query = query,
                    repository = repository,
                    onFound = { recentStore.add(it.word) },
                    onOpen = { entry ->
                        // The full entry joins this task, so Back from it returns to
                        // the app the text came from.
                        startActivity(definitionIntent(this, entry))
                        finish()
                        overrideActivityTransitionCompat()
                    },
                    onDismiss = {
                        finish()
                        overrideActivityTransitionCompat()
                    }
                )
            }
        }
    }

    private fun overrideActivityTransitionCompat() {
        if (android.os.Build.VERSION.SDK_INT >= 34) {
            overrideActivityTransition(OVERRIDE_TRANSITION_CLOSE, 0, 0)
        } else {
            @Suppress("DEPRECATION")
            overridePendingTransition(0, 0)
        }
    }
}

/** Selected text trimmed to something worth looking up: no quotes, punctuation or line breaks. */
private fun cleanLookupText(text: String): String =
    text.replace(Regex("\\s+"), " ").trim()
        .trim { !it.isLetterOrDigit() }
        .take(64)

private sealed interface DefineLookup {
    data object Loading : DefineLookup
    data class Found(val entry: Entry) : DefineLookup
    data class Missing(val suggestions: List<Entry>) : DefineLookup
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun DefineTextSheet(
    query: String,
    repository: DictionaryRepository,
    onFound: (Entry) -> Unit,
    onOpen: (Entry) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = androidx.compose.material3.rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    val lookup by produceState<DefineLookup>(DefineLookup.Loading, query) {
        val found = lookupCandidates(query).firstNotNullOfOrNull { repository.lookupExact(it) }
        value = if (found != null) {
            onFound(found)
            DefineLookup.Found(found)
        } else {
            DefineLookup.Missing(repository.search(query).take(5))
        }
    }
    fun open(entry: Entry) {
        scope.launch {
            sheetState.hide()
            onOpen(entry)
        }
    }
    // Same calm sheet motion as the list editor: no bounce as it settles.
    MaterialTheme(
        colorScheme = MaterialTheme.colorScheme,
        motionScheme = androidx.compose.material3.MotionScheme.standard(),
        shapes = MaterialTheme.shapes,
        typography = MaterialTheme.typography
    ) {
    // Shown once the lookup is done, so the sheet opens at its final height.
    if (lookup != DefineLookup.Loading) ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            modifier = Modifier.fillMaxWidth()
                .padding(start = 24.dp, end = 24.dp, bottom = 24.dp)
                .verticalScroll(androidx.compose.foundation.rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            when (val result = lookup) {
                is DefineLookup.Found -> DefineFoundContent(result.entry, onOpen = { open(result.entry) }, onOpenWord = { word ->
                    scope.launch { repository.lookupExact(word)?.let { open(it) } }
                })
                is DefineLookup.Missing -> {
                    Text(
                        "No entry for “$query”",
                        style = MaterialTheme.typography.headlineSmall,
                        modifier = Modifier.semantics { heading() }
                    )
                    if (result.suggestions.isEmpty()) {
                        Text(
                            "Try selecting a single word.",
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        Text(
                            "Close matches",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap)) {
                            result.suggestions.forEachIndexed { index, entry ->
                                SearchResultRow(entry, index, result.suggestions.size, recent = false) { open(entry) }
                            }
                        }
                    }
                }
                DefineLookup.Loading -> Unit
            }
        }
    }
    }
}

/** The entry at a glance: word, pronunciation, the first meanings of each part of speech. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun DefineFoundContent(entry: Entry, onOpen: () -> Unit, onOpenWord: (String) -> Unit) {
    val sections = remember(entry) { entry.definitionSections() }
    Text(
        entry.word,
        style = MaterialTheme.typography.headlineMedium,
        modifier = Modifier.semantics { heading() }
    )
    if (entry.pronunciation.isNotBlank()) {
        Text(
            entry.pronunciation,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
    sections.take(3).forEach { section ->
        Text(
            partOfSpeechLabel(section.part),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(top = 4.dp)
        )
        val definitions = section.definition.lines().filter { it.isNotBlank() }
            .map { it.replaceFirst(Regex("^\\d+\\.\\s*"), "") }
        definitions.take(2).forEachIndexed { index, definition ->
            Column {
                Text(
                    "${index + 1}.  $definition",
                    style = MaterialTheme.typography.bodyLarge
                )
                val synonyms = section.synonyms.getOrNull(index).orEmpty()
                if (synonyms.isNotEmpty()) {
                    Spacer(Modifier.height(4.dp))
                    RelatedWords("Synonyms", synonyms.take(4), onOpenWord)
                }
            }
        }
    }
    Spacer(Modifier.height(4.dp))
    androidx.compose.material3.Button(
        onClick = onOpen,
        shapes = androidx.compose.material3.ButtonDefaults.shapes(),
        modifier = Modifier.fillMaxWidth()
    ) {
        Text("Open in Dictionary")
    }
}
