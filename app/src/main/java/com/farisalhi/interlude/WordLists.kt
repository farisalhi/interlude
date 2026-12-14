package com.farisalhi.interlude

import androidx.compose.foundation.layout.imeAnimationTarget
import android.content.Context
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MotionScheme
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.IconButton
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.unit.sp
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.ripple
import androidx.compose.material3.toShape
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CheckableDropdownMenuItem
import androidx.compose.material3.DropdownMenuGroup
import androidx.compose.material3.DropdownMenuPopup
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.Shapes
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import java.util.UUID
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.first
import org.json.JSONArray
import org.json.JSONObject

internal data class WordList(
    val id: String,
    val name: String,
    val description: String,
    val words: List<String> = emptyList(),
    /** The page title's typeface (a PosterFonts voice); null picks one from the id. */
    val font: String? = null,
    /** A line set under the name in its own face, such as a book's author; optional. */
    val subtitle: String = "",
    /** Seed colour of the list's own Material theme (ListThemes); null is the app's. */
    val theme: Int? = null
)

/** The id the Saved words page is opened with; never a real list's id (those are UUIDs). */
internal const val SavedWordsListId = "saved-words"

// Every tile is the same height, so the grid reads as calm, even rows: room for a
// two-line name beside the badge, two lines of description and the menu button.
internal val ListTileHeight = 164.dp

/**
 * The Lists grid is one grouped block, like a segmented list: tiles sit 2dp apart
 * (the list gap) and only the block's own outside corners are fully round;
 * corners that face another tile take the list's tight inner radius. Shown as a
 * list, it is a single column of rows, the same rules giving a segmented list.
 */
internal val ListRowHeight = 72.dp
// The longest a closed sheet keeps its window for the keyboard to finish going down.
private const val KeyboardDropTimeoutMillis = 450L

/** Which of a tile's corners are on the outside of the grid (true = fully round). */
internal data class TileCorners(
    val topStart: Boolean = true,
    val topEnd: Boolean = true,
    val bottomEnd: Boolean = true,
    val bottomStart: Boolean = true
)

/**
 * A tile's corners in a grid of [count] tiles, [columns] wide: a corner is on the
 * outside only where no tile sits beyond it in either direction, so a short last
 * row still gets a round end.
 */
internal fun tileCorners(index: Int, count: Int, columns: Int): TileCorners {
    val column = index % columns
    val firstRow = index < columns
    val lastInRow = column == columns - 1 || index == count - 1
    val nothingBelow = index + columns >= count
    return TileCorners(
        topStart = firstRow && column == 0,
        topEnd = firstRow && lastInRow,
        bottomEnd = nothingBelow && lastInRow,
        bottomStart = nothingBelow && column == 0
    )
}
private val BadgeSize = 40.dp

/** One of the Expressive shapes in a tonal container: a collection's identity. */
private class BadgeStyle(
    val shape: androidx.graphics.shapes.RoundedPolygon,
    val container: Color,
    val content: Color
)

/**
 * A list's badge, picked from its id so it keeps the same shape and colour across
 * launches and edits.
 */
/** The shapes list badges are picked from (Saved words has its own). */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
private val ListBadgeShapes = listOf(
    MaterialShapes.Cookie9Sided,
    MaterialShapes.Clover4Leaf,
    MaterialShapes.Sunny,
    MaterialShapes.SoftBurst,
    MaterialShapes.Cookie6Sided,
    MaterialShapes.Gem
)

private fun badgeSeed(id: String): Int = id.hashCode().let { if (it == Int.MIN_VALUE) 0 else kotlin.math.abs(it) }

