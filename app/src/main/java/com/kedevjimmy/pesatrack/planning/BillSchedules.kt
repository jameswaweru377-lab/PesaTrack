package com.kedevjimmy.pesatrack.planning

import com.kedevjimmy.pesatrack.domain.model.ReviewState
import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.work.*
import com.kedevjimmy.pesatrack.MainActivity
import com.kedevjimmy.pesatrack.data.local.*
import com.kedevjimmy.pesatrack.domain.model.MoneyDirection
import com.kedevjimmy.pesatrack.domain.model.RulePreset
import com.kedevjimmy.pesatrack.domain.model.SmartRule
import com.kedevjimmy.pesatrack.domain.rules.LedgerClock
import com.kedevjimmy.pesatrack.domain.rules.SmartRuleEngine
import com.kedevjimmy.pesatrack.domain.rules.PhoneAlertPolicy
import com.kedevjimmy.pesatrack.domain.rules.BillNotificationCopy
import com.kedevjimmy.pesatrack.domain.model.TransactionCategory
import java.util.Calendar
import java.util.concurrent.TimeUnit

/** Source-compatible scheduling API; the type is owned by the pure domain layer. */
typealias BillCadence = com.kedevjimmy.pesatrack.domain.planning.BillCadence

data class BillScheduleConfig(
    val cadence: BillCadence,
    val dueDay: Int?,
    val dueDayOfWeek: Int?,
    val reminders: Boolean
)

data class BillQuestion(
    val rule: SmartRule, val transactionId: Long, val payee: String, val amountMinor: Long, val paymentKey: String
)

private const val DAY_MS = 86_400_000L

data class ScheduledBill(
    val rule: SmartRule,
    val remainingMinor: Long,
    val dueDay: Int?,
    val reminders: Boolean,
    val cadence: BillCadence = BillCadence.MONTHLY,
    val dueDayOfWeek: Int? = null,
    val expectedMinor: Long = 0L,
    val paidMinor: Long = 0L,
    val dueThisMonth: Boolean = false,
    val nextDueEpochMs: Long? = null
)

/**
 * User-defined bill schedules.
 *
 * A repeated transaction is not a bill by itself. Only rules explicitly accepted
 * as OTHER_RECURRING are eligible, and a due schedule is required before the bill
 * appears in Upcoming bills. Payment status is always derived from the trusted
 * ledger for the calendar month being viewed.
 */
class BillSchedules(private val context: Context) {
    private val prefs =
        context.getSharedPreferences(
            "bill_schedules",
            Context.MODE_PRIVATE
        )

    fun globalReminderLeadDays(): Int =
        prefs.getInt(
            "global_reminder_lead_days",
            3
        ).coerceIn(1, 30)

    fun remindersEnabled(): Boolean =
        prefs.getBoolean("reminders_allowed", true) && (globalRemindersEnabled() || list().any { it.reminders })

    fun globalRemindersEnabled(): Boolean =
        prefs.getBoolean(
            "global_reminders_enabled",
            false
        )

    fun setGlobalReminderLeadDays(
        days: Int,
        enable: Boolean = true
    ) {
        prefs.edit().putBoolean("reminders_allowed", enable).apply()
        require(days in 1..30) {
            "Reminder lead days must be between 1 and 30."
        }
        prefs.edit()
            .putInt(
                "global_reminder_lead_days",
                days
            )
            .putBoolean(
                "global_reminders_enabled",
                enable
            )
            .apply()
        schedule(context)
        LedgerUpdateBus.notifyChanged()
    }

    fun config(ruleId: String): BillScheduleConfig {
        val cadence =
            runCatching {
                BillCadence.valueOf(
                    prefs.getString(
                        "cadence:$ruleId",
                        BillCadence.MONTHLY.name
                    ) ?: BillCadence.MONTHLY.name
                )
            }.getOrDefault(BillCadence.MONTHLY)

        return BillScheduleConfig(
            cadence = cadence,
            dueDay =
                prefs.getInt("day:$ruleId", 0)
                    .takeIf { it in 1..31 },
            dueDayOfWeek =
                prefs.getInt("weekday:$ruleId", 0)
                    .takeIf {
                        it in Calendar.SUNDAY..Calendar.SATURDAY
                    },
            reminders =
                prefs.getBoolean(
                    "enabled:$ruleId",
                    false
                )
        )
    }

