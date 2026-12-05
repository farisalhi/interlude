package com.farisalhi.interlude

import android.content.Context
import android.content.Intent
import android.database.sqlite.SQLiteDatabase
import android.os.Bundle
import android.os.SystemClock
import android.graphics.Typeface
import androidx.activity.ComponentActivity
import androidx.activity.enableEdgeToEdge
import androidx.activity.compose.PredictiveBackHandler
import androidx.activity.BackEventCompat
import androidx.activity.compose.setContent
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.tween
import androidx.compose.ui.geometry.Offset
import kotlin.math.roundToInt
import androidx.compose.ui.layout.layout
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import kotlinx.coroutines.flow.first
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.updateTransition
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imeAnimationTarget
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridItemSpan
import androidx.compose.foundation.lazy.staggeredgrid.items
import androidx.compose.foundation.lazy.staggeredgrid.itemsIndexed
import androidx.compose.foundation.lazy.staggeredgrid.rememberLazyStaggeredGridState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.automirrored.rounded.ViewList
import androidx.compose.material.icons.rounded.HelpOutline
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material3.HorizontalFloatingToolbar
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.FloatingToolbarDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.toPath
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.LargeFlexibleTopAppBar
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.Typography
import androidx.compose.material3.Shapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.ListItemShapes
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.produceState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.graphics.shadow.Shadow
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.blur.BlurRadiusSpec
import androidx.compose.ui.graphics.blur.BlurStop
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.geometry.center
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.text.drawText
import androidx.compose.ui.semantics.heading
import androidx.compose.foundation.combinedClickable
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.em
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withLink
import androidx.compose.material3.lightColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.foundation.isSystemInDarkTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import kotlinx.coroutines.launch
import androidx.graphics.shapes.Morph
import kotlin.math.abs
import kotlin.math.hypot
import java.io.File
import org.json.JSONArray
import java.io.FileOutputStream

/*
 * The thesaurus: similar and opposite words for a search, grouped by meaning,
 * with tappable chips that hop from word to word (Back retraces the hops).
 *
 * It used to be a second tab on the search page (Dictionary | Thesaurus). The
 * tab is switched off for now, since the app is a dictionary first; its wiring
 * in SearchScreen (MainActivity.kt) is commented out under "Thesaurus tab", and
 * everything it needs lives here, ready to switch back on.
 */

internal val SearchModeToggleHeight = 40.dp

/** Where a thesaurus hop came from, so Back can return there. */
internal data class ThesaurusHop(val query: String, val scrollIndex: Int, val scrollOffset: Int)

// M3 shared axis X: 90ms out, then 210ms in over 30dp, emphasized decelerate.
internal const val ThesaurusHopOutMillis = 90
internal const val ThesaurusHopInMillis = 210
internal val ThesaurusHopDistance = 30.dp
internal val ThesaurusHopInEasing = CubicBezierEasing(0.05f, 0.7f, 0.1f, 1f)

internal enum class SearchMode(val label: String) { Dictionary("Dictionary"), Thesaurus("Thesaurus") }

/**
 * Dictionary | Thesaurus, an M3 Expressive connected button group sitting under
 * the search field as part of the search header. The selected side uses the tab
 * bar's selected colours so the two read as the same kind of control.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun SearchModeToggle(mode: SearchMode, onSelect: (SearchMode) -> Unit, modifier: Modifier = Modifier) {
    val tones = rememberToolbarTones()
    val haptics = rememberAppHaptics()
    Row(
        modifier.fillMaxWidth().selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(androidx.compose.material3.ButtonGroupDefaults.ConnectedSpaceBetween)
    ) {
        SearchMode.entries.forEachIndexed { index, option ->
            ToggleButton(
                checked = mode == option,
                onCheckedChange = {
                    if (mode != option) haptics(Haptic.Tick)
                    onSelect(option)
                },
                modifier = Modifier.weight(1f).height(SearchModeToggleHeight)
                    .semantics { role = androidx.compose.ui.semantics.Role.Tab },
                shapes = if (index == 0) {
                    androidx.compose.material3.ButtonGroupDefaults.connectedLeadingButtonShapes()
                } else {
                    androidx.compose.material3.ButtonGroupDefaults.connectedTrailingButtonShapes()
                },
                // The tab bar's full set of tones, so light theme keeps the same
                // clear step between the selected side and the other.
                colors = ToggleButtonDefaults.colors(
                    containerColor = tones.container,
                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    checkedContainerColor = tones.selected,
                    checkedContentColor = tones.onSelected
                )
            ) {
                Text(option.label, style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

/** One meaning of a word with its similar and opposite words. */
internal data class ThesaurusSense(val part: String, val gloss: String, val synonyms: List<String>, val antonyms: List<String>)

