package com.farisalhi.interlude

import android.app.Activity
import android.app.Application
import android.content.pm.ActivityInfo
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.window.embedding.RuleController

/*
 * Large screens (unfolded foldables, tablets, desktop windows): the app shows two
 * panes side by side with Activity Embedding instead of stretching one page. The
 * activities stay as they are; res/xml/split_rules.xml tells Android which pairs
 * share the screen:
 *
 *   Home or Lists | a definition, or a word list (a placeholder until one opens)
 *   A word list   | a definition
 *
 * Words opened from a definition stack up in its pane, so Back and the trail
 * menu work there as they do on a phone. Narrow windows never split.
 */
class InterludeApp : Application() {
    override fun onCreate() {
        super.onCreate()
        RuleController.getInstance(this).setRules(RuleController.parseRules(this, R.xml.split_rules))
    }
}

/** Below this smallest width the device is a phone (or a folded foldable). */
private const val LargeScreenMinWidthDp = 600

/**
 * Phones stay in portrait, as the app is designed; larger screens rotate freely,
 * as Android 16 requires of them anyway. Called from each activity's onCreate, so
 * unfolding (which recreates the activity) lifts the lock.
 */
internal fun Activity.lockPortraitOnPhones() {
    requestedOrientation = if (resources.configuration.smallestScreenWidthDp < LargeScreenMinWidthDp) {
        ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
    } else {
        ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
    }
}

/** The definition pane before a word is chosen. Android closes it when the window narrows. */
class DefinitionPlaceholderActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (android.os.Build.VERSION.SDK_INT >= 29) {
            window.isNavigationBarContrastEnforced = false
        }
        setContent {
            DictionaryTheme(insetStatusBar = android.os.Build.VERSION.SDK_INT < 33) {
                DefinitionPlaceholder()
            }
        }
    }
}

@Composable
private fun DefinitionPlaceholder() {
    Box(
        Modifier.fillMaxSize().background(DictionarySurfaces.page).padding(32.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(
                Icons.AutoMirrored.Rounded.MenuBook,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(48.dp)
            )
            Text(
                "Look up a word",
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                "Its meaning opens here, beside your search and lists.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
        }
    }
}