    /** All user-defined bills, with status calculated for the month containing [now]. */
    fun list(
        now: Long = System.currentTimeMillis()
    ): List<ScheduledBill> {
        val trusted =
            TransactionStore.get(context)
                .activitySnapshot(now)
                .trustedTransactions

        val explicitBillRules = RuleStore.get(context)
            .listRules(true)
            .filter {
                it.direction == MoneyDirection.EXPENSE &&
                    it.preset == RulePreset.OTHER_RECURRING &&
                    (it.plannedAmountMinor ?: 0L) > 0L &&
                    isExplicitBill(it.id)
            }
        val ahead = aheadBefore(explicitBillRules, monthStart(now), now)
        return explicitBillRules
            .map { rule ->
                buildScheduledBill(
                    rule = rule,
                    trusted = trusted,
                    monthReference = now,
                    candidateBillRules = explicitBillRules,
                    ahead = ahead[rule.id] ?: 0L
                )
            }
            .sortedWith(
                compareBy<ScheduledBill> {
                    it.nextDueEpochMs
                        ?: Long.MAX_VALUE
                }.thenBy {
                    it.rule.displayLabel
                        ?: it.rule.name
                }
            )
    }

    /**
     * Rules accepted using older Plan versions might lack an explicit due
     * schedule. Don't silently call them bills or create a guessed due date:
     * offer a one-time completion flow instead.
     */
    fun unconfiguredRecurringRules(): List<SmartRule> =
        RuleStore.get(context).listRules(true).filter {
            it.direction == MoneyDirection.EXPENSE &&
                it.preset == RulePreset.OTHER_RECURRING &&
                (it.plannedAmountMinor ?: 0L) > 0L &&
                !isExplicitBill(it.id)
        }

    /** Bills that are scheduled in the current month and still have money due. */
    fun upcomingThisMonth(
        now: Long = System.currentTimeMillis()
    ): List<ScheduledBill> =
        list(now).filter {
            it.dueThisMonth &&
                it.remainingMinor > 0L
        }

    fun saveSchedule(
        ruleId: String,
        cadence: BillCadence,
        dueDay: Int? = null,
        dueDayOfWeek: Int? = null,
        enabled: Boolean
    ) {
        when (cadence) {
            BillCadence.MONTHLY ->
                require(dueDay != null && dueDay in 1..31) {
                    "Choose a monthly due day."
                }
            BillCadence.WEEKLY ->
                require(
                    dueDayOfWeek != null &&
                        dueDayOfWeek in
                        Calendar.SUNDAY..
                            Calendar.SATURDAY
                ) {
                    "Choose a weekly due day."
                }
        }

        prefs.edit()
            .putBoolean(
                "bill:$ruleId",
                true
            )
            .putString(
                "cadence:$ruleId",
                cadence.name
            )
            .apply {
                if (cadence == BillCadence.MONTHLY) {
                    putInt(
                        "day:$ruleId",
                        requireNotNull(dueDay)
                    )
                    remove("weekday:$ruleId")
                } else {
                    putInt(
                        "weekday:$ruleId",
                        requireNotNull(
                            dueDayOfWeek
                        )
                    )
                    remove("day:$ruleId")
                }
            }
            .putBoolean(
                "enabled:$ruleId",
                enabled
            )
            .apply()

        if (!enabled) {
            (
                context.getSystemService(
                    Context.NOTIFICATION_SERVICE
                ) as NotificationManager
            ).cancel(ruleId, 921)
        }

        schedule(context)
        LedgerUpdateBus.notifyChanged()
    }

