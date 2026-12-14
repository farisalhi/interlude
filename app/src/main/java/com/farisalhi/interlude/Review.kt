package com.farisalhi.interlude

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Style
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import java.time.LocalDate
import org.json.JSONObject

/*
 * Review: spaced recall of the words in Saved words and the lists.
 *
 * Each word sits in a box. Recalling it moves it up a box, to be seen again after
 * a longer gap; missing it brings it back the next day, from the first box, or
 * from two boxes down once it's well learned, so one slip doesn't undo months.
 * No word ever leaves: forgetting doesn't stop, so even a well learned word comes
 * back, a few times a year at most, at a cost of seconds. Fixed gaps are enough:
 * research finds growing gaps work no better than any steady spacing, and two
 * answers (Knew it / Not yet) keep each card quick.
 *
 * The words under review are whatever is in the collections: a word gets a record
 * the first time it's seen there, due the next day, so saving a word, adding it to
 * a list and importing a backup all enter it without any of them knowing about
 * review. The exception is review's very first run, after updating to a version
 * that has it: the words already saved were looked up long before, so they're due
 * at once rather than leaving the Review tile hidden for a day. Records of words
 * no longer in any collection are kept (re-adding a word picks its progress back
 * up) but never come due.
 */

/** Days before a word in each box comes due again. The last box repeats: a year, every year. */
internal val ReviewGapsDays = listOf(1, 3, 7, 16, 35, 90, 180, 365)

/**
 * The box a word reaches by being recalled after the 35-day gap: about two months
 * of remembering it. A milestone (Review's end says so), not an exit.
 */
internal const val WellLearnedBox = 5

/** How far a miss drops a well learned word; any other goes back to the first box. */
private const val WellLearnedMissDrop = 2

/** The most cards one session asks for, so a review is a few minutes, never a chore. */
internal const val ReviewSessionSize = 10

internal data class ReviewRecord(
    /**
     * How far along it is, as an index into ReviewGapsDays: recalled, it waits out
     * the gap of the box above. 0 until first recalled (and again after a miss,
     * unless it was well learned).
     */
    val box: Int,
    /** The day it next comes due, as LocalDate.toEpochDay(). */
    val dueDay: Long
) {
    val wellLearned: Boolean get() = box >= WellLearnedBox
}

/** A new word's record: first box, due tomorrow, so it isn't quizzed the day it's looked up. */
internal fun newReviewRecord(today: Long): ReviewRecord = ReviewRecord(box = 0, dueDay = today + ReviewGapsDays[0])

/** Where a word goes after an answer, on [today]. */
internal fun ReviewRecord.answered(knewIt: Boolean, today: Long): ReviewRecord {
    if (!knewIt) {
        // Back tomorrow either way; a well learned word keeps most of its place, so
        // recalling it then puts it one box below where it was.
        val back = if (wellLearned) box - WellLearnedMissDrop else 0
        return ReviewRecord(box = back, dueDay = today + ReviewGapsDays[0])
    }
    val next = (box + 1).coerceAtMost(ReviewGapsDays.lastIndex)
    return ReviewRecord(box = next, dueDay = today + ReviewGapsDays[next])
}

internal fun ReviewRecord.isDue(today: Long): Boolean = dueDay <= today

/** A gap as words: "3 days", "3 months", "a year". */
internal fun reviewGapText(days: Int): String = when {
    days >= 365 -> "a year"
    days >= 60 -> "${days / 30} months"
    days >= 28 -> "a month"
    days >= 14 -> "${days / 7} weeks"
    days == 1 -> "a day"
    else -> "$days days"
}

internal class ReviewStore(context: Context) {
    private val preferences = context.getSharedPreferences("review", Context.MODE_PRIVATE)

