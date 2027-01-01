package com.kedevjimmy.pesatrack.ingestion

import com.kedevjimmy.pesatrack.data.local.*

/** A fresh Robolectric application must not reuse a prior fixture's database through a cached store. */
internal fun resetIngestionStores() {
    waitForBackgroundReads()
    PesaTrackDatabase.resetForTests()
    listOf(
        FinancialMessageIngestionCoordinator::class.java, FinancialIngestionDiagnosticsStore::class.java,
        MessageLabStore::class.java, FinancialUnderstandingStore::class.java, BudgetStore::class.java,
        CategoryStore::class.java, CycleProtectionStore::class.java, DebtStore::class.java,
        EntityEnrichmentCacheStore::class.java, EntityEnrichmentCoordinator::class.java,
        IdentityGraphStore::class.java, InvestmentStore::class.java, PayCycleStore::class.java,
        PaydaySnapshotStore::class.java, PersonalLearningStore::class.java, RecurringPatternStore::class.java,
        RelationshipReviewStore::class.java, RuleStore::class.java, SavingGoalMetadataStore::class.java
    ).forEach { type ->
        type.declaredFields.firstOrNull { it.name == "instance" }?.apply {
            isAccessible = true
            set(null, null)
        }
    }
}

/** Closing a page cannot stop a read already running, and that read could open the old database again after the reset. */
private fun waitForBackgroundReads() {
    val giveUpAt = System.nanoTime() + 20_000_000_000L
    while (true) {
        val running = Thread.getAllStackTraces().filter { (thread, stack) ->
            thread.name.startsWith("DefaultDispatcher-worker") && stack.any { it.className.startsWith("com.kedevjimmy.pesatrack") }
        }
        if (running.isEmpty()) return
        check(System.nanoTime() < giveUpAt) { "A background read never finished: ${running.values.first().joinToString("\n")}" }
        Thread.sleep(10)
    }
}
