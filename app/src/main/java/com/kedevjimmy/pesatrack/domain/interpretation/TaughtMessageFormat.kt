package com.kedevjimmy.pesatrack.domain.interpretation

import com.google.gson.JsonArray
import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.JsonParseException
import com.google.gson.JsonParser
import com.kedevjimmy.pesatrack.domain.ingestion.FinancialSmsSenderPolicy
import com.kedevjimmy.pesatrack.domain.model.AccountType
import com.kedevjimmy.pesatrack.domain.model.KesMoneyInput
import java.security.MessageDigest

enum class TaughtMessageKind { MONEY_OUT, MONEY_IN }

enum class TaughtMessageField(internal val pattern: String) {
    AMOUNT(MONEY), BALANCE(MONEY), FEE(MONEY),
    PARTY("(.{2,60}?)"),
    REFERENCE("([A-Za-z0-9]{6,40})")
}

private const val MONEY = "([0-9][0-9,]*(?:\\.[0-9]{1,2})?)"

/** Fixed wording, or the place of one field. Wording never holds the example's numbers or codes. */
sealed interface TaughtPart {
    data class Words(val text: String) : TaughtPart
    data class Field(val field: TaughtMessageField) : TaughtPart
}

data class TaughtReading(
    val amountMinor: Long,
    val party: String,
    val balanceMinor: Long?,
    val feeMinor: Long,
    val reference: String?
)

/** One message shape a person taught on this phone. It matches whole messages from one sender only. */
data class TaughtMessageFormat(
    val sender: String,
    val kind: TaughtMessageKind,
    val accountType: AccountType,
    val parts: List<TaughtPart>
) {
    val id: String by lazy {
        val digest = MessageDigest.getInstance("SHA-256").digest(
            (FinancialSmsSenderPolicy.normalize(sender) + parts.joinToString("|")).toByteArray(Charsets.UTF_8)
        )
        ID_PREFIX + digest.take(8).joinToString("") { "%02x".format(it) }
    }

    private val fields = parts.filterIsInstance<TaughtPart.Field>().map { it.field }

    private val regex by lazy {
        Regex(parts.joinToString("") {
            when (it) {
                is TaughtPart.Field -> it.field.pattern
                is TaughtPart.Words -> TaughtWording.pattern(it.text)
            }
        })
    }

    fun read(from: String?, body: String): TaughtReading? {
        if (body.length > MAX_BODY || FinancialSmsSenderPolicy.normalize(from) != FinancialSmsSenderPolicy.normalize(sender)) return null
        val groups = regex.matchEntire(body.trim())?.groupValues ?: return null
        fun value(field: TaughtMessageField) = fields.indexOf(field).takeIf { it >= 0 }?.let { groups[it + 1].trim() }
        val amount = value(TaughtMessageField.AMOUNT)?.let(KesMoneyInput::parse)?.takeIf { it > 0L } ?: return null
        val party = value(TaughtMessageField.PARTY)?.takeIf(TaughtParty::isName) ?: return null
        return TaughtReading(
            amountMinor = amount,
            party = party,
            balanceMinor = value(TaughtMessageField.BALANCE)?.let(KesMoneyInput::parse),
            feeMinor = value(TaughtMessageField.FEE)?.let { KesMoneyInput.parse(it) ?: return null } ?: 0L,
            reference = value(TaughtMessageField.REFERENCE)?.uppercase()
        )
    }

    companion object {
        const val MAX_BODY = 1_000
        const val ID_PREFIX = "user."
    }
}

/**
 * A name, and nothing else. The place of a name can match any text, so without this a later
 * "SHOP was not completed" or "SHOP. New balance ..." would be recorded as a payment to that "shop".
 */
internal object TaughtParty {
    private val joiners = setOf("and", "of", "the", "for", "in", "at", "de", "la", "na", "ya", "wa", "za", "cha")
    private val shortForm = Regex("(?i)\\b(?:st|dr|mr|mrs|ms|no|co|ltd|[a-z])\\.(?=\\s+[A-Za-z0-9])")
    private val sentenceBreak = Regex("[.!?;:]\\s")
    private val money = Regex("(?i)(?:(?<![A-Z])(?:KES|KSHS?|SHS?)[\\s.:]*[0-9]|[0-9]\\.[0-9]{2}(?![0-9]))")

    fun isName(text: String): Boolean {
        if (text.none(Char::isLetter) || money.containsMatchIn(text) || TaughtFailure.isIn(text)) return false
        // "LTD. New balance" is a new sentence; only titles and initials may be followed by more of the name.
        val joined = shortForm.replace(text) { if (it.value.lowercase() in setOf("co.", "ltd.")) it.value else it.value.dropLast(1) }
        if (sentenceBreak.containsMatchIn(joined)) return false
        // Names are capitalised. Ordinary lower-case words mean the message is saying something else.
        return text.split(Regex("\\s+")).all { word ->
            word.firstOrNull()?.isLowerCase() != true || word.lowercase() in joiners
        }
    }
}

