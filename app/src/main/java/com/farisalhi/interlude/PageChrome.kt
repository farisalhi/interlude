package com.farisalhi.interlude

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.layout.layout
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.toPath
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LargeFlexibleTopAppBar
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.dropShadow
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.blur.BlurRadiusSpec
import androidx.compose.ui.graphics.blur.BlurStop
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.geometry.center
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.em
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.graphics.shapes.Morph

/**
 * The floating controls' shadow (FAB and toolbar): a wide, soft key shadow set
 * well below the control, so it reads as lifted off the page, over a faint
 * ambient one. Lighter in its tight layer than M3 level 3, whose 30% ambient
 * made the controls look pressed onto the page.
 */
internal fun Modifier.floatingControlShadow(shape: Shape, alpha: () -> Float = { 1f }): Modifier =
    dropShadow(shape) {
        radius = 16.dp.toPx()
        offset = Offset(0f, 8.dp.toPx())
        color = Color.Black.copy(alpha = 0.18f)
        this.alpha = alpha()
    }.dropShadow(shape) {
        radius = 4.dp.toPx()
        offset = Offset(0f, 2.dp.toPx())
        color = Color.Black.copy(alpha = 0.12f)
        this.alpha = alpha()
    }

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
internal class MorphFabShape(private val morph: Morph, private val progress: Float) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: androidx.compose.ui.unit.Density): Outline {
        val path = morph.toPath(progress = progress.coerceIn(0f, 1f), path = Path())
        path.transform(Matrix().apply { scale(size.width, size.height) })
        path.translate(size.center - path.getBounds().center)
        return Outline.Generic(path)
    }
}

// The floating controls: an 80dp (M3 medium) FAB, easy to hit, beside the 64dp
// toolbar (48dp tabs), the two centred on one line.
internal val FloatingControlHeight = 80.dp

internal val ToolbarButtonHeight = 48.dp

internal val FabIconSize = 32.dp

internal val FabAddIconSize = 36.dp

internal class ToolbarTones(val container: Color, val selected: Color, val onSelected: Color)

/**
 * Dark theme: a raised neutral toolbar with a light primary pill. Light theme: a
 * near-white toolbar lifted off the grey page, with a muted secondaryContainer
 * pill a step darker than it (Pixel's selected-indicator colour), rather than a
 * heavy dark primary one.
 */
/** M3's standard snackbar, with the larger rounded corners of the app's other floating surfaces. */
@Composable
internal fun RoundedSnackbar(data: androidx.compose.material3.SnackbarData) {
    androidx.compose.material3.Snackbar(
        snackbarData = data,
        modifier = Modifier.padding(12.dp),
        shape = MaterialTheme.shapes.large
    )
}

@Composable
internal fun rememberToolbarTones(): ToolbarTones {
    val colors = MaterialTheme.colorScheme
    return if (isSystemInDarkTheme()) {
        ToolbarTones(colors.surfaceContainerHighest, colors.primary, colors.onPrimary)
    } else {
        ToolbarTones(DictionarySurfaces.card, colors.secondaryContainer, colors.onSecondaryContainer)
    }
}

// Content stops widening past this on tablets, unfolded foldables and landscape,
// so lines stay a readable length (about 75 characters of body text) and list rows
// don't stretch; the page around it keeps its own colour. The same cap as Material's
// bottom sheets. In a split (Adaptive.kt) each pane is narrower than this anyway.
private val ContentMaxWidth = 640.dp

/** Side inset for page content: 16dp, or wider to centre a ContentMaxWidth column. */
@Composable
internal fun contentHorizontalInset(): Dp {
    val width = androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp.dp
    return maxOf(16.dp, (width - ContentMaxWidth) / 2)
}

// Every header's progressive blur and scrim: Home, Lists, search, definitions
// and word lists. Content stays sharp until it reaches the header's bottom edge,
// then blurs as it slides beneath, easing up to full strength 32dp in. Enough to
// read as frosted glass under the header without smearing anything that has
// not reached it yet.
private val HeaderBlurRamp = 64.dp // how quickly the blur builds.

private val HeaderBlurMaxRadius = 16.dp // how strong it gets.

private const val HeaderScrimMaxAlpha = 0.85f // how strong the tint gets.

private val HeaderRampSteps = listOf(0f, 0.25f, 0.5f, 0.75f, 1f)

/** Smoothstep falloff across the ramp: 1 at its top, 0 at the header's edge. */
private fun headerRampStrength(t: Float) = 1f - t * t * (3f - 2f * t)

/** Where the ramp begins, as a fraction of the distance down to the header's edge. */
private fun headerRampStart(edge: Float, ramp: Float) =
    if (edge <= 0f) 0f else ((edge - ramp) / edge).coerceIn(0f, 1f)

