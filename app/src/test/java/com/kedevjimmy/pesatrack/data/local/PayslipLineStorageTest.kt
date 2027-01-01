package com.kedevjimmy.pesatrack.data.local

import android.app.Application
import android.content.Context
import com.kedevjimmy.pesatrack.domain.payroll.*
import com.kedevjimmy.pesatrack.ingestion.resetIngestionStores
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** Every kind of payslip line can be saved and read back. Invented figures. */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, manifest = Config.NONE, sdk = [28])
class PayslipLineStorageTest {
    private lateinit var app: Context
    @Before fun setup() { app = RuntimeEnvironment.getApplication(); clear() }
    @After fun clear() { resetIngestionStores(); app.deleteDatabase("pesatrack.db") }

    private fun draft(vararg lines: Pair<String, PayrollLineType>) = PayrollDraft("Example employer", "2026-12", 7_000_000,
        7_000_000 - 1_000L * lines.size, PayrollSource.MANUAL, lines.map { PayrollLine(it.first, it.second, PayrollLineRole.EMPLOYEE_DEDUCTION, 1_000) })

    @Test fun everyKindIsSavedAndReadBack() {
        val all = draft(*PayrollLineType.entries.map { "My ${it.name.lowercase()}" to it }.toTypedArray())
        val saved = PayrollJournalStore(app).save(all, true, null)
        assertEquals(PayrollLineType.entries, saved.draft.lines.map { it.type })
        assertEquals(all.lines.map { it.amountMinor }, saved.draft.lines.map { it.amountMinor })
        assertEquals(listOf(saved), PayrollJournalStore(app).records(10))
    }

    @Test fun aPrintedLabelIsKeptAndSavingAgainChangesNothing() {
        val store = PayrollJournalStore(app)
        val slip = draft("A.H.L." to PayrollLineType.HOUSING_LEVY, "Lunch club" to PayrollLineType.HOUSING_LEVY, "Union dues" to PayrollLineType.OTHER)
        val saved = store.save(slip, true, null)
        assertEquals(listOf("A.H.L.", "Affordable housing levy: Lunch club", "Union dues"), saved.draft.lines.map { it.label })
        assertEquals(PayrollLineType.OTHER, saved.draft.lines.last().type)
        assertEquals("The same payslip again is the same record", saved, store.save(slip, true, null))
        // Editing what was read back does not add the name twice.
        assertEquals(saved.draft.lines, store.save(saved.draft, true, saved).draft.lines)
    }

    @Test fun aDifferentPayslipForTheSameMonthIsStillRefused() {
        val store = PayrollJournalStore(app)
        store.save(draft("AHL" to PayrollLineType.HOUSING_LEVY), true, null)
        assertThrows(IllegalArgumentException::class.java) { store.save(draft("HELB" to PayrollLineType.STUDENT_LOAN), true, null) }
    }
}
