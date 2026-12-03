package com.farisalhi.interlude

import androidx.activity.BackEventCompat
import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imeAnimationTarget
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FloatingToolbarDefaults
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.center
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.blur.BlurRadiusSpec
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/*
 * A FAB that opens into a full-screen page and closes back into itself, the way
 * the Pixel launcher opens an app from its icon and returns it: the timed,
 * centre-cropped launch, the spring return with its landing dip, the page
 * behind receding and blurring, a tap mid-close reopening it, and Predictive
 * Back that shrinks the page toward the launcher's back-to-home window.
 *
 * To use it, for any FAB and any page:
 *
 *     val overlay = rememberFabOverlayState()
 *     Page(Modifier.fabOverlayBackdrop(overlay, pageColor)) // recedes and blurs
 *     Fab(Modifier.fabOverlayAnchor(overlay), onClick = { overlay.open() })
 *     FabOverlay(overlay, icon = Icons.Rounded.Search) { page ->
 *         MyPage(page.modifier, onBack = page.onBack)
 *     }
 */

/** One FAB's overlay: whether it's open, and the animation state shared with the page behind. */
@Stable
internal class FabOverlayState {
    /** True from the moment the FAB is tapped until the window has landed back in it. */
    var isShown by mutableStateOf(false)
        private set
    internal var origin by mutableStateOf<Rect?>(null)
    // True once the real FAB has been hidden and the morph stands in for it.
    internal var fabHandedOff by mutableStateOf(false)
    internal var anchorBounds: Rect? = null
    // How far the page has taken over (0 = FAB, 1 = full screen).
    internal val progress = mutableFloatStateOf(0f)
    // Launcher depth behind the window (0 = in front, 0.7 = an app open over it).
    // Launcher3 BaseDepthController blurs the surface behind an app by
    // min(3 × depth, 1) × max_depth_blur_radius.
    internal val backdropDepth = mutableFloatStateOf(0f)
    // Blur on the page behind during a Predictive Back drag, in dp.
    internal val backdropBlur = mutableFloatStateOf(0f)
    // Bumped when the FAB is tapped while the overlay is still closing, so it
    // reverses into an open instead of waiting to finish.
    internal var reopenRequests by mutableIntStateOf(0)

    /** Opens the overlay from its FAB, or turns a close in progress back around. */
    fun open() {
        if (isShown) {
            reopenRequests++
        } else {
            anchorBounds?.let { bounds ->
                origin = bounds
                isShown = true
            }
        }
    }

    internal fun dismissed() {
        isShown = false
        fabHandedOff = false
    }
}

@Composable
internal fun rememberFabOverlayState(): FabOverlayState = remember { FabOverlayState() }

/**
 * Marks the FAB the overlay opens from: records where it is, and hides it while
 * the morphing window stands in for it.
 */
internal fun Modifier.fabOverlayAnchor(state: FabOverlayState): Modifier =
    graphicsLayer { alpha = if (state.fabHandedOff) 0f else 1f }
        .onGloballyPositioned { state.anchorBounds = it.boundsInWindow() }

/**
 * For the page the overlay opens over: it sinks back as the window grows and
 * comes forward as it shrinks, blurring with depth (and with a back gesture),
 * like the home screen behind an opening app. At rest it is untouched.
 *
 * [background] is the page's own colour, painted full size behind it, so the
 * margin left as it shrinks is the page's colour rather than whatever is under
 * it (a themed list over the app's default page, say).
 */
internal fun Modifier.fabOverlayBackdrop(state: FabOverlayState, background: Color): Modifier =
    drawBehind { drawRect(background) }.graphicsLayer {
        val recede = BackdropRecedeScale * state.progress.floatValue.coerceIn(0f, 1f)
        scaleX = 1f - recede
        scaleY = 1f - recede
    }.then(if (android.os.Build.VERSION.SDK_INT >= 31) Modifier.blur {
        val depthBlur = (state.backdropDepth.floatValue * 3f).coerceIn(0f, 1f) * BackdropMaxDepthBlurPx / density
        // The back gesture's own blur takes over while it is stronger.
        blurRadiusSpec = BlurRadiusSpec.uniform(maxOf(state.backdropBlur.floatValue, depthBlur).dp)
    } else Modifier)

/** What the overlay hands its page. */
internal class FabOverlayPage(
    /** Places the page in the morphing window; apply it to the page's root. */
    val modifier: Modifier,
    /** How soft the page should be, 0 to 1 (it blurs as it shrinks into the FAB). */
    val contentBlur: () -> Float,
    /** Back from inside the page: puts the keyboard away first, then closes. */
    val onBack: () -> Unit,
    /** Closes the overlay back into its FAB. */
    val close: () -> Unit
)