    /** Backward-compatible monthly reminder save. */
    fun save(
        ruleId: String,
        day: Int,
        enabled: Boolean
    ) {
        saveSchedule(
            ruleId = ruleId,
            cadence = BillCadence.MONTHLY,
            dueDay = day,
            enabled = enabled
        )
    }

    fun remove(ruleId: String) {
        prefs.edit()
            .remove("bill:$ruleId")
            .remove("cadence:$ruleId")
            .remove("day:$ruleId")
            .remove("weekday:$ruleId")
            .remove("enabled:$ruleId")
            .apply()
        (
            context.getSystemService(
                Context.NOTIFICATION_SERVICE
            ) as NotificationManager
        ).cancel(ruleId, 921)
        LedgerUpdateBus.notifyChanged()
    }

    fun notifyDue() {
        if (!prefs.getBoolean("reminders_allowed", true)) return
        if (Calendar.getInstance().get(Calendar.HOUR_OF_DAY) !in 8..20) return
        if (!PhoneNotificationChannels.canPost(context)) return

        val manager =
            context.getSystemService(
                Context.NOTIFICATION_SERVICE
            ) as NotificationManager
        PhoneNotificationChannels.ensure(context, PhoneAlertPolicy.BILL_CHANNEL, "Upcoming bills")

        val now = Calendar.getInstance()

        val globalReminderOn =
            globalRemindersEnabled()
        val leadDays =
            globalReminderLeadDays()

        list(now.timeInMillis)
            .filter {
                (
                    it.reminders ||
                        globalReminderOn
                    ) &&
                    it.dueThisMonth &&
                    it.remainingMinor > 0L
            }
            .forEach { bill ->
                    val planned =
                        bill.rule.plannedAmountMinor
                            ?: return@forEach
                    val config =
                        config(bill.rule.id)
                    val paidOccurrences =
                        if (planned > 0L) {
                            (
                                bill.paidMinor /
                                    planned
                                ).toInt()
                        } else {
                            0
                        }

                    occurrenceDates(
                        config,
                        now.timeInMillis
                    )
                        .drop(paidOccurrences)
                        .forEach { dueEpochMs ->
                            val delta =
                                dueEpochMs -
                                    now.timeInMillis
                            if (
                                delta !in
                                0..
                                    TimeUnit.DAYS
                                        .toMillis(
                                            leadDays.toLong()
                                        )
                            ) {
                                return@forEach
                            }

                            val key =
                                "sent:" +
                                    bill.rule.id +
                                    ":" +
                                    dueEpochMs
                            if (
                                prefs.getBoolean(
                                    key,
                                    false
                                )
                            ) {
                                return@forEach
                            }

                            val open =
                                PendingIntent
                                    .getActivity(
                                        context,
                                        921,
                                        Intent(
                                            context,
                                            MainActivity::class.java
                                        )
                                            .putExtra(
                                                OPEN_BILLS,
                                                true
                                            )
                                            .addFlags(
                                                Intent.FLAG_ACTIVITY_SINGLE_TOP
                                            ),
                                        PendingIntent.FLAG_IMMUTABLE or
                                            PendingIntent.FLAG_UPDATE_CURRENT
                                    )

                            val category = bill.rule.category
                            val notice = PhoneNoticeDesign.apply(
                                NotificationCompat.Builder(context, PhoneAlertPolicy.BILL_CHANNEL),
                                context,
                                BillNotificationCopy.badge(category),
                                BillNotificationCopy.headline(category),
                                BillNotificationCopy.merchant(bill.rule.displayLabel, bill.rule.name) +
                                    " • " + BillNotificationCopy.dueLabel(now.timeInMillis, dueEpochMs),
                                "View bill",
                                if (category == TransactionCategory.RENT) PhoneNoticeDesign.Illustration.HOME
                                else PhoneNoticeDesign.Illustration.BELL,
                                open,
                                supportingText = BillNotificationCopy.description(category)
                            ).setAutoCancel(true)
                                .setPriority(NotificationCompat.PRIORITY_HIGH)
                                .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
                                .setPublicVersion(PhoneNotificationChannels.privatePublicVersion(
                                    context, PhoneAlertPolicy.BILL_CHANNEL
                                )).build()
                            try {
                                manager.notify(bill.rule.id + dueEpochMs, 921, notice)
                                LocalNotificationInboxStore.record(context,
                                    "bill:${bill.rule.id}:$dueEpochMs", "BILLS",
                                    BillNotificationCopy.headline(category),
                                    "Review your upcoming payment.", "bills")
                            } catch (_: SecurityException) {
                                return@forEach
                            }
                            prefs.edit()
                                .putBoolean(
                                    key,
                                    true
                                )
                                .apply()
                        }
            }
    }

