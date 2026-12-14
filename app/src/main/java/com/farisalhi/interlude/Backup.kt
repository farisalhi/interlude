package com.farisalhi.interlude

import android.content.Context
import android.net.Uri
import org.json.JSONArray
import org.json.JSONObject
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.rounded.FileOpen
import androidx.compose.material.icons.rounded.SaveAlt
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

/*
 * Backups: saved words and lists in one JSON file, so they can move between
 * installs (a sideloaded build and the Play version are signed differently and
 * can't share data) and between phones.
 *
 *   {
 *     "format": "interlude-backup",
 *     "version": 1,
 *     "savedWords": ["serendipity", ...],
 *     "lists": [
 *       { "id": "...", "name": "Middlemarch", "subtitle": "George Eliot",
 *         "description": "", "words": ["ardent", ...], "theme": -14776258, "font": null }
 *     ],
 *     "review": { "ardent": { "box": 2, "due": "2026-12-21" }, ... }
 *   }
 *
 * Only "format", and each list's "name", are required. Importing merges: nothing
 * already in the app is removed or reordered. "review" is each word's place in
 * Review (Review.kt), its due day written as a date so the file stays readable;
 * it was added without a version bump, since older versions just skip it.
 */

internal const val BackupFormat = "interlude-backup"
private const val BackupVersion = 1

/** Large enough for tens of thousands of words; a guard against picking the wrong file. */
private const val MaxBackupBytes = 5 * 1024 * 1024

internal class BackupContents(
    val savedWords: List<String>,
    val lists: List<WordList>,
    val review: Map<String, ReviewRecord> = emptyMap()
)

/** What an import added, for the message shown afterwards. */
internal data class ImportSummary(
    val newLists: Int,
    val updatedLists: Int,
    val newSavedWords: Int,
    /** Words whose review progress the backup moved on (or gave them, if they had none). */
    val reviewProgress: Int = 0
) {
    val changedNothing get() = newLists == 0 && updatedLists == 0 && newSavedWords == 0 && reviewProgress == 0
}

/** Reads and parses a backup the user picked; null if it isn't one this version understands. */
internal fun readBackup(context: Context, uri: Uri): BackupContents? = runCatching {
    val bytes = context.contentResolver.openInputStream(uri)?.use { input ->
        val buffer = input.readNBytesCompat(MaxBackupBytes + 1)
        if (buffer.size > MaxBackupBytes) return null
        buffer
    } ?: return null
    parseBackup(bytes.toString(Charsets.UTF_8))
}.getOrNull()

/** A backup of [savedWords], [lists] and their [review] progress, as the JSON [parseBackup] reads. */
internal fun backupJson(savedWords: List<String>, lists: List<WordList>, review: Map<String, ReviewRecord> = emptyMap()): String {
    val root = JSONObject()
        .put("format", BackupFormat)
        .put("version", BackupVersion)
        .put("savedWords", JSONArray(savedWords))
        .put("lists", JSONArray().apply {
            for (list in lists) {
                put(JSONObject()
                    .put("id", list.id)
                    .put("name", list.name)
                    .put("subtitle", list.subtitle)
                    .put("description", list.description)
                    .put("words", JSONArray(list.words))
                    .apply {
                        list.theme?.let { put("theme", it) }
                        list.font?.let { put("font", it) }
                    })
            }
        })
        .put("review", JSONObject().apply {
            for ((word, record) in review) {
                put(word, JSONObject()
                    .put("box", record.box)
                    .put("due", java.time.LocalDate.ofEpochDay(record.dueDay).toString()))
            }
        })
    return root.toString(2)
}

/** Writes a backup to a file the user chose; false if it couldn't be written. */
internal fun writeBackup(
    context: Context,
    uri: Uri,
    savedWords: List<String>,
    lists: List<WordList>,
    review: Map<String, ReviewRecord>
): Boolean = runCatching {
    // "wt" truncates, so saving over an older, longer backup leaves no trailing bytes.
    context.contentResolver.openOutputStream(uri, "wt")?.use { output ->
        output.write(backupJson(savedWords, lists, review).toByteArray(Charsets.UTF_8))
    } != null
}.getOrDefault(false)

/** The file name the save dialog suggests: interlude-backup-2026-12-05.json. */
internal fun backupFileName(): String =
    "interlude-backup-${java.time.LocalDate.now()}.json"

