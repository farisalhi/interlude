package com.farisalhi.interlude

import android.app.Activity
import android.content.Intent
import android.graphics.Bitmap
import android.os.SystemClock
import android.view.InputDevice
import android.view.MotionEvent
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** Exercises Android's real edge gestures, including reversal before release. */
class NativeBackTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()

    @Test
    fun nativeBackCancelsAndPopsOneDefinitionAtATime() {
        val main = instrumentation.startActivitySync(
            Intent(instrumentation.targetContext, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
        )
        settle()
        val first = openDefinition(main, "first")
        val second = openDefinition(first, "second")

        gesture(fromRight = false, cancel = true, capture = true)
        assertCurrent(second)
        gesture(fromRight = true, cancel = true)
        assertCurrent(second)

        gesture(fromRight = true, cancel = false)
        assertTrue("Committed Back must finish just the top definition", second.isFinishing)
        assertCurrent(first)

        gesture(fromRight = false, cancel = true)
        assertCurrent(first)
        gesture(fromRight = false, cancel = false)
        assertTrue(first.isFinishing)
        assertCurrent(main)

        // Toolbar Back uses the normal dispatcher fallback, also exactly one pop.
        val toolbar = openDefinition(main, "toolbar")
        instrumentation.runOnMainSync {
            (toolbar as DefinitionActivity).onBackPressedDispatcher.onBackPressed()
        }
        settle()
        assertTrue(toolbar.isFinishing)
        assertCurrent(main)
    }

    private fun openDefinition(from: Activity, word: String): Activity {
        val monitor = instrumentation.addMonitor(DefinitionActivity::class.java.name, null, false)
        instrumentation.runOnMainSync {
            from.startActivity(Intent(from, DefinitionActivity::class.java).apply {
                putExtra("word", word)
                putExtra("part", "n")
                putExtra("definition", "A definition for testing native Back.")
            })
        }
        val activity = requireNotNull(instrumentation.waitForMonitorWithTimeout(monitor, 5000))
        instrumentation.removeMonitor(monitor)
        settle()
        return activity
    }

    private fun assertCurrent(activity: Activity) {
        instrumentation.runOnMainSync {
            assertFalse("Cancelled Back must keep the current definition", activity.isFinishing)
            assertTrue("Expected previous Activity to regain focus", activity.hasWindowFocus())
        }
    }

    private fun gesture(fromRight: Boolean, cancel: Boolean, capture: Boolean = false) {
        val metrics = instrumentation.targetContext.resources.displayMetrics
        val width = metrics.widthPixels.toFloat()
        val y = metrics.heightPixels * 0.55f
        val start = if (fromRight) width - 1f else 1f
        val direction = if (fromRight) -1f else 1f
        val downTime = SystemClock.uptimeMillis()
        fun event(action: Int, distance: Float) {
            val motion = MotionEvent.obtain(
                downTime, SystemClock.uptimeMillis(), action, start + direction * distance, y, 0
            ).apply { source = InputDevice.SOURCE_TOUCHSCREEN }
            assertTrue(instrumentation.uiAutomation.injectInputEvent(motion, true))
            motion.recycle()
            SystemClock.sleep(16)
        }
        event(MotionEvent.ACTION_DOWN, 0f)
        for (step in 1..20) event(MotionEvent.ACTION_MOVE, width * 0.3f * step / 20)
        if (capture) {
            instrumentation.uiAutomation.takeScreenshot()?.let { bitmap ->
                File(instrumentation.targetContext.getExternalFilesDir(null), "native-back-preview.png")
                    .outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
                bitmap.recycle()
            }
        }
        if (cancel) {
            for (step in 19 downTo 0) event(MotionEvent.ACTION_MOVE, width * 0.3f * step / 20)
        }
        event(if (cancel) MotionEvent.ACTION_CANCEL else MotionEvent.ACTION_UP, if (cancel) 0f else width * 0.3f)
        settle()
    }

    private fun settle() {
        instrumentation.waitForIdleSync()
        SystemClock.sleep(1000)
    }
}
