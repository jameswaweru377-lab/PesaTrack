package com.kedevjimmy.pesatrack.documents

import com.kedevjimmy.pesatrack.domain.model.UserFacingError
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MpesaPdfRefusalTest {
    @Test fun everyReasonReachesTheScreenWithItsCode() {
        val engine = listOf(File("src/main/python"), File("app/src/main/python")).first { it.isDirectory }
        val codes = listOf("mpesa_pdf_engine.py", "mpesa_wallet_reconcile.py").flatMap { name ->
            Regex("""ValueError\(['"]([a-z_]+)['"]\)""").findAll(File(engine, name).readText()).map { it.groupValues[1] }
        }
        assertTrue(codes.size > 20)
        codes.forEach { code ->
            val text = MpesaPdfRefusal.explain(code)
            assertTrue(text.endsWith("(Code: $code)"))
            assertEquals(text, UserFacingError.message(IllegalArgumentException(text), "fallback"))
        }
    }

    @Test fun anythingElseIsNeverShown() {
        assertFalse(MpesaPdfRefusal.explain("JANE 0700 000 000").contains("JANE"))
        assertTrue(MpesaPdfRefusal.explain("").endsWith("(Code: unknown)"))
    }
}
