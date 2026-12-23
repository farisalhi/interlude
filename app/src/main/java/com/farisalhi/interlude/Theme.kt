package com.farisalhi.interlude

import android.graphics.Typeface
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.Typography
import androidx.compose.material3.Shapes
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.material3.lightColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.foundation.isSystemInDarkTheme

// Full Material Theme Builder schemes for the blue seed, so pre-Android 12 devices get
// blue-tinted neutrals instead of the baseline purple surfaces and outlines.
private val DictionaryLightColors = lightColorScheme(
    primary = Color(0xFF415F91),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFD6E3FF),
    onPrimaryContainer = Color(0xFF284777),
    secondary = Color(0xFF565F71),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFDAE2F9),
    onSecondaryContainer = Color(0xFF3E4759),
    tertiary = Color(0xFF705575),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFFAD8FD),
    onTertiaryContainer = Color(0xFF573E5C),
    error = Color(0xFFBA1A1A),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFFDAD6),
    onErrorContainer = Color(0xFF93000A),
    background = Color(0xFFF9F9FF),
    onBackground = Color(0xFF191C20),
    surface = Color(0xFFF9F9FF),
    onSurface = Color(0xFF191C20),
    surfaceVariant = Color(0xFFE0E2EC),
    onSurfaceVariant = Color(0xFF44474E),
    outline = Color(0xFF74777F),
    outlineVariant = Color(0xFFC4C6D0),
    inverseSurface = Color(0xFF2E3036),
    inverseOnSurface = Color(0xFFF0F0F7),
    inversePrimary = Color(0xFFAAC7FF),
    surfaceTint = Color(0xFF415F91),
    surfaceDim = Color(0xFFD9D9E0),
    surfaceBright = Color(0xFFF9F9FF),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF3F3FA),
    surfaceContainer = Color(0xFFEDEDF4),
    surfaceContainerHigh = Color(0xFFE7E8EE),
    surfaceContainerHighest = Color(0xFFE2E2E9)
)

private val DictionaryDarkColors = darkColorScheme(
    primary = Color(0xFFAAC7FF),
    onPrimary = Color(0xFF0A305F),
    primaryContainer = Color(0xFF284777),
    onPrimaryContainer = Color(0xFFD6E3FF),
    secondary = Color(0xFFBEC6DC),
    onSecondary = Color(0xFF283141),
    secondaryContainer = Color(0xFF3E4759),
    onSecondaryContainer = Color(0xFFDAE2F9),
    tertiary = Color(0xFFDDBCE0),
    onTertiary = Color(0xFF3F2844),
    tertiaryContainer = Color(0xFF573E5C),
    onTertiaryContainer = Color(0xFFFAD8FD),
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF690005),
    errorContainer = Color(0xFF93000A),
    onErrorContainer = Color(0xFFFFDAD6),
    background = Color(0xFF111318),
    onBackground = Color(0xFFE2E2E9),
    surface = Color(0xFF111318),
    onSurface = Color(0xFFE2E2E9),
    surfaceVariant = Color(0xFF44474E),
    onSurfaceVariant = Color(0xFFC4C6D0),
    outline = Color(0xFF8E9099),
    outlineVariant = Color(0xFF44474E),
    inverseSurface = Color(0xFFE2E2E9),
    inverseOnSurface = Color(0xFF2E3036),
    inversePrimary = Color(0xFF415F91),
    surfaceTint = Color(0xFFAAC7FF),
    surfaceDim = Color(0xFF111318),
    surfaceBright = Color(0xFF37393E),
    surfaceContainerLowest = Color(0xFF0C0E13),
    surfaceContainerLow = Color(0xFF191C20),
    surfaceContainer = Color(0xFF1D2024),
    surfaceContainerHigh = Color(0xFF282A2F),
    surfaceContainerHighest = Color(0xFF33353A)
)

/**
 * The two tones of the Settings-style grouped lists: a recessed page with brighter
 * cards on it. Chosen per role here rather than by remapping scheme tokens, so stock
 * components (bottom sheets, elevated cards, menus) keep their own spec colours.
 */
/** The app's page and card colours from a scheme: page recessed, cards bright. */
internal fun surfaceTonesFor(colors: androidx.compose.material3.ColorScheme, dark: Boolean) = SurfaceTones(
    page = colors.surfaceContainer,
    card = if (dark) colors.surfaceBright else colors.surface
)

internal data class SurfaceTones(val page: Color, val card: Color)

internal val LocalSurfaceTones = androidx.compose.runtime.staticCompositionLocalOf {
    SurfaceTones(page = Color.Unspecified, card = Color.Unspecified)
}

internal object DictionarySurfaces {
    val page: Color
        @Composable @androidx.compose.runtime.ReadOnlyComposable get() = LocalSurfaceTones.current.page
    val card: Color
        @Composable @androidx.compose.runtime.ReadOnlyComposable get() = LocalSurfaceTones.current.card
}