    private fun isExplicitBill(
        ruleId: String
    ): Boolean =
        prefs.getBoolean(
            "bill:$ruleId",
            false
        ) ||
            prefs.contains(
                "day:$ruleId"
            ) ||
            prefs.contains(
                "weekday:$ruleId"
            )

    /** What counts towards each of [bills] in the Kenyan calendar month before [now]. */
    fun paidLastMonth(bills: List<ScheduledBill>, now: Long): Map<String, Long> {
        val month = monthStart(now)
        val monthStart = month.timeInMillis
        val lastMonth = (month.clone() as Calendar).apply { add(Calendar.MONTH, -1) }
        val trusted = TransactionStore.get(context).activitySnapshotBetween(
            lastMonth.timeInMillis, monthStart, now, LedgerClock.zone, performMaintenance = false
        ).trustedTransactions
        val rules = bills.map { it.rule }
        val ahead = aheadBefore(rules, lastMonth, now)
        return rules.associate {
            it.id to counted(it, lastMonth.timeInMillis, paidMinor(it, trusted, rules) + (ahead[it.id] ?: 0L))
        }
    }

    private fun monthStart(at: Long): Calendar = Calendar.getInstance(LedgerClock.zone).apply {
        timeInMillis = at
        set(Calendar.DAY_OF_MONTH, 1)
        set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
    }

    /** What each bill had already been paid ahead when [month] began, from the three months before. */
    private fun aheadBefore(rules: List<SmartRule>, month: Calendar, now: Long): Map<String, Long> {
        if (rules.isEmpty()) return emptyMap()
        val starts = (3 downTo 0).map { back ->
            (month.clone() as Calendar).apply { add(Calendar.MONTH, -back) }.timeInMillis
        }
        val trusted = TransactionStore.get(context).activitySnapshotBetween(
            starts.first(), starts.last(), now, LedgerClock.zone, performMaintenance = false
        ).trustedTransactions
        return rules.associate { rule ->
            val config = config(rule.id)
            val each = rule.plannedAmountMinor ?: 0L
            rule.id to BillAdvancePolicy.ahead(starts.zipWithNext { from, to ->
                each * occurrenceDates(config, from).size to counted(rule, from, paidMinor(
                    rule, trusted.filter { it.occurredAtEpochMs >= from && it.occurredAtEpochMs < to }, rules))
            }, each)
        }
    }

    private fun paidMinor(
        rule: SmartRule, trusted: List<StoredTransaction>, candidates: List<SmartRule>
    ): Long {
        val otherNames = prefs.getStringSet("names:${rule.id}", emptySet()).orEmpty()
        return trusted.filter {
            it.direction == MoneyDirection.EXPENSE.name && (BillPaymentMatchingPolicy.matches(
                transactionRuleId = it.ruleId, rule = rule, counterparty = it.counterparty,
                counterpartyPhone = it.counterpartyPhone, amountMinor = it.amountMinor,
                candidateBills = candidates
            ) || (it.ruleId.isNullOrBlank() && payeeKey(it.counterparty) in otherNames))
        }.sumOf { it.amountMinor }
    }

    private fun payeeKey(name: String?): String = name.orEmpty().trim().lowercase().replace(Regex("\\s+"), " ")

    private fun markKey(ruleId: String, at: Long): String = monthStart(at).let {
        "mark:$ruleId:${it.get(Calendar.YEAR)}-${it.get(Calendar.MONTH) + 1}"
    }

