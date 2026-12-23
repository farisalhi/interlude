package com.farisalhi.interlude

import android.app.Activity
import android.content.Context
import android.content.res.Configuration
import android.os.Process
import android.view.ViewTreeObserver

/**
 * Startup work kept off the main thread and out of the way of the first frame.
 */
internal object Warmup {
    /** The preference files Home and Lists read while composing their first frame. */
    private val startupPreferences = listOf("recent_searches", "saved_words", "word_lists", "lists_layout")

    /**
     * Starts loading the preference files from disk. Android reads each file on its
     * own thread once it is first asked for, so asking at the top of onCreate lets
     * the reads overlap Compose's setup instead of blocking the first composition.
     */
    fun prefetchPreferences(context: Context) {
        startupPreferences.forEach { context.getSharedPreferences(it, Context.MODE_PRIVATE) }
    }

    @Volatile private var warmed = false

    /**
     * Once [activity] has drawn its first frame, builds what Lists and the first
     * definition need on a background thread: the dictionary, the poster fonts and each saved
     * list's colour scheme. Once per process.
     */
    fun afterFirstFrame(activity: Activity) {
        if (warmed) return
        val decor = activity.window.decorView
        val context = activity.applicationContext
        val dark = (activity.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
            Configuration.UI_MODE_NIGHT_YES
        val listener = object : ViewTreeObserver.OnDrawListener {
            var started = false
            override fun onDraw() {
                if (started) return
                started = true
                // A draw listener can't remove itself from inside onDraw.
                decor.post { decor.viewTreeObserver.removeOnDrawListener(this) }
                if (warmed) return
                warmed = true
                Thread({
                    Process.setThreadPriority(Process.THREAD_PRIORITY_BACKGROUND)
                    // First, as any page may want a word before it wants a font.
                    runCatching { kotlinx.coroutines.runBlocking { DictionaryRepository(context).warmUp() } }
                    PosterFonts.warmAll()
                    runCatching {
                        val style = ListThemes.systemStyle(context)
                        savedListThemeSeeds(context).forEach { ListThemes.scheme(it, dark, style) }
                    }
                }, "Warmup").start()
            }
        }
        decor.viewTreeObserver.addOnDrawListener(listener)
    }
}