internal fun parseBackup(text: String): BackupContents? {
    val root = runCatching { JSONObject(text) }.getOrNull() ?: return null
    if (root.optString("format") != BackupFormat) return null
    if (root.optInt("version", 1) > BackupVersion) return null
    val savedWords = root.optJSONArray("savedWords").strings()
    val lists = root.optJSONArray("lists")?.let { array ->
        (0 until array.length()).mapNotNull { index ->
            val list = array.optJSONObject(index) ?: return@mapNotNull null
            val name = list.optString("name").trim().takeIf { it.isNotEmpty() } ?: return@mapNotNull null
            WordList(
                id = list.optString("id"),
                name = name,
                description = list.optString("description"),
                words = list.optJSONArray("words").strings(),
                font = list.optString("font").takeIf { it.isNotEmpty() && it != "null" },
                subtitle = list.optString("subtitle").trim(),
                theme = if (list.has("theme") && !list.isNull("theme")) list.optInt("theme") else null
            )
        }
    }.orEmpty()
    return BackupContents(savedWords, lists, root.optJSONObject("review").reviewRecords())
}

/** Review progress from a backup; a word with a box or date that doesn't make sense is skipped. */
private fun JSONObject?.reviewRecords(): Map<String, ReviewRecord> {
    if (this == null) return emptyMap()
    return keys().asSequence().mapNotNull { key ->
        val word = key.trim().takeIf { it.isNotEmpty() } ?: return@mapNotNull null
        val record = optJSONObject(key) ?: return@mapNotNull null
        val box = record.optInt("box", -1).takeIf { it >= 0 }?.coerceAtMost(ReviewGapsDays.lastIndex) ?: return@mapNotNull null
        val due = runCatching { java.time.LocalDate.parse(record.optString("due")).toEpochDay() }.getOrNull()
            ?: return@mapNotNull null
        word to ReviewRecord(box, due)
    }.toMap()
}

/** Distinct, trimmed, non-blank strings, in order. */
private fun JSONArray?.strings(): List<String> {
    if (this == null) return emptyList()
    return (0 until length()).mapNotNull { optString(it).trim().takeIf { word -> word.isNotEmpty() } }.distinct()
}

private fun java.io.InputStream.readNBytesCompat(limit: Int): ByteArray {
    val output = java.io.ByteArrayOutputStream()
    val chunk = ByteArray(64 * 1024)
    while (output.size() < limit) {
        val read = read(chunk, 0, minOf(chunk.size, limit - output.size()))
        if (read < 0) break
        output.write(chunk, 0, read)
    }
    return output.toByteArray()
}

/**
 * Lists' backup sheet, opened from the cog on the Lists page: Export and Import as
 * a short list, each with an icon and a line on what it does.
 */
@androidx.compose.runtime.Composable
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class, androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)
internal fun BackupSheet(onDismiss: () -> Unit, onExport: () -> Unit, onImport: () -> Unit) {
    androidx.compose.material3.ModalBottomSheet(onDismissRequest = onDismiss) {
        androidx.compose.foundation.layout.Column(
            androidx.compose.ui.Modifier.fillMaxWidth()
                .padding(start = 16.dp, end = 16.dp, bottom = 32.dp),
            verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(androidx.compose.material3.ListItemDefaults.SegmentedGap)
        ) {
            androidx.compose.material3.Text(
                "Backup",
                style = androidx.compose.material3.MaterialTheme.typography.headlineSmall,
                modifier = androidx.compose.ui.Modifier.padding(start = 8.dp, bottom = 16.dp)
                    .semantics { heading() }
            )
            val rows = listOf(
                Triple(androidx.compose.material.icons.Icons.Rounded.SaveAlt, "Export backup", "Save your lists, saved words and review progress to a file") to onExport,
                Triple(androidx.compose.material.icons.Icons.Rounded.FileOpen, "Import backup", "Add lists and saved words from a backup file. Nothing is removed.") to onImport
            )
            rows.forEachIndexed { index, (row, onClick) ->
                val (icon, title, description) = row
                androidx.compose.material3.SegmentedListItem(
                    onClick = onClick,
                    shapes = androidx.compose.material3.ListItemDefaults.segmentedShapes(index = index, count = rows.size),
                    colors = androidx.compose.material3.ListItemDefaults.segmentedColors(containerColor = DictionarySurfaces.card),
                    leadingContent = {
                        androidx.compose.material3.Icon(icon, contentDescription = null, tint = androidx.compose.material3.MaterialTheme.colorScheme.primary)
                    },
                    supportingContent = {
                        androidx.compose.material3.Text(
                            description,
                            style = androidx.compose.material3.MaterialTheme.typography.bodyMedium,
                            color = androidx.compose.material3.MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    },
                    content = { androidx.compose.material3.Text(title, style = androidx.compose.material3.MaterialTheme.typography.titleMedium) },
                    modifier = androidx.compose.ui.Modifier.fillMaxWidth()
                )
            }
        }
    }
}
