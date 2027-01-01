package com.kedevjimmy.pesatrack.ui.screens

import com.kedevjimmy.pesatrack.data.local.DebtAccountSnapshot
import com.kedevjimmy.pesatrack.data.local.DebtBalanceQuality
import com.kedevjimmy.pesatrack.domain.model.CheckedMoney
import com.kedevjimmy.pesatrack.domain.rules.LedgerClock
import com.kedevjimmy.pesatrack.domain.rules.SalaryForecastCommitment
import java.util.concurrent.TimeUnit

/** Drawn on a 390 by 121 board. The front of the matatu is today; the flag is payday. */
internal data class PlanRoad(val front: Float, val pins: List<PlanRoadPin>, val hasPayday: Boolean)
internal data class PlanRoadPin(val x: Float, val y: Float, val label: String)

internal const val PLAN_ROAD_FLAG = 352f
private const val FRONT_AT_START = 104f
private const val FRONT_AT_PAYDAY = 344f
private const val PIN_GAP = 16f

/** [paydayMs] is a payday the person confirmed. Bills stand at their dates; a crowded one is left to the list below. */
internal fun planRoad(nowMs: Long, cycleStartMs: Long?, paydayMs: Long?, bills: List<SalaryForecastCommitment>): PlanRoad {
    if (paydayMs == null) return PlanRoad(130f, emptyList(), false)
    val today = planDay(nowMs)
    val payday = planDay(paydayMs)
    val start = cycleStartMs?.let(::planDay)?.takeIf { it <= today } ?: today
    val share = if (payday <= start) 1f else ((today - start).toFloat() / (payday - start)).coerceIn(0f, 1f)
    val front = FRONT_AT_START + (FRONT_AT_PAYDAY - FRONT_AT_START) * share
    val first = front + PIN_GAP
    val last = PLAN_ROAD_FLAG - 22f
    if (first > last || payday <= today) return PlanRoad(front, emptyList(), true)
    val pins = mutableListOf<PlanRoadPin>()
    bills.mapNotNull { bill -> bill.dueEpochMs?.let { planDay(it) to bill.label } }.sortedBy { it.first }.forEach { (due, label) ->
        val ahead = (due.coerceIn(today, payday) - today).toFloat() / (payday - today)
        val x = (front + (PLAN_ROAD_FLAG - front) * ahead).coerceIn(first, last)
        if (pins.isEmpty() || x - pins.last().x >= PIN_GAP)
            pins += PlanRoadPin(x, if (pins.size % 2 == 0) 46f else 72f, label)
    }
    return PlanRoad(front, pins, true)
}

/** The day in Kenya, counted from 1970. */
internal fun planDay(atMs: Long): Long =
    Math.floorDiv(atMs + LedgerClock.zone.getOffset(atMs), TimeUnit.DAYS.toMillis(1))

internal enum class PlanDebtState { OWED, UNSURE, CLEAR, NONE }
internal data class PlanDebts(val state: PlanDebtState, val owedMinor: Long = 0L, val estimated: Boolean = false)

/** An amount is given only when every open debt has one. "Nothing owed" needs a message that says so. */
internal fun planDebts(accounts: List<DebtAccountSnapshot>): PlanDebts {
    val open = accounts.filter { it.isActive }
    if (open.isEmpty()) return PlanDebts(if (accounts.any { it.isSettled }) PlanDebtState.CLEAR else PlanDebtState.NONE)
    val total = CheckedMoney.orNull { CheckedMoney.sum(open.asSequence().map { it.outstandingMinor }) }
    if (total == null || open.any {
            it.outstandingMinor <= 0L || it.hasUnresolvedDrawdown || it.balanceQuality == DebtBalanceQuality.UNKNOWN
        }) return PlanDebts(PlanDebtState.UNSURE)
    return PlanDebts(PlanDebtState.OWED, total, open.any { it.balanceQuality == DebtBalanceQuality.ESTIMATED })
}

/** The start of the first or of the last day of this month in Kenya. */
internal fun monthEdge(nowMs: Long, last: Boolean): Long = java.util.Calendar.getInstance(com.kedevjimmy.pesatrack.domain.rules.LedgerClock.zone).apply {
    timeInMillis = nowMs
    set(java.util.Calendar.DAY_OF_MONTH, if (last) getActualMaximum(java.util.Calendar.DAY_OF_MONTH) else 1)
    set(java.util.Calendar.HOUR_OF_DAY, 0); set(java.util.Calendar.MINUTE, 0); set(java.util.Calendar.SECOND, 0); set(java.util.Calendar.MILLISECOND, 0)
}.timeInMillis
