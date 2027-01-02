package com.kedevjimmy.pesatrack.domain.learning

import com.kedevjimmy.pesatrack.domain.identity.IdentityGraphPolicy
import java.util.Locale

/** Explicit category consent applies to an exact identity, never a substring of an SMS. */
object RememberedCategoryMatchPolicy {
    fun matches(sourceName: String?, sourcePhone: String?, name: String?, phone: String?): Boolean =
        key(sourceName, sourcePhone).let { it != null && it == key(name, phone) }

    /** What a payment is known by: its number, or its name when no number was given. Null when neither is proof. */
    fun key(name: String?, phone: String?): String? {
        IdentityGraphPolicy.normalizeKenyanPhone(phone)?.let { return "phone:$it" }
        // An unresolved number is not proof of a shared recipient, whatever the name says.
        if (!phone.isNullOrBlank()) return null
        return normalize(name)?.let { "name:$it" }
    }

    private val spaces = Regex("[\\s\\p{Zs}]+")

    private fun normalize(value: String?): String? = value
        ?.replace('\u200B', ' ')
        ?.replace(spaces, " ")?.trim()
        ?.uppercase(Locale.ROOT)?.takeIf { it.isNotBlank() }
}