    /** [paid] plus what the person said by hand about that month, in whole bills. */
    private fun counted(rule: SmartRule, month: Long, paid: Long): Long =
        (paid + prefs.getInt(markKey(rule.id, month), 0) * (rule.plannedAmountMinor ?: 0L)).coerceAtLeast(0L)

    /** "Already paid": one more of this month's bills counts as paid. No money moves. */
    fun markPaid(ruleId: String, now: Long = System.currentTimeMillis()) = mark(ruleId, now, 1)

    /** "Not paid": as many are taken back as it takes for one to be asked for again. */
    fun markNotPaid(bill: ScheduledBill, now: Long = System.currentTimeMillis()) {
        val each = bill.rule.plannedAmountMinor?.takeIf { it > 0L } ?: return
        val over = bill.paidMinor - (bill.expectedMinor - each)
        if (over > 0L) mark(bill.rule.id, now, -((over + each - 1L) / each).toInt())
    }

    private fun mark(ruleId: String, now: Long, steps: Int) {
        val key = markKey(ruleId, now)
        prefs.edit().putInt(key, prefs.getInt(key, 0) + steps).apply()
        LedgerUpdateBus.notifyChanged()
    }

    /**
     * One recent payment close to an unpaid bill, sent to a name the app does not know for it. Near the
     * end of a month the next month's bill is asked about too, because people pay early.
     */
    fun question(now: Long = System.currentTimeMillis()): BillQuestion? {
        val bills = list(now)
        if (bills.isEmpty()) return null
        val recent = TransactionStore.get(context).activitySnapshotBetween(
            now - 10 * DAY_MS, now + 1L, now, LedgerClock.zone, performMaintenance = false
        ).trustedTransactions.sortedByDescending { it.occurredAtEpochMs }
        val said = prefs.getStringSet("not_a_bill", emptySet()).orEmpty()
        val rules = bills.map { it.rule }
        val nextMonth = monthStart(now).apply { add(Calendar.MONTH, 1) }.timeInMillis
        for (bill in bills) {
            val each = bill.rule.plannedAmountMinor ?: continue
            val next = occurrenceDates(config(bill.rule.id), nextMonth).firstOrNull()
            val wanted = bill.expectedMinor + if (next != null && next - now <= 10 * DAY_MS) each else 0L
            if (bill.paidMinor >= wanted) continue
            val payment = recent.firstOrNull {
                it.direction == MoneyDirection.EXPENSE.name && it.ruleId.isNullOrBlank() &&
                    !it.counterparty.isNullOrBlank() && it.fingerprintKey() !in said &&
                    it.amountMinor in (each - each / 10)..(each + each / 10) &&
                    (it.reviewState != ReviewState.USER_CLASSIFIED.name || it.category == bill.rule.category.name) &&
                    rules.none { rule -> paidMinor(rule, listOf(it), rules) > 0L }
            } ?: continue
            return BillQuestion(bill.rule, payment.id, payment.counterparty.orEmpty(), payment.amountMinor, payment.fingerprintKey())
        }
        return null
    }

    /** Yes links the payment to the bill and keeps the name for next time; no stops asking about it. */
    fun answer(question: BillQuestion, yes: Boolean) {
        if (yes) {
            val key = "names:${question.rule.id}"
            prefs.edit().putStringSet(key, prefs.getStringSet(key, emptySet()).orEmpty() + payeeKey(question.payee)).apply()
            if (!TransactionStore.get(context).applyRuleToTransaction(question.transactionId, question.rule))
                LedgerUpdateBus.notifyChanged()
        } else {
            prefs.edit().putStringSet("not_a_bill", prefs.getStringSet("not_a_bill", emptySet()).orEmpty() + question.paymentKey).apply()
            LedgerUpdateBus.notifyChanged()
        }
    }

    // A row id can be reused after a restore; the time and amount cannot point at another payment.
    private fun StoredTransaction.fingerprintKey(): String = "$occurredAtEpochMs:$amountMinor"

