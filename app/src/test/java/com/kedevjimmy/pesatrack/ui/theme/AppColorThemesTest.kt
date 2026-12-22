package com.kedevjimmy.pesatrack.ui.theme

import android.content.Context
import com.kedevjimmy.pesatrack.ui.screens.BrownHomePalette
import com.kedevjimmy.pesatrack.ui.screens.HomeReferencePalette
import com.kedevjimmy.pesatrack.ui.screens.statementPalette
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.assertNotEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class AppColorThemesTest {
    private val context: Context get() = RuntimeEnvironment.getApplication()
    private val prefs get() = context.getSharedPreferences("pesatrack_appearance", Context.MODE_PRIVATE)

    @Before
    @After
    fun reset() {
        prefs.edit().clear().commit()
        AppColorThemes.load(context)
    }

    @Test
    fun missingOrUnknownValueFallsBackToEmerald() {
        assertEquals(AppColorTheme.EMERALD, AppColorThemes.selected)
        prefs.edit().putString("light_color_theme", "obsolete").commit()
        AppColorThemes.load(context)
        assertEquals(AppColorTheme.EMERALD, AppColorThemes.selected)
    }

    @Test
    fun aPreviouslySavedPaletteIsKeptAfterTheNewDefault() {
        prefs.edit().putString("light_color_theme", "SAGE").commit()
        AppColorThemes.load(context)
        assertEquals(AppColorTheme.SAGE, AppColorThemes.selected)
        assertTrue(AppColorTheme.LIME.plainCanvas)
        assertTrue(AppColorTheme.SAGE.plainCanvas)
        assertFalse(AppColorTheme.COFFEE.plainCanvas)
    }

    @Test
    fun allPalettesPersistAndUpdateSharedSurfacesWithoutChangingFinancialColors() {
        val income = PremiumVisualTokens.moneyIn
        val expense = PremiumVisualTokens.moneyOut
        val transfer = PremiumVisualTokens.transfer
        val categoryOther = CategoryIconPalette.other
        val primaries = AppColorTheme.entries.map { it.palette.primary }
        assertEquals(primaries.size, primaries.toSet().size)
        for (theme in AppColorTheme.entries) {
            AppColorThemes.choose(context, theme)
            assertEquals(theme.name, prefs.getString("light_color_theme", null))
            assertEquals(theme.palette.primary, PremiumVisualTokens.coffee)
            assertEquals(theme.palette.canvas, BrownHomePalette.canvas)
            assertEquals(theme.palette.canvas, HomeReferencePalette.canvas)
            assertEquals(theme.palette.primary, AuroraIndigo)
            assertEquals(theme.palette.soft, ProfileVisualColors.sand)
            assertEquals(theme.palette.primary, statementPalette.first())
            assertEquals(theme.palette.highlight, PremiumVisualTokens.transactionDetailLight.sage)
            assertEquals(theme.palette.primary, PremiumVisualTokens.transactionDetailLight.action)
            assertEquals(income, PremiumVisualTokens.moneyIn)
            assertEquals(expense, PremiumVisualTokens.moneyOut)
            assertEquals(transfer, PremiumVisualTokens.transfer)
            assertEquals(categoryOther, CategoryIconPalette.other)
            AppColorThemes.load(context)
            assertEquals(theme, AppColorThemes.selected)
        }
        assertNotEquals(AppColorTheme.SAGE, AppColorThemes.selected)
    }

    @Test
    fun v2MigrationMovesSageAndUnsetToLimeOnce() {
        assertEquals("LIME", AppColorThemes.v2Migrated(null, false))
        assertEquals("LIME", AppColorThemes.v2Migrated("SAGE", false))
        assertEquals("SAGE", AppColorThemes.v2Migrated("SAGE", true))
        assertEquals("GOLD", AppColorThemes.v2Migrated("GOLD", false))
    }

    @Test
    fun emeraldUpgradeThenManualChoice() {
        assertEquals("EMERALD", AppColorThemes.emeraldMigrated("LIME", false))
        assertEquals("EMERALD", AppColorThemes.emeraldMigrated("COFFEE", false))
        assertEquals("SAGE", AppColorThemes.emeraldMigrated("SAGE", true))
        assertEquals(PesaDesignTokens.emeraldCanvas, AppColorTheme.EMERALD.palette.canvas)
        assertEquals(PesaDesignTokens.emeraldHero, AppColorTheme.EMERALD.palette.accent)
    }

    @Test
    fun loadAppliesMigrationOnlyOnce() {
        prefs.edit().clear().putString("light_color_theme", "SAGE").commit()
        AppColorThemes.load(context)
        assertEquals(AppColorTheme.EMERALD, AppColorThemes.selected)
        AppColorThemes.choose(context, AppColorTheme.SAGE)
        AppColorThemes.load(context)
        assertEquals(AppColorTheme.SAGE, AppColorThemes.selected)
    }
}
