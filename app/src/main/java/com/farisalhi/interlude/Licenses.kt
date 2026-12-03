package com.farisalhi.interlude

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.staggeredgrid.itemsIndexed
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.produceState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun LicenseBottomSheet(onDismiss: () -> Unit) {
    val context = LocalContext.current
    var showFullNotices by rememberSaveable { mutableStateOf(false) }
    val documents by produceState<List<Pair<String, String>>>(emptyList(), context) {
        value = withContext(Dispatchers.IO) {
            listOf(
                "Data sources and attribution" to "ATTRIBUTION.txt",
                "Open English WordNet · CC BY 4.0" to "OPEN-ENGLISH-WORDNET-LICENSE.md",
                "Underlying WordNet notices" to "WORDNET-LICENSE.txt",
                "CMUdict pronunciation data" to "CMUDICT-LICENSE.txt"
            ).map { (title, filename) ->
                val raw = context.assets.open(filename).bufferedReader().use { it.readText() }
                title to if (filename == "ATTRIBUTION.txt") raw.trim() else reflowLicenseText(
                    raw, stripPrintedLineNumbers = filename == "WORDNET-LICENSE.txt"
                )
            }
        }
    }
    // Mount the native sheet only after its complete content is available, so its
    // first measurement already includes the partially-expanded resting position.
    if (documents.isEmpty()) return
    ModalBottomSheet(onDismissRequest = onDismiss) {
        LazyColumn(
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(start = 24.dp, end = 24.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(24.dp)
        ) {
            item {
                Text("Licenses and attribution", style = MaterialTheme.typography.headlineSmall, modifier = Modifier.semantics { heading() })
            }
            // The app's own GPL notice (GPLv3 §5d: interactive programs show their
            // copyright, the absence of warranty, and where to find the license).
            item {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Interlude", style = MaterialTheme.typography.titleMedium, modifier = Modifier.semantics { heading() })
                    SelectionContainer {
                        Text(AppLicenseNotice, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Start)
                    }
                }
            }
            itemsIndexed(if (showFullNotices) documents else documents.take(1)) { index, (title, body) ->
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.semantics { heading() })
                    SelectionContainer {
                        Text(body, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Start)
                    }
                    if (index == 0) {
                        TextButton(onClick = { showFullNotices = !showFullNotices }) {
                            Text(if (showFullNotices) "Hide full license notices" else "Show full license notices")
                        }
                    }
                }
            }
        }
    }
}

private fun reflowLicenseText(raw: String, stripPrintedLineNumbers: Boolean): String {
    val lines = raw.lineSequence().map { line ->
        val text = if (stripPrintedLineNumbers) {
            line.replaceFirst(Regex("^\\s*\\d+\\s+"), "").trim()
        } else line.trim()
        if (text.matches(Regex("[=-]{3,}"))) "" else text
    }.joinToString("\n")
    return lines.trim().split(Regex("\n\\s*\n"))
        .filter { it.isNotBlank() }
        .joinToString("\n\n") { paragraph ->
            paragraph.lineSequence().map { it.trim() }.filter { it.isNotEmpty() }.joinToString(" ")
        }
}

private const val SourceCodeUrl = "https://github.com/farisalhi/interlude"

private const val AppLicenseNotice =
    "Copyright © 2026 Faris Salhi\n\n" +
        "Interlude is free software: you can redistribute it and/or modify it under the " +
        "terms of the GNU General Public License as published by the Free Software " +
        "Foundation, either version 3 of the License, or (at your option) any later version.\n\n" +
        "It is distributed in the hope that it will be useful, but WITHOUT ANY WARRANTY; " +
        "without even the implied warranty of MERCHANTABILITY or FITNESS FOR A PARTICULAR " +
        "PURPOSE. See the GNU General Public License for more details.\n\n" +
        "Source code and the full license: $SourceCodeUrl"
