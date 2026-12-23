package com.farisalhi.interlude

import kotlinx.coroutines.launch
import kotlin.math.abs
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.runtime.setValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.getValue
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.animate
import androidx.compose.runtime.mutableFloatStateOf
import kotlinx.coroutines.Job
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
import androidx.compose.foundation.background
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
/**
 * M3's standard snackbar, with the larger rounded corners of the app's other floating
 * surfaces. Swiped either way, it goes at once instead of waiting out its time; that
 * only puts the message away, and never undoes what it's about. (Screen readers get
 * a dismiss action from SnackbarHost.)
 */
@Composable
internal fun RoundedSnackbar(data: androidx.compose.material3.SnackbarData) {
    val haptics = rememberAppHaptics()
    // Moved straight from the drag, not through a coroutine: letting go is judged by
    // where the snackbar is, so it can't be lagging behind the finger.
    var offset by remember(data) { mutableFloatStateOf(0f) }
    var settling by remember(data) { mutableStateOf<Job?>(null) }
    val scope = rememberCoroutineScope()
    var width by remember { mutableIntStateOf(1) }
    var dismissed by remember(data) { mutableStateOf(false) }
    val flingVelocity = with(LocalDensity.current) { SnackbarFlingVelocity.toPx() }
    androidx.compose.material3.Snackbar(
        snackbarData = data,
        modifier = Modifier
            .onSizeChanged { width = it.width.coerceAtLeast(1) }
            .draggable(
                orientation = Orientation.Horizontal,
                enabled = !dismissed,
                state = rememberDraggableState { delta -> offset += delta },
                onDragStarted = { settling?.cancel() },
                onDragStopped = { velocity ->
                    val far = abs(offset) > width * SnackbarDismissFraction
                    // A flick counts only the way it's already going, so flicking back keeps it.
                    val flung = abs(velocity) > flingVelocity && velocity * offset > 0f
                    val keptByFlick = abs(velocity) > flingVelocity && velocity * offset < 0f
                    if ((far || flung) && !keptByFlick) {
                        dismissed = true
                        haptics(Haptic.LowTick)
                        val end = if (offset > 0f) width.toFloat() else -width.toFloat()
                        settling = scope.launch {
                            animate(offset, end, velocity, tween(150)) { value, _ -> offset = value }
                            data.dismiss()
                        }
                    } else {
                        settling = scope.launch {
                            animate(offset, 0f, velocity, spring(dampingRatio = 0.8f, stiffness = 500f)) { value, _ -> offset = value }
                        }
                    }
                }
            )
            .graphicsLayer {
                translationX = offset
                alpha = 1f - (abs(offset) / width).coerceIn(0f, 1f)
                // Fades the shadow along with it, rather than clipping it off.
                compositingStrategy = CompositingStrategy.ModulateAlpha
            }
            .padding(12.dp),
        shape = MaterialTheme.shapes.large
    )
}

/** How much of its width a snackbar is pulled before letting go dismisses it. */
private const val SnackbarDismissFraction = 0.3f
private val SnackbarFlingVelocity = 600.dp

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

// The one "blur and fade as content passes under a bar" treatment, used by
// every bar that content scrolls beneath: the status bar on Home and Lists,
// the status bar and docked search bar on Search, and the app bar on
// definitions and word lists, and the buttons along the bottom of Review. Content stays sharp until it reaches a bar's
// inner edge, then blurs and is tinted toward the page colour as it slides
// beneath, easing up to full strength over UnderBarRamp (or the whole bar, if
// the bar is shorter than that). Change it here and it changes everywhere.
internal val UnderBarRamp = 64.dp // how quickly blur and tint build.

private val UnderBarMaxBlur = 16.dp // how strong the blur gets.

private const val UnderBarMaxTint = 0.85f // how strong the tint gets.

private val UnderBarRampSteps = listOf(0f, 0.25f, 0.5f, 0.75f, 1f)

