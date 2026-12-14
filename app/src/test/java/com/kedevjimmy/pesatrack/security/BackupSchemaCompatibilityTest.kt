package com.kedevjimmy.pesatrack.security

import com.kedevjimmy.pesatrack.data.local.PesaTrackDatabase
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BackupSchemaCompatibilityTest {
    /**
     * If this fails, the database version went up without saying what the new
     * version added. Add an entry to BackupSchemaCompatibility.tablesAddedInSchema
     * (an empty list when only nullable columns were added), or every older
     * backup will be refused by the new app.
     */
    @Test fun everyDatabaseVersionIsDescribedForBackupRestore() {
        assertEquals(
            PesaTrackDatabase.DATABASE_VERSION,
            BackupSchemaCompatibility.newestDescribedSchema
        )
        val described = BackupSchemaCompatibility.tablesAddedInSchema.keys
        val expected = (BackupSchemaCompatibility.OLDEST_RESTORABLE_SCHEMA + 1)..PesaTrackDatabase.DATABASE_VERSION
        assertEquals(expected.toSet(), described)
    }

    @Test fun everySupportedOlderBackupCanUpgradeToTheCurrentSchema() {
        val current = PesaTrackDatabase.DATABASE_VERSION
        for (version in BackupSchemaCompatibility.OLDEST_RESTORABLE_SCHEMA until current) {
            assertTrue("schema $version", BackupSchemaCompatibility.canUpgrade(version, current))
        }
        assertFalse(BackupSchemaCompatibility.canUpgrade(current, current))
        assertFalse(BackupSchemaCompatibility.canUpgrade(BackupSchemaCompatibility.OLDEST_RESTORABLE_SCHEMA - 1, current))
        assertFalse(BackupSchemaCompatibility.canUpgrade(current + 1, current))
    }

    @Test fun aFutureVersionWithoutADescriptionIsRefusedNotGuessed() {
        val undescribed = BackupSchemaCompatibility.newestDescribedSchema + 1
        assertFalse(BackupSchemaCompatibility.canUpgrade(40, undescribed))
    }

    @Test fun upgradeAddsExactlyTheTablesIntroducedAfterTheBackup() {
        assertEquals(
            listOf("evidence_observations", "evidence_links", "evidence_link_audit", "fingerprint_conflicts"),
            BackupSchemaCompatibility.emptyTables(39, 41)
        )
        assertEquals(listOf("fingerprint_conflicts"), BackupSchemaCompatibility.emptyTables(40, 41))
    }
}