@Composable
internal fun DictionaryTheme(
    insetStatusBar: Boolean = true,
    // False for windows that float over another app and draw no page of their own.
    showPage: Boolean = true,
    content: @Composable () -> Unit
) {
    val context = LocalContext.current
    val dark = isSystemInDarkTheme()
    val baseColors = when {
        android.os.Build.VERSION.SDK_INT >= 31 && dark -> dynamicDarkColorScheme(context)
        android.os.Build.VERSION.SDK_INT >= 31 -> dynamicLightColorScheme(context)
        dark -> DictionaryDarkColors
        else -> DictionaryLightColors
    }
    val colors = baseColors
    val surfaceTones = surfaceTonesFor(colors, dark)
    val typography = remember {
        val defaults = Typography()
        // Resolve the same native expressive families used by Pixel Settings. Android
        // falls back to its system sans serif on devices without these named families.
        fun family(name: String) = FontFamily(Typeface.create(name, Typeface.NORMAL))
        // Every role, so nothing (a sheet title, a field's floating label) falls
        // back to a different typeface from the rest of the app.
        defaults.copy(
            displayLarge = defaults.displayLarge.copy(fontFamily = family("variable-display-large")),
            displayLargeEmphasized = defaults.displayLargeEmphasized.copy(fontFamily = family("variable-display-large-emphasized")),
            displayMedium = defaults.displayMedium.copy(fontFamily = family("variable-display-medium")),
            displayMediumEmphasized = defaults.displayMediumEmphasized.copy(fontFamily = family("variable-display-medium-emphasized")),
            displaySmall = defaults.displaySmall.copy(
                fontFamily = family("variable-display-small-emphasized"), fontWeight = FontWeight.Medium
            ),
            displaySmallEmphasized = defaults.displaySmallEmphasized.copy(fontFamily = family("variable-display-small-emphasized")),
            headlineLarge = defaults.headlineLarge.copy(fontFamily = family("variable-headline-large")),
            headlineLargeEmphasized = defaults.headlineLargeEmphasized.copy(fontFamily = family("variable-headline-large-emphasized")),
            headlineMedium = defaults.headlineMedium.copy(fontFamily = family("variable-headline-medium")),
            headlineMediumEmphasized = defaults.headlineMediumEmphasized.copy(fontFamily = family("variable-headline-medium-emphasized")),
            headlineSmall = defaults.headlineSmall.copy(fontFamily = family("variable-headline-small")),
            headlineSmallEmphasized = defaults.headlineSmallEmphasized.copy(fontFamily = family("variable-headline-small-emphasized")),
            titleLarge = defaults.titleLarge.copy(fontFamily = family("variable-title-large")),
            titleLargeEmphasized = defaults.titleLargeEmphasized.copy(fontFamily = family("variable-title-large-emphasized")),
            titleMedium = defaults.titleMedium.copy(fontFamily = family("variable-title-medium")),
            titleMediumEmphasized = defaults.titleMediumEmphasized.copy(fontFamily = family("variable-title-medium-emphasized")),
            titleSmall = defaults.titleSmall.copy(fontFamily = family("variable-title-small")),
            titleSmallEmphasized = defaults.titleSmallEmphasized.copy(fontFamily = family("variable-title-small-emphasized")),
            bodyLarge = defaults.bodyLarge.copy(fontFamily = family("variable-body-large")),
            bodyLargeEmphasized = defaults.bodyLargeEmphasized.copy(fontFamily = family("variable-body-large-emphasized")),
            bodyMedium = defaults.bodyMedium.copy(fontFamily = family("variable-body-medium")),
            bodyMediumEmphasized = defaults.bodyMediumEmphasized.copy(fontFamily = family("variable-body-medium-emphasized")),
            bodySmall = defaults.bodySmall.copy(fontFamily = family("variable-body-small")),
            bodySmallEmphasized = defaults.bodySmallEmphasized.copy(fontFamily = family("variable-body-small-emphasized")),
            labelLarge = defaults.labelLarge.copy(fontFamily = family("variable-label-large")),
            labelLargeEmphasized = defaults.labelLargeEmphasized.copy(fontFamily = family("variable-label-large-emphasized")),
            labelMedium = defaults.labelMedium.copy(fontFamily = family("variable-label-medium")),
            labelMediumEmphasized = defaults.labelMediumEmphasized.copy(fontFamily = family("variable-label-medium-emphasized")),
            labelSmall = defaults.labelSmall.copy(fontFamily = family("variable-label-small")),
            labelSmallEmphasized = defaults.labelSmallEmphasized.copy(fontFamily = family("variable-label-small-emphasized"))
        )
    }
    val shapes = remember {
        val defaults = Shapes()
        // Settings uses the Material extra-large corners for the outside of list groups.
        defaults.copy(large = defaults.extraLarge)
    }
    MaterialExpressiveTheme(colorScheme = colors, typography = typography, shapes = shapes) {
        androidx.compose.runtime.CompositionLocalProvider(
            LocalSurfaceTones provides surfaceTones,
            androidx.compose.ui.platform.LocalHapticFeedback provides rememberSwitchedHapticFeedback()
        ) {
        if (!showPage) {
            content()
        } else
        Surface(modifier = Modifier.fillMaxSize(), color = DictionarySurfaces.page) {
            Box(Modifier.fillMaxSize().then(if (insetStatusBar) Modifier.windowInsetsPadding(WindowInsets.statusBars) else Modifier)) {
                content()
            }
        }
        }
    }
}
