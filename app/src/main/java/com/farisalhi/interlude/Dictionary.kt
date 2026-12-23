package com.farisalhi.interlude

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.compose.foundation.layout.size
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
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
    private val databaseVersion = 8

    private suspend fun open(): SQLiteDatabase = withContext(Dispatchers.IO) {
        sharedDatabase ?: opening.withLock { sharedDatabase ?: run {
            val target = context.getDatabasePath("dictionary.db")
            val versionPreferences = context.getSharedPreferences("dictionary_database", Context.MODE_PRIVATE)
            if (!target.exists() || versionPreferences.getInt("version", 0) != databaseVersion) {
                if (target.exists()) target.delete()
                target.parentFile?.mkdirs()
                context.assets.open("dictionary.db").use { input -> FileOutputStream(target).use { output -> input.copyTo(output) } }
                versionPreferences.edit().putInt("version", databaseVersion).apply()
            }
            SQLiteDatabase.openDatabase(target.path, null, SQLiteDatabase.OPEN_READONLY).also { sharedDatabase = it }
        } }
    }

    /** Opens the dictionary ahead of the first lookup (and, after an update, copies it into place). */
    suspend fun warmUp() {
        open()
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

    /** Looks up a list's words as it's opened, for its page to have from its first frame. */
    suspend fun prefetchList(words: List<String>) {
        prefetchedList = words to lookupWords(words, matchCase = true)
    }

    /** What [prefetchList] found, if it was for these [words]; otherwise nothing yet. */
    fun prefetchedList(words: List<String>): List<Entry> =
        prefetchedList?.takeIf { it.first == words }?.second.orEmpty()

    suspend fun lookupExact(word: String): Entry? = lookupWords(listOf(word)).firstOrNull()

    /** The entry for [text] as written, or for the word it's a form of ("went" → "go"). */
    suspend fun findEntry(text: String): Entry? =
        resolveWords(listOf(text))[text.lowercase()]?.let { lookupExact(it) }

    /**
     * For each word as it appears in text, the headword it has an entry under
     * (itself, or a base form: "disclaimed" → "disclaim", "mice" → "mouse"), or
     * nothing. In a few queries, so a whole definition page resolves at once.
     */
    suspend fun resolveWords(words: Collection<String>): Map<String, String> {
        val irregular = irregularBases(words)
        val candidates = words.associateWith { word ->
            listOf(word) + irregular[word.lowercase()].orEmpty() + regularBases(word)
        }
        val found = lookupWords(candidates.values.flatten().distinct())
            .associateBy { it.word.lowercase() }
        return candidates.mapNotNull { (word, forms) ->
            forms.firstNotNullOfOrNull { found[it.lowercase()]?.word }?.let { word.lowercase() to it }
        }.toMap()
    }

    /** The headwords each of [words] is an irregular form of, by lowercase word. */
    private suspend fun irregularBases(words: Collection<String>): Map<String, List<String>> = withContext(Dispatchers.IO) {
        val db = open()
        val bases = mutableMapOf<String, MutableList<String>>()
        for (batch in words.map { it.lowercase() }.distinct().chunked(500)) {
            val placeholders = batch.joinToString(",") { "?" }
            db.rawQuery("SELECT form, word_lc FROM forms WHERE form IN ($placeholders)", batch.toTypedArray()).use { cursor ->
                while (cursor.moveToNext()) bases.getOrPut(cursor.getString(0)) { mutableListOf() }.add(cursor.getString(1))
            }
        }
        bases
    }

    /**
     * What to show for [query]: the word itself, then what it's a form of ("left" is
     * also "leave"), then the words that start with it. With none of those, the words
     * it may be a misspelling of, marked as guesses.
     */
    suspend fun search(query: String): SearchResults {
        val typed = query.trim().lowercase()
        if (typed.isEmpty()) return SearchResults()
        val matches = searchPrefix(typed)
        val exact = matches.filter { it.word.lowercase() == typed }
        val irregular = irregularBases(listOf(typed))[typed].orEmpty()
        // Endings are only a guess at the grammar, so not when the word has its own
        // entry ("bring" isn't a form of "br").
        val bases = lookupWords(irregular).ifEmpty {
            if (exact.isEmpty()) listOfNotNull(findEntry(typed)) else emptyList()
        }
        val entries = (exact + bases + matches).distinctBy { it.word }
        if (entries.isNotEmpty()) return SearchResults(entries)
        return SearchResults(lookupWords(nearestWords(typed)), guesses = true)
    }

    /** The dictionary's words spelled most like [word]. */
    private suspend fun nearestWords(word: String): List<String> {
        val words = spellings()
        return withContext(Dispatchers.Default) {
            nearestSpellings(word, words) { ensureActive() }
        }
    }

    private suspend fun spellings(): List<Spelling> = sharedSpellings ?: withContext(Dispatchers.IO) {
        open().rawQuery("SELECT word, weight FROM spellings", null).use { cursor ->
            buildList(cursor.count) {
                while (cursor.moveToNext()) add(Spelling(cursor.getString(0), cursor.getInt(1)))
            }
        }.also { sharedSpellings = it }
    }

    private suspend fun searchPrefix(prefix: String): List<Entry> = withContext(Dispatchers.IO) {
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

    private companion object {
        // One connection for the whole app, kept open: every page has its own
        // repository, and opening the file again would hold back its first words.
        @Volatile
        var sharedDatabase: SQLiteDatabase? = null
        val opening = Mutex()

        // The last list opened: handed from the page that opens it to the list's own.
        @Volatile
        var prefetchedList: Pair<List<String>, List<Entry>>? = null

        // Read once, on the first misspelling, and shared by every page's repository.
        @Volatile
        var sharedSpellings: List<Spelling>? = null
    }
}

/**
 * What a search found. [guesses] when nothing matched and [entries] are only words
 * spelled like it: worth offering, never worth opening or saving unasked.
 */
internal data class SearchResults(val entries: List<Entry> = emptyList(), val guesses: Boolean = false)

/**
 * What [text] could be a regular form of ("running" → "run", "studies" → "study"),
 * likeliest first. Many won't be words; the dictionary decides. Irregular forms
 * ("went") come from the dictionary's own list.
 */
internal fun regularBases(text: String): List<String> {
    val word = text.lowercase().replace('\u2019', '\'')
    val bases = mutableListOf<String>()
    fun add(base: String) {
        if (base.length >= 2 && base != word && base !in bases) bases.add(base)
    }
    // A stem left by a vowel ending may have lost its e ("hoping" → "hope") or doubled
    // its last letter ("hopping" → "hop").
    fun addStem(stem: String) {
        if (stem.length < 2) return
        val doubled = stem[stem.length - 1] == stem[stem.length - 2]
        if (losesE(stem)) add(stem + "e")
        add(stem)
        if (doubled) add(stem.dropLast(1))
        add(stem + "e")
    }
    if (word.endsWith("'s")) add(word.dropLast(2))
    if (word.endsWith("s'")) {
        add(word.dropLast(1))
        add(word.dropLast(2))
    }
    if (word.endsWith("ies")) add(word.dropLast(3) + "y")
    if (word.endsWith("s") && !word.endsWith("ss")) add(word.dropLast(1))
    if (word.endsWith("es")) add(word.dropLast(2))
    if (word.endsWith("ied") || word.endsWith("ier")) add(word.dropLast(3) + "y")
    if (word.endsWith("iest")) add(word.dropLast(4) + "y")
    if (word.endsWith("ed") || word.endsWith("er")) addStem(word.dropLast(2))
    if (word.endsWith("ing") || word.endsWith("est")) addStem(word.dropLast(3))
    if (word.endsWith("ily")) add(word.dropLast(3) + "y")
    if (word.endsWith("ly")) add(word.dropLast(2))
    return bases
}

/**
 * Whether a stem like "hop" (from "hoping") is really a word missing its e: one
 * syllable ending in a single vowel and consonant would have doubled the consonant.
 */
private fun losesE(stem: String): Boolean {
    fun vowel(letter: Char) = letter in "aeiou"
    val last = stem.last()
    return !vowel(last) && last !in "wxy" &&
        vowel(stem[stem.length - 2]) &&
        stem.count(::vowel) == 1
}
