package com.kedevjimmy.pesatrack.documents

import android.net.Uri
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Test

/** Runs the packaged Python PDF libraries on Android, which host tests cannot do. Invented statements only. */
class OfflinePdfReaderDeviceTest {
    private val tools = InstrumentationRegistry.getInstrumentation()
    private val app = tools.targetContext

    private fun statement(name: String): Uri {
        val file = File(app.cacheDir, name)
        tools.context.assets.open(name).use { input -> file.outputStream().use(input::copyTo) }
        return Uri.fromFile(file)
    }

    @Test fun readsAnOpenStatement() {
        assertEquals(4, OfflineMpesaPdfReader.inspect(app, statement("invented-mpesa-open.pdf"), "").lines.size)
    }

    @Test fun readsALockedStatementWithItsPassword() {
        assertEquals(4, OfflineMpesaPdfReader.inspect(app, statement("invented-mpesa-locked.pdf"), "invented-opening-pass").lines.size)
    }

    @Test(expected = StatementPdfOpeningPasswordRequiredException::class)
    fun asksForThePasswordOfALockedStatement() {
        OfflineMpesaPdfReader.inspect(app, statement("invented-mpesa-locked.pdf"), "")
    }
}
