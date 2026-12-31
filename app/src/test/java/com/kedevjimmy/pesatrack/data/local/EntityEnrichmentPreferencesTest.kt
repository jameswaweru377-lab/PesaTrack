package com.kedevjimmy.pesatrack.data.local

import android.content.Context
import org.junit.Assert.assertFalse
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class EntityEnrichmentPreferencesTest {
    @Test
    fun onlineLookupStaysOffEvenWhenAnOlderVersionSavedItOn() {
        val context: Context = RuntimeEnvironment.getApplication()
        context.getSharedPreferences("entity_enrichment_preferences", Context.MODE_PRIVATE)
            .edit().putBoolean("online_lookup_enabled", true).commit()
        val preferences = EntityEnrichmentPreferences.get(context)
        preferences.setOnlineLookupEnabled(true)
        assertFalse(preferences.isOnlineLookupEnabled())
    }
}