/**
 * A list's badge shape, the one its tile shows: picked from its id so it
 * stays the same across launches and edits.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
internal fun listBadgeShape(id: String): androidx.graphics.shapes.RoundedPolygon =
    if (id == SavedWordsListId) MaterialShapes.Cookie12Sided
    else ListBadgeShapes[badgeSeed(id) % ListBadgeShapes.size]

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun badgeStyleFor(id: String): BadgeStyle {
    val colors = MaterialTheme.colorScheme
    // Tertiary is kept for the Saved words badge alone, so it stands out first.
    val tones = listOf(
        colors.primaryContainer to colors.onPrimaryContainer,
        colors.secondaryContainer to colors.onSecondaryContainer
    )
    val shapes = ListBadgeShapes
    val seed = badgeSeed(id)
    // Picked from three slots, as before tertiary was reserved, so lists that
    // never had it keep their colour; only those that had it move, to one of
    // the other two.
    val slot = (seed / shapes.size) % 3
    val (container, content) = tones[if (slot < 2) slot else (seed / (shapes.size * 3)) % 2]
    return BadgeStyle(listBadgeShape(id), container, content)
}

@Composable
internal fun WordListTile(
    list: WordList,
    onClick: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
    corners: TileCorners = TileCorners(),
    asRow: Boolean = false
) {
    var showMenu by rememberSaveable(list.id) { mutableStateOf(false) }
    val touch = rememberTouchAnchor()
    Box(modifier.trackTouch(touch)) {
      // The tile wears the list's own theme, like its page.
      ListTheme(list.theme) {
        CollectionTile(
            corners = corners,
            asRow = asRow,
            titleVoice = remember(list.id, list.font) { PosterFonts.forList(list.font, list.id) },
            title = list.name,
            subtitle = list.subtitle,
            description = list.description,
            count = list.words.size,
            badge = badgeStyleFor(list.id),
            onClick = onClick,
            onLongClick = { showMenu = true },
            bottomEnd = {
                IconButton(onClick = { showMenu = true }) {
                    Icon(Icons.Rounded.MoreVert, contentDescription = "More options for ${list.name}")
                }
            }
        )
      }
        WordListDropdownMenu(expanded = showMenu, onDismiss = { showMenu = false }, at = touch) {
            DropdownMenuItem(
                text = { Text("Edit list") },
                shape = MenuDefaults.itemShape(index = 0, count = 2).shape,
                leadingIcon = { Icon(Icons.Rounded.Edit, contentDescription = null) },
                onClick = {
                    showMenu = false
                    onEdit()
                }
            )
            DropdownMenuItem(
                text = { Text("Delete list") },
                shape = MenuDefaults.itemShape(index = 1, count = 2).shape,
                leadingIcon = { Icon(Icons.Rounded.Delete, contentDescription = null) },
                onClick = {
                    showMenu = false
                    onDelete()
                }
            )
        }
    }
}

/** Saved words, pinned first in the grid and opened like any other list. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun SavedWordsTile(
    count: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    corners: TileCorners = TileCorners(),
    asRow: Boolean = false
) {
    val colors = MaterialTheme.colorScheme
    CollectionTile(
        corners = corners,
        asRow = asRow,
        titleVoice = PosterFonts.savedWords,
        title = "Saved words",
        description = "Words you've bookmarked",
        count = count,
        badge = BadgeStyle(listBadgeShape(SavedWordsListId), colors.tertiaryContainer, colors.onTertiaryContainer),
        onClick = onClick,
        onLongClick = null,
        modifier = modifier,
        bottomEnd = {
            // Sits where a list's menu button does; Saved can't be edited or deleted.
            Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                Icon(
                    Icons.Rounded.Bookmark,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    )
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun CollectionTile(
    title: String,
    description: String,
    subtitle: String = "",
    count: Int,
    badge: BadgeStyle,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)?,
    bottomEnd: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    corners: TileCorners = TileCorners(),
    /** Shown as a list row: badge at the start, the menu at the end. */
    asRow: Boolean = false,
    /** The collection's own title face (its page's poster font); null uses the theme's. */
    titleVoice: PosterFonts.Voice? = null
) {
    // The warm-up has usually built the face already; if not, it is built off the
    // main thread (a font file parse per voice) and the title switches to it.
    val titleFamily by androidx.compose.runtime.produceState(
        initialValue = titleVoice?.let { PosterFonts.ready(it)?.first() },
        titleVoice
    ) {
        // Runs again when the voice changes (a new font picked in the editor), so
        // always switch to it: the state still holds the previous voice's face.
        value = titleVoice?.let { voice ->
            PosterFonts.ready(voice)?.first()
                ?: kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
                    PosterFonts.load(voice)?.first()
                }
        }
    }
    val titleStyle = MaterialTheme.typography.titleMediumEmphasized.let { style ->
        // The face file carries its own weight and slant.
        if (titleFamily == null) style
        else style.copy(fontFamily = titleFamily, fontWeight = FontWeight.Normal, fontSize = 18.sp)
    }
    // The subtitle in the title's face, smaller and quieter.
    val subtitleStyle = titleStyle.copy(fontSize = 15.sp, lineHeight = 20.sp)
    // Press feedback as in the app's segmented lists (below).
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val density = LocalDensity.current
    val restingCorner = with(density) {
        // The outer corner of the app's grouped lists (theme large), so a tile
        // reads as the same component as a list, just in another form.
        MaterialTheme.shapes.large.topStart.toPx(Size.Unspecified, density).toDp()
    }
    // Corners facing another tile use the list's inner radius.
    val innerCorner = with(density) {
        MaterialTheme.shapes.extraSmall.topStart.toPx(Size.Unspecified, density).toDp()
    }
    val press by androidx.compose.animation.core.animateFloatAsState(
        targetValue = if (pressed) 1f else 0f,
        animationSpec = MaterialTheme.motionScheme.fastSpatialSpec(),
        label = "Collection tile press"
    )
    // Pressed, like a segmented list item: inner corners open up to the outer
    // radius, and outer corners, already there, stay put.
    // Each corner eases to its new place when the layout switches between grid
    // and list (a tile's neighbours change).
    @Composable
    fun animatedCorner(outside: Boolean, label: String) = animateDpAsState(
        targetValue = if (outside) restingCorner else innerCorner,
        animationSpec = MaterialTheme.motionScheme.defaultSpatialSpec(),
        label = label
    ).value
    val topStart = animatedCorner(corners.topStart, "Tile top start")
    val topEnd = animatedCorner(corners.topEnd, "Tile top end")
    val bottomEnd = animatedCorner(corners.bottomEnd, "Tile bottom end")
    val bottomStart = animatedCorner(corners.bottomStart, "Tile bottom start")
    fun corner(resting: androidx.compose.ui.unit.Dp) = androidx.compose.ui.unit.lerp(resting, restingCorner, press)
    val shape = RoundedCornerShape(
        topStart = corner(topStart),
        topEnd = corner(topEnd),
        bottomEnd = corner(bottomEnd),
        bottomStart = corner(bottomStart)
    )
    val height by animateDpAsState(
        targetValue = if (asRow) ListRowHeight else ListTileHeight,
        animationSpec = MaterialTheme.motionScheme.defaultSpatialSpec(),
        label = "Collection tile height"
    )
    Card(
        modifier = modifier.fillMaxWidth().height(height).clip(shape)
            .combinedClickable(
                interactionSource = interactionSource,
                indication = ripple(),
                role = Role.Button,
                onClick = onClick,
                onLongClickLabel = onLongClick?.let { "Manage list" },
                onLongClick = onLongClick
            ),
        shape = shape,
        colors = CardDefaults.cardColors(containerColor = DictionarySurfaces.card)
    ) {
      androidx.compose.animation.Crossfade(
          targetState = asRow,
          animationSpec = MaterialTheme.motionScheme.fastEffectsSpec(),
          label = "Tile or row"
      ) { row ->
        if (row) {
            // A list row: badge, name over description, then the menu.
            Row(
                Modifier.fillMaxSize().padding(start = 16.dp, end = 4.dp, top = 12.dp, bottom = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                CountBadge(count, badge)
                Spacer(Modifier.width(16.dp))
                TitleFirst(
                    title, titleStyle,
                    description, MaterialTheme.typography.bodyMedium,
                    Modifier.weight(1f),
                    subtitle = subtitle, subtitleStyle = subtitleStyle
                )
                Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) { bottomEnd() }
            }
        } else {
        Column(Modifier.fillMaxSize().padding(16.dp)) {
            Row(Modifier.weight(1f), verticalAlignment = Alignment.Top) {
                TitleFirst(
                    title, titleStyle,
                    description, MaterialTheme.typography.bodyLarge,
                    Modifier.weight(1f).padding(top = 8.dp),
                    subtitle = subtitle, subtitleStyle = subtitleStyle
                )
                Spacer(Modifier.width(8.dp))
                CountBadge(count, badge)
            }
            // The button keeps its 48dp target but tucks into the tile's corner.
            Box(Modifier.fillMaxWidth().height(24.dp)) {
                Box(
                    Modifier.align(Alignment.CenterEnd).offset(x = 12.dp).requiredSize(48.dp),
                    contentAlignment = Alignment.Center
                ) { bottomEnd() }
            }
        }
        }
      }
    }
}

