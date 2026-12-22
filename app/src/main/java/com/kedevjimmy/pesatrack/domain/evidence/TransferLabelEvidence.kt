package com.kedevjimmy.pesatrack.domain.evidence

import com.kedevjimmy.pesatrack.domain.identity.IdentityGraphPolicy
import java.util.Locale

/** An account the person confirmed as theirs. */
data class OwnAccount(val id: String, val name: String, val phone: String? = null)

/** One earlier answer about a pair, kept as the names the two messages used. */
data class TransferAnswer(
    val confirmed: Boolean,
    val sourceAccountId: String,
    val sourceLabel: String?,
    val destinationAccountId: String,
    val destinationLabel: String?
)

enum class TransferClue { SHARED_CODE, SHARED_REFERENCE, OWN_NAME, OWN_PHONE, ACCOUNT_NAMED, LEARNED }

/** How well the name in one message points at the person's own account on the other side. */
internal data class LabelEvidence(val points: Int, val clues: Set<TransferClue> = emptySet())

/**
 * Reads the name in a message as evidence, with no list of banks: an institution is recognised
 * only because the person has an account with that name.
 */
internal class TransferLabelEvidence(profileName: String?, private val answers: List<TransferAnswer>) {
    private val ownNames = words(profileName).filter { it.length > 1 }.distinct()

    fun read(label: String?, outgoing: Boolean, account: OwnAccount, other: OwnAccount): LabelEvidence {
        val said = words(label)
        if (said.isEmpty()) return LabelEvidence(0)
        if (isLearned(said, outgoing, account.id, other.id)) return LabelEvidence(2, setOf(TransferClue.LEARNED))
        val otherWords = words(other.name).filter { it !in GENERIC || it == WALLET }.toSet()
        val namesOther = said.any { sameInstitution(it, otherWords) }
        val names = said.filter { it !in GENERIC && !sameInstitution(it, otherWords) }
        val clues = buildSet { if (namesOther) add(TransferClue.ACCOUNT_NAMED) }
        val own = ownNameStrength(names)
        return when {
            own > 0 -> LabelEvidence(if (own == 2 || namesOther) 2 else 1, clues + TransferClue.OWN_NAME)
            // The other bank is named, but so is somebody else.
            namesOther -> LabelEvidence(1, clues)
            names.isEmpty() -> LabelEvidence(0)
            else -> LabelEvidence(-1)
        }
    }

    /** Refused more than once and never confirmed. One no may be about that pair only, so it cannot hide the next real transfer. */
    fun isRefused(source: String?, sourceId: String, destination: String?, destinationId: String): Boolean {
        val from = words(source)
        val to = words(destination)
        if (from.isEmpty() || to.isEmpty()) return false
        val same = answers.filter {
            it.sourceAccountId == sourceId && it.destinationAccountId == destinationId &&
                words(it.sourceLabel) == from && words(it.destinationLabel) == to
        }
        return same.size >= 2 && same.none { it.confirmed }
    }

    /** "Co-op" and "Co-operative" are one bank, so a long enough shortened form counts. */
    private fun sameInstitution(word: String, account: Set<String>) = account.any {
        it == word || minOf(it.length, word.length) >= 4 && (it.startsWith(word) || word.startsWith(it))
    }

    /** 2 for two of the person's names, 1 for one name alone, 0 when anyone else is named. */
    private fun ownNameStrength(said: List<String>): Int {
        val left = ownNames.toMutableList()
        val full = said.mapIndexedNotNull { index, word ->
            // Banks cut long names short, so only the last word may be incomplete.
            left.firstOrNull { it == word || index == said.lastIndex && index > 0 && word.length >= 3 && it.startsWith(word) }
                ?.also { left.remove(it) }?.let { word }
        }
        val initials = said.filter { it !in full }
        if (full.isEmpty() || initials.any { word -> word.length > 1 || left.none { it.startsWith(word) } }) return 0
        return if (full.size >= 2) 2 else 1
    }

    private fun isLearned(said: List<String>, outgoing: Boolean, accountId: String, otherId: String): Boolean {
        val same = answers.filter {
            val (own, far, label) = if (outgoing) Triple(it.sourceAccountId, it.destinationAccountId, it.sourceLabel)
            else Triple(it.destinationAccountId, it.sourceAccountId, it.destinationLabel)
            own == accountId && far == otherId && words(label) == said
        }
        return same.isNotEmpty() && same.all { it.confirmed }
    }

    companion object {
        private const val WALLET = "MPESA"
        private val GENERIC = setOf(
            WALLET, "BANK", "ACCOUNT", "ACC", "AC", "PAYBILL", "PAY", "BILL", "TRANSFER", "FROM", "TO", "VIA", "FOR",
            "MOBILE", "MONEY", "WALLET", "KENYA", "LTD", "LIMITED", "MR", "MRS", "MS", "MY", "YOUR", "THE"
        )
        private val notLetters = Regex("[^\\p{L}]+")
        /** Ng'ang'a is one word, and banks often drop the apostrophe. */
        private val apostrophes = Regex("['\u2018\u2019\u02BC`\u00B4]")
        private val mpesa = Regex("M-?\\s?PESA")

        fun words(text: String?): List<String> = text.orEmpty().uppercase(Locale.ROOT).replace(apostrophes, "")
            .replace(mpesa, WALLET).replace("A/C", "AC").replace("CO-OP", "COOP")
            .split(notLetters).filter(String::isNotEmpty)

        fun phone(text: String?): String? = IdentityGraphPolicy.normalizeKenyanPhone(text)
    }
}
