package com.kedevjimmy.pesatrack.domain.rules

import java.util.TimeZone

/**
 * PesaTrack keeps its ledger in Kenyan time.
 *
 * Kenyan providers write message times in East Africa Time, and Statements already
 * use Africa/Nairobi. Pinning the app process to the same zone means Activity, Plan,
 * Reports, the stored planning month and SMS times all agree, whatever zone the phone
 * itself is set to (a traveller, or a phone left on UTC). Nairobi has no daylight saving.
 */
object LedgerClock {
    const val ZONE_ID = "Africa/Nairobi"

    val zone: TimeZone get() = TimeZone.getTimeZone(ZONE_ID)

    /**
     * Make Nairobi the process default so every date calculation agrees. Android resets
     * the default when the phone's zone changes, so callers re-apply it on start, on
     * resume and when the zone changes. Returns true when it had to change the default.
     */
    fun pinProcessDefault(): Boolean {
        if (TimeZone.getDefault().id == ZONE_ID) return false
        TimeZone.setDefault(zone)
        return true
    }
}
