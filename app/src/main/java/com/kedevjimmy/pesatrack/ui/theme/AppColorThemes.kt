package com.kedevjimmy.pesatrack.ui.theme

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter

/** Identity colors only. Money movement and status colors are deliberately independent. */
internal data class LightColorPalette(
    val primary: Color,
    val mid: Color,
    val deep: Color,
    val highlight: Color,
    val glow: Color,
    val canvas: Color,
    val soft: Color,
    val border: Color,
    val accent: Color
)

internal enum class AppColorTheme(
    val label: String,
    val description: String,
    val palette: LightColorPalette,
    /** Solid canvas without the decorative corner gradients. */
    val plainCanvas: Boolean = false
) {
    EMERALD("Emerald & Off-White", "Emerald green and cool off-white", LightColorPalette(
        Color(0xFF006B52), Color(0xFF047857), Color(0xFF006B52),
        Color(0xFFDDF3EA), Color(0xFFFFEBCF), Color(0xFFF7F9FC),
        Color(0xFFE7EDF2), Color(0xFFDCE5EC), Color(0xFF059669)
    ), plainCanvas = true),
    // Owner-approved v2 default (17 Dec 2026): near-black ink with one lime accent.
    LIME("Lime & Night", "Near-black and fresh lime", LightColorPalette(
        Color(0xFF0C0F0E), Color(0xFF2E3A36), Color(0xFF0C0F0E),
        Color(0xFFD4F55B), Color(0xFFE9F9B5), Color(0xFFF2F3EF),
        Color(0xFFE9ECE6), Color(0xFFE0E4DE), Color(0xFFD4F55B)
    ), plainCanvas = true),
    SAGE("Sage & Ivory", "Forest green and warm ivory", LightColorPalette(
        Color(0xFF123D2B), Color(0xFF326B49), Color(0xFF123D2B),
        Color(0xFFD4E8C8), Color(0xFFFFEBB0), Color(0xFFF8F8F3),
        Color(0xFFE8F1DF), Color(0xFFE5E9E3), Color(0xFFA9C98C)
    ), plainCanvas = true),
    COFFEE("Coffee & Cream", "Warm brown and cream", LightColorPalette(
        Color(0xFF68351D), Color(0xFF92502D), Color(0xFF4D291B),
        Color(0xFFEAD2BA), Color(0xFFFFE5CE), Color(0xFFFAF3EB),
        Color(0xFFF4E5D8), Color(0xFFE4D3C6), Color(0xFFC59572)
    )),
    ROSE("Rose & Blush", "Deep red and soft rose", LightColorPalette(
        Color(0xFF722D43), Color(0xFF98445C), Color(0xFF572337),
        Color(0xFFF4CFD7), Color(0xFFFFE4D7), Color(0xFFFFF5F5),
        Color(0xFFF9E5E9), Color(0xFFEBD5DB), Color(0xFFDA9BAA)
    )),
    OCEAN("Ocean & Mist", "Deep blue and pale aqua", LightColorPalette(
        Color(0xFF23435F), Color(0xFF376B8A), Color(0xFF183951),
        Color(0xFFCCE4F4), Color(0xFFD7F0EB), Color(0xFFF3F7FA),
        Color(0xFFE6EFF6), Color(0xFFD6E2EC), Color(0xFF98C5D8)
    )),
    PLUM("Plum & Lilac", "Muted purple and lavender", LightColorPalette(
        Color(0xFF49315E), Color(0xFF6E4D87), Color(0xFF382349),
        Color(0xFFE2D2F1), Color(0xFFF7E1EC), Color(0xFFF8F5FA),
        Color(0xFFF0E7F6), Color(0xFFE3D9ED), Color(0xFFC3A7DC)
    ));

    companion object {
        fun fromStored(value: String?): AppColorTheme =
            entries.firstOrNull { it.name == value } ?: EMERALD
    }
}

/** One process-local observable selection; save only the enum name, never financial data. */
internal object AppColorThemes {
    private const val PREFS = "pesatrack_appearance"
    private const val KEY = "light_color_theme"

    var selected by mutableStateOf(AppColorTheme.EMERALD)
        private set

    val palette: LightColorPalette get() = selected.palette

    private const val V2_KEY = "v2_palette_applied"

    /** One-time move off the old default (Sage, or nothing saved) onto Lime & Night. */
    internal fun v2Migrated(stored: String?, alreadyApplied: Boolean): String? =
        if (!alreadyApplied && (stored == null || stored == AppColorTheme.SAGE.name))
            AppColorTheme.LIME.name else stored

    private const val EMERALD_KEY = "emerald_palette_applied"

    internal fun emeraldMigrated(stored: String?, alreadyApplied: Boolean): String? =
        if (!alreadyApplied) AppColorTheme.EMERALD.name else stored

    fun load(context: Context) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val stored = prefs.getString(KEY, null)
        val migrated = v2Migrated(stored, prefs.getBoolean(V2_KEY, false))
        if (!prefs.getBoolean(V2_KEY, false)) {
            prefs.edit().putBoolean(V2_KEY, true).apply {
                if (migrated != stored) putString(KEY, migrated)
            }.apply()
        }
        val applied = prefs.getBoolean(EMERALD_KEY, false)
        val emerald = emeraldMigrated(migrated, applied)
        if (!applied) prefs.edit().putBoolean(EMERALD_KEY, true).putString(KEY, emerald).apply()
        selected = AppColorTheme.fromStored(emerald)
    }

    fun choose(context: Context, theme: AppColorTheme) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString(KEY, theme.name).apply()
        selected = theme
    }

    /** The Android launcher remains the permanent brand; non-default in-app marks follow the theme. */
    fun markColorFilter(): ColorFilter? =
        if (selected.plainCanvas) null else ColorFilter.tint(palette.mid)
}
