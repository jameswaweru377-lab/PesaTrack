package com.kedevjimmy.pesatrack.domain.rules

import java.util.TimeZone

/** The ledger's days and months follow Kenya, whatever zone the phone is set to. */
object LedgerClock {
    val zone: TimeZone get() = TimeZone.getTimeZone("Africa/Nairobi")
}
