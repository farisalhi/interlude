package com.farisalhi.interlude

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.enableEdgeToEdge
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import kotlinx.coroutines.launch

// Definitions use a platform Activity so Android owns the predictive cross-activity
// transition, gesture cancellation, and back stack. Do not intercept system Back.
class DefinitionActivity : ComponentActivity() {
    private val depth by lazy { intent.getIntExtra("depth", 1) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        lockPortraitOnPhones()
        val selected = intent.definitionEntry() ?: run {
            finish()
            return
        }
        // Recreated mid-jump (after process death): step aside unseen.
        if (DefinitionTrail.shouldSkip(depth)) {
            finish()
            return
        }
        DefinitionTrail.register(this, depth)
        val trail = intent.getStringArrayListExtra("trail").orEmpty()
        val origin = intent.getStringExtra("trailOrigin")
        val theme = if (intent.hasExtra("listTheme")) intent.getIntExtra("listTheme", 0) else null
        val recentStore = RecentSearchStore(applicationContext)
        recentStore.add(selected.word)
        keepScreenOnWhileReading()
        enableEdgeToEdge()
        if (android.os.Build.VERSION.SDK_INT >= 29) {
            window.isNavigationBarContrastEnforced = false
        }
        setContent {
            DictionaryTheme(insetStatusBar = android.os.Build.VERSION.SDK_INT < 33) {
                val repository = remember { DictionaryRepository(applicationContext) }
                val collections = rememberWordCollections()
                val scope = rememberCoroutineScope()
                // Opened from a themed list: the definition wears its theme.
                ListTheme(theme) {
                    DefinitionScreen(
                        selected = selected,
                        history = trail.reversed(),
                        historyOrigin = origin,
                        onJumpBack = { steps -> DefinitionTrail.jumpTo(depth - steps) },
                    resolveWords = { repository.resolveWords(it) },
                        bookmarkAction = { DefinitionActions(selected.word, collections) },
                        onBack = {
                            if (lifecycle.currentState == Lifecycle.State.RESUMED) {
                                onBackPressedDispatcher.onBackPressed()
                            }
                        },
                        onOpenWord = { word ->
                            scope.launch {
                                repository.lookupExact(word)?.let { next ->
                                    if (lifecycle.currentState == Lifecycle.State.RESUMED) {
                                        startActivity(
                                            definitionIntent(this@DefinitionActivity, next, trail + selected.word, origin, theme)
                                                .continueReading(intent)
                                        )
                                    }
                                }
                            }
                        }
                    )
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        DefinitionTrail.arrived(depth)
    }

    override fun onDestroy() {
        DefinitionTrail.unregister(this)
        super.onDestroy()
    }
}

/** A definition's top bar buttons: search the web (while online), and save to lists. */
@androidx.compose.runtime.Composable
internal fun DefinitionActions(word: String, collections: WordCollections) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        WebSearchButton(word)
        BookmarkListMenu(
            word = word,
            collections = collections,
            modifier = Modifier.padding(end = 16.dp)
        )
    }
}

/**
 * [trail] is the words opened before this one, oldest first, and [origin] names
 * where the trail started ("Dictionary", a list's name); both feed the long
 * press menu on Back.
 */
internal fun definitionIntent(
    context: Context,
    entry: Entry,
    trail: List<String> = emptyList(),
    origin: String? = null,
    // The theme of the list the trail started in (ListThemes seed), carried on
    // through every word opened from it.
    theme: Int? = null
): Intent =
    Intent(context, DefinitionActivity::class.java).apply {
        putStringArrayListExtra("trail", ArrayList(trail))
        putExtra("depth", trail.size + 1)
        // Not "origin": the entry's own origin (etymology) extra uses that name.
        putExtra("trailOrigin", origin)
        theme?.let { putExtra("listTheme", it) }
        putExtra("word", entry.word)
        putExtra("part", entry.part)
        putExtra("definition", entry.definition)
        putExtra("example", entry.example)
        putExtra("pronunciation", entry.pronunciation)
        putExtra("origin", entry.origin)
        putExtra("sections", entry.sections)
    }

// Primitive intent extras also let Android restore a definition after process death.
private fun Intent.definitionEntry(): Entry? {
    return Entry(
        word = getStringExtra("word") ?: return null,
        part = getStringExtra("part").orEmpty(),
        definition = getStringExtra("definition") ?: return null,
        example = getStringExtra("example").orEmpty(),
        pronunciation = getStringExtra("pronunciation").orEmpty(),
        origin = getStringExtra("origin").orEmpty(),
        sections = getStringExtra("sections").orEmpty()
    )
}