/** Blurs content beneath a header whose bottom edge is [headerBottom] from the top. */
internal fun Modifier.progressiveHeaderBlur(headerBottom: () -> Dp): Modifier = blur {
    val edge = headerBottom()
    if (edge <= 0.dp) {
        blurRadiusSpec = BlurRadiusSpec.uniform(0.dp)
        return@blur
    }
    val rampStart = headerRampStart(edge.value, HeaderBlurRamp.value)
    val ramp = HeaderRampSteps.map { t ->
        BlurStop(fraction = rampStart + (1f - rampStart) * t, radius = HeaderBlurMaxRadius * headerRampStrength(t))
    }
    blurRadiusSpec = BlurRadiusSpec.linearGradient(
        start = DpOffset.Zero,
        end = DpOffset(0.dp, edge),
        stops = if (rampStart > 0f) listOf(BlurStop(fraction = 0f, radius = HeaderBlurMaxRadius)) + ramp else ramp
    )
}

/**
 * [progressiveHeaderBlur] flipped for a bar docked at the bottom: content blurs
 * as it slides beneath a footer whose top edge is [footerHeight] above the
 * bottom of this element, which is [height] tall.
 */
internal fun Modifier.progressiveFooterBlur(height: () -> Dp, footerHeight: () -> Dp): Modifier = blur {
    val edge = footerHeight()
    val total = height()
    if (edge <= 0.dp || total <= 0.dp) {
        blurRadiusSpec = BlurRadiusSpec.uniform(0.dp)
        return@blur
    }
    val rampStart = headerRampStart(edge.value, HeaderBlurRamp.value)
    val ramp = HeaderRampSteps.map { t ->
        BlurStop(fraction = rampStart + (1f - rampStart) * t, radius = HeaderBlurMaxRadius * headerRampStrength(t))
    }
    blurRadiusSpec = BlurRadiusSpec.linearGradient(
        start = DpOffset(0.dp, total),
        end = DpOffset(0.dp, total - edge),
        stops = if (rampStart > 0f) listOf(BlurStop(fraction = 0f, radius = HeaderBlurMaxRadius)) + ramp else ramp
    )
}

/** [headerScrimBehind] flipped: strongest at this element's bottom, fading out at its top. */
internal fun Modifier.footerScrimBehind(color: Color): Modifier = drawBehind {
    val ramp = HeaderBlurRamp.toPx()
    val edge = size.height
    val rampStart = headerRampStart(edge, ramp)
    val stops = HeaderRampSteps.map { t ->
        (rampStart + (1f - rampStart) * t) to color.copy(alpha = HeaderScrimMaxAlpha * headerRampStrength(t))
    }
    val all = if (rampStart > 0f) listOf(0f to color.copy(alpha = HeaderScrimMaxAlpha)) + stops else stops
    drawRect(brush = Brush.verticalGradient(*all.toTypedArray(), startY = edge, endY = 0f))
}

/** The scrim over a header, following the blur's ramp down to its bottom edge. */
private fun headerScrim(color: Color, headerBottom: Float, ramp: Float): Brush {
    val rampStart = headerRampStart(headerBottom, ramp)
    val stops = HeaderRampSteps.map { t ->
        (rampStart + (1f - rampStart) * t) to color.copy(alpha = HeaderScrimMaxAlpha * headerRampStrength(t))
    }
    val all = if (rampStart > 0f) listOf(0f to color.copy(alpha = HeaderScrimMaxAlpha)) + stops else stops
    return Brush.verticalGradient(*all.toTypedArray(), endY = headerBottom)
}

/** Draws [headerScrim] over this element, which spans the whole header. */
internal fun Modifier.headerScrimBehind(color: Color): Modifier = drawBehind {
    drawRect(brush = headerScrim(color, size.height, HeaderBlurRamp.toPx()))
}

/**
 * A section's header under a page headline (Recent searches, Saved lists):
 * title in primary, an optional action at the end, one height whether or not
 * the action is there, so the content below starts at the same place on every
 * tab.
 */
@Composable
internal fun SectionHeader(
    title: String,
    verticalPadding: Dp = SectionHeaderPadding,
    action: @Composable () -> Unit = {}
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = verticalPadding)
            .heightIn(min = 48.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            title,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.semantics { heading() }
        )
        Spacer(Modifier.weight(1f))
        action()
    }
}

private val SectionHeaderPadding = 12.dp

internal val ListTileMinWidth = 144.dp

/**
 * Home's and Lists' headline: big, heavy, leaning sans (PosterFonts.headline),
 * sized so "Dictionary" fills the width, and both tabs share that size. Actions
 * sit on a row above it.
 */