    fun load(): Map<String, ReviewRecord> {
        val json = JSONObject(preferences.getString("words", "{}") ?: "{}")
        return json.keys().asSequence().associateWith { word ->
            val record = json.getJSONObject(word)
            ReviewRecord(box = record.optInt("box").coerceIn(0, ReviewGapsDays.lastIndex), dueDay = record.optLong("due"))
        }
    }

    /**
     * Gives every word in [words] that has no record yet a new one; returns all
     * records. On the first run ever, those words are already due today.
     */
    fun sync(words: Collection<String>, today: Long = today()): Map<String, ReviewRecord> {
        // Nothing stored yet, not even an empty map: review has never run here.
        val firstRun = !preferences.contains("words")
        val records = load()
        val missing = words.filter { it !in records }
        // Saved even when empty, so a fresh install's first saved word counts as new.
        if (missing.isEmpty()) return if (firstRun) save(records) else records
        val record = if (firstRun) ReviewRecord(box = 0, dueDay = today) else newReviewRecord(today)
        return save(records + missing.associateWith { record })
    }

    /**
     * Takes progress from a backup, adding only: a word gets the backup's record if
     * it has none here, or if the backup has it further along (a higher box). Returns
     * all records and how many words changed.
     */
    fun merge(imported: Map<String, ReviewRecord>): Pair<Map<String, ReviewRecord>, Int> {
        val records = load()
        val taken = imported.filter { (word, record) -> records[word].let { it == null || record.box > it.box } }
        if (taken.isEmpty()) return records to 0
        return save(records + taken) to taken.size
    }

    fun answer(word: String, knewIt: Boolean, today: Long = today()): Map<String, ReviewRecord> {
        val records = load()
        val record = records[word] ?: newReviewRecord(today)
        return save(records + (word to record.answered(knewIt, today)))
    }

    private fun save(records: Map<String, ReviewRecord>): Map<String, ReviewRecord> {
        val json = JSONObject()
        records.forEach { (word, record) ->
            json.put(word, JSONObject().put("box", record.box).put("due", record.dueDay))
        }
        preferences.edit().putString("words", json.toString()).apply()
        return records
    }

    companion object {
        fun today(): Long = LocalDate.now().toEpochDay()
    }
}

/**
 * The words due on [today] among [words] (the collections' words, in their order),
 * longest overdue first, at most one session's worth.
 */
internal fun dueWords(
    words: List<String>,
    records: Map<String, ReviewRecord>,
    today: Long,
    limit: Int = ReviewSessionSize
): List<String> =
    words.distinct()
        .filter { records[it]?.isDue(today) == true }
        .sortedBy { records.getValue(it).dueDay }
        .take(limit)

/**
 * The way into review, at the top of Lists while words are due. Says how many
 * one session holds, not the whole backlog: ten is an invitation, a hundred a debt.
 */
@androidx.compose.runtime.Composable
internal fun ReviewTile(count: Int, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val colors = androidx.compose.material3.MaterialTheme.colorScheme
    val shown = minOf(count, ReviewSessionSize)
    androidx.compose.material3.Surface(
        onClick = onClick,
        shape = androidx.compose.foundation.shape.RoundedCornerShape(28.dp),
        color = colors.primaryContainer,
        contentColor = colors.onPrimaryContainer,
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            Modifier.padding(start = 16.dp, end = 20.dp, top = 16.dp, bottom = 16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                Modifier.size(48.dp).background(colors.primary, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Rounded.Style, contentDescription = null, tint = colors.onPrimary)
            }
            Column(Modifier.weight(1f).padding(horizontal = 16.dp)) {
                Text("Review", style = androidx.compose.material3.MaterialTheme.typography.titleLarge)
                Text(
                    "$shown ${if (shown == 1) "word" else "words"} ready · a few minutes",
                    style = androidx.compose.material3.MaterialTheme.typography.bodyMedium,
                    color = colors.onPrimaryContainer.copy(alpha = 0.8f)
                )
            }
            Icon(Icons.AutoMirrored.Rounded.ArrowForward, contentDescription = null)
        }
    }
}
