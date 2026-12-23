package com.farisalhi.interlude

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SpellingTest {
    private val words = listOf(
        "receive", "relieve", "definitely", "defiantly", "separate", "desperate", "accommodate",
        "necessary", "believe", "government", "environment", "mnemonic", "rhythm", "embarrass",
        "tomorrow", "quixotic", "melancholy", "Friend", "cat", "cot", "house"
    ).map { Spelling(it, weight = 5) }

    private fun nearest(query: String) = nearestSpellings(query, words)

    @Test
    fun putsTheIntendedWordFirst() {
        val expected = mapOf(
            "recieve" to "receive", "definately" to "definitely", "seperate" to "separate",
            "accomodate" to "accommodate", "neccessary" to "necessary", "beleive" to "believe",
            "goverment" to "government", "enviroment" to "environment", "nemonic" to "mnemonic",
            "rythm" to "rhythm", "embarass" to "embarrass", "tommorow" to "tomorrow",
            "quixotik" to "quixotic", "melancoly" to "melancholy", "freind" to "Friend"
        )
        assertEquals(expected, expected.keys.associateWith { nearest(it).firstOrNull() })
    }

    @Test
    fun likelierWordsWinTies() {
        val tied = listOf(Spelling("cot", 1), Spelling("cat", 6), Spelling("cut", 3))
        assertEquals(listOf("cat", "cut", "cot"), nearestSpellings("cet", tied))
    }

    @Test
    fun offersNothingWhenNothingIsNear() {
        assertTrue(nearest("zzzzqqq").isEmpty())
        assertTrue(nearest("ct").isEmpty())
        assertTrue(nearest("two words").isEmpty())
        assertTrue(nearest("").isEmpty())
    }

    @Test
    fun mashedKeysAreNotDoubledLetters() {
        assertTrue(nearestSpellings("zzzzqqq", listOf(Spelling("zizz", 5))).isEmpty())
    }

    @Test
    fun ignoresCaseAndKeepsToTheLimit() {
        assertEquals("receive", nearest("RECIEVE").first())
        assertEquals(1, nearestSpellings("cet", words, limit = 1).size)
    }

    @Test(expected = InterruptedException::class)
    fun stopsWhenNoLongerWanted() {
        nearestSpellings("recieve", words) { throw InterruptedException() }
    }
}
