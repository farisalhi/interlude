package com.farisalhi.interlude

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.materialkolor.hct.Hct
import com.materialkolor.scheme.SchemeTonalSpot

/**
 * A list's own Material theme. Android doesn't let apps borrow Wallpaper &
 * style's palettes, but those are generated from a seed colour by Material Color
 * Utilities, which the app runs itself, offline: one of the basic colours it
 * offers, built in whichever style the phone is set to (see [systemStyle]).
 */
internal object ListThemes {
    /** The seeds offered, like Wallpaper & style's basic colours. */
    val seeds: List<Int> = listOf(
        0xFF1A73E8.toInt(), // blue
        0xFF12A4B8.toInt(), // teal
        0xFF1E8E3E.toInt(), // green
        0xFFB59A00.toInt(), // yellow
        0xFFE8710A.toInt(), // orange
        0xFFD93025.toInt(), // red
        0xFFE52592.toInt(), // pink
        0xFF9334E6.toInt()  // purple
    )

    private val names = listOf("Blue", "Teal", "Green", "Yellow", "Orange", "Red", "Pink", "Purple")
    fun nameOf(seed: Int): String = names.getOrNull(seeds.indexOf(seed)) ?: "Custom"

    private val cache = java.util.concurrent.ConcurrentHashMap<Triple<Int, Boolean, String>, ColorScheme>()

    /**
     * The phone's Wallpaper & style colour style (TONAL_SPOT, VIBRANT,
     * EXPRESSIVE, SPRITZ…), so a list's theme is built the same way as the
     * system's. Read from the system's theme setting where the phone allows it;
     * otherwise guessed from how colourful the system palette is. A style change
     * restarts the app's screens, so this is simply read again; nothing is stored.
     */
    fun systemStyle(context: android.content.Context): String {
        val fromSetting = runCatching {
            android.provider.Settings.Secure.getString(context.contentResolver, "theme_customization_overlay_packages")
                ?.let { org.json.JSONObject(it).optString("android.theme.customization.theme_style") }
        }.getOrNull()
        if (!fromSetting.isNullOrEmpty()) return fromSetting
        if (android.os.Build.VERSION.SDK_INT < 31) return "TONAL_SPOT"
        // The primary accent's colourfulness gives the style away.
        val chroma = Hct.fromInt(context.getColor(android.R.color.system_accent1_500)).chroma
        return when {
            chroma < 4 -> "MONOCHROMATIC"
            chroma < 20 -> "SPRITZ"
            chroma > 60 -> "VIBRANT"
            else -> "TONAL_SPOT"
        }
    }

