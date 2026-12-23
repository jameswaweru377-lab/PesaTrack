package com.kedevjimmy.pesatrack.ui.screens

import android.content.Context
import androidx.core.app.NotificationManagerCompat
import com.kedevjimmy.pesatrack.R
import com.kedevjimmy.pesatrack.data.local.SmsAccessConsentStore
import com.kedevjimmy.pesatrack.domain.rules.SmartNoticeKind
import com.kedevjimmy.pesatrack.planning.BackupReminders
import com.kedevjimmy.pesatrack.planning.BillSchedules
import com.kedevjimmy.pesatrack.planning.PlanningReminders
import com.kedevjimmy.pesatrack.planning.ReviewAttentionReminders
import com.kedevjimmy.pesatrack.salary.SalaryReminders
import com.kedevjimmy.pesatrack.planning.SmartNoticePreferences
import com.kedevjimmy.pesatrack.security.AppLockManager
import com.kedevjimmy.pesatrack.security.StrongBiometrics
import java.util.Calendar

/** What looks after the money on this phone: the lock, the backup, the reminders and the messages. */
internal data class ProfileCare(
    val locked: Boolean, val fingerprint: Boolean, val backupMs: Long?, val reminders: Int,
    val alertsAllowed: Boolean, val smsOn: Boolean, val bankAlertsOn: Boolean
)

internal enum class CareNeed { LOCK, MESSAGES, BACKUP, OLD_BACKUP }

private const val BACKUP_GETS_OLD_MS = 31L * 86_400_000L

/** The one thing to look at first, or null when everything is looked after. */
internal fun nextCare(care: ProfileCare, nowMs: Long): CareNeed? = when {
    !care.locked -> CareNeed.LOCK
    !care.smsOn && !care.bankAlertsOn -> CareNeed.MESSAGES
    care.backupMs == null -> CareNeed.BACKUP
    nowMs - care.backupMs > BACKUP_GETS_OLD_MS -> CareNeed.OLD_BACKUP
    else -> null
}

internal fun readProfileCare(context: Context): ProfileCare {
    val lock = AppLockManager(context)
    return ProfileCare(
        locked = lock.isEnabled(),
        fingerprint = lock.isEnabled() && lock.isBiometricUnlockEnabled() && StrongBiometrics.available(context),
        backupMs = BackupReminders.lastVerifiedAt(context),
        reminders = remindersOn(context),
        alertsAllowed = NotificationManagerCompat.from(context).areNotificationsEnabled(),
        smsOn = SmsAccessConsentStore.canRead(context),
        bankAlertsOn = bankAlertsAllowed(context)
    )
}

internal fun bankAlertsAllowed(context: Context): Boolean =
    NotificationManagerCompat.getEnabledListenerPackages(context).contains(context.packageName)

/** Reminders switched on. Review reminders are silent while their style is off. Tips are not reminders. */
internal fun remindersOn(context: Context): Int {
    val smart = SmartNoticePreferences(context)
    val reviews = if (smart.mode() == "off") emptyList() else listOf(ReviewAttentionReminders.enabled(context),
        smart.enabled(SmartNoticeKind.PAYMENT), smart.enabled(SmartNoticeKind.ACCOUNT))
    return (reviews + listOf(BillSchedules(context).remindersEnabled(), salaryChecksOn(context),
        PlanningReminders.enabled(context, "budgets"), PlanningReminders.enabled(context, "goals"),
        BackupReminders.enabled(context))).count { it }
}

internal fun salaryChecksOn(context: Context): Boolean =
    SalaryReminders.preferences(context).getBoolean("salary_reminders_enabled", false)

internal fun swahiliGreeting(hour: Int): Int = when (hour) {
    in 5..11 -> R.string.pro_morning
    in 12..15 -> R.string.pro_afternoon
    in 16..18 -> R.string.pro_evening
    else -> R.string.pro_night
}

internal fun hourNow(): Int = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)

/** How the month looks. Missing details are mist, never sunshine. */
internal enum class MoneySky(val label: Int) { SUNNY(R.string.pro_sunny), CLOUDY(R.string.pro_cloudy), MISTY(R.string.pro_misty) }

internal fun moneySky(kind: ProfileMoneyHabitsKind): MoneySky = when (kind) {
    ProfileMoneyHabitsKind.LOOKING_GOOD -> MoneySky.SUNNY
    ProfileMoneyHabitsKind.AT_RISK -> MoneySky.CLOUDY
    ProfileMoneyHabitsKind.NEEDS_INFORMATION -> MoneySky.MISTY
}

/** The same limit [presentProfileMoneyHabits] uses to name what needs attention. */
internal fun checkSky(score: Int?): MoneySky = when {
    score == null -> MoneySky.MISTY
    score < 60 -> MoneySky.CLOUDY
    else -> MoneySky.SUNNY
}
