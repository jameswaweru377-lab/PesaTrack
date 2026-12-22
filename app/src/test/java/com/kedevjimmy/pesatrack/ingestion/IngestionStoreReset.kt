package com.kedevjimmy.pesatrack.ingestion

import com.kedevjimmy.pesatrack.data.local.*

/** A fresh Robolectric application must not reuse a prior fixture's database through a cached store. */
internal fun resetIngestionStores() {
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
