package com.kedevjimmy.pesatrack.domain.model

/**
 * The single rule for what an error may say on screen.
 *
 * Validation messages written for people (`require(...) { "Enter ..." }`, `check`,
 * `error(...)`) are shown. Anything else - SQLite errors, platform exceptions,
 * parse failures, Kotlin's default "Failed requirement." - is replaced by the
 * screen's own fallback, so table names, SQL and file paths never reach the user.
 */
object UserFacingError {
    private const val MAX_LENGTH = 240
    private val internalDetail = Regex(
        """(?i)sqlite|\bsql\b|constraint failed|syntax error|no such (table|column)|has no column|""" +
            """while compiling|near "|cursor|connection pool|exception|java\.|android\.|kotlin\.|""" +
            """\bnull\b|for input string|failed requirement|check failed|index out of"""
    )

    fun message(error: Throwable, fallback: String): String {
        val authored = (error is IllegalArgumentException && error !is NumberFormatException) ||
            error is IllegalStateException
        val text = error.message?.trim().orEmpty()
        return if (
            authored && text.isNotEmpty() && text.length <= MAX_LENGTH && !internalDetail.containsMatchIn(text)
        ) {
            text
        } else {
            fallback
        }
    }
}
