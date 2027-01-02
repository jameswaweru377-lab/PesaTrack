package com.kedevjimmy.pesatrack.domain.learning

import com.kedevjimmy.pesatrack.domain.model.TransactionCategory

private val clues = listOf(
    TransactionCategory.GROCERIES to "supermarket|minimart|mini mart|grocer|groceries|butcher|butchery|greengrocers|meat|meats",
    TransactionCategory.EATING_OUT to "hotel|restaurant|cafe|coffee|eatery|foods|kitchen|pizza|chicken inn",
    TransactionCategory.TRANSPORT to "petrol|filling station|service station|shell|rubis|totalenergies|sacco bus|shuttle|parking",
    TransactionCategory.HEALTH to "pharmacy|chemist|hospital|clinic|medical|dental|optician",
    TransactionCategory.EDUCATION to "school|academy|university|college|kindergarten",
    TransactionCategory.PERSONAL_CARE to "salon|barber|kinyozi|spa"
).map { (group, words) -> group to Regex("""\b(?:$words)\b""", RegexOption.IGNORE_CASE) }

// Words that leave no doubt. The rest of the list is only suggested: a "hotel" or a "kitchen" may be something else.
private val unsure = Regex("""\b(?:hotel|coffee|foods|kitchen|shell|shuttle|medical|spa)\b""", RegexOption.IGNORE_CASE)

/** A name clear enough to file a payment to that business without asking. */
fun clearNameClue(name: String): TransactionCategory? = nameClue(unsure.replace(name, " "))

/** What a business name itself says it sells. Offered for the person to accept. */
fun nameClue(name: String): TransactionCategory? = clues.firstOrNull { it.second.containsMatchIn(name) }?.first
