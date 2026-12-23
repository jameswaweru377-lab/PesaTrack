package com.kedevjimmy.pesatrack.ui.screens

/** Honour an explicitly chosen avatar; otherwise use the name or an offline placeholder. */
internal fun profileAvatarLabel(name: String, savedAvatar: String): String {
    val explicitAvatar = savedAvatar.trim().takeUnless { it.isEmpty() || it == "🌿" }
    if (explicitAvatar != null) return explicitAvatar
    val initials = name.split(' ').mapNotNull { word -> word.firstOrNull(Char::isLetter)?.uppercaseChar() }
    return if (initials.size > 1) "${initials.first()}${initials.last()}" else initials.firstOrNull()?.toString() ?: "J"
}

/** The first name, shown large, and the names after it. */
internal fun profileNameLines(name: String): Pair<String, String> {
    val words = name.trim().split(Regex("\\s+"))
    return words.first() to words.drop(1).joinToString(" ")
}
