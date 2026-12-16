package com.kedevjimmy.pesatrack.ui.screens

import com.kedevjimmy.pesatrack.data.local.CanonicalStoreLock

/** Keep both synchronous reads on the same side of an ingestion commit. */
internal fun <B, A> readHomeLedger(balances: () -> B, activity: () -> A): Pair<B, A> =
    synchronized(CanonicalStoreLock.monitor) { balances() to activity() }

internal fun homeRevisionCurrent(loaded: Long, current: Long): Boolean = loaded == current
