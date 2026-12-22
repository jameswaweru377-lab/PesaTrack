package com.kedevjimmy.pesatrack.domain.evidence

import java.util.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Random invented months with a known answer, so the engine is not judged only on stories written for it. */
class OwnTransferStressTest {
    private val accounts = OwnTransferCorpus.accounts
    private val ids = accounts.map { it.id }
    private val strangers = listOf("JOHN KAMAU", "PETER OTIENO", "GRACE WANJIRU", "SAMPLE SHOP", "SAMPLE EMPLOYER LTD", "AMINA ACHIENG OTIENO")
    private val ownNames = listOf("AMINA WANJIRU OTIENO", "AMINA OTIENO", "AMINA WANJIRU", "AMINA", "A W OTIENO", "AMINA WANJIRU OTI")

    private class Month(val rows: List<TransferReviewObservation>, val truth: Set<Pair<Long, Long>>)

    private fun month(random: Random): Month {
        var next = 1L
        val rows = mutableListOf<TransferReviewObservation>()
        val truth = mutableSetOf<Pair<Long, Long>>()
        fun <T> pick(from: List<T>) = from[random.nextInt(from.size)]
        fun code() = "TST" + (1..7).map { "ABCDEFGHJK0123456789"[random.nextInt(20)] }.joinToString("")
        fun row(account: String, direction: String, amount: Long, at: Long, name: String?, code: String?, refs: Set<String>, phone: String? = null): Long {
            rows += TransferReviewObservation(next, account, if (account in setOf("account-mpesa", "airtel")) "MOBILE_WALLET" else "BANK",
                direction, amount, 0, "KES", at, refs + setOfNotNull(code), name, phone, "row-$next", primaryReference = code)
            return next++
        }
        // Few, round amounts on purpose: this is what makes unrelated payments look like transfers.
        fun amount() = pick(listOf(50_000L, 100_000L, 200_000L, 500_000L, 1_000_000L))
        fun moment() = random.nextInt(30 * 24 * 60) * 60_000L + 1_000_000L
        repeat(12) {
            val from = pick(ids)
            val to = pick(ids - from)
            val amount = amount()
            val at = moment()
            val code = code()
            val quotes = random.nextInt(10) < 6
            val out = row(from, "EXPENSE", amount, at, pick(listOf(accounts.first { it.id == to }.name + " Paybill", pick(ownNames), null)), code, emptySet())
            val into = row(to, "INCOME", amount, at + (random.nextInt(14) - 1) * 60_000L,
                pick(listOf(pick(ownNames), accounts.first { it.id == from }.name, null)), code(), if (quotes) setOf(code) else emptySet())
            truth += out to into
        }
        repeat(60) {
            val out = random.nextBoolean()
            row(pick(ids), if (out) "EXPENSE" else "INCOME", amount(), moment(), pick(strangers), code(), emptySet(),
                if (random.nextInt(3) == 0) "07222222${10 + random.nextInt(80)}" else null)
        }
        return Month(rows.shuffled(random), truth)
    }

    private fun ask(rows: List<TransferReviewObservation>) = OwnedTransferReviewPolicy.candidates(
        rows, ids.associateWith { 1L }, OwnTransferCorpus.OWNER, accounts).map { it.source.id to it.destination.id }.toSet()

    @Test fun randomMonthsAreAnsweredAlmostAlwaysAndAlmostNeverWrongly() {
        var real = 0; var found = 0; var asked = 0; var wrong = 0
        for (seed in 1L..500L) {
            val month = month(Random(seed))
            val answer = ask(month.rows)
            real += month.truth.size; asked += answer.size
            found += answer.count { it in month.truth }; wrong += answer.count { it !in month.truth }
        }
        println("random months: found $found of $real, asked $asked, wrong $wrong")
        assertEquals(6_000, real)
        assertTrue("found only $found of $real", found >= real * 85 / 100)
        assertTrue("$wrong wrong questions out of $asked", wrong * 200 <= asked)
    }

    @Test fun oneMessageIsNeverUsedTwiceAndOrderNeverMatters() {
        for (seed in 1L..100L) {
            val rows = month(Random(seed)).rows
            val answer = ask(rows)
            val used = answer.flatMap { listOf(it.first, it.second) }
            assertEquals(used.size, used.distinct().size)
            assertEquals(answer, ask(rows.shuffled(Random(seed + 1))))
        }
    }

    @Test fun aYearOfMessagesIsQuick() {
        val random = Random(7)
        val rows = (1..14).flatMap { month(random).rows }.mapIndexed { index, row -> row.copy(id = index + 1L) }
        val started = System.nanoTime()
        ask(rows)
        val millis = (System.nanoTime() - started) / 1_000_000
        println("${rows.size} rows in $millis ms")
        assertTrue("took $millis ms", millis < 5_000)
    }
}
