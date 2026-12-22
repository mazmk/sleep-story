package com.offlinewellbeing.app

import android.content.Context
import android.os.Build
import android.os.ParcelFileDescriptor
import android.os.PowerManager
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.offlinewellbeing.data.ActivityRepository
import com.offlinewellbeing.engine.EventType
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Runs on a real Android system, so the events are the ones Android itself reports. */
@RunWith(AndroidJUnit4::class)
class DeviceTest {
    @get:Rule
    val compose = createEmptyComposeRule()

    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val app = instrumentation.targetContext
    private val repository = ActivityRepository.get(app)

    private fun shell(command: String) {
        // Reading to the end waits for the command to finish.
        ParcelFileDescriptor.AutoCloseInputStream(instrumentation.uiAutomation.executeShellCommand(command)).use {
            val _ = it.readBytes()
        }
    }

    private fun setAccess(allowed: Boolean) =
        shell("appops set ${app.packageName} GET_USAGE_STATS ${if (allowed) "allow" else "ignore"}")

    @Before
    fun wake() {
        shell("input keyevent KEYCODE_WAKEUP")
        shell("wm dismiss-keyguard")
        runBlocking { repository.deleteEverything() }
    }

    @Test
    fun everySectionOpensWithoutAccess() {
        setAccess(false)
        ActivityScenario.launch(MainActivity::class.java).use {
            compose.waitUntil(10_000) { shows("Open Usage access") }
            openEverySection()
        }
    }

    @Test
    fun realEventsAreCollectedOnceAccessIsAllowed() {
        setAccess(true)
        ActivityScenario.launch(MainActivity::class.java).use {
            compose.waitUntil(10_000) { !shows("Open Usage access") }
            Thread.sleep(2_000)
            keepingCpuAwake {
                shell("input keyevent KEYCODE_SLEEP")
                Thread.sleep(3_000)
                shell("input keyevent KEYCODE_WAKEUP")
            }
            shell("wm dismiss-keyguard")
            Thread.sleep(3_000)
        }
        val day = runBlocking {
            assertTrue(repository.sync())
            repository.day(repository.today())
        }
        assertTrue("this app is in ${day.summary.apps}", day.summary.apps.any { it.packageName == app.packageName })
        val hasScreenEvents = day.events.any { it.type == EventType.SCREEN_OFF }
        assertEquals("screen events", Build.VERSION.SDK_INT >= Build.VERSION_CODES.P, hasScreenEvents)
        assertEquals("screen time is known", hasScreenEvents, day.summary.screenTime != null)
        ActivityScenario.launch(MainActivity::class.java).use { openEverySection() }
    }

    /** With the screen off, older systems suspend at once, and this test with them. */
    private fun keepingCpuAwake(action: () -> Unit) {
        val lock = (app.getSystemService(Context.POWER_SERVICE) as PowerManager)
            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "wellbeing:test")
        lock.acquire(60_000)
        try {
            action()
        } finally {
            lock.release()
        }
    }

    private fun shows(text: String) = compose.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()

    private fun openEverySection() {
        for (section in listOf("Sleep", "Apps", "Timeline", "Insights", "Overview")) {
            compose.onAllNodesWithText(section).onFirst().performClick()
            compose.waitForIdle()
        }
        compose.onNodeWithContentDescription("Settings and privacy").performClick()
        compose.waitUntil(5_000) { shows("Privacy") }
    }
}
