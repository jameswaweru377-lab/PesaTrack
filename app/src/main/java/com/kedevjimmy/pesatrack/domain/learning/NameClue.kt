package com.kedevjimmy.pesatrack.domain.learning

import com.kedevjimmy.pesatrack.domain.model.TransactionCategory

private val clues = listOf(
    TransactionCategory.GROCERIES to "supermarket|minimart|mini mart|grocer|groceries|butcher|butchery|greengrocers",
    TransactionCategory.EATING_OUT to "hotel|restaurant|cafe|coffee|eatery|foods|kitchen|pizza|chicken inn",
    TransactionCategory.TRANSPORT to "petrol|filling station|service station|shell|rubis|totalenergies|sacco bus|shuttle|parking",
    TransactionCategory.HEALTH to "pharmacy|chemist|hospital|clinic|medical|dental|optician",
    TransactionCategory.EDUCATION to "school|academy|university|college|kindergarten",
    TransactionCategory.PERSONAL_CARE to "salon|barber|kinyozi|spa"
).map { (group, words) -> group to Regex("""\b(?:$words)\b""", RegexOption.IGNORE_CASE) }

/** What a business name itself says it sells. Only ever offered for the person to accept, never filed by itself. */
fun nameClue(name: String): TransactionCategory? = clues.firstOrNull { it.second.containsMatchIn(name) }?.first
