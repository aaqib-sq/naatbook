package com.aistudio.mynaatnotebook.data

import android.content.Context
import android.view.View
import androidx.test.core.app.ApplicationProvider
import com.aistudio.mynaatnotebook.viewmodel.StatusReporter
import java.util.Locale
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28])
class Batch1SafetyTest {

    @Test
    fun `LocaleHelper persists synchronously and restores system locale cleanly`() {
        val context: Context = ApplicationProvider.getApplicationContext()
        val originalLocale = Locale.getDefault()
        try {
            LocaleHelper.writeChoice(context, LocaleHelper.URDU)
            assertEquals(LocaleHelper.URDU, LocaleHelper.readChoice(context))
            val urContext = LocaleHelper.wrap(context)
            assertEquals("ur", urContext.resources.configuration.locales[0].language)
            assertEquals(View.LAYOUT_DIRECTION_LTR, urContext.resources.configuration.layoutDirection)

            LocaleHelper.writeChoice(context, LocaleHelper.SYSTEM)
            assertEquals(LocaleHelper.SYSTEM, LocaleHelper.readChoice(context))
            val sysContext = LocaleHelper.wrap(context)
            assertEquals(originalLocale.language, sysContext.resources.configuration.locales[0].language)
        } finally {
            LocaleHelper.writeChoice(context, LocaleHelper.SYSTEM)
            Locale.setDefault(originalLocale)
        }
    }

    @Test
    fun `StatusReporter foreground refcount tracks overlapping transitions safely`() {
        val reporter = StatusReporter()
        assertFalse(reporter.isAppInForeground)
        reporter.onActivityStarted()
        assertTrue(reporter.isAppInForeground)
        // Rotation overlap: new Activity starts before old stops.
        reporter.onActivityStarted()
        reporter.onActivityStopped()
        assertTrue(reporter.isAppInForeground)
        reporter.onActivityStopped()
        assertFalse(reporter.isAppInForeground)
        // Extra stop must never go negative.
        reporter.onActivityStopped()
        reporter.onActivityStarted()
        assertTrue(reporter.isAppInForeground)
    }

    @Test
    fun `SettingsStore per-run cancel token does not cancel newer queued runs`() = runBlocking {
        val context: Context = ApplicationProvider.getApplicationContext()
        val store = SettingsStore(context)
        val oldRunId = "run-old"
        val newRunId = "run-new"
        store.recordDriveCancel(workId = oldRunId, cancelBeforeMs = 1_000L)

        assertTrue(store.isDriveRunCancelled(oldRunId, enqueuedAtMs = 900L))
        assertTrue(store.isDriveRunCancelled("other-old-run", enqueuedAtMs = 1_000L))
        assertFalse(store.isDriveRunCancelled(newRunId, enqueuedAtMs = 1_001L))

        store.clearDriveCancelTokenFor(oldRunId)
        assertFalse(store.isDriveRunCancelled(oldRunId, enqueuedAtMs = 2_000L))
    }
}