@Composable
internal fun PageHeadline(text: String, actions: @Composable () -> Unit = {}) {
    val base = MaterialTheme.typography.displayLarge
    val family = remember { PosterFonts.headline }
    val style = base.copy(
        fontFamily = family ?: base.fontFamily,
        fontWeight = if (family == null) FontWeight.Bold else FontWeight.Normal,
        fontStyle = if (family == null) FontStyle.Italic else FontStyle.Normal,
        letterSpacing = (-0.03).em
    )
    val measurer = rememberTextMeasurer()
    Column(Modifier.fillMaxWidth().padding(horizontal = 8.dp)) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 48.dp),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically
        ) { actions() }
        androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxWidth()) {
            val maxWidthPx = constraints.maxWidth
            val size = remember(maxWidthPx, family) {
                val probe = measurer.measure(PageHeadlineReference, style.copy(fontSize = 100.sp), softWrap = false)
                    .size.width.coerceAtLeast(1)
                (100f * maxWidthPx / probe * PageHeadlineFill).coerceIn(36f, PageHeadlineMaxSp).sp
            }
            Text(
                text,
                style = style.copy(fontSize = size, lineHeight = size * 1.05f),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                modifier = Modifier.padding(bottom = 8.dp).semantics { heading() }
            )
        }
    }
}

private const val PageHeadlineReference = "Dictionary"

// "Dictionary" spans about three quarters of the width, not all of it.
private const val PageHeadlineFill = 0.74f

private const val PageHeadlineMaxSp = 76f

@Composable
private fun DictionaryPageTitle(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        fontFamily = MaterialTheme.typography.displaySmall.fontFamily,
        fontWeight = FontWeight.Medium,
        modifier = modifier
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun DictionaryDetailScaffold(
    title: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    actions: @Composable () -> Unit = {},
    contentTopPadding: Dp = 8.dp,
    listState: androidx.compose.foundation.lazy.LazyListState = rememberLazyListState(),
    // Poster pages put their own giant title in the list; the bar then stays
    // small and shows the title only once the poster has scrolled away.
    collapsedTitleAlpha: (() -> Float)? = null,
    // Words behind this page, nearest first, and where the trail began: a long
    // press on Back lists them to jump straight to one.
    history: List<String> = emptyList(),
    historyOrigin: String? = null,
    onJumpBack: (steps: Int) -> Unit = {},
    content: LazyListScope.() -> Unit
) {
    val scrollBehavior = if (collapsedTitleAlpha != null) {
        TopAppBarDefaults.pinnedScrollBehavior()
    } else {
        TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    }
    val contentInset = contentHorizontalInset()
    val progressiveBlurSupported = android.os.Build.VERSION.SDK_INT >= 33
    val pageColor = DictionarySurfaces.page
    val appBarColor = if (progressiveBlurSupported) Color.Transparent else pageColor
    val trailMenu = remember { TrailMenuState() }
    Box(Modifier.fillMaxSize()) {
        Scaffold(
            modifier = modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
            containerColor = pageColor,
            topBar = {
                Box(if (progressiveBlurSupported) Modifier.headerScrimBehind(pageColor) else Modifier) {
                    val navigationIcon = @Composable {
                        TrailBackButton(
                            onBack = onBack,
                            hasHistory = history.isNotEmpty(),
                            state = trailMenu,
                            onSelect = { index -> onJumpBack(index + 1) },
                            modifier = Modifier.padding(start = 16.dp)
                        )
                    }
                    val barColors = TopAppBarDefaults.topAppBarColors(
                        containerColor = appBarColor,
                        scrolledContainerColor = appBarColor
                    )
                    if (collapsedTitleAlpha != null) {
                        TopAppBar(
                            title = {
                                Text(
                                    title,
                                    style = MaterialTheme.typography.titleLargeEmphasized,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(start = 8.dp).graphicsLayer {
                                        val visible = collapsedTitleAlpha()
                                        alpha = visible
                                        // Rises into place as the poster leaves.
                                        translationY = (1f - visible) * 8.dp.toPx()
                                    }
                                )
                            },
                            navigationIcon = navigationIcon,
                            actions = { actions() },
                            scrollBehavior = scrollBehavior,
                            colors = barColors
                        )
                    } else {
                        LargeFlexibleTopAppBar(
                            title = { DictionaryPageTitle(title, Modifier.padding(start = 8.dp, bottom = 4.dp)) },
                            navigationIcon = navigationIcon,
                            actions = { actions() },
                            scrollBehavior = scrollBehavior,
                            colors = barColors
                        )
                    }
                }
            }
        ) { padding ->
            val headerOverlap = if (progressiveBlurSupported) {
                // Follow the measured app bar height, including wrapped titles and status bar insets.
                Modifier.progressiveHeaderBlur { padding.calculateTopPadding() }
            } else {
                Modifier.padding(top = padding.calculateTopPadding())
            }
            val edgeHaptics = rememberEdgeHaptics()
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize().then(edgeHaptics).then(headerOverlap).consumeWindowInsets(padding),
                contentPadding = PaddingValues(
                    start = contentInset,
                    end = contentInset,
                    top = contentTopPadding + if (progressiveBlurSupported) padding.calculateTopPadding() else 0.dp,
                    bottom = 8.dp + padding.calculateBottomPadding()
                ),
                verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap),
                content = content
            )
        }
        // Over everything, so the menu sits above the page and its header.
        TrailMenu(
            state = trailMenu,
            words = history,
            origin = historyOrigin,
            onSelect = { index -> onJumpBack(index + 1) }
        )
    }
}