/** Smoothstep falloff across the ramp: 1 at the screen edge's end, 0 at the bar's inner edge. */
private fun underBarStrength(t: Float) = 1f - t * t * (3f - 2f * t)

/**
 * Strength (0..1) through a bar [extent] deep, as (distance from the screen
 * edge, strength) pairs: full from the screen edge to where the ramp starts,
 * then easing to nothing at the bar's inner edge.
 */
private fun underBarProfile(extent: Float, ramp: Float): List<Pair<Float, Float>> {
    val rampStart = (extent - ramp).coerceAtLeast(0f)
    val steps = UnderBarRampSteps.map { t -> rampStart + (extent - rampStart) * t to underBarStrength(t) }
    return if (rampStart > 0f) listOf(0f to 1f) + steps else steps
}

/**
 * Blurs content as it passes under bars reaching [top] down from this
 * element's top edge and [bottom] up from its bottom edge (zero for no bar).
 * Read at draw time, so they can follow a collapsing app bar or the keyboard.
 */
internal fun Modifier.underBarBlur(
    top: () -> Dp = { 0.dp },
    bottom: () -> Dp = { 0.dp }
): Modifier = blur {
    // Worked out in dp (the scope's size is a DpSize), as plain numbers.
    val height = this.size.height.value
    val topExtent = top().value.coerceIn(0f, height)
    val bottomExtent = bottom().value.coerceIn(0f, height - topExtent)
    if (height <= 0f || (topExtent <= 0f && bottomExtent <= 0f)) {
        blurRadiusSpec = BlurRadiusSpec.uniform(0.dp)
        return@blur
    }
    fun stop(y: Float, strength: Float) =
        BlurStop(fraction = (y / height).coerceIn(0f, 1f), radius = UnderBarMaxBlur * strength)
    val topStops = if (topExtent > 0f) {
        underBarProfile(topExtent, UnderBarRamp.value).map { (d, k) -> stop(d, k) }
    } else emptyList()
    val bottomStops = if (bottomExtent > 0f) {
        underBarProfile(bottomExtent, UnderBarRamp.value).reversed().map { (d, k) -> stop(height - d, k) }
    } else emptyList()
    blurRadiusSpec = BlurRadiusSpec.linearGradient(
        start = DpOffset.Zero,
        end = DpOffset(0.dp, height.dp),
        stops = topStops + bottomStops
    )
}

/** Which screen edge a bar sits against. */
internal enum class BarEdge { Top, Bottom }

/**
 * The tint behind a bar, matching [underBarBlur]'s ramp. This element spans the
 * bar, from the screen edge (including any system bar or keyboard inset) to
 * its inner edge, and is drawn behind the bar's own content.
 */
internal fun Modifier.underBarTint(color: Color, edge: BarEdge): Modifier = drawBehind {
    val extent = size.height
    val profile = underBarProfile(extent, UnderBarRamp.toPx())
    val stops = profile.map { (d, k) -> (d / extent).coerceIn(0f, 1f) to color.copy(alpha = UnderBarMaxTint * k) }
    drawRect(
        brush = when (edge) {
            BarEdge.Top -> Brush.verticalGradient(*stops.toTypedArray(), startY = 0f, endY = extent)
            BarEdge.Bottom -> Brush.verticalGradient(*stops.toTypedArray(), startY = extent, endY = 0f)
        }
    )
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

/** Home's and Lists' headline face: heavy, leaning sans (PosterFonts.headline). */
@Composable
private fun pageHeadlineStyle(): androidx.compose.ui.text.TextStyle {
    val base = MaterialTheme.typography.displayLarge
    val family = remember { PosterFonts.headline }
    return base.copy(
        fontFamily = family ?: base.fontFamily,
        fontWeight = if (family == null) FontWeight.Bold else FontWeight.Normal,
        fontStyle = if (family == null) FontStyle.Italic else FontStyle.Normal,
        letterSpacing = (-0.03).em
    )
}

/**
 * Home's and Lists' headline: big, sized so "Dictionary" fills the width, and
 * both tabs share that size. It sits under the page's [PageTopBar] and
 * collapses into it as it scrolls away ([gone]: 0 on screen, 1 scrolled away).
 */
@Composable
internal fun PageHeadline(text: String, gone: () -> Float, modifier: Modifier = Modifier) {
    val style = pageHeadlineStyle()
    val family = remember { PosterFonts.headline }
    val measurer = rememberTextMeasurer()
    androidx.compose.foundation.layout.BoxWithConstraints(modifier.fillMaxWidth().padding(horizontal = 8.dp)) {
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
            modifier = Modifier.padding(bottom = 8.dp).semantics { heading() }.graphicsLayer {
                // Leaves like a word page's poster: shrinking toward its
                // bottom-left corner and fading out as it scrolls under the bar.
                val progress = gone()
                val scale = 1f - 0.3f * progress
                scaleX = scale
                scaleY = scale
                transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0f, 1f)
                alpha = 1f - progress * progress
            }
        )
    }
}

