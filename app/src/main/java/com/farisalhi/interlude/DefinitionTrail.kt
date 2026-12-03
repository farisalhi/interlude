package com.farisalhi.interlude

import android.app.Activity
import java.lang.ref.WeakReference

/**
 * The stack of definition pages opened one from another, so a long press on
 * Back can jump several words back at once (Android has no system equivalent).
 *
 * Each definition knows its depth (1 for the first word opened from Home, a
 * list or another app). A jump finishes every live page deeper than the
 * target in one go, so the system plays a single close transition. Pages that
 * aren't alive (after the process was killed in the background) get recreated
 * as they come back into view; they see the pending jump and finish themselves
 * before drawing.
 */
internal object DefinitionTrail {
    private val open = mutableListOf<Pair<Int, WeakReference<Activity>>>()

    /** Pages deeper than this finish as they appear; -1 when no jump is pending. */
    var popToDepth = -1
        private set

    fun register(activity: Activity, depth: Int) {
        open.removeAll { it.second.get() == null }
        open += depth to WeakReference(activity)
    }

    fun unregister(activity: Activity) {
        open.removeAll { it.second.get().let { live -> live == null || live === activity } }
    }

    /** True if a page at this depth should finish without showing. */
    fun shouldSkip(depth: Int): Boolean = popToDepth in 0 until depth

    /** Called when a page (or the screen under the trail) is reached. */
    fun arrived(depth: Int) {
        if (depth <= popToDepth) popToDepth = -1
    }

    /** Goes back to the page at [depth]; 0 is whatever the trail started from. */
    fun jumpTo(depth: Int) {
        popToDepth = depth
        open.filter { it.first > depth }
            .sortedByDescending { it.first }
            .forEach { it.second.get()?.finish() }
    }
}
