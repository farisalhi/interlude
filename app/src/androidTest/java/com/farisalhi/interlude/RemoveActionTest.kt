package com.farisalhi.interlude

import android.app.Activity
import android.content.Intent
import android.os.SystemClock
import android.view.accessibility.AccessibilityNodeInfo
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Swiping a row away has an equal for screen readers: a Remove action on the row they land on. */
class RemoveActionTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val word = "serendipity"

    @Test
    fun aRowCanBeRemovedWithoutSwiping() {
        val context = instrumentation.targetContext
        val recents = RecentSearchStore(context)
        val before = recents.load()
        recents.add(word)
        var activity: Activity? = null
        try {
            activity = instrumentation.startActivitySync(
                Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
            val row = waitForRow()
            assertNotNull("The row should offer Remove", row)
            assertTrue("Remove belongs on the row itself", row!!.isClickable)
            val remove = row.actionList.first { it.label == "Remove" }
            assertTrue(row.performAction(remove.id))
            instrumentation.waitForIdleSync()
            assertFalse(word in recents.load())
        } finally {
            activity?.let { instrumentation.runOnMainSync(it::finish) }
            recents.replaceAll(before)
        }
    }

    private fun waitForRow(): AccessibilityNodeInfo? {
        val deadline = SystemClock.uptimeMillis() + 15_000
        while (SystemClock.uptimeMillis() < deadline) {
            instrumentation.uiAutomation.rootInActiveWindow?.let { root -> find(root)?.let { return it } }
            SystemClock.sleep(250)
        }
        return null
    }

    /** The node with a Remove action that holds [word]. */
    private fun find(node: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        if (node.actionList.any { it.label == "Remove" } && holds(node)) return node
        for (i in 0 until node.childCount) node.getChild(i)?.let { child -> find(child)?.let { return it } }
        return null
    }

    // Walked by hand: Compose doesn't answer findAccessibilityNodeInfosByText.
    private fun holds(node: AccessibilityNodeInfo): Boolean =
        node.text?.toString() == word || (0 until node.childCount).any { i -> node.getChild(i)?.let(::holds) == true }
}
