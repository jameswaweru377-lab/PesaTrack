package com.kedevjimmy.pesatrack.ui.screens

import com.kedevjimmy.pesatrack.domain.model.KesMoneyFormat

/** Exact KES formatting for live Activity summaries, including fractional shillings. */
internal fun activityKesLabel(minor: Long, showCents: Boolean = false): String =
    if (showCents) KesMoneyFormat.amountWithCents(minor) else KesMoneyFormat.amount(minor)
