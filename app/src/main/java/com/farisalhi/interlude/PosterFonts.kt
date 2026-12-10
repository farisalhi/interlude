package com.farisalhi.interlude

import android.graphics.Typeface
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.em
import java.io.File

/**
 * The poster word's typefaces: a cast of "voices" drawn from fonts the Pixel
 * already ships (nothing is bundled), so each word gets its own look, like a
 * wall of event posters. A word always gets the same voice.
 *
 * Variable voices also move as the poster scrolls away: each has a resting and a
 * scrolled set of axis values, and a short ladder of typefaces in between.
 * Building a typeface takes a few milliseconds, so ladders are built off the
 * main thread, once per voice per process.
 */
internal object PosterFonts {
    class Voice(
        val name: String,
        val file: String,
        /** Axis values at rest; null for a static font. */
        val rest: Map<String, Float>? = null,
        /** Axis values once scrolled away. */
        val scrolled: Map<String, Float>? = null,
        val tracking: TextUnit = (-0.03).em,
        /** Narrow voices may go taller before they fill the width. */
        val maxSp: Float = 168f
    )

    // Serifs first, then sans: a word reads as a printed title, in a bookish
    // serif or a bold poster sans. The static faces only scale as the poster
    // scrolls away; the variable sans also change shape (lighter, squarer).
    private val voices = listOf(
        Voice("fraunces-semibold", "Fraunces-SemiBold.ttf"),
        Voice("fraunces", "Fraunces-Regular.ttf"),
        Voice("noto-serif-bold", "NotoSerif-Bold.ttf"),
        Voice("noto-serif-bold-italic", "NotoSerif-BoldItalic.ttf"),
        Voice("noto-serif-italic", "NotoSerif-Italic.ttf"),
        Voice("zilla-slab", "ZillaSlab-SemiBold.ttf"),
        Voice("zilla-slab-italic", "ZillaSlab-MediumItalic.ttf"),
        Voice("lustria", "Lustria-Regular.ttf", tracking = (-0.02).em),
        Voice("arbutus-slab", "ArbutusSlab-Regular.ttf", tracking = (-0.02).em),
        // Sans.
        Voice("big-shoulders", "BigShouldersText-ExtraBold.ttf", tracking = 0.em, maxSp = 220f),
        Voice("barlow", "Barlow-Bold.ttf", tracking = (-0.02).em),
        Voice("rubik", "Rubik-Bold.ttf"),
        Voice("rubik-italic", "Rubik-BoldItalic.ttf"),
        Voice("lato-italic", "Lato-BoldItalic.ttf"),
        // Heavy and soft-cornered at rest, settling lighter and squarer.
        Voice(
            "google-sans-flex", "GoogleSansFlex-Regular.ttf",
            rest = mapOf("wght" to 800f, "wdth" to 100f, "opsz" to 144f, "ROND" to 100f),
            scrolled = mapOf("wght" to 500f, "wdth" to 100f, "opsz" to 144f, "ROND" to 0f)
        ),
        // Black and wide at rest, narrowing as it goes. Not the full 151 width:
        // that is too wide for longer words to fit on one line.
        Voice(
            "google-sans-flex-wide", "GoogleSansFlex-Regular.ttf",
            rest = mapOf("wght" to 900f, "wdth" to 120f, "opsz" to 144f),
            scrolled = mapOf("wght" to 600f, "wdth" to 100f, "opsz" to 144f)
        )
    )

    /** The app's house serif: Noto Serif Bold Italic, for the tab headlines and Saved words. */
    private val houseSerif = Voice("noto-serif-bold-italic", "NotoSerif-BoldItalic.ttf")

    /** The page headlines (Dictionary, Lists), in the house serif. Null on phones without it. */
    val headline: FontFamily? by lazy {
        find(houseSerif.file)?.let { source ->
            runCatching { FontFamily(Typeface.createFromFile(source)) }.getOrNull()
        }
    }

    private val folders = listOf("/product/fonts", "/system/fonts")
    private fun find(name: String): File? = folders.map { File(it, name) }.firstOrNull { it.canRead() }

    /** The voices whose font this phone has, in a stable order. */
    val available: List<Voice> by lazy { voices.filter { find(it.file) != null } }

    /** A word's voice: picked from its letters, so it is the same every time. */
    fun voiceFor(word: String): Voice? =
        available.takeIf { it.isNotEmpty() }?.let { it[Math.floorMod(word.lowercase().hashCode(), it.size)] }

    fun named(name: String?): Voice? = name?.let { wanted -> available.firstOrNull { it.name == wanted } }

    /** A list's voice: the one chosen in its editor, else one picked from its id. */
    fun forList(fontName: String?, listId: String): Voice? = named(fontName) ?: voiceFor(listId)

    /** Saved words always gets the house serif. */
    val savedWords: Voice? by lazy { named(houseSerif.name) ?: houseSerif.takeIf { find(it.file) != null } }

    private const val Steps = 12
    private val ladders = java.util.concurrent.ConcurrentHashMap<String, List<FontFamily>>()

    fun ready(voice: Voice): List<FontFamily>? = ladders[voice.name]

    /**
     * Typefaces from rest (first) to scrolled (last); a single one for a static
     * voice. Call off the main thread.
     */
    fun load(voice: Voice): List<FontFamily>? {
        ladders[voice.name]?.let { return it }
        val source = find(voice.file) ?: return null
        val built = runCatching {
            val rest = voice.rest
            val scrolled = voice.scrolled
            if (rest == null || scrolled == null) {
                listOf(FontFamily(Typeface.createFromFile(source)))
            } else {
                (0 until Steps).map { step ->
                    val t = step / (Steps - 1f)
                    val settings = rest.keys.joinToString(", ") { axis ->
                        val from = rest.getValue(axis)
                        val to = scrolled[axis] ?: from
                        "'$axis' ${from + (to - from) * t}"
                    }
                    FontFamily(Typeface.Builder(source).setFontVariationSettings(settings).build())
                }
            }
        }.getOrNull() ?: return null
        ladders[voice.name] = built
        return built
    }

    /** Builds every voice's ladder; call off the main thread at startup. */
    fun warmAll() {
        headline
        voices.forEach(::load)
        savedWords?.let(::load)
    }
}