/** How far a page's top bar reaches below the status bar. */
internal val PageTopBarHeight = TopAppBarDefaults.TopAppBarExpandedHeight

/** Where Home's and Lists' headline starts below the status bar: just under the top bar. */
internal val PageHeadlineTop = PageTopBarHeight + 8.dp

/**
 * A collapsed title's visibility, from how far the big title has scrolled away
 * (0 on screen, 1 gone): it fades in over the last part of the way. Shared by
 * Home, Lists, word pages and word lists.
 */
internal fun collapsedTitleAlpha(titleGone: Float) = ((titleGone - 0.55f) / 0.35f).coerceIn(0f, 1f)

/**
 * Home's and Lists' top app bar, pinned over the page like a word page's: the
 * page's actions, and [title] in the bar's plain title face, which rises and fades in as
 * the big headline scrolls away ([collapsedTitleAlpha]: 0 while it is on
 * screen, 1 once it has gone). Content blurs and fades beneath it.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun PageTopBar(
    title: String,
    collapsedTitleAlpha: () -> Float,
    modifier: Modifier = Modifier,
    actions: @Composable () -> Unit = {}
) {
    val pageColor = DictionarySurfaces.page
    val contentInset = contentHorizontalInset()
    val blurSupported = android.os.Build.VERSION.SDK_INT >= 33
    Box(
        modifier.fillMaxWidth().then(
            if (blurSupported) Modifier.underBarTint(pageColor, BarEdge.Top) else Modifier.background(pageColor)
        )
    ) {
        TopAppBar(
            title = {
                Text(
                    title,
                    // Collapses to the plain title face, like a word page's bar.
                    style = MaterialTheme.typography.titleLargeEmphasized,
                    maxLines = 1,
                    // Lined up with the headline below.
                    modifier = Modifier.padding(start = contentInset + 8.dp - 16.dp).graphicsLayer {
                        val visible = collapsedTitleAlpha()
                        alpha = visible
                        // Rises into place as the headline leaves.
                        translationY = (1f - visible) * 8.dp.toPx()
                    }
                )
            },
            actions = { Row(Modifier.padding(end = contentInset + 4.dp - 4.dp)) { actions() } },
            colors = TopAppBarDefaults.topAppBarColors(
                containerColor = Color.Transparent,
                scrolledContainerColor = Color.Transparent
            )
        )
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
    // The height of a bar floating over the bottom of the page, above the
    // navigation bar (Review's buttons): content blurs beneath it, as under the
    // app bar, and the end of the page scrolls clear of it.
    bottomBar: Dp = 0.dp,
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
                Box(if (progressiveBlurSupported) Modifier.underBarTint(pageColor, BarEdge.Top) else Modifier) {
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
                Modifier.underBarBlur(
                    top = { padding.calculateTopPadding() },
                    bottom = { if (bottomBar > 0.dp) padding.calculateBottomPadding() + bottomBar else 0.dp }
                )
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
                    bottom = 8.dp + padding.calculateBottomPadding() + bottomBar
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