/**
 * The overlay itself; draws nothing until [FabOverlayState.open]. [icon] and the
 * colours are the FAB's, drawn on the morphing window. [sourceGone] is true when
 * the page behind no longer shows the FAB (Home switched to Lists, say): a close
 * in progress then fades out instead of landing. [onDismissed] runs once the
 * window has landed (or faded) and the overlay is gone.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun FabOverlay(
    state: FabOverlayState,
    icon: ImageVector,
    sourceGone: Boolean = false,
    containerColor: Color = FloatingToolbarDefaults.vibrantFloatingToolbarColors().fabContainerColor,
    contentColor: Color = FloatingToolbarDefaults.vibrantFloatingToolbarColors().fabContentColor,
    iconSize: Dp = FabIconSize,
    onDismissed: () -> Unit = {},
    content: @Composable (FabOverlayPage) -> Unit
) {
    if (!state.isShown) return
    val origin = state.origin ?: return
    FabOverlayWindow(
        state, origin, icon, sourceGone, containerColor, contentColor, iconSize,
        onDismissed = {
            // The window has already played the landing bounce in the FAB's
            // exact shape and come to rest, so the swap back is invisible.
            state.dismissed()
            onDismissed()
        },
        content = content
    )
}

@Composable
private fun FabOverlayWindow(
    state: FabOverlayState,
    origin: Rect,
    icon: ImageVector,
    sourceGone: Boolean,
    containerColor: Color,
    contentColor: Color,
    iconSize: Dp,
    onDismissed: () -> Unit,
    content: @Composable (FabOverlayPage) -> Unit
) {
    val progress = state.progress
    val backdropDepth = state.backdropDepth
    val backdropBlur = state.backdropBlur
    // progress is how far the page has taken over (0 = FAB, 1 = full screen),
    // kept in the state so the page behind can recede with it. The window is an
    // OverlayWindow: it opens exactly like the launcher's app launch (a timed,
    // centre-cropped reveal; Launcher3 QuickstepTransitionManager) and closes like
    // its app-to-icon return (RectFSpringAnim springs).
    // Predictive Back, mirroring the launcher's back-to-home gesture
    // (Launcher3 LauncherBackAnimationController): the framework already
    // spring-smooths the gesture progress we receive; we apply the same
    // BACK_GESTURE curve, 0.85 scale, edge anchoring, Y follow, corner radius and
    // scrim, then hand off to the app-to-icon springs.
    // Kept separate from progress so cancelling leaves the reveal untouched.
    val backProgress = remember { Animatable(0f, visibilityThreshold = 0.001f) }
    var backSwipeEdge by remember { mutableStateOf(BackEventCompat.EDGE_LEFT) }
    var backTouchStartY by remember { mutableStateOf<Float?>(null) }
    var backTouchDeltaY by remember { mutableFloatStateOf(0f) }
    // System back scrim strength; fades out over 233ms once the gesture commits.
    val backScrim = remember { Animatable(0f) }
    // Post-commit "fling" scale (from the system's cross-activity animation): a
    // release shrinks the page further with the gesture's velocity and springs
    // back, the pop as it lets go.
    val backFlingScale = remember { Animatable(1f, visibilityThreshold = 0.0005f) }
    val maxScrimAlpha = if (isSystemInDarkTheme()) 0.8f else 0.2f
    val scope = rememberCoroutineScope()
    val keyboardController = LocalSoftwareKeyboardController.current
    val density = LocalDensity.current
    val view = LocalView.current
    val fallbackCornerRadius = remember(density) {
        val resourceId = android.content.res.Resources.getSystem().getIdentifier(
            "rounded_corner_radius", "dimen", "android"
        )
        if (resourceId != 0) android.content.res.Resources.getSystem().getDimension(resourceId) else 0f
    }
    val systemCornerRadii = remember(view, fallbackCornerRadius) {
        fun radius(position: Int): Float = if (android.os.Build.VERSION.SDK_INT >= 31) {
            view.rootWindowInsets?.getRoundedCorner(position)?.radius?.toFloat() ?: fallbackCornerRadius
        } else fallbackCornerRadius
        ScreenCornerRadii(
            topLeft = radius(android.view.RoundedCorner.POSITION_TOP_LEFT),
            topRight = radius(android.view.RoundedCorner.POSITION_TOP_RIGHT),
            bottomRight = radius(android.view.RoundedCorner.POSITION_BOTTOM_RIGHT),
            bottomLeft = radius(android.view.RoundedCorner.POSITION_BOTTOM_LEFT)
        )
    }
    // Where the keyboard is heading, not where its animation is: while it slides
    // away its insets are still non-zero, and judging by those made a quick
    // second Back get spent on "hide the keyboard" again instead of closing.
    @OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
    val imeVisible = WindowInsets.imeAnimationTarget.getBottom(LocalDensity.current) > 0
    // True once the real FAB has been hidden and the morph stands in for it.
    var fabHandedOff by remember { mutableStateOf(false) }
    var closing by remember { mutableStateOf(false) }
    var dismissed by remember { mutableStateOf(false) }
    var revealGeometry by remember(origin) { mutableStateOf<RevealGeometry?>(null) }
    val backGestureEndCornerRadius = with(density) { BackEndCornerRadius.toPx() }
    val landingDipGain = with(density) { LandingDipGain.toPx() }
    val launchCropSize = with(density) { LaunchCropSize.toPx() }
    // Shaped back-gesture progress, unwound as the window shrinks so the shape
    // still lands exactly on the FAB after a committed gesture.
    val gestureAmount = {
        BackGestureEasing.transform(backProgress.value.coerceIn(0f, 1f)) *
            progress.floatValue.coerceIn(0f, 1f)
    }
    val window = remember(revealGeometry) {
        revealGeometry?.let {
            OverlayWindow(
                geometry = it,
                launchCropSize = launchCropSize,
                gesture = gestureAmount,
                gestureEndCornerRadius = backGestureEndCornerRadius,
                landingDipGain = landingDipGain
            )
        }
    }

    var openJob by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    var closeJob by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    val appHaptics = rememberAppHaptics()

    LaunchedEffect(window) {
        val overlayWindow = window ?: return@LaunchedEffect
        // The launcher starts its launch animator one frame late; that frame
        // also draws the FAB-sized morph over the real button before handing off
        // its visibility, avoiding a one-frame hole.
        androidx.compose.runtime.withFrameNanos { }
        state.fabHandedOff = true
        fabHandedOff = true
        appHaptics(Haptic.Rise)
        openJob = launch { overlayWindow.open(overlayWindow.fabFrame(), iconAlpha = 1f, pageAlpha = 0f, reveal = 0f, progress, backdropDepth) }
    }

    fun closeOverlay() {
        if (closing) return
        val overlayWindow = window ?: return
        closing = true
        keyboardController?.hide()
        openJob?.cancel()
        openJob = null
        closeJob = scope.launch {
            // Wherever the open had got to becomes the far end of the close, so a
            // close mid-launch shrinks from what is on screen without a jump.
            // The thud lands with the button's little dip as it comes home.
            overlayWindow.close(progress, backdropDepth, onLand = { appHaptics(Haptic.Land) })
            if (!dismissed) {
                dismissed = true
                onDismissed()
            }
        }
    }

    // Tapping the FAB (or the shrinking window) while the overlay is closing turns the
    // close around: the launch animation restarts from wherever the window is.
    fun reopenOverlay() {
        val overlayWindow = window ?: return
        if (!closing || dismissed) return
        closeJob?.cancel()
        closeJob = null
        closing = false
        keyboardController?.show()
        // A committed back gesture left its shrink weighted by the window's size;
        // ease it out so it doesn't grow back with the page.
        scope.launch { backProgress.animateTo(0f, BackSettleSpring) }
        val from = overlayWindow.frame(includeGesture = false)
        val iconAlpha = overlayWindow.iconAlpha()
        val pageAlpha = overlayWindow.pageAlpha()
        val reveal = progress.floatValue
        appHaptics(Haptic.Rise)
        openJob = scope.launch { overlayWindow.open(from, iconAlpha, pageAlpha, reveal, progress, backdropDepth) }
    }

    LaunchedEffect(state.reopenRequests) { reopenOverlay() }

    // The page behind is live again as soon as the overlay starts closing, so the
    // user can carry on (switch tabs, say) without waiting. If that takes away the
    // FAB the window is flying back to (sourceGone), it fades out instead of landing.
    var abandoned by remember { mutableStateOf(false) }
    val abandonAlpha = remember { Animatable(1f) }
    LaunchedEffect(sourceGone, closing) {
        if (sourceGone && closing && !abandoned) {
            abandoned = true
            state.fabHandedOff = false
            // Finish here rather than wait for the springs, so the invisible
            // window can't keep catching touches; the page behind settles with the fade.
            closeJob?.cancel()
            closeJob = null
            val fromProgress = progress.floatValue
            val fromDepth = backdropDepth.floatValue
            abandonAlpha.animateTo(0f, tween(AbandonFadeMillis, easing = LinearEasing)) {
                progress.floatValue = fromProgress * value
                backdropDepth.floatValue = fromDepth * value
            }
            // A back gesture's blur fades over 233ms; don't leave a trace of it.
            backdropBlur.floatValue = 0f
            if (!dismissed) {
                dismissed = true
                onDismissed()
            }
        }
    }

    fun handleBack() {
        if (imeVisible) keyboardController?.hide() else closeOverlay()
    }

    PredictiveBackHandler(enabled = !closing) { events ->
        var lastShaped = 0f
        var lastTimeNanos = 0L
        var shapedVelocity = 0f
        try {
            events.collect { event ->
                if (backScrim.value != maxScrimAlpha) backScrim.snapTo(maxScrimAlpha)
                backSwipeEdge = event.swipeEdge
                val startY = backTouchStartY ?: event.touchY.also { backTouchStartY = it }
                backTouchDeltaY = event.touchY - startY
                backProgress.snapTo(event.progress)
                // Launcher back-to-home (Android 16 QPR2): Home behind the window is
                // blurred at 30dp as the drag starts, clearing to 10px as it grows.
                backdropBlur.floatValue = BackMaxBlur.value +
                    (BackMinBlurPx / density.density - BackMaxBlur.value) *
                    BackGestureEasing.transform(event.progress)
                // Track the velocity of the shaped progress, as the system does,
                // to size the release fling.
                val shaped = BackGestureEasing.transform(event.progress)
                val now = System.nanoTime()
                if (lastTimeNanos != 0L) {
                    val dt = (now - lastTimeNanos) / 1_000_000_000f
                    if (dt > 0f) shapedVelocity = 0.6f * shapedVelocity + 0.4f * (shaped - lastShaped) / dt
                }
                lastShaped = shaped
                lastTimeNanos = now
            }
            if (imeVisible) {
                keyboardController?.hide()
                scope.launch {
                    backProgress.animateTo(0f, BackSettleSpring)
                    backScrim.snapTo(0f)
                    backdropBlur.floatValue = 0f
                }
            } else {
                // The system sizes its fling from the gesture's velocity; this
                // exaggerates it (×3 rather than ×2) and always gives it a floor,
                // so even a slow, deliberate swipe gets a visible pop.
                val flingVelocity = (shapedVelocity * BackFlingScaleRange * 3f)
                    .coerceIn(BackMinFlingVelocity, 10f)
                scope.launch {
                    backFlingScale.snapTo(1f)
                    backFlingScale.animateTo(1f, BackFlingSpring, initialVelocity = -flingVelocity)
                }
                scope.launch {
                    // The blur clears with the scrim, as the launcher's does.
                    val releaseBlur = backdropBlur.floatValue
                    backScrim.animateTo(0f, tween(BackScrimFadeMillis, easing = LinearEasing)) {
                        backdropBlur.floatValue = releaseBlur * (value / maxScrimAlpha)
                    }
                    backdropBlur.floatValue = 0f
                }
                // Leave backProgress where the finger let go: its effect is weighted
                // by progress, so it unwinds exactly as the page lands in the FAB.
                closeOverlay()
            }
        } catch (cancelled: kotlin.coroutines.cancellation.CancellationException) {
            // The framework has already animated progress back to 0 by the time
            // it cancels; this only tidies any remainder.
            scope.launch {
                backProgress.animateTo(0f, BackSettleSpring)
                backScrim.snapTo(0f)
                backdropBlur.floatValue = 0f
            }
            throw cancelled
        } finally {
            backTouchStartY = null
        }
    }

    Box(
        Modifier.fillMaxSize().graphicsLayer { alpha = abandonAlpha.value }.onGloballyPositioned { coordinates ->
            if (revealGeometry == null) {
                val bounds = coordinates.boundsInWindow()
                revealGeometry = RevealGeometry(
                    fab = origin.translate(-bounds.left, -bounds.top),
                    screenWidth = coordinates.size.width.toFloat(),
                    screenHeight = coordinates.size.height.toFloat(),
                    screenCornerRadii = systemCornerRadii
                )
            }
        }
    ) {
        // Keep the full-screen touch barrier behind the clipped page so taps
        // outside the reveal cannot reach the page behind while it opens. Once
        // closing, touches outside the shrinking window go through, as on the launcher.
        if (!closing) {
            Box(
                Modifier.fillMaxSize().clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null
                ) { }
            )
        }
        val geometry = revealGeometry
        // System back scrim: drawn at full strength behind the shrinking page, as
        // the system does, so it only shows in the gaps; fades with the close.
        if (backScrim.value > 0f) {
            Box(Modifier.fillMaxSize().graphicsLayer {
                alpha = backScrim.value
            }.background(Color.Black))
        }
        // Predictive Back transform for everything that morphs. It is weighted by
        // progress, so after a committed gesture it unwinds as the page shrinks and
        // the shape still lands exactly on the FAB.
        Box(Modifier.fillMaxSize().graphicsLayer {
            val reveal = progress.floatValue.coerceIn(0f, 1f)
            val gesture = gestureAmount()
            // Keep the fling at full strength until the window is small, then let
            // it go so it can't pull the landing off the FAB.
            val fling = 1f - (1f - backFlingScale.value.coerceAtMost(1f)) * (reveal / 0.3f).coerceIn(0f, 1f)
            if (gesture > 0f || fling < 1f) {
                val margin = BackWindowMargin.toPx()
                // Scale about the centre to 0.85, like the launcher's back-to-home.
                val gestureScale = 1f - (1f - BackMaxScale) * gesture
                val scale = gestureScale * fling
                scaleX = scale
                scaleY = scale
                // The launcher pins the window to the side away from the swipe,
                // creeping in to a 10dp margin; with no edge it stays centred.
                val centredLeft = size.width * (1f - gestureScale) / 2f
                translationX = when (backSwipeEdge) {
                    BackEventCompat.EDGE_LEFT -> centredLeft - gesture * margin
                    BackEventCompat.EDGE_RIGHT -> gesture * margin - centredLeft
                    else -> 0f
                }
                // Follow the finger vertically with a decelerating curve, never
                // closer than 10dp to the screen's top or bottom.
                val halfHeight = size.height / 2f
                val yRatio = (kotlin.math.abs(backTouchDeltaY).coerceAtMost(halfHeight) / halfHeight)
                    .let { 1f - (1f - it) * (1f - it) }
                val currentHeight = size.height * gestureScale
                val maxYShift = ((size.height - currentHeight) / 2f - margin).coerceAtLeast(0f)
                translationY = maxYShift * yRatio * kotlin.math.sign(backTouchDeltaY)
            }
        }) {
        val windowShape = remember(window) { window?.let { OverlayWindowShape(it) } }
        val contentClipShape = remember(window) { window?.let { ContentClipShape(it) } }
        // Places a child exactly over the morphing window, so things that belong
        // to the FAB (its shadow, its tap target) travel and resize with it.
        val followWindow = Modifier.layout { measurable, constraints ->
            val visible = window?.frame()?.visible
            val width = (visible?.width ?: 0f).roundToInt().coerceAtLeast(0)
            val height = (visible?.height ?: 0f).roundToInt().coerceAtLeast(0)
            val placeable = measurable.measure(androidx.compose.ui.unit.Constraints.fixed(width, height))
            layout(constraints.maxWidth, constraints.maxHeight) {
                placeable.place((visible?.left ?: 0f).roundToInt(), (visible?.top ?: 0f).roundToInt())
            }
        }
        if (window != null) {
            // The FAB's own drop shadow, carried by the morph so it is there the
            // whole way in and out instead of popping back at the handoff. It
            // fades with the FAB as the page takes over.
            val shadowShape = remember(window) { WindowShadowShape(window) }
            // Until the handoff the real FAB is still drawing its own shadow;
            // drawing this one too would double it and darken the ground.
            Box(followWindow.floatingControlShadow(shadowShape) { if (fabHandedOff) window.iconAlpha() else 0f })
        }
        content(
            FabOverlayPage(
                modifier = Modifier.fillMaxSize()
                    .graphicsLayer {
                    if (window == null) {
                        alpha = 0f
                    } else {
                        // Like an app window: the page is cropped and scaled into the
                        // window, never uncovered at full size. The launch shows the
                        // middle of the page first and widens the crop out to its
                        // edges; the clip is that crop, in the page's own coordinates.
                        val frame = window.frame()
                        val pageScale = (frame.visible.width / frame.crop.width).coerceAtLeast(0.01f)
                        transformOrigin = TransformOrigin(0f, 0f)
                        scaleX = pageScale
                        scaleY = pageScale
                        translationX = frame.visible.left - frame.crop.left * pageScale
                        translationY = frame.visible.top - frame.crop.top * pageScale
                        shape = contentClipShape ?: CircleShape
                        clip = true
                        alpha = window.pageAlpha()
                    }
                },
                // The launch reveals the page sharp, as an app's window is; only the
                // close softens it as it shrinks into the FAB.
                contentBlur = { if (closing) 1f - progress.floatValue.coerceIn(0f, 1f) else 0f },
                onBack = { handleBack() },
                close = { closeOverlay() }
            )
        )
        if (window != null && geometry != null) {
            // The FAB itself, the launcher's floating icon: filling the window's
            // shape and fading out early in the launch, back in near the end of
            // the close.
            Box(
                Modifier.fillMaxSize().graphicsLayer {
                    shape = windowShape ?: CircleShape
                    clip = true
                    alpha = window.iconAlpha()
                }.background(containerColor)
            )
            Icon(
                icon,
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier.offset(
                    x = with(density) { geometry.fab.center.x.toDp() } - iconSize / 2,
                    y = with(density) { geometry.fab.center.y.toDp() } - iconSize / 2
                ).size(iconSize).graphicsLayer {
                    // Travels with the window and is sized to it, as the
                    // launcher's floating icon is.
                    val visible = window.frame().visible
                    translationX = visible.center.x - geometry.fab.center.x
                    translationY = visible.center.y - geometry.fab.center.y
                    val glyphScale = (visible.width / geometry.fab.width).coerceIn(0.5f, 4f)
                    scaleX = glyphScale
                    scaleY = glyphScale
                    alpha = window.iconAlpha()
                }
            )
        }
        if (closing && !abandoned && window != null) {
            // While closing, the window is the FAB on its way home: tapping it,
            // like tapping an app's icon mid-close, sends it straight back open.
            Box(followWindow.clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) { reopenOverlay() })
        }
        }
    }
}

// How far the page behind shrinks while the overlay is open.
private const val BackdropRecedeScale = 0.06f
// Fade when the FAB goes away (sourceGone) while the overlay is closing.
private const val AbandonFadeMillis = 200
// Launch (Launcher3 QuickstepTransitionManager): APP_LAUNCH_DURATION, with the
// icon fading out over 50ms after a 25ms delay (APP_LAUNCH_ALPHA_*), and the
// window's crop starting from the splash icon's size (starting_surface_icon_size).
private const val LaunchDurationMillis = 500f
private const val LaunchIconFadeStartMillis = 25f
private const val LaunchIconFadeMillis = 50f
private val LaunchCropSize = 108.dp
// BackgroundAppState depth (enableScalingRevealHomeAnimation) and
// R.integer.max_depth_blur_radius: the blur behind a launched app, in pixels.
private const val LaunchBackgroundDepth = 0.7f
private const val BackdropMaxDepthBlurPx = 23f
// ValueAnimator's default interpolator (AccelerateDecelerateInterpolator).
private val AccelerateDecelerateEasing = androidx.compose.animation.core.Easing {
    (kotlin.math.cos((it + 1f) * Math.PI) / 2.0 + 0.5).toFloat()
}
// R.interpolator.emphasized_interpolator, as Interpolators.EMPHASIZED: size,
// crop, corners and vertical travel.
private val LaunchEmphasizedEasing = androidx.compose.animation.core.PathEasing(Path().apply {
    moveTo(0f, 0f)
    cubicTo(0.05f, 0f, 0.133333f, 0.06f, 0.166666f, 0.4f)
    cubicTo(0.208333f, 0.82f, 0.25f, 1f, 1f, 1f)
})
// R.interpolator.app_open_x: horizontal travel, quicker than the rest so the
// window's path curves.
private val LaunchXEasing = androidx.compose.animation.core.PathEasing(Path().apply {
    moveTo(0f, 0f)
    cubicTo(0.1217f, 0.0462f, 0.15f, 0.4686f, 0.1667f, 0.66f)
    cubicTo(0.1834f, 0.8878f, 0.1667f, 1f, 1f, 1f)
})
// Close springs (the launcher's RectFSpringAnim app-to-icon). The size spring
// undershoots by ~4.5%, which LandingDipGain turns into a ~6dp bob: the FAB
// dips below its spot as it lands. The position springs don't overshoot, so the
// bob is the only bounce; the bottom edge is a little stiffer than the centre so
// the path curves.
private val CloseSizeSpring = spring<Float>(dampingRatio = 0.7f, stiffness = 300f)
private val CloseCenterXSpring = spring<Float>(dampingRatio = 0.95f, stiffness = 260f)
private val CloseBottomSpring = spring<Float>(dampingRatio = 1f, stiffness = 320f)
private val LandingDipGain = 130.dp
// The framework's own back progress spring (STIFFNESS_MEDIUM, no bounce).
private val BackSettleSpring = spring<Float>(dampingRatio = 1f, stiffness = 1500f)
// Post-commit fling spring. The system uses stiffness 200 / damping 0.75; this is
// a little softer and bouncier so the pop reads more clearly and lasts longer.
private val BackFlingSpring = spring<Float>(dampingRatio = 0.7f, stiffness = 140f)
// Minimum fling start velocity: about a 6% extra shrink at its peak.
private const val BackMinFlingVelocity = 1.6f
private const val BackScrimFadeMillis = 233
// Interpolators.BACK_GESTURE: front-loaded, so the page pops out as the drag begins.
private val BackGestureEasing = CubicBezierEasing(0.1f, 0.1f, 0f, 1f)
// Launcher back-to-home window (Android 16 QPR2, predictive_back_to_home_polish):
// 0.75 scale, 10dp margin, 40dp corners, Home blurred 30dp → 10px behind it.
private const val BackMaxScale = 0.75f
private val BackMaxBlur = 30.dp
private const val BackMinBlurPx = 10f
// The fling keeps the 0.85 scale range it was tuned against, so the deeper drag
// doesn't change the release pop.
private const val BackFlingScaleRange = 0.15f
private val BackWindowMargin = 10.dp
private val BackEndCornerRadius = 40.dp

/** The FAB's bounds and the screen it opens into, in the overlay's coordinates. */
private data class RevealGeometry(
    val fab: Rect,
    val screenWidth: Float,
    val screenHeight: Float,
    val screenCornerRadii: ScreenCornerRadii
) {
    val page get() = Rect(0f, 0f, screenWidth, screenHeight)
}

