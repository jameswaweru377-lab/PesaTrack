package com.kedevjimmy.pesatrack.domain.receivables

/** One payment to or from somebody, before anyone has said whether it was a loan. */
data class LoanPayment(
    val id: Long, val name: String?, val phone: String?, val atMs: Long, val sent: Boolean,
    /** [name] is a line from a statement, which has the person's name somewhere inside it. */
    val statementLine: Boolean = false,
    val toPerson: Boolean = false
)

/** Payments that belong to one person. [unsureIds] are known only by a number inside a statement line, so they are never ticked together. */
data class LoanPerson(val key: String, val name: String?, val phone: String?, val payments: List<LoanPayment>, val unsureIds: Set<Long>) {
    val sentCount: Int get() = payments.count { it.sent }
}

/**
 * Who each payment was with. A phone number decides first. A payment without one joins the same full name,
 * unless that name has two numbers: those could be two people, so it stays apart.
 */
object LoanPeoplePolicy {
    private fun clean(value: String?) = ReceivableHistoryPolicy.normalizedName(value)
    private fun number(value: String?) = ReceivableHistoryPolicy.normalizedPhone(value)
    private fun isFullName(cleanName: String) = cleanName.count { it == ' ' } >= 1 && number(cleanName) == null

    fun people(payments: List<LoanPayment>): List<LoanPerson> {
        val (lines, named) = payments.partition { it.statementLine && number(it.phone) == null }
        val phone = { payment: LoanPayment -> number(payment.phone) ?: number(payment.name) }
        val phonesOf = named.groupBy { clean(it.name) }.mapValues { (_, same) -> same.mapNotNull(phone).distinct() }
        val groups = LinkedHashMap<String, MutableList<LoanPayment>>()
        fun put(key: String, payment: LoanPayment) { groups.getOrPut(key) { mutableListOf() } += payment }
        named.forEach { payment ->
            val name = clean(payment.name)
            val known = phone(payment) ?: phonesOf[name]?.singleOrNull()?.takeIf { isFullName(name) }
            if (known != null) put("phone:$known", payment) else if (name.isNotEmpty()) put("name:$name", payment)
        }
        val fullNames = groups.entries.flatMap { (key, same) -> same.map { clean(it.name) }.distinct().filter(::isFullName).map { it to key } }
        val unsure = mutableSetOf<Long>()
        lines.forEach { payment ->
            val line = clean(payment.name)
            val inside = ReceivableHistoryPolicy.phoneInStatementDescription(payment.name)
            val byName = fullNames.filter { holds(line, it.first) }.map { it.second }.distinct()
                // A different number in the line means a different person.
                .filter { inside == null || !it.startsWith("phone:") || it == "phone:$inside" }
            when {
                byName.size == 1 -> put(byName.single(), payment)
                inside != null -> { unsure += payment.id; put("phone:$inside", payment) }
                line.isNotEmpty() -> put("name:$line", payment)
            }
        }
        return groups.map { (key, same) ->
            val newest = same.sortedByDescending { it.atMs }
            val name = newest.firstOrNull { !it.statementLine && !it.name.isNullOrBlank() && number(it.name) == null } ?: newest.firstOrNull { it.statementLine }
            LoanPerson(key, name?.name?.trim(), key.removePrefix("phone:").takeIf { it != key }, newest, same.mapNotNullTo(mutableSetOf()) { it.id.takeIf(unsure::contains) })
        }.sortedWith(compareByDescending<LoanPerson> { it.sentCount }.thenByDescending { it.payments.first().atMs })
    }

    /** Whether [line] has the whole of [name] in it, not a part of a longer word. */
    private fun holds(line: String, name: String): Boolean {
        var at = line.indexOf(name)
        while (at >= 0) {
            val end = at + name.length
            if ((at == 0 || !line[at - 1].isLetterOrDigit()) && (end == line.length || !line[end].isLetterOrDigit())) return true
            at = line.indexOf(name, at + 1)
        }
        return false
    }

    fun search(people: List<LoanPerson>, query: String): List<LoanPerson> {
        val phone = number(query)
        val digits = query.filter(Char::isDigit)
        val words = clean(query).split(' ').filter { it.isNotEmpty() }
        if (query.trim().length < 2) return emptyList()
        return people.filter { person ->
            if (phone != null) person.phone == phone
            else if (digits.length >= 4 && query.none(Char::isLetter)) person.phone?.contains(digits.removePrefix("0")) == true
            else person.payments.any { payment -> clean(payment.name).let { name -> words.all { it in name } } }
        }
    }

    /** The payments of somebody already on the list, or null when it is not certain which are theirs. */
    fun forSaved(people: List<LoanPerson>, name: String, phone: String?): LoanPerson? {
        number(phone)?.let { saved -> people.firstOrNull { it.phone == saved }?.let { return it } }
        return people.filter { sameName(it, name) }.singleOrNull()?.takeIf { it.phone == null || number(phone) == null }
    }

    /** Whether a saved person and these payments share a full name, with no number that says otherwise. */
    fun mayBe(person: LoanPerson, name: String, phone: String?): Boolean =
        if (person.phone != null && number(phone) != null) person.phone == number(phone) else sameName(person, name)

    private fun sameName(person: LoanPerson, name: String) =
        clean(name).let { wanted -> isFullName(wanted) && person.payments.any { !it.statementLine && clean(it.name) == wanted } }
}