/** Words that say the money did not move, in English and Swahili. */
internal object TaughtFailure {
    private val words = Regex(
        "(?i)\\b(?:failed|fail|unsuccessful|declined|rejected|cancell?ed|not\\s+(?:been\\s+)?(?:completed?|successful|processed|sent|go\\s+through)|" +
            "imeshindikana|imeshindwa|imefeli|imekataliwa|imesitishwa|imeghairiwa|haikufanikiwa|haijafanikiwa|haikukamilika|haijakamilika)\\b"
    )
    fun isIn(text: String) = words.containsMatchIn(text)
}

/** Decides which pieces of the wording may change from one message to the next. */
internal object TaughtWording {
    private const val MONTHS =
        "Jan(?:uary)?|Feb(?:ruary)?|Mar(?:ch)?|Apr(?:il)?|May|June?|July?|Aug(?:ust)?|Sept?(?:ember)?|Oct(?:ober)?|Nov(?:ember)?|Dec(?:ember)?"
    private const val DAYS =
        "Mon(?:day)?|Tue(?:s|sday)?|Wed(?:nesday)?|Thu(?:rs|rsday)?|Fri(?:day)?|Sat(?:urday)?|Sun(?:day)?"

    /** Each kind of changing text: what finds it, what may replace it, and what is stored in its place. */
    private enum class Variable(val find: String, val allow: String, val stored: String?) {
        SPACE("\\s+", "\\s+", " "),
        CODE(
            "(?<![A-Za-z0-9])(?!(?:KES|KSHS?|SHS?)[0-9])(?=[A-Z]*[0-9])(?=[0-9]*[A-Z])[A-Z0-9]{6,}(?![A-Za-z0-9])",
            "[A-Z0-9]{6,}", "A00000"
        ),
        NUMBER("[0-9](?:[0-9,.]*[0-9])?", "[0-9](?:[0-9,.]*[0-9])?", "0"),
        HALF_DAY("(?<![A-Za-z])[AaPp][Mm](?![A-Za-z])", "[AaPp][Mm]", null),
        MONTH("(?<![A-Za-z])(?i:$MONTHS)(?![A-Za-z])", "(?i:$MONTHS)", null),
        DAY("(?<![A-Za-z])(?i:$DAYS)(?![A-Za-z])", "(?i:$DAYS)", null)
    }

    private val variable = Regex(Variable.entries.joinToString("|") { "(${it.find})" })
    private val word = Regex("[A-Za-z]{3,}")
    private val currency = setOf("KES", "KSH", "KSHS")

    fun mask(text: String): String = variable.replace(text) { match -> kindOf(match).stored ?: match.value }

    fun pattern(text: String): String = buildString {
        var at = 0
        variable.findAll(text).forEach { match ->
            append(Regex.escape(text.substring(at, match.range.first)))
            append(kindOf(match).allow)
            at = match.range.last + 1
        }
        append(Regex.escape(text.substring(at)))
    }

    fun fixedWordCount(text: String): Int =
        variable.replace(text, " ").let(word::findAll).count { it.value.uppercase() !in currency }

    private fun kindOf(match: MatchResult): Variable =
        Variable.entries.first { match.groups[it.ordinal + 1] != null }
}

/** Unreadable entries are skipped, so a damaged setting can never stop messages being read. */
object TaughtMessageFormatCodec {
    fun encode(formats: List<TaughtMessageFormat>): String = JsonArray().apply {
        formats.forEach { format ->
            add(JsonObject().apply {
                addProperty("sender", format.sender)
                addProperty("kind", format.kind.name)
                addProperty("account", format.accountType.name)
                add("parts", JsonArray().apply {
                    format.parts.forEach { part ->
                        add(JsonObject().apply {
                            when (part) {
                                is TaughtPart.Words -> addProperty("words", part.text)
                                is TaughtPart.Field -> addProperty("field", part.field.name)
                            }
                        })
                    }
                })
            })
        }
    }.toString()

    fun decode(json: String): List<TaughtMessageFormat> {
        val root = try { JsonParser.parseString(json) } catch (_: JsonParseException) { return emptyList() }
        return if (root.isJsonArray) root.asJsonArray.mapNotNull(::format) else emptyList()
    }

    private fun format(element: JsonElement): TaughtMessageFormat? {
        if (!element.isJsonObject) return null
        val item = element.asJsonObject
        val parts = item.get("parts")?.takeIf { it.isJsonArray }?.asJsonArray?.map { part ->
            if (!part.isJsonObject) return null
            val field = part.asJsonObject.text("field")
            if (field != null) TaughtPart.Field(TaughtMessageField.entries.find { it.name == field } ?: return null)
            else TaughtPart.Words(part.asJsonObject.text("words") ?: return null)
        } ?: return null
        return TaughtMessageFormat(
            sender = item.text("sender") ?: return null,
            kind = TaughtMessageKind.entries.find { it.name == item.text("kind") } ?: return null,
            accountType = AccountType.entries.find { it.name == item.text("account") } ?: return null,
            parts = parts
        )
    }

    private fun JsonObject.text(name: String): String? =
        get(name)?.takeIf { it.isJsonPrimitive && it.asJsonPrimitive.isString }?.asString
}
