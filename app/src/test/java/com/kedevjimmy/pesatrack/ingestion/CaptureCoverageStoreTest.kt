package com.kedevjimmy.pesatrack.ingestion

import android.app.Application
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, manifest = Config.NONE, sdk = [28])
class CaptureCoverageStoreTest {
    @Test fun cappedSilentGapSurvivesFreshScansUntilHistoryCoversTheMissingDates() {
        val app = RuntimeEnvironment.getApplication()
        val day = 86_400_000L
        val now = 100L * day
        with(ListenerHealthStore) {
            recordCatchUpSuccess(app, now - 30 * day, now - 32 * day)
            assertFalse(hasUnscannedHistory(app))
            recordCatchUpSuccess(app, now, now - 14 * day)
            assertTrue(hasUnscannedHistory(app))
            recordCatchUpSuccess(app, now + day, now - 300_000L)
            recordImportCoverage(app, now - 20 * day, now + day)
            assertTrue(hasUnscannedHistory(app))
            recordImportCoverage(app, now - 31 * day, now + day)
            assertFalse(hasUnscannedHistory(app))
        }
    }
}
