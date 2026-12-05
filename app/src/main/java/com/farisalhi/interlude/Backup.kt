package com.farisalhi.interlude

import android.content.Context
import android.net.Uri
import org.json.JSONArray
import org.json.JSONObject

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
 *     ]
 *   }
 *
 * Only "format", and each list's "name", are required. Importing merges: nothing
 * already in the app is removed or reordered.
 */

internal const val BackupFormat = "interlude-backup"
private const val BackupVersion = 1

/** Large enough for tens of thousands of words; a guard against picking the wrong file. */
private const val MaxBackupBytes = 5 * 1024 * 1024

internal class BackupContents(val savedWords: List<String>, val lists: List<WordList>)

/** What an import added, for the message shown afterwards. */
internal data class ImportSummary(val newLists: Int, val updatedLists: Int, val newSavedWords: Int) {
    val changedNothing get() = newLists == 0 && updatedLists == 0 && newSavedWords == 0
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
    return BackupContents(savedWords, lists)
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
