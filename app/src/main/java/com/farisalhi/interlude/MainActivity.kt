package com.farisalhi.interlude

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.enableEdgeToEdge
import androidx.activity.compose.setContent
import androidx.compose.runtime.remember
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/** The longest a tapped list waits for its words before opening without them. */
private const val ListPrefetchMillis = 100L

class MainActivity : ComponentActivity() {
    private var openingList: Job? = null

    override fun onResume() {
        super.onResume()
        DefinitionTrail.arrived(0)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        lockPortraitOnPhones()
        Warmup.prefetchPreferences(applicationContext)
        // Poster fonts and list colour schemes are built once the first frame is up,
        // so they don't compete with it; Lists and the first definition then open warm.
        Warmup.afterFirstFrame(this)
        enableEdgeToEdge()
        if (android.os.Build.VERSION.SDK_INT >= 29) {
            window.isNavigationBarContrastEnforced = false
        }
        setContent {
            DictionaryTheme(insetStatusBar = android.os.Build.VERSION.SDK_INT < 33) {
                val repository = remember { DictionaryRepository(applicationContext) }
                val recentStore = remember { RecentSearchStore(applicationContext) }
                DictionaryScreen(
                    repository = repository,
                    recentStore = recentStore,
                    onOpenDefinition = { entry ->
                        if (lifecycle.currentState == Lifecycle.State.RESUMED) {
                            startActivity(definitionIntent(this, entry, origin = "Dictionary"))
                        }
                    },
                    onOpenList = { list ->
                        if (openingList?.isActive != true) openingList = lifecycleScope.launch {
                            // A few milliseconds, so the page opens with its words on it. If
                            // it's ever slower, the page opens anyway and they follow.
                            val words = lifecycleScope.launch { repository.prefetchList(list.words) }
                            withTimeoutOrNull(ListPrefetchMillis) { words.join() }
                            if (lifecycle.currentState == Lifecycle.State.RESUMED) {
                                startActivity(Intent(this@MainActivity, WordListActivity::class.java).putExtra("listId", list.id))
                            }
                        }
                    },
                    onOpenReview = {
                        if (lifecycle.currentState == Lifecycle.State.RESUMED) {
                            startActivity(Intent(this, ReviewActivity::class.java))
                        }
                    },
                    onOpenSettings = {
                        if (lifecycle.currentState == Lifecycle.State.RESUMED) {
                            startActivity(Intent(this, SettingsActivity::class.java))
                        }
                    }
                )
            }
        }
    }
}