private data class ScreenCornerRadii(
    val topLeft: Float,
    val topRight: Float,
    val bottomRight: Float,
    val bottomLeft: Float
) {
    fun map(transform: (Float) -> Float) =
        ScreenCornerRadii(transform(topLeft), transform(topRight), transform(bottomRight), transform(bottomLeft))

    fun zip(other: ScreenCornerRadii, transform: (Float, Float) -> Float) = ScreenCornerRadii(
        transform(topLeft, other.topLeft),
        transform(topRight, other.topRight),
        transform(bottomRight, other.bottomRight),
        transform(bottomLeft, other.bottomLeft)
    )
}

/**
 * One frame of the overlay window: where it sits on screen, which part of the page
 * it shows (scaled uniformly into it), and its on-screen corner radii.
 */
private class WindowFrame(val visible: Rect, val crop: Rect, val radii: ScreenCornerRadii)

private fun mix(start: Float, stop: Float, fraction: Float) = start + (stop - start) * fraction

/**
 * The overlay's window, animated like an app window launched from and returned to
 * its icon. Opening is the launcher's timed launch from any starting frame; closing
 * is its spring return to the FAB from wherever the window was.
 */
private class OverlayWindow(
    private val geometry: RevealGeometry,
    private val launchCropSize: Float,
    private val gesture: () -> Float,
    private val gestureEndCornerRadius: Float,
    private val landingDipGain: Float
) {
    private var closing by mutableStateOf(false)

    // Launch: linear time, shaped per property as the launcher does.
    private val launchTime = Animatable(0f)
    private var launchFrom by mutableStateOf(fabFrame())
    private var launchFromIconAlpha by mutableFloatStateOf(1f)
    private var launchFromPageAlpha by mutableFloatStateOf(0f)

    // Close: each spring runs 1 (the frame the close began from) → 0 (the FAB).
    private val size = Animatable(1f, visibilityThreshold = 0.0005f)
    private val centerX = Animatable(1f, visibilityThreshold = 0.0005f)
    private val bottom = Animatable(1f, visibilityThreshold = 0.0005f)
    private val corner = Animatable(1f, visibilityThreshold = 0.0005f)
    private var closeFrom by mutableStateOf(fabFrame())
    private var closeFromIconAlpha by mutableFloatStateOf(0f)
    private var closeFromPageAlpha by mutableFloatStateOf(1f)

    /**
     * The FAB as a launching window: the splash icon's square cropped from the
     * middle of the page and scaled into the button, rounded to a circle.
     */
    fun fabFrame(): WindowFrame {
        val page = geometry.page
        val crop = Rect(page.center, launchCropSize / 2f)
        val circle = minOf(geometry.fab.width, geometry.fab.height) / 2f
        return WindowFrame(geometry.fab, crop, ScreenCornerRadii(circle, circle, circle, circle))
    }

    suspend fun open(
        from: WindowFrame,
        iconAlpha: Float,
        pageAlpha: Float,
        reveal: Float,
        progress: androidx.compose.runtime.MutableFloatState,
        backdropDepth: androidx.compose.runtime.MutableFloatState
    ) {
        closing = false
        launchFrom = from
        launchFromIconAlpha = iconAlpha
        launchFromPageAlpha = pageAlpha
        val depth = backdropDepth.floatValue
        launchTime.snapTo(0f)
        launchTime.animateTo(1f, tween(LaunchDurationMillis.toInt(), easing = LinearEasing)) {
            progress.floatValue = mix(reveal, 1f, LaunchEmphasizedEasing.transform(value))
            // getBackgroundAnimator: Home's depth runs to BACKGROUND_APP's over the
            // same 500ms on the animator default, accelerate-decelerate.
            backdropDepth.floatValue = mix(depth, LaunchBackgroundDepth, AccelerateDecelerateEasing.transform(value))
        }
    }

    suspend fun close(
        progress: androidx.compose.runtime.MutableFloatState,
        backdropDepth: androidx.compose.runtime.MutableFloatState,
        onLand: () -> Unit = {}
    ) {
        val reveal = progress.floatValue
        val depth = backdropDepth.floatValue
        var landed = false
        closeFrom = frame(includeGesture = false)
        closeFromIconAlpha = iconAlpha()
        closeFromPageAlpha = pageAlpha()
        size.snapTo(1f)
        centerX.snapTo(1f)
        bottom.snapTo(1f)
        corner.snapTo(1f)
        closing = true
        kotlinx.coroutines.coroutineScope {
            launch { centerX.animateTo(0f, CloseCenterXSpring) }
            launch { bottom.animateTo(0f, CloseBottomSpring) }
            // Corners follow the size on the way down, as the launcher's do.
            launch { corner.animateTo(0f, CloseSizeSpring) }
            // The size spring undershoots: the button lands a little small and
            // settles back out to its real size, the launcher's icon settle.
            size.animateTo(0f, CloseSizeSpring) {
                progress.floatValue = reveal * value
                // Home comes back into focus as the window shrinks into the FAB.
                backdropDepth.floatValue = depth * value.coerceIn(0f, 1f)
                if (!landed && value <= 0f) {
                    landed = true
                    onLand()
                }
            }
        }
    }

    /** The launch's icon fade: linear, 25ms → 75ms of the 500ms. */
    private fun launchIconFade(): Float =
        ((launchTime.value * LaunchDurationMillis - LaunchIconFadeStartMillis) /
            LaunchIconFadeMillis).coerceIn(0f, 1f)

    /** How solid the FAB is over the window. */
    fun iconAlpha(): Float = if (closing) {
        // Launcher window alpha while closing: the page stays mostly opaque, then
        // the icon comes back by 85% of the way home (ACCELERATE_1_5, i.e. t³).
        val towardIcon = ((1f - size.value) / 0.85f).coerceIn(0f, 1f)
        mix(closeFromIconAlpha, 1f, towardIcon * towardIcon * towardIcon)
    } else {
        launchFromIconAlpha * (1f - launchIconFade())
    }

    /** The page's own alpha: the launched window fades in as the icon fades out. */
    fun pageAlpha(): Float = if (closing) closeFromPageAlpha else mix(launchFromPageAlpha, 1f, launchIconFade())

    fun frame(includeGesture: Boolean = true): WindowFrame {
        val g = if (includeGesture) gesture() else 0f
        return if (closing) closeFrame(g) else launchFrame(g)
    }

    // Launcher3 getOpeningWindowAnimators: the crop stays centred on the window
    // and grows from the splash square to the whole page while the window is
    // scaled to keep it covering the growing icon. The page's middle shows first,
    // at a size close to its real one, and its edges are uncovered all round.
    private fun launchFrame(g: Float): WindowFrame {
        val p = launchTime.value
        val e = LaunchEmphasizedEasing.transform(p)
        val ex = LaunchXEasing.transform(p)
        val from = launchFrom
        val page = geometry.page
        val crop = androidx.compose.ui.geometry.lerp(from.crop, page, e)
        val fromScale = from.visible.width / from.crop.width
        val iconSize = mix(
            fromScale * minOf(from.crop.width, from.crop.height),
            minOf(page.width, page.height),
            e
        )
        val scale = minOf(1f, maxOf(iconSize / crop.width, iconSize / crop.height))
        val center = Offset(
            mix(from.visible.center.x, page.center.x, ex),
            mix(from.visible.center.y, page.center.y, e)
        )
        val visible = Rect(
            center.x - crop.width * scale / 2f,
            center.y - crop.height * scale / 2f,
            center.x + crop.width * scale / 2f,
            center.y + crop.height * scale / 2f
        )
        // Corner radii run in window space, from the start frame's to the
        // screen's, and are scaled with the window.
        val windowRadii = from.radii.map { it / fromScale }
            .zip(geometry.screenCornerRadii) { start, end -> mix(start, end, e) }
        val radii = windowRadii.map { r ->
            val screen = r * scale
            // The back gesture rounds the window toward 40dp, as the launcher does.
            mix(screen, gestureEndCornerRadius, g).coerceAtMost(minOf(visible.width, visible.height) / 2f)
        }
        return WindowFrame(visible, crop, radii)
    }

    // RectFSpringAnim: the window's centre, bottom edge, size and corners each
    // spring from the frame the close began from to the FAB. The crop eases back
    // to the whole width of the page, pinned to its top, as the window shrinks.
    private fun closeFrame(g: Float): WindowFrame {
        val from = closeFrom
        val fab = geometry.fab
        val sizeFraction = size.value.coerceIn(0f, 1f)
        val width = mix(fab.width, from.visible.width, sizeFraction)
        val height = mix(fab.height, from.visible.height, sizeFraction)
        val screenWidth = geometry.screenWidth
        val screenHeight = geometry.screenHeight
        // The springs run independently, so keep the window on screen: as it
        // nears full size the centre and bottom are pulled into place.
        val centre = mix(fab.center.x, from.visible.center.x, centerX.value)
            .coerceIn(minOf(width / 2f, screenWidth / 2f), maxOf(screenWidth - width / 2f, screenWidth / 2f))
        val bottomEdge = mix(fab.bottom, from.visible.bottom, bottom.value)
            .coerceIn(minOf(height, screenHeight), screenHeight)
        // Below 0 the size spring is landing: the button keeps its real size and
        // bobs down past its spot instead of squishing, then settles back up.
        val landingDip = (-size.value).coerceAtLeast(0f) * landingDipGain
        val visible = Rect(centre - width / 2f, bottomEdge - height, centre + width / 2f, bottomEdge)
            .translate(0f, landingDip)
        val cropWidth = mix(screenWidth, from.crop.width, sizeFraction)
        val cropLeft = from.crop.left * sizeFraction
        val cropTop = from.crop.top * sizeFraction
        val crop = Rect(cropLeft, cropTop, cropLeft + cropWidth, cropTop + cropWidth * visible.height / visible.width)
        val circle = minOf(fab.width, fab.height) / 2f
        val cornerFraction = corner.value.coerceIn(0f, 1f)
        val radii = from.radii.map { start ->
            // The back gesture rounds the window toward 40dp, as the launcher does.
            val end = mix(start, gestureEndCornerRadius, g)
            mix(circle, end, cornerFraction).coerceAtLeast(0f)
        }
        return WindowFrame(visible, crop, radii)
    }
}