    /** The full Material scheme for [seed], in the system's [style]. */
    fun scheme(seed: Int, dark: Boolean, style: String = "TONAL_SPOT"): ColorScheme = cache.getOrPut(Triple(seed, dark, style)) {
        val hct = Hct.fromInt(seed)
        // Android 16 builds its own themes to the 2025 colour spec.
        val spec = if (android.os.Build.VERSION.SDK_INT >= 36) com.materialkolor.dynamiccolor.ColorSpec.SpecVersion.SPEC_2025
            else com.materialkolor.dynamiccolor.ColorSpec.SpecVersion.SPEC_2021
        val platform = com.materialkolor.scheme.DynamicScheme.Platform.PHONE
        val s = when (style) {
            "VIBRANT" -> com.materialkolor.scheme.SchemeVibrant(hct, dark, 0.0, spec, platform)
            "EXPRESSIVE" -> com.materialkolor.scheme.SchemeExpressive(hct, dark, 0.0, spec, platform)
            "SPRITZ" -> com.materialkolor.scheme.SchemeNeutral(hct, dark, 0.0, spec, platform)
            "MONOCHROMATIC" -> com.materialkolor.scheme.SchemeMonochrome(hct, dark, 0.0, spec, platform)
            "RAINBOW" -> com.materialkolor.scheme.SchemeRainbow(hct, dark, 0.0, spec, platform)
            "FRUIT_SALAD" -> com.materialkolor.scheme.SchemeFruitSalad(hct, dark, 0.0, spec, platform)
            "CONTENT" -> com.materialkolor.scheme.SchemeContent(hct, dark, 0.0, spec, platform)
            "FIDELITY" -> com.materialkolor.scheme.SchemeFidelity(hct, dark, 0.0, spec, platform)
            else -> SchemeTonalSpot(hct, dark, 0.0, spec, platform)
        }
        fun c(argb: Int) = Color(argb)
        if (dark) {
            darkColorScheme(
                primary = c(s.primary),
                onPrimary = c(s.onPrimary),
                primaryContainer = c(s.primaryContainer),
                onPrimaryContainer = c(s.onPrimaryContainer),
                inversePrimary = c(s.inversePrimary),
                secondary = c(s.secondary),
                onSecondary = c(s.onSecondary),
                secondaryContainer = c(s.secondaryContainer),
                onSecondaryContainer = c(s.onSecondaryContainer),
                tertiary = c(s.tertiary),
                onTertiary = c(s.onTertiary),
                tertiaryContainer = c(s.tertiaryContainer),
                onTertiaryContainer = c(s.onTertiaryContainer),
                background = c(s.background),
                onBackground = c(s.onBackground),
                surface = c(s.surface),
                onSurface = c(s.onSurface),
                surfaceVariant = c(s.surfaceVariant),
                onSurfaceVariant = c(s.onSurfaceVariant),
                surfaceTint = c(s.surfaceTint),
                inverseSurface = c(s.inverseSurface),
                inverseOnSurface = c(s.inverseOnSurface),
                error = c(s.error),
                onError = c(s.onError),
                errorContainer = c(s.errorContainer),
                onErrorContainer = c(s.onErrorContainer),
                outline = c(s.outline),
                outlineVariant = c(s.outlineVariant),
                scrim = c(s.scrim),
                surfaceBright = c(s.surfaceBright),
                surfaceContainer = c(s.surfaceContainer),
                surfaceContainerHigh = c(s.surfaceContainerHigh),
                surfaceContainerHighest = c(s.surfaceContainerHighest),
                surfaceContainerLow = c(s.surfaceContainerLow),
                surfaceContainerLowest = c(s.surfaceContainerLowest),
                surfaceDim = c(s.surfaceDim),
                primaryFixed = c(s.primaryFixed),
                primaryFixedDim = c(s.primaryFixedDim),
                onPrimaryFixed = c(s.onPrimaryFixed),
                onPrimaryFixedVariant = c(s.onPrimaryFixedVariant),
                secondaryFixed = c(s.secondaryFixed),
                secondaryFixedDim = c(s.secondaryFixedDim),
                onSecondaryFixed = c(s.onSecondaryFixed),
                onSecondaryFixedVariant = c(s.onSecondaryFixedVariant),
                tertiaryFixed = c(s.tertiaryFixed),
                tertiaryFixedDim = c(s.tertiaryFixedDim),
                onTertiaryFixed = c(s.onTertiaryFixed),
                onTertiaryFixedVariant = c(s.onTertiaryFixedVariant)
            )
        } else {
            lightColorScheme(
                primary = c(s.primary),
                onPrimary = c(s.onPrimary),
                primaryContainer = c(s.primaryContainer),
                onPrimaryContainer = c(s.onPrimaryContainer),
                inversePrimary = c(s.inversePrimary),
                secondary = c(s.secondary),
                onSecondary = c(s.onSecondary),
                secondaryContainer = c(s.secondaryContainer),
                onSecondaryContainer = c(s.onSecondaryContainer),
                tertiary = c(s.tertiary),
                onTertiary = c(s.onTertiary),
                tertiaryContainer = c(s.tertiaryContainer),
                onTertiaryContainer = c(s.onTertiaryContainer),
                background = c(s.background),
                onBackground = c(s.onBackground),
                surface = c(s.surface),
                onSurface = c(s.onSurface),
                surfaceVariant = c(s.surfaceVariant),
                onSurfaceVariant = c(s.onSurfaceVariant),
                surfaceTint = c(s.surfaceTint),
                inverseSurface = c(s.inverseSurface),
                inverseOnSurface = c(s.inverseOnSurface),
                error = c(s.error),
                onError = c(s.onError),
                errorContainer = c(s.errorContainer),
                onErrorContainer = c(s.onErrorContainer),
                outline = c(s.outline),
                outlineVariant = c(s.outlineVariant),
                scrim = c(s.scrim),
                surfaceBright = c(s.surfaceBright),
                surfaceContainer = c(s.surfaceContainer),
                surfaceContainerHigh = c(s.surfaceContainerHigh),
                surfaceContainerHighest = c(s.surfaceContainerHighest),
                surfaceContainerLow = c(s.surfaceContainerLow),
                surfaceContainerLowest = c(s.surfaceContainerLowest),
                surfaceDim = c(s.surfaceDim),
                primaryFixed = c(s.primaryFixed),
                primaryFixedDim = c(s.primaryFixedDim),
                onPrimaryFixed = c(s.onPrimaryFixed),
                onPrimaryFixedVariant = c(s.onPrimaryFixedVariant),
                secondaryFixed = c(s.secondaryFixed),
                secondaryFixedDim = c(s.secondaryFixedDim),
                onSecondaryFixed = c(s.onSecondaryFixed),
                onSecondaryFixedVariant = c(s.onSecondaryFixedVariant),
                tertiaryFixed = c(s.tertiaryFixed),
                tertiaryFixedDim = c(s.tertiaryFixedDim),
                onTertiaryFixed = c(s.onTertiaryFixed),
                onTertiaryFixedVariant = c(s.onTertiaryFixedVariant)
            )
        }
    }
}

