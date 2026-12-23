package com.farisalhi.interlude

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class WordFormsTest {
    private val headwords = setOf(
        "walk", "study", "tie", "ti", "die", "box", "bus", "hop", "hope", "sing", "singe",
        "visit", "decide", "plan", "plane", "cold", "happy", "nice", "big", "dog", "quick", "agree", "make", "fix"
    )

    /** The first base the dictionary has, as looking a word up picks it. */
    private fun base(word: String) = regularBases(word).firstOrNull { it in headwords }

    @Test
    fun findsTheWordAnEndingWasAddedTo() {
        val expected = mapOf(
            "walked" to "walk", "walking" to "walk", "walks" to "walk",
            "studies" to "study", "studied" to "study", "boxes" to "box", "buses" to "bus",
            "visited" to "visit", "decided" to "decide", "agreed" to "agree", "making" to "make",
            "fixed" to "fix", "colder" to "cold", "coldest" to "cold", "nicer" to "nice",
            "happier" to "happy", "happiest" to "happy", "happily" to "happy",
            "bigger" to "big", "quickly" to "quick"
        )
        assertEquals(expected, expected.keys.associateWith(::base))
    }

    @Test
    fun picksTheLikelierOfTwoWords() {
        assertEquals("hope", base("hoping"))
        assertEquals("hop", base("hopping"))
        assertEquals("plane", base("planed"))
        assertEquals("plan", base("planned"))
        assertEquals("sing", base("singing"))
        assertEquals("tie", base("ties"))
        assertEquals("die", base("dies"))
    }

    @Test
    fun ignoresCaseAndPossessives() {
        assertEquals("walk", base("Walked"))
        assertEquals("dog", base("dog's"))
        assertEquals("dog", base("dog\u2019s"))
        assertEquals("dog", base("dogs'"))
    }

    @Test
    fun neverOffersTheWordItselfOrASingleLetter() {
        for (word in listOf("", "s", "is", "ed", "ing", "est", "class", "red", "'s", "s'", "eed")) {
            val bases = regularBases(word)
            assertFalse(word, word in bases)
            assertFalse(word, bases.any { it.length < 2 })
        }
    }
}
