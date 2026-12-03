package com.farisalhi.interlude

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.compose.foundation.layout.size
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.FileOutputStream

internal data class Entry(val word: String, val part: String, val definition: String, val example: String, val pronunciation: String, val origin: String, val sections: String = "")

internal class RecentSearchStore(context: Context) {
    private val preferences = context.getSharedPreferences("recent_searches", Context.MODE_PRIVATE)
    private val separator = "\u001F"

    fun load(): List<String> = preferences.getString("words", "").orEmpty()
        .split(separator)
        .filter { it.isNotBlank() }

    fun add(word: String) {
        val updated = (listOf(word) + load().filterNot { it.equals(word, ignoreCase = true) }).take(12)
        preferences.edit().putString("words", updated.joinToString(separator)).apply()
    }

    fun restore(word: String, index: Int) {
        val words = load().toMutableList()
        if (words.any { it.equals(word, ignoreCase = true) }) return
        words.add(index.coerceIn(0, words.size), word)
        preferences.edit().putString("words", words.take(12).joinToString(separator)).apply()
    }

    fun remove(word: String) {
        val updated = load().filterNot { it.equals(word, ignoreCase = true) }
        preferences.edit().putString("words", updated.joinToString(separator)).apply()
    }

    fun replaceAll(words: List<String>) {
        preferences.edit().putString("words", words.take(12).joinToString(separator)).apply()
    }
}

internal class DictionaryRepository(private val context: Context) {
    private var database: SQLiteDatabase? = null
    private val databaseVersion = 6

    private suspend fun open(): SQLiteDatabase = withContext(Dispatchers.IO) {
        database ?: run {
            val target = context.getDatabasePath("dictionary.db")
            val versionPreferences = context.getSharedPreferences("dictionary_database", Context.MODE_PRIVATE)
            if (!target.exists() || versionPreferences.getInt("version", 0) != databaseVersion) {
                if (target.exists()) target.delete()
                target.parentFile?.mkdirs()
                context.assets.open("dictionary.db").use { input -> FileOutputStream(target).use { output -> input.copyTo(output) } }
                versionPreferences.edit().putInt("version", databaseVersion).apply()
            }
            SQLiteDatabase.openDatabase(target.path, null, SQLiteDatabase.OPEN_READONLY).also { database = it }
        }
    }

    suspend fun count(): Int = withContext(Dispatchers.IO) {
        val db = open()
        db.rawQuery("SELECT COUNT(*) FROM entries", null).use { if (it.moveToFirst()) it.getInt(0) else 0 }
    }

    suspend fun lookupWords(words: List<String>, matchCase: Boolean = false): List<Entry> = withContext(Dispatchers.IO) {
        if (words.isEmpty()) return@withContext emptyList()
        val db = open()
        fun key(word: String) = if (matchCase) word else word.lowercase()
        val column = if (matchCase) "word" else "word_lc"
        val grouped = linkedMapOf<String, MutableList<Entry>>()
        // Stay below SQLite's bind parameter limit as the saved list grows.
        for (batch in words.map(::key).distinct().chunked(500)) {
            val placeholders = batch.joinToString(",") { "?" }
            val sql = "SELECT word, part, definition, example, pronunciation_guide AS pronunciation, origin, sections FROM entries WHERE $column IN ($placeholders)"
            db.rawQuery(sql, batch.toTypedArray()).use { cursor ->
                while (cursor.moveToNext()) {
                    val entry = Entry(cursor.getString(0), cursor.getString(1), cursor.getString(2), cursor.getString(3), cursor.getString(4), cursor.getString(5), cursor.getString(6))
                    grouped.getOrPut(key(entry.word)) { mutableListOf() }.add(entry)
                }
            }
        }
        words.flatMap { grouped[key(it)].orEmpty() }
    }

    suspend fun lookupExact(word: String): Entry? = lookupWords(listOf(word)).firstOrNull()

    /**
     * For each word as it appears in text, the headword it has an entry under
     * (itself, or a base form: "disclaimed" → "disclaim"), or nothing. In one
     * query, so a whole definition page resolves at once.
     */
    suspend fun resolveWords(words: Collection<String>): Map<String, String> {
        val candidates = words.associateWith { lookupCandidates(it) }
        val found = lookupWords(candidates.values.flatten().distinct())
            .associateBy { it.word.lowercase() }
        return candidates.mapNotNull { (word, forms) ->
            forms.firstNotNullOfOrNull { found[it.lowercase()]?.word }?.let { word.lowercase() to it }
        }.toMap()
    }

    suspend fun search(query: String): List<Entry> = withContext(Dispatchers.IO) {
        val prefix = query.trim().lowercase()
        if (prefix.isEmpty()) return@withContext emptyList()
        val db = open()
        // Binary prefix bounds use entries_word_lc directly. Exact matches sort first,
        // and punctuation such as % and _ stays literal instead of acting as LIKE wildcards.
        val sql = "SELECT word, part, definition, example, pronunciation_guide AS pronunciation, origin, sections FROM entries " +
            "WHERE word_lc >= ? AND word_lc < ? ORDER BY word_lc LIMIT 50"
        db.rawQuery(sql, arrayOf(prefix, prefix + "\uFFFF")).use { cursor ->
            buildList {
                while (cursor.moveToNext()) {
                    add(Entry(cursor.getString(0), cursor.getString(1), cursor.getString(2), cursor.getString(3), cursor.getString(4), cursor.getString(5), cursor.getString(6)))
                }
            }
        }
    }
}

/**
 * The selection, then simple word forms of it ("running" → "run", "studies" →
 * "study"), so text picked out of a sentence still finds its entry.
 */
internal fun lookupCandidates(query: String): List<String> {
    val word = query.lowercase()
    val candidates = mutableListOf(query)
    fun add(candidate: String) {
        if (candidate.length >= 2 && candidate !in candidates) candidates.add(candidate)
    }
    if (word.endsWith("ies")) add(word.dropLast(3) + "y")
    if (word.endsWith("es")) add(word.dropLast(2))
    if (word.endsWith("s") && !word.endsWith("ss")) add(word.dropLast(1))
    if (word.endsWith("ied")) add(word.dropLast(3) + "y")
    if (word.endsWith("ed")) {
        add(word.dropLast(2))
        add(word.dropLast(1))
        if (word.length > 4 && word[word.length - 3] == word[word.length - 4]) add(word.dropLast(3))
    }
    if (word.endsWith("ing")) {
        add(word.dropLast(3))
        add(word.dropLast(3) + "e")
        if (word.length > 5 && word[word.length - 4] == word[word.length - 5]) add(word.dropLast(4))
    }
    if (word.endsWith("ly")) add(word.dropLast(2))
    return candidates
}