/** The system's colour style, read again whenever the configuration changes. */
@Composable
internal fun rememberSystemThemeStyle(): String {
    val context = androidx.compose.ui.platform.LocalContext.current
    val configuration = androidx.compose.ui.platform.LocalConfiguration.current
    return remember(configuration) { ListThemes.systemStyle(context) }
}

/**
 * Applies a list's theme to [content] (its page, its tile): the colour scheme
 * and the app's page/card surfaces drawn from it. No seed: the app's own theme.
 */
@Composable
internal fun ListTheme(seed: Int?, content: @Composable () -> Unit) {
    if (seed == null) {
        content()
        return
    }
    val dark = isSystemInDarkTheme()
    val style = rememberSystemThemeStyle()
    // Error colours stay the app's own: they mean "remove", not the list's hue,
    // and the 2025 colour spec's dark error is a deep red, unlike the light red
    // the app uses in dark everywhere else (the swipe-to-remove band, say).
    val base = MaterialTheme.colorScheme
    val scheme = remember(seed, dark, style, base) {
        ListThemes.scheme(seed, dark, style).copy(
            error = base.error,
            onError = base.onError,
            errorContainer = base.errorContainer,
            onErrorContainer = base.onErrorContainer
        )
    }
    MaterialTheme(
        colorScheme = scheme,
        typography = MaterialTheme.typography,
        shapes = MaterialTheme.shapes,
        motionScheme = MaterialTheme.motionScheme
    ) {
        CompositionLocalProvider(LocalSurfaceTones provides surfaceTonesFor(scheme, dark)) { content() }
    }
}

/**
 * Picks a list's theme: the app's own (first), then the seed colours, each a
 * swatch in Wallpaper & style's manner (primary over secondary and tertiary).
 */
@Composable
internal fun ListThemePicker(selected: Int?, onSelect: (Int?) -> Unit) {
    val haptics = rememberAppHaptics()
    val dark = isSystemInDarkTheme()
    val style = rememberSystemThemeStyle()
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            "Theme",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 4.dp)
        )
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val options = listOf<Int?>(null) + ListThemes.seeds
            items(options.size) { index ->
                val seed = options[index]
                val scheme = if (seed == null) MaterialTheme.colorScheme
                    else remember(seed, dark, style) { ListThemes.scheme(seed, dark, style) }
                val isSelected = seed == selected
                Box(
                    Modifier.size(56.dp).clip(CircleShape)
                        .then(
                            if (isSelected) Modifier.border(2.dp, MaterialTheme.colorScheme.onSurface, CircleShape)
                            else Modifier
                        )
                        .clickable {
                            haptics(Haptic.Tick)
                            onSelect(seed)
                        }
                        .semantics {
                            this.selected = isSelected
                            contentDescription = if (seed == null) "App theme" else "${ListThemes.nameOf(seed)} theme"
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Swatch(scheme, Modifier.size(if (isSelected) 44.dp else 52.dp))
                    if (isSelected) {
                        Icon(
                            Icons.Rounded.Check,
                            contentDescription = null,
                            tint = scheme.onPrimary,
                            modifier = Modifier.size(20.dp).padding(bottom = 0.dp)
                        )
                    }
                }
            }
        }
    }
}

/** A round swatch: primary across the top half, secondary and tertiary below. */
@Composable
private fun Swatch(scheme: ColorScheme, modifier: Modifier) {
    Canvas(modifier.clip(CircleShape)) {
        val w = size.width
        val h = size.height
        drawRect(scheme.primary, Offset.Zero, Size(w, h / 2f))
        drawRect(scheme.secondaryContainer, Offset(0f, h / 2f), Size(w / 2f, h / 2f))
        drawRect(scheme.tertiaryContainer, Offset(w / 2f, h / 2f), Size(w / 2f, h / 2f))
    }
}
