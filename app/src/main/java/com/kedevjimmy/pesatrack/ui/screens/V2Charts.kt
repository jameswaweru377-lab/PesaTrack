package com.kedevjimmy.pesatrack.ui.screens

/** One arc of the spending ring; [fraction] is the share of the total, 0..1. */
internal data class RingSlice(val label: String, val amountMinor: Long, val fraction: Float)

/**
 * Groups [spending] into at most [maxNamed] named slices plus one [otherLabel] slice.
 * Non-positive amounts are ignored, so the fractions always add up to 1 (or the list is empty).
 */
internal fun ringSlices(
    spending: List<Pair<String, Long>>, otherLabel: String, maxNamed: Int = 4
): List<RingSlice> {
    val positive = spending.filter { it.second > 0L }.sortedByDescending { it.second }
    val total = positive.sumOf { it.second }
    if (total <= 0L) return emptyList()
    val named = positive.take(maxNamed)
    val restMinor = positive.drop(maxNamed).sumOf { it.second }
    val all = named + if (restMinor > 0L) listOf(otherLabel to restMinor) else emptyList()
    return all.map { RingSlice(it.first, it.second, it.second.toFloat() / total.toFloat()) }
}