private fun WindowFrame.roundRect(rect: Rect = visible, scale: Float = 1f) = RoundRect(
    rect = rect,
    topLeft = CornerRadius(radii.topLeft / scale),
    topRight = CornerRadius(radii.topRight / scale),
    bottomRight = CornerRadius(radii.bottomRight / scale),
    bottomLeft = CornerRadius(radii.bottomLeft / scale)
)

/** The window's rounded outline on screen. */
/** The window's rounded outline on screen. */
private class OverlayWindowShape(private val window: OverlayWindow) : Shape {
    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: androidx.compose.ui.unit.Density
    ): Outline = Outline.Rounded(window.frame().roundRect())
}

/** The window's rounded outline, for a box laid out exactly over the window. */
private class WindowShadowShape(private val window: OverlayWindow) : Shape {
    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: androidx.compose.ui.unit.Density
    ): Outline = Outline.Rounded(window.frame().roundRect(Rect(Offset.Zero, size)))
}

/** The window's crop, in the coordinates of the page scaled into it. */
private class ContentClipShape(private val window: OverlayWindow) : Shape {
    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: androidx.compose.ui.unit.Density
    ): Outline {
        val frame = window.frame()
        val scale = (frame.visible.width / frame.crop.width).coerceAtLeast(0.01f)
        return Outline.Rounded(frame.roundRect(frame.crop, scale))
    }
}
