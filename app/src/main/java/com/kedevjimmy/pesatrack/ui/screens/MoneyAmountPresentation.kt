package com.kedevjimmy.pesatrack.ui.screens

import com.kedevjimmy.pesatrack.domain.model.KesMoneyFormat

/** Money display for screens. Delegates to the single [KesMoneyFormat] rule. */
internal fun formatKesAmount(minor: Long): String = KesMoneyFormat.amount(minor)

/** Numeric label for compact visualizations, including signed adjustments. */
internal fun formatKesNumber(minor: Long): String = KesMoneyFormat.number(minor)