    private fun buildScheduledBill(
        rule: SmartRule,
        trusted:
            List<StoredTransaction>,
        monthReference: Long,
        candidateBillRules: List<SmartRule>,
        ahead: Long
    ): ScheduledBill {
        val config = config(rule.id)
        val occurrenceDates =
            occurrenceDates(
                config,
                monthReference
            )
        val planned =
            rule.plannedAmountMinor
                ?: 0L
        val expected =
            planned *
                occurrenceDates.size
        val paid = counted(rule, monthReference, paidMinor(rule, trusted, candidateBillRules) + ahead)
        val remaining =
            (expected - paid)
                .coerceAtLeast(0L)

        val paidOccurrences =
            if (planned > 0L) {
                (paid / planned)
                    .toInt()
                    .coerceAtMost(
                        occurrenceDates.size
                    )
            } else {
                0
            }

        return ScheduledBill(
            rule = rule,
            remainingMinor = remaining,
            dueDay = config.dueDay,
            reminders = config.reminders,
            cadence = config.cadence,
            dueDayOfWeek =
                config.dueDayOfWeek,
            expectedMinor = expected,
            paidMinor = paid,
            dueThisMonth =
                occurrenceDates
                    .isNotEmpty(),
            nextDueEpochMs =
                occurrenceDates
                    .drop(
                        paidOccurrences
                    )
                    .firstOrNull()
        )
    }

    private fun occurrenceDates(
        config: BillScheduleConfig,
        monthReference: Long
    ): List<Long> {
        val month =
            Calendar.getInstance()
                .apply {
                    timeInMillis =
                        monthReference
                    set(
                        Calendar.DAY_OF_MONTH,
                        1
                    )
                    set(
                        Calendar.HOUR_OF_DAY,
                        23
                    )
                    set(
                        Calendar.MINUTE,
                        59
                    )
                    set(
                        Calendar.SECOND,
                        0
                    )
                    set(
                        Calendar.MILLISECOND,
                        0
                    )
                }

        return when (
            config.cadence
        ) {
            BillCadence.MONTHLY -> {
                val dueDay =
                    config.dueDay
                        ?: return emptyList()
                listOf(
                    (
                        month.clone()
                            as Calendar
                        ).apply {
                            set(
                                Calendar.DAY_OF_MONTH,
                                minOf(
                                    dueDay,
                                    getActualMaximum(
                                        Calendar.DAY_OF_MONTH
                                    )
                                )
                            )
                        }.timeInMillis
                )
            }

            BillCadence.WEEKLY -> {
                val dayOfWeek =
                    config.dueDayOfWeek
                        ?: return emptyList()
                val dates =
                    mutableListOf<Long>()
                val cursor =
                    month.clone()
                        as Calendar
                val targetMonth =
                    month.get(
                        Calendar.MONTH
                    )
                while (
                    cursor.get(
                        Calendar.MONTH
                    ) == targetMonth
                ) {
                    if (
                        cursor.get(
                            Calendar.DAY_OF_WEEK
                        ) == dayOfWeek
                    ) {
                        dates +=
                            cursor
                                .timeInMillis
                    }
                    cursor.add(
                        Calendar.DAY_OF_MONTH,
                        1
                    )
                }
                dates
            }
        }
    }

    companion object {
        const val OPEN_BILLS =
            "open_bills"

        fun schedule(
            context: Context
        ) {
            WorkManager
                .getInstance(context)
                .enqueueUniquePeriodicWork(
                    "bill-reminders",
                    ExistingPeriodicWorkPolicy.KEEP,
                    PeriodicWorkRequestBuilder<
                        BillReminderWorker
                        >(
                        12,
                        TimeUnit.HOURS
                    ).build()
                )
        }
    }
}

class BillReminderWorker(
    context: Context,
    params: WorkerParameters
) : Worker(context, params) {
    override fun doWork(): Result =
        try {
            BillSchedules(
                applicationContext
            ).notifyDue()
            Result.success()
        } catch (
            e: Exception
        ) {
            Result.retry()
        }
}
