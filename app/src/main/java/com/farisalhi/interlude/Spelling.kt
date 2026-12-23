package com.farisalhi.interlude

/*
 * "Did you mean": the words nearest a misspelled one. Nearness is an edit distance
 * where the slips people really make cost less than arbitrary ones: a doubled or
 * missed double letter, one vowel for another, two letters swapped, a silent h.
 * Pure Kotlin, so it's tested off the device.
 */

/** A word that can be suggested, and how likely it is to be meant (0 to 8, see build_dictionary.py). */
internal class Spelling(val word: String, val weight: Int) {
    val key: String = word.lowercase()
    /** Which of a to z it uses, a bit each. */
    val letters: Int = lettersOf(key)
}

private fun lettersOf(word: String): Int {
    var letters = 0
    for (letter in word) if (letter in 'a'..'z') letters = letters or (1 shl (letter - 'a'))
    return letters
}

/** Shorter than this, almost anything is near, so nothing is suggested. */
internal const val MinSpellingLength = 3

private const val TooFar = Int.MAX_VALUE / 2
private const val Vowels = "aeiouy"

/** Consonants that are easily written for one another. */
private val SoundAlikes = listOf("cks", "sz", "gj", "fv", "mn")

/** How far a suggestion may be from a word of [length]: about one slip in a short word, three in a long one. */
private fun allowedDistance(length: Int): Int = when {
    length <= 4 -> 3
    length <= 7 -> 6
    else -> 8
}

/** What it costs to write one letter for another, a to z by a to z. */
private val SubstitutionCosts = IntArray(26 * 26) { pair ->
    val a = 'a' + pair / 26
    val b = 'a' + pair % 26
    when {
        a == b -> 0
        a in Vowels && b in Vowels -> 2
        SoundAlikes.any { a in it && b in it } -> 2
        else -> 3
    }
}

private fun substitutionCost(a: Char, b: Char): Int = when {
    a == b -> 0
    a in 'a'..'z' && b in 'a'..'z' -> SubstitutionCosts[(a - 'a') * 26 + (b - 'a')]
    else -> 3
}

/** What it costs for the letter at [index] to be missing from the other word. */
private fun gapCost(word: String, index: Int): Int {
    val letter = word[index]
    var start = index
    var end = index
    while (start > 0 && word[start - 1] == letter) start--
    while (end < word.lastIndex && word[end + 1] == letter) end++
    return when {
        // One of a pair. A longer run is mashed keys, not a spelling slip.
        end - start == 1 -> 1
        letter in Vowels || letter == 'h' -> 2
        else -> 3
    }
}

/** The weighted distance between two lowercase words; [TooFar] once it must pass [limit]. */
private fun spellingDistance(a: String, aGaps: IntArray, b: String, limit: Int): Int {
    val bGaps = IntArray(b.length) { gapCost(b, it) }
    var beforeLast = IntArray(b.length + 1)
    var last = IntArray(b.length + 1)
    var row = IntArray(b.length + 1)
    for (j in b.indices) last[j + 1] = last[j] + bGaps[j]
    var lastBest = 0
    for (i in a.indices) {
        row[0] = last[0] + aGaps[i]
        var best = row[0]
        for (j in b.indices) {
            var cost = minOf(
                last[j] + substitutionCost(a[i], b[j]),
                last[j + 1] + aGaps[i],
                row[j] + bGaps[j]
            )
            if (i > 0 && j > 0 && a[i] == b[j - 1] && a[i - 1] == b[j]) {
                cost = minOf(cost, beforeLast[j - 1] + 2)
            }
            row[j + 1] = cost
            best = minOf(best, cost)
        }
        // A swap reaches back two rows, so both have to be out of reach.
        if (best > limit && lastBest > limit) return TooFar
        lastBest = best
        val spare = beforeLast
        beforeLast = last
        last = row
        row = spare
    }
    // The first letter is rarely the one that's wrong.
    return last[b.length] + if (a[0] != b[0]) 2 else 0
}

/**
 * The words in [spellings] nearest to [query], best first. [checkActive] is called
 * now and then, so a search the user has typed past can stop by throwing.
 */
internal fun nearestSpellings(
    query: String,
    spellings: List<Spelling>,
    limit: Int = 5,
    checkActive: () -> Unit = {}
): List<String> {
    val word = query.trim().lowercase()
    if (word.length < MinSpellingLength || word.any { it.isWhitespace() || it.isDigit() }) return emptyList()
    val allowed = allowedDistance(word.length)
    val letters = lettersOf(word)
    val gaps = IntArray(word.length) { gapCost(word, it) }
    val near = mutableListOf<Pair<Spelling, Int>>()
    spellings.forEachIndexed { index, spelling ->
        if (index % 2048 == 0) checkActive()
        if (kotlin.math.abs(spelling.key.length - word.length) > 3) return@forEachIndexed
        // A letter only one of them has costs at least 2 to account for, and one edit
        // can cover at most one from each: a quick way past most of the dictionary.
        val unshared = maxOf(
            Integer.bitCount(letters and spelling.letters.inv()),
            Integer.bitCount(spelling.letters and letters.inv())
        )
        if (unshared * 2 > allowed) return@forEachIndexed
        val distance = spellingDistance(word, gaps, spelling.key, allowed)
        if (distance <= allowed) near += spelling to distance * 3 - spelling.weight
    }
    return near.sortedWith(compareBy({ it.second }, { it.first.key })).take(limit).map { it.first.word }
}
