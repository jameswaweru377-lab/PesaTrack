package com.kedevjimmy.pesatrack.ingestion

import android.app.Application
import com.kedevjimmy.pesatrack.data.local.PesaTrackDatabase
import java.util.concurrent.CountDownLatch
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [33])
class IngestionStoreResetTest {
    @After fun leaveNothingBehind() = resetIngestionStores()

    /** A late read would open the finished test's database again and hand it to the next test. */
    @Test fun aReadStillRunningEndsBeforeTheReset() {
        val started = CountDownLatch(1)
        val reopened = AtomicBoolean(false)
        CoroutineScope(Dispatchers.IO).launch {
            started.countDown()
            Thread.sleep(600)
            PesaTrackDatabase.get(RuntimeEnvironment.getApplication())
            reopened.set(true)
        }
        started.await()
        resetIngestionStores()
        assertTrue("The reset must come after the late read, not before it", reopened.get())
    }
}