/**
 * A name, its subtitle and its description in whatever height there is, in that
 * order of priority: the name wraps onto as many lines as fit (an ellipsis only
 * once it runs out of room), the subtitle takes the lines left after it, and the
 * description gets what remains, or doesn't appear at all.
 */
@Composable
private fun TitleFirst(
    title: String,
    titleStyle: androidx.compose.ui.text.TextStyle,
    description: String,
    descriptionStyle: androidx.compose.ui.text.TextStyle,
    modifier: Modifier = Modifier,
    subtitle: String = "",
    subtitleStyle: androidx.compose.ui.text.TextStyle = titleStyle
) {
    val measurer = androidx.compose.ui.text.rememberTextMeasurer()
    androidx.compose.foundation.layout.BoxWithConstraints(modifier) {
        val width = constraints.maxWidth
        val height = constraints.maxHeight
        val (titleLines, subtitleLines, descriptionLines) = remember(
            title, subtitle, description, titleStyle, subtitleStyle, descriptionStyle, width, height
        ) {
            fun linesOf(text: String, style: androidx.compose.ui.text.TextStyle): Pair<Int, Float> {
                val layout = measurer.measure(text, style, constraints = androidx.compose.ui.unit.Constraints(maxWidth = width))
                return layout.lineCount to layout.size.height.toFloat() / layout.lineCount.coerceAtLeast(1)
            }
            val (titleCount, titleLineHeight) = linesOf(title, titleStyle)
            val fittingTitle = (height / titleLineHeight).toInt().coerceAtLeast(1)
            val shownTitle = minOf(titleCount, fittingTitle)
            var left = height - shownTitle * titleLineHeight
            val shownSubtitle = if (subtitle.isBlank()) 0 else {
                val (subtitleCount, subtitleLineHeight) = linesOf(subtitle, subtitleStyle)
                minOf(subtitleCount, (left / subtitleLineHeight).toInt()).also { left -= it * subtitleLineHeight }
            }
            val shownDescription = if (description.isBlank()) 0 else {
                val (descriptionCount, descriptionLineHeight) = linesOf(description, descriptionStyle)
                minOf(descriptionCount, (left / descriptionLineHeight).toInt())
            }
            Triple(shownTitle, shownSubtitle, shownDescription)
        }
        Column {
            Text(title, style = titleStyle, maxLines = titleLines, overflow = TextOverflow.Ellipsis)
            if (subtitleLines > 0) {
                Text(
                    subtitle,
                    style = subtitleStyle,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = subtitleLines,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (descriptionLines > 0) {
                Text(
                    description,
                    style = descriptionStyle,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = descriptionLines,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

/** The collection's word count, inside its shape. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun CountBadge(count: Int, badge: BadgeStyle) {
    val shape = badge.shape.toShape()
    Box(
        modifier = Modifier.size(BadgeSize).clip(shape).background(badge.container)
            .semantics { contentDescription = if (count == 1) "1 word" else "$count words" },
        contentAlignment = Alignment.Center
    ) {
        Text(
            if (count > 999) "999+" else count.toString(),
            style = if (count > 99) MaterialTheme.typography.labelMedium else MaterialTheme.typography.labelLarge,
            color = badge.content,
            modifier = Modifier.clearAndSetSemantics {}
        )
    }
}

/** No lists and nothing saved yet: an Expressive shape, what Lists is for, and a way in. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun ListsEmptyState(onCreateList: () -> Unit, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 48.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            Modifier.size(120.dp).clip(MaterialShapes.Cookie9Sided.toShape())
                .background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                Icons.Rounded.Bookmark,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.size(48.dp)
            )
        }
        Spacer(Modifier.height(24.dp))
        Text(
            "No lists yet",
            style = MaterialTheme.typography.titleLarge,
            modifier = Modifier.semantics { heading() }
        )
        Spacer(Modifier.height(8.dp))
        Text(
            "Bookmark words from their definitions, or make a list to group them.",
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(24.dp))
        Button(onClick = onCreateList) {
            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(ButtonDefaults.IconSize))
            Spacer(Modifier.width(ButtonDefaults.IconSpacing))
            Text("New list")
        }
    }
}

@Composable
internal fun WordListSectionHeading(title: String, count: Int) {
    Row(
        modifier = Modifier.fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 12.dp)
            .semantics { heading() },
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            title,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.primary
        )
        androidx.compose.foundation.layout.Spacer(Modifier.weight(1f))
        Text(
            count.toString(),
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
internal fun rememberWordCollections(): WordCollections {
    val context = LocalContext.current.applicationContext
    val collections = remember(context) { WordCollections(context) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { collections.reload() }
    return collections
}

internal class WordCollections(context: Context) {
    private val savedWordsStore = SavedWordsStore(context)
    private val wordListsStore = WordListsStore(context)

    var savedWords by mutableStateOf(savedWordsStore.load())
        private set
    var lists by mutableStateOf(wordListsStore.load())
        private set

    private val reviewStore = ReviewStore(context)

    /**
     * Today, as review counts it. Kept as state and moved on in [reload], so a page
     * left open overnight shows the new day's words once it's back on screen.
     */
    private var reviewDay by mutableStateOf(ReviewStore.today())

    /** Every word's review progress (Review.kt), including words since removed. */
    var reviewRecords by mutableStateOf(reviewStore.sync(collectedWords()))
        private set

    /** Every word in Saved words and the lists, Saved words first, without repeats. */
    private fun collectedWords(): List<String> =
        (savedWords + lists.flatMap { it.words }).distinct()

    /** Gives words new to the collections a review record, so they come due tomorrow. */
    private fun syncReview() {
        reviewRecords = reviewStore.sync(collectedWords())
    }

    /** The next review session's words: due today, most overdue first, at most a session's worth. */
    fun reviewSession(): List<String> =
        dueWords(collectedWords(), reviewRecords, reviewDay)

    /** How many words are due today in all, beyond the one session [reviewSession] gives. */
    fun reviewDueCount(): Int =
        dueWords(collectedWords(), reviewRecords, reviewDay, limit = Int.MAX_VALUE).size

    /** Records an answer on a review card: up a box for Knew it, back to the first for Not yet. */
    fun answerReview(word: String, knewIt: Boolean) {
        reviewRecords = reviewStore.answer(word, knewIt)
    }

    fun reload() {
        savedWords = savedWordsStore.load()
        lists = wordListsStore.load()
        reviewDay = ReviewStore.today()
        syncReview()
    }

    fun setSaved(word: String, saved: Boolean) {
        savedWords = savedWordsStore.setSaved(word, saved)
        if (saved) syncReview()
    }

    fun setMembership(listId: String, word: String, included: Boolean) {
        lists = wordListsStore.setMembership(listId, word, included)
        if (included) syncReview()
    }

    /** Puts [word] back at [index] of a list (or Saved words), as Undo after removing it. */
    fun restoreWord(listId: String, word: String, index: Int) {
        if (listId == SavedWordsListId) savedWords = savedWordsStore.restore(word, index)
        else lists = wordListsStore.restore(listId, word, index)
        syncReview()
    }

    fun createList(name: String, subtitle: String, description: String, font: String?, theme: Int?, firstWord: String? = null) {
        lists = wordListsStore.create(name, subtitle, description, font, theme, firstWord)
        if (firstWord != null) syncReview()
    }

    fun editList(listId: String, name: String, subtitle: String, description: String, font: String?, theme: Int?) {
        lists = wordListsStore.edit(listId, name, subtitle, description, font, theme)
    }

    fun deleteList(listId: String) {
        lists = wordListsStore.delete(listId)
    }

    /** Merges a backup in (Backup.kt): adds what's missing, removes and reorders nothing. */
    fun importBackup(backup: BackupContents): ImportSummary {
        val before = savedWords.size
        savedWords = savedWordsStore.addAll(backup.savedWords)
        val (merged, newLists, updatedLists) = wordListsStore.merge(backup.lists)
        lists = merged
        // Before syncing, so the imported words keep their progress rather than
        // being entered as new.
        val (_, reviewProgress) = reviewStore.merge(backup.review)
        syncReview()
        return ImportSummary(
            newLists = newLists, updatedLists = updatedLists,
            newSavedWords = savedWords.size - before, reviewProgress = reviewProgress
        )
    }
}

private class SavedWordsStore(context: Context) {
    private val preferences = context.getSharedPreferences("saved_words", Context.MODE_PRIVATE)

    fun load(): List<String> {
        val words = JSONArray(preferences.getString("words", "[]") ?: "[]")
        return List(words.length()) { words.getString(it) }
    }

    fun setSaved(word: String, saved: Boolean): List<String> {
        val words = load()
        if (saved == (word in words)) return words
        val updated = if (saved) listOf(word) + words else words - word
        preferences.edit().putString("words", JSONArray(updated).toString()).apply()
        return updated
    }

    fun restore(word: String, index: Int): List<String> {
        val words = load()
        if (word in words) return words
        val updated = words.toMutableList().apply { add(index.coerceIn(0, size), word) }
        preferences.edit().putString("words", JSONArray(updated).toString()).apply()
        return updated
    }

    /** Adds the words not saved yet, after the ones that are. */
    fun addAll(newWords: List<String>): List<String> {
        val words = load()
        val added = newWords.filter { it !in words }.distinct()
        if (added.isEmpty()) return words
        val updated = words + added
        preferences.edit().putString("words", JSONArray(updated).toString()).apply()
        return updated
    }
}

/** The theme seeds the saved lists use, for building their colour schemes ahead of time. */
internal fun savedListThemeSeeds(context: Context): List<Int> =
    WordListsStore(context).load().mapNotNull { it.theme }.distinct()

private class WordListsStore(context: Context) {
    private val preferences = context.getSharedPreferences("word_lists", Context.MODE_PRIVATE)

    fun load(): List<WordList> {
        val lists = JSONArray(preferences.getString("lists", "[]") ?: "[]")
        return List(lists.length()) { index ->
            val list = lists.getJSONObject(index)
            val words = list.optJSONArray("words") ?: JSONArray()
            WordList(
                list.getString("id"), list.getString("name"), list.getString("description"),
                List(words.length()) { words.getString(it) },
                font = list.optString("font").takeIf { it.isNotEmpty() },
                subtitle = list.optString("subtitle"),
                theme = if (list.has("theme")) list.getInt("theme") else null
            )
        }
    }

    fun create(name: String, subtitle: String, description: String, font: String?, theme: Int?, firstWord: String? = null): List<WordList> {
        val newList = WordList(UUID.randomUUID().toString(), name, description, listOfNotNull(firstWord), font, subtitle, theme)
        return save(listOf(newList) + load())
    }

    fun edit(listId: String, name: String, subtitle: String, description: String, font: String?, theme: Int?): List<WordList> =
        updateList(listId) { it.copy(name = name, subtitle = subtitle, description = description, font = font, theme = theme) }

    fun delete(listId: String): List<WordList> {
        val lists = load()
        val updated = lists.filterNot { it.id == listId }
        return if (updated == lists) lists else save(updated)
    }

    fun setMembership(listId: String, word: String, included: Boolean): List<WordList> =
        updateList(listId) { list ->
            if (included == (word in list.words)) list
            else list.copy(words = if (included) listOf(word) + list.words else list.words - word)
        }

    fun restore(listId: String, word: String, index: Int): List<WordList> =
        updateList(listId) { list ->
            if (word in list.words) list
            else list.copy(words = list.words.toMutableList().apply { add(index.coerceIn(0, size), word) })
        }

    /**
     * Imported lists join the existing list with the same id, or the same name and
     * subtitle (a book read again, a backup imported twice), gaining the words it
     * lacks; the rest are added after the existing lists. Returns the lists, how many
     * were added, and how many gained words.
     */
    fun merge(imported: List<WordList>): Triple<List<WordList>, Int, Int> {
        val lists = load().toMutableList()
        var added = 0
        var updated = 0
        for (incoming in imported) {
            val index = lists.indexOfFirst { it.id == incoming.id && incoming.id.isNotEmpty() }
                .takeIf { it >= 0 }
                ?: lists.indexOfFirst {
                    it.name.equals(incoming.name, ignoreCase = true) && it.subtitle.equals(incoming.subtitle, ignoreCase = true)
                }
            if (index >= 0) {
                val existing = lists[index]
                val newWords = incoming.words.filter { it !in existing.words }
                if (newWords.isNotEmpty()) {
                    lists[index] = existing.copy(words = existing.words + newWords)
                    updated++
                }
            } else {
                val idTaken = incoming.id.isEmpty() || incoming.id == SavedWordsListId || lists.any { it.id == incoming.id }
                lists += incoming.copy(id = if (idTaken) UUID.randomUUID().toString() else incoming.id)
                added++
            }
        }
        val result = if (added == 0 && updated == 0) lists else save(lists)
        return Triple(result, added, updated)
    }

    private fun updateList(listId: String, update: (WordList) -> WordList): List<WordList> {
        val lists = load()
        val updated = lists.map { list -> if (list.id == listId) update(list) else list }
        return if (updated == lists) lists else save(updated)
    }

    private fun save(updated: List<WordList>): List<WordList> {
        val json = JSONArray()
        for (list in updated) {
            json.put(JSONObject().put("id", list.id).put("name", list.name)
                .put("description", list.description).put("words", JSONArray(list.words))
                .apply {
                    list.font?.let { put("font", it) }
                    if (list.subtitle.isNotEmpty()) put("subtitle", list.subtitle)
                    list.theme?.let { put("theme", it) }
                })
        }
        preferences.edit().putString("lists", json.toString()).apply()
        return updated
    }
}

@OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun BookmarkListMenu(
    word: String,
    collections: WordCollections,
    modifier: Modifier = Modifier
) {
    val isSaved = word in collections.savedWords
    val haptics = rememberAppHaptics()
    // Saving morphs the button from a circle into the Saved words badge's
    // scalloped cookie, filled, with a quick spin and pop; unsaving melts back.
    val morph = remember { androidx.graphics.shapes.Morph(MaterialShapes.Circle, MaterialShapes.Cookie12Sided) }
    val fill by androidx.compose.animation.core.animateFloatAsState(
        if (isSaved) 1f else 0f,
        androidx.compose.animation.core.spring(dampingRatio = 0.8f, stiffness = 380f),
        label = "Bookmark fill"
    )
    val spin = remember { androidx.compose.animation.core.Animatable(0f) }
    val pop = remember { androidx.compose.animation.core.Animatable(1f) }
    var firstValue by remember { mutableStateOf(true) }
    LaunchedEffect(isSaved) {
        // A word that was already saved shows its badge without the flourish.
        if (firstValue) {
            firstValue = false
            return@LaunchedEffect
        }
        if (isSaved) {
            launch {
                pop.snapTo(0.78f)
                pop.animateTo(1f, androidx.compose.animation.core.spring(dampingRatio = 0.4f, stiffness = 500f))
            }
            spin.snapTo(0f)
            spin.animateTo(1f, androidx.compose.animation.core.spring(dampingRatio = 0.75f, stiffness = 160f))
        }
    }
    val savedContainer = MaterialTheme.colorScheme.primaryContainer
    val savedContent = MaterialTheme.colorScheme.onPrimaryContainer
    val idleContent = MaterialTheme.colorScheme.onSurfaceVariant
    WordListMenu(word, collections, modifier) { openMenu ->
        Box(
            modifier = Modifier.minimumInteractiveComponentSize().size(40.dp)
                .graphicsLayer {
                    rotationZ = spin.value * 120f
                    scaleX = pop.value
                    scaleY = pop.value
                }
                .clip(com.farisalhi.interlude.MorphFabShape(morph, fill))
                .background(savedContainer.copy(alpha = savedContainer.alpha * fill.coerceIn(0f, 1f)))
                .combinedClickable(
                    role = Role.Button,
                    onLongClickLabel = "Choose lists",
                    onLongClick = openMenu,
                    onClick = {
                        haptics(if (isSaved) Haptic.Unsave else Haptic.Save)
                        collections.setSaved(word, !isSaved)
                    }
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                if (isSaved || collections.lists.any { word in it.words }) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
                contentDescription = if (isSaved) "Remove bookmark" else "Save word",
                tint = androidx.compose.ui.graphics.lerp(idleContent, savedContent, fill.coerceIn(0f, 1f)),
                // The glyph stays upright while its badge spins.
                modifier = Modifier.graphicsLayer { rotationZ = -spin.value * 120f }
            )
        }
    }
}

@Composable
internal fun WordListMenu(
    word: String,
    collections: WordCollections,
    modifier: Modifier = Modifier,
    // False where the menu opens over a search field: a focusable popup takes
    // focus from the field, and the keyboard sliding away under it relays out
    // (and re-blurs) the whole search page every frame.
    takesFocus: Boolean = true,
    anchor: @Composable (openMenu: () -> Unit) -> Unit
) {
    var showMenu by rememberSaveable(word) { mutableStateOf(false) }
    var showCreateList by rememberSaveable(word) { mutableStateOf(false) }
    val haptics = rememberAppHaptics()
    val touch = rememberTouchAnchor()
    Box(modifier.trackTouch(touch)) {
        anchor { showMenu = true }
        WordListDropdownMenu(expanded = showMenu, onDismiss = { showMenu = false }, at = touch, takesFocus = takesFocus) {
            val lists = collections.lists
            MenuDefaults.DropdownMenuGroupLabel(Modifier.semantics { heading() }) {
                Text("Save to lists")
            }
            CheckableDropdownMenuItem(
                checked = word in collections.savedWords,
                onCheckedChange = {
                    haptics(if (it) Haptic.Save else Haptic.Unsave)
                    collections.setSaved(word, it)
                },
                text = { Text("Saved words") },
                shapes = MenuDefaults.itemShape(index = 0, count = lists.size + 1),
                leadingIcon = { Icon(Icons.Rounded.BookmarkBorder, contentDescription = null) },
                checkedLeadingIcon = { Icon(Icons.Rounded.Check, contentDescription = null) }
            )
            lists.forEachIndexed { index, list ->
                CheckableDropdownMenuItem(
                    checked = word in list.words,
                    onCheckedChange = {
                        haptics(if (it) Haptic.Save else Haptic.Unsave)
                        collections.setMembership(list.id, word, it)
                    },
                    text = { Text(list.name) },
                    shapes = MenuDefaults.itemShape(index = index + 1, count = lists.size + 1),
                    leadingIcon = { Icon(Icons.Rounded.Folder, contentDescription = null) },
                    checkedLeadingIcon = { Icon(Icons.Rounded.Check, contentDescription = null) }
                )
            }
            HorizontalDivider(Modifier.padding(MenuDefaults.HorizontalDividerPadding))
            DropdownMenuItem(
                text = { Text("Create list") },
                shape = MenuDefaults.standaloneItemShape,
                leadingIcon = { Icon(Icons.Rounded.Add, contentDescription = null) },
                onClick = {
                    showMenu = false
                    showCreateList = true
                }
            )
        }
    }
    if (showCreateList) {
        WordListEditorSheet(onDismiss = { showCreateList = false }) { name, subtitle, description, font, theme ->
            collections.createList(name, subtitle, description, font, theme, firstWord = word)
        }
    }
}

/**
 * Where the finger last went down on a menu's anchor, so the menu can open in
 * line with it (a long press on a row, a tap on its ⋮) instead of at the
 * anchor's start edge.
 */
internal class TouchAnchor {
    var touch by mutableStateOf(androidx.compose.ui.geometry.Offset.Zero)
}

@Composable
internal fun rememberTouchAnchor(): TouchAnchor = remember { TouchAnchor() }

/** Records touches on this element for [anchor]; never consumes them. */
internal fun Modifier.trackTouch(anchor: TouchAnchor): Modifier =
    pointerInput(anchor) {
            awaitEachGesture {
                val down = awaitFirstDown(
                    requireUnconsumed = false,
                    pass = androidx.compose.ui.input.pointer.PointerEventPass.Initial
                )
                anchor.touch = down.position
            }
        }

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun WordListDropdownMenu(
    expanded: Boolean,
    onDismiss: () -> Unit,
    at: TouchAnchor? = null,
    takesFocus: Boolean = true,
    content: @Composable ColumnScope.() -> Unit
) {
    if (!takesFocus) {
        // A popup without focus never sees Back, so the page closes it instead.
        androidx.activity.compose.BackHandler(enabled = expanded) { onDismiss() }
        // With the keyboard up, the keyboard takes Back first to hide itself;
        // the menu goes with it, so one Back still closes the menu.
        @OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
        val keyboardUp = androidx.compose.foundation.layout.WindowInsets.imeAnimationTarget
            .getBottom(LocalDensity.current) > 0
        var keyboardWasUp by remember { mutableStateOf(keyboardUp) }
        LaunchedEffect(keyboardUp) {
            if (expanded && keyboardWasUp && !keyboardUp) onDismiss()
            keyboardWasUp = keyboardUp
        }
    }
    // Stays on the anchor's bottom edge (or its top, when there's no room below),
    // but slides along it to the finger. The position provider keeps it on
    // screen, so near a side it takes the closest spot that fits.
    val density = LocalDensity.current
    val offset = at?.let {
        with(density) { androidx.compose.ui.unit.DpOffset(it.touch.x.toDp(), 0.dp) }
    } ?: androidx.compose.ui.unit.DpOffset.Zero
    val positionProvider = MenuDefaults.rememberDropdownMenuPopupPositionProvider(
        androidx.compose.material3.MenuAnchorPosition.Below,
        offset
    )
    // Use stock menu corners instead of the app's enlarged large-shape token.
    MaterialTheme(shapes = remember { Shapes() }) {
        DropdownMenuPopup(
            expanded = expanded,
            onDismissRequest = onDismiss,
            popupPositionProvider = positionProvider,
            properties = androidx.compose.ui.window.PopupProperties(focusable = takesFocus)
        ) {
            DropdownMenuGroup(
                shapes = MenuDefaults.groupShapes(),
                modifier = Modifier.verticalScroll(rememberScrollState()),
                content = content
            )
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
/** Edits [list] from its own page: a pencil that opens the list editor sheet. */
@Composable
internal fun EditListButton(list: WordList, collections: WordCollections, modifier: Modifier = Modifier) {
    val haptics = rememberAppHaptics()
    var editing by rememberSaveable(list.id) { mutableStateOf(false) }
    IconButton(
        onClick = {
            haptics(Haptic.Tick)
            editing = true
        },
        modifier = modifier
    ) {
        Icon(Icons.Rounded.Edit, contentDescription = "Edit list")
    }
    if (editing) {
        WordListEditorSheet(list = list, onDismiss = { editing = false }) { name, subtitle, description, font, theme ->
            collections.editList(list.id, name, subtitle, description, font, theme)
        }
    }
}

@Composable
internal fun DeleteWordListDialog(list: WordList, onDismiss: () -> Unit, onDelete: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Delete list?") },
        text = { Text("“${list.name}” will be permanently removed.") },
        dismissButton = { TextButton(onClick = onDismiss, shapes = ButtonDefaults.shapes()) { Text("Cancel") } },
        confirmButton = { TextButton(onClick = onDelete, shapes = ButtonDefaults.shapes()) { Text("Delete") } }
    )
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun WordListEditorSheet(
    onDismiss: () -> Unit,
    list: WordList? = null,
    onSave: (name: String, subtitle: String, description: String, font: String?, theme: Int?) -> Unit
) {
    var theme by rememberSaveable(list?.id) { mutableStateOf(list?.theme) }
    var name by rememberSaveable(list?.id) { mutableStateOf(list?.name.orEmpty()) }
    var subtitle by rememberSaveable(list?.id) { mutableStateOf(list?.subtitle.orEmpty()) }
    var description by rememberSaveable(list?.id) { mutableStateOf(list?.description.orEmpty()) }
    // An existing list keeps the face it shows now; a new one starts on a random one.
    var font by rememberSaveable(list?.id) {
        mutableStateOf(
            if (list != null) PosterFonts.forList(list.font, list.id)?.name
            else PosterFonts.available.randomOrNull()?.name
        )
    }
    var closing by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    // The sheet's own window (it, not the page behind, has the keyboard), asked
    // directly whether the keyboard is showing.
    var sheetView by remember { mutableStateOf<android.view.View?>(null) }
    fun keyboardUp(): Boolean = sheetView?.let { view ->
        androidx.core.view.ViewCompat.getRootWindowInsets(view)
            ?.isVisible(androidx.core.view.WindowInsetsCompat.Type.ime())
    } == true
    // The sheet's focus manager, set from inside it: the one out here belongs to
    // the page behind and can't reach the sheet's fields or keyboard.
    var sheetFocus by remember { mutableStateOf<androidx.compose.ui.focus.FocusManager?>(null) }
    // While closing, the sheet's bottom spacing is frozen at what it was (the
    // keyboard's height, if it was up), so the keyboard dropping doesn't make the
    // sheet re-lay itself out mid-slide: it just slides away as the keyboard goes.
    var frozenBottom by remember { mutableStateOf<Int?>(null) }
    // The sheet's bottom spacing as it last laid out (set from inside it).
    var liveBottom by remember { androidx.compose.runtime.mutableIntStateOf(0) }
    fun freezeSpacing() {
        if (frozenBottom == null) frozenBottom = liveBottom
    }
    // One stable insets function for the sheet, reading the frozen value: handing
    // the sheet a different function when closing rebuilt it mid-animation.
    val sheetInsets: @Composable () -> androidx.compose.foundation.layout.WindowInsets = remember {
        {
            val live = androidx.compose.material3.BottomSheetDefaults.modalWindowInsets
            val frozen = frozenBottom
            if (frozen == null) {
                liveBottom = live.getBottom(LocalDensity.current)
                live
            } else {
                androidx.compose.foundation.layout.WindowInsets(bottom = frozen)
            }
        }
    }
    fun dropKeyboard() {
        freezeSpacing()
        sheetFocus?.clearFocus(force = true)
        sheetView?.let { view ->
            view.context.getSystemService(android.view.inputmethod.InputMethodManager::class.java)
                ?.hideSoftInputFromWindow(view.windowToken, 0)
        }
    }

    // Closing with the keyboard up: the keyboard and the sheet go down together,
    // and the sheet's window (which owns the keyboard) stays until the keyboard
    // has finished, so it never lingers on its own or makes the sheet jump.
    lateinit var sheetState: androidx.compose.material3.SheetState
    suspend fun finish() {
        kotlinx.coroutines.withTimeoutOrNull(KeyboardDropTimeoutMillis) {
            while (keyboardUp()) kotlinx.coroutines.delay(16)
        }
        onDismiss()
    }
    fun close() {
        if (closing) return
        closing = true
        // From a button (Cancel, Save): like a swipe, the sheet and the keyboard go
        // down together, the sheet's spacing frozen so it doesn't jump.
        dropKeyboard()
        scope.launch {
            sheetState.hide()
            finish()
        }
    }
    // A tap outside or a swipe down: the keyboard starts down as the sheet does.
    // The check must be one stable function: the sheet's state is remembered
    // against it, and a new one each redraw would rebuild the sheet.
    val currentDrop = androidx.compose.runtime.rememberUpdatedState(::dropKeyboard)
    val confirm = remember {
        { target: SheetValue ->
            if (target == SheetValue.Hidden) currentDrop.value()
            true
        }
    }
    sheetState = rememberBottomSheetState(
        initialValue = SheetValue.Hidden,
        enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded),
        confirmValueChange = confirm
    )
    val canSave = name.isNotBlank() && !closing

    fun save() {
        if (!canSave) return
        onSave(name.trim(), subtitle.trim(), description.trim(), font, theme)
        close()
    }

    // The sheet grows with the keyboard as a field takes focus. The Expressive
    // scheme's bouncy spatial spring overshot that and set the whole sheet
    // wobbling; the standard scheme settles it without a bounce.
    MaterialTheme(
        colorScheme = MaterialTheme.colorScheme,
        motionScheme = MotionScheme.standard(),
        shapes = MaterialTheme.shapes,
        typography = MaterialTheme.typography
    ) {
    ModalBottomSheet(
        contentWindowInsets = sheetInsets,
        onDismissRequest = {
            closing = true
            dropKeyboard()
            scope.launch { finish() }
        },
        sheetState = sheetState
    ) {
        val view = androidx.compose.ui.platform.LocalView.current
        val focus = androidx.compose.ui.platform.LocalFocusManager.current
        androidx.compose.runtime.SideEffect {
            sheetView = view
            sheetFocus = focus
        }
        // Scrolls when the keyboard leaves too little room, instead of squeezing
        // the theme and font rows.
        Column(
            modifier = Modifier.fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(start = 24.dp, end = 24.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text(
                if (list == null) "Create list" else "Edit list",
                style = MaterialTheme.typography.headlineSmall,
                modifier = Modifier.semantics { heading() }
            )
            // One grouped set, shaped like the app's segmented lists.
            Column(verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap)) {
                ListField(
                    value = name,
                    onValueChange = { name = it },
                    label = "Name",
                    shape = ListItemDefaults.segmentedShapes(index = 0, count = 3).shape,
                    singleLine = true,
                    imeAction = ImeAction.Next
                )
                // Set under the name in its face: an author, a course, a source.
                ListField(
                    value = subtitle,
                    onValueChange = { subtitle = it },
                    label = "Subtitle (optional)",
                    shape = ListItemDefaults.segmentedShapes(index = 1, count = 3).shape,
                    singleLine = true,
                    imeAction = ImeAction.Next,
                    capitalization = KeyboardCapitalization.Words
                )
                ListField(
                    value = description,
                    onValueChange = { description = it },
                    label = "Description (optional)",
                    shape = ListItemDefaults.segmentedShapes(index = 2, count = 3).shape,
                    singleLine = false,
                    imeAction = ImeAction.Done,
                    onDone = { save() }
                )
            }
            ListThemePicker(selected = theme, onSelect = { theme = it })
            if (PosterFonts.available.isNotEmpty()) {
                ListFontPicker(
                    selected = font,
                    sample = name.trim().ifEmpty { "Aa" },
                    onSelect = { font = it }
                )
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)) {
                TextButton(enabled = !closing, onClick = { close() }, shapes = ButtonDefaults.shapes()) {
                    Text("Cancel")
                }
                Button(enabled = canSave, onClick = { save() }, shapes = ButtonDefaults.shapes()) {
                    Text(if (list == null) "Create" else "Save")
                }
            }
        }
    }
    }
}

/**
 * The title face for a list: a scrolling row of tiles, each showing the list's
 * name (or "Aa") set in one face, the chosen one outlined in primary.
 */
@Composable
private fun ListFontPicker(selected: String?, sample: String, onSelect: (String) -> Unit) {
    val haptics = rememberAppHaptics()
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            "Title font",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 4.dp)
        )
        androidx.compose.foundation.lazy.LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(PosterFonts.available.size) { index ->
                val voice = PosterFonts.available[index]
                val family = remember(voice) { (PosterFonts.ready(voice) ?: PosterFonts.load(voice))?.first() }
                val isSelected = voice.name == selected
                val shape = MaterialTheme.shapes.large
                Box(
                    Modifier.size(width = 112.dp, height = 72.dp)
                        .clip(shape)
                        .background(
                            if (isSelected) MaterialTheme.colorScheme.secondaryContainer
                            else MaterialTheme.colorScheme.surfaceContainerHigh
                        )
                        .then(
                            if (isSelected) Modifier.border(2.dp, MaterialTheme.colorScheme.primary, shape)
                            else Modifier
                        )
                        .clickable {
                            haptics(Haptic.Tick)
                            onSelect(voice.name)
                        }
                        .semantics { this.selected = isSelected }
                        .padding(horizontal = 12.dp),
                    contentAlignment = Alignment.CenterStart
                ) {
                    Text(
                        sample,
                        fontFamily = family,
                        fontSize = 26.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        color = if (isSelected) MaterialTheme.colorScheme.onSecondaryContainer
                            else MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }
    }
}

/** A filled field in the editor's grouped pair: tonal, no underline, a step deeper while focused. */
@Composable
private fun ListField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    shape: androidx.compose.ui.graphics.Shape,
    singleLine: Boolean,
    imeAction: ImeAction,
    modifier: Modifier = Modifier,
    capitalization: KeyboardCapitalization = KeyboardCapitalization.Sentences,
    onDone: () -> Unit = {}
) {
    TextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        textStyle = MaterialTheme.typography.bodyLarge,
        singleLine = singleLine,
        minLines = if (singleLine) 1 else 2,
        maxLines = if (singleLine) 1 else 4,
        shape = shape,
        keyboardOptions = KeyboardOptions(
            capitalization = capitalization,
            imeAction = imeAction
        ),
        keyboardActions = KeyboardActions(onDone = { onDone() }),
        colors = TextFieldDefaults.colors(
            focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            focusedIndicatorColor = Color.Transparent,
            unfocusedIndicatorColor = Color.Transparent
        ),
        modifier = modifier.fillMaxWidth()
    )
}
