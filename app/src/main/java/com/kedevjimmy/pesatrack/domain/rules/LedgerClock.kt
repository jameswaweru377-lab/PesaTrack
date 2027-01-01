package com.kedevjimmy.pesatrack.domain.rules

import java.util.Calendar
import java.util.TimeZone

/** The ledger's days and months follow Kenya, whatever zone the phone is set to. Kenya has no summer time. */
object LedgerClock {
    private const val KENYA = "Africa/Nairobi"
    val zone: TimeZone get() = TimeZone.getTimeZone(KENYA)

    @Volatile private var phoneZone: TimeZone? = null

    /**
     * Makes Kenyan time the default for the whole app, so every date agrees. Android puts the phone's own zone back
     * when the person changes it, so this runs at start, on each return to the app and on that change, which names
     * the [changedTo] zone.
     */
    @Synchronized fun useKenyanTime(changedTo: String? = null) {
        val current = TimeZone.getDefault() // rules-allow: device-time-zone owner approved, remembers where the phone is, 2027-01-01
        if (changedTo != null) phoneZone = TimeZone.getTimeZone(changedTo)
        else if (phoneZone == null || current.id != KENYA) phoneZone = current
        TimeZone.setDefault(zone)
    }

    /** The hour where the person is, so that no reminder comes in their night. */
    fun phoneHour(atEpochMs: Long = System.currentTimeMillis()): Int =
        Calendar.getInstance(phoneZone ?: TimeZone.getDefault()).apply { timeInMillis = atEpochMs }.get(Calendar.HOUR_OF_DAY) // rules-allow: device-time-zone owner approved, reminder hours only, 2027-01-01
}