internal data class ThesaurusEntry(val entry: Entry, val senses: List<ThesaurusSense>, val exact: Boolean) {
    val preview: String get() = senses.flatMap { it.synonyms }.distinct().joinToString(", ")
}

internal data class ThesaurusResultsState(val query: String, val entries: List<ThesaurusEntry>)

/**
 * Thesaurus results for a search: the exact match (shown in full, even if it has
 * no related words, so the user learns that) and the other matching words that
 * have any similar or opposite words.
 */
internal fun thesaurusEntries(query: String, entries: List<Entry>): List<ThesaurusEntry> {
    val wanted = query.trim()
    return entries.mapIndexedNotNull { index, entry ->
        val exact = index == 0 && entry.word.equals(wanted, ignoreCase = true)
        val senses = entry.thesaurusSenses()
        if (exact || senses.isNotEmpty()) ThesaurusEntry(entry, senses, exact) else null
    }
}

internal fun Entry.thesaurusSenses(): List<ThesaurusSense> {
    if (sections.isBlank()) return emptyList()
    val data = JSONArray(sections)
    return buildList {
        for (index in 0 until data.length()) {
            val section = data.getJSONObject(index)
            val definitions = section.getJSONArray("definitions")
            val synonyms = section.wordLists("synonyms")
            val antonyms = section.wordLists("antonyms")
            for (sense in 0 until definitions.length()) {
                val similar = synonyms.getOrNull(sense).orEmpty()
                val opposite = antonyms.getOrNull(sense).orEmpty()
                if (similar.isEmpty() && opposite.isEmpty()) continue
                add(ThesaurusSense(section.getString("part"), definitions.getString(sense), similar, opposite))
            }
        }
    }
}

/** The searched word in full: each meaning that has related words, with its chips. */
@Composable
internal fun ThesaurusCard(
    result: ThesaurusEntry,
    index: Int,
    count: Int,
    onOpenDefinition: () -> Unit,
    onWordTap: (String) -> Unit
) {
    SegmentedListItem(
        onClick = onOpenDefinition,
        shapes = ListItemDefaults.segmentedShapes(index = index, count = count),
        content = {
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Text(result.entry.word, style = MaterialTheme.typography.titleLargeEmphasized)
                if (result.senses.isEmpty()) {
                    Text(
                        "No similar or opposite words",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                var lastPart: String? = null
                result.senses.forEach { sense ->
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        // Label the part of speech where it changes, as the definition page does.
                        if (sense.part != lastPart) {
                            Text(
                                partOfSpeechLabel(sense.part),
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        Text(
                            sense.gloss,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (sense.synonyms.isNotEmpty()) RelatedWords("Synonyms", sense.synonyms, onWordTap)
                        if (sense.antonyms.isNotEmpty()) RelatedWords("Antonyms", sense.antonyms, onWordTap)
                    }
                    lastPart = sense.part
                }
            }
        },
        trailingContent = {
            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = "Open definition")
        },
        modifier = Modifier.fillMaxWidth(),
        colors = ListItemDefaults.segmentedColors(containerColor = DictionarySurfaces.card)
    )
}

/** Another matching word: its similar words at a glance; tapping looks it up. */
@Composable
internal fun ThesaurusRow(result: ThesaurusEntry, index: Int, count: Int, onClick: () -> Unit) {
    SegmentedListItem(
        onClick = onClick,
        shapes = ListItemDefaults.segmentedShapes(index = index, count = count),
        content = { Text(result.entry.word, style = MaterialTheme.typography.titleMedium) },
        supportingContent = {
            Text(
                result.preview.ifEmpty { "Antonyms: " + result.senses.flatMap { it.antonyms }.distinct().joinToString(", ") },
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        },
        modifier = Modifier.fillMaxWidth(),
        colors = ListItemDefaults.segmentedColors(containerColor = DictionarySurfaces.card)
    )
}
