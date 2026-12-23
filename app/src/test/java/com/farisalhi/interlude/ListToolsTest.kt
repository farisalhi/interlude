package com.farisalhi.interlude

import org.junit.Assert.assertEquals
import org.junit.Test

class ListToolsTest {
    // As stored: newest first.
    private val words = listOf("zeal", "Ardent", "mien", "ardor", "bower")

    @Test
    fun sortsWithoutChangingTheStoredOrder() {
        assertEquals(words, arrangeWords(words, WordSort.Newest))
        assertEquals(listOf("bower", "ardor", "mien", "Ardent", "zeal"), arrangeWords(words, WordSort.Oldest))
        assertEquals(listOf("Ardent", "ardor", "bower", "mien", "zeal"), arrangeWords(words, WordSort.Alphabetical))
        assertEquals("zeal", words.first())
    }

    @Test
    fun filtersAnywhereInTheWordWhateverTheCase() {
        assertEquals(listOf("Ardent", "ardor"), arrangeWords(words, WordSort.Alphabetical, " ARD "))
        assertEquals(listOf("mien"), arrangeWords(words, WordSort.Newest, "ien"))
        assertEquals(words, arrangeWords(words, WordSort.Newest, "  "))
        assertEquals(emptyList<String>(), arrangeWords(words, WordSort.Oldest, "xyz"))
    }
}
