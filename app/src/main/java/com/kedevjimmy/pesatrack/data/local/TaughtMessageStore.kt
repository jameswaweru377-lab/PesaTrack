package com.kedevjimmy.pesatrack.data.local

import android.content.Context
import com.kedevjimmy.pesatrack.domain.ingestion.FinancialSmsSenderPolicy
import com.kedevjimmy.pesatrack.domain.interpretation.TaughtMessageFormat
import com.kedevjimmy.pesatrack.domain.interpretation.TaughtMessageFormatCodec
import com.kedevjimmy.pesatrack.domain.interpretation.TaughtMessages

enum class TaughtSaveResult {
    SAVED,
    /** Saved for alerts, but SMS from this sender stay unread until the person approves the sender. */
    SAVED_SENDER_NOT_APPROVED,
    /** The sender already belongs to an account of another type, so nothing was saved. */
    ACCOUNT_DIFFERS,
    NOT_SAVED
}

/** Message formats taught on this phone. Kept in settings, so encrypted backups already include them. */
class TaughtMessageStore(context: Context) {
    private val app = context.applicationContext
    private val preferences = app.getSharedPreferences("pesatrack_taught_message_formats", Context.MODE_PRIVATE)
    @Volatile private var cached: Pair<String, List<TaughtMessageFormat>> = "" to emptyList()

    fun list(): List<TaughtMessageFormat> {
        // Compared with the saved text each time, so a restored backup is used at once.
        val saved = preferences.getString(FORMATS, null).orEmpty()
        cached.let { (text, formats) -> if (text == saved) return formats }
        val formats = if (saved.isEmpty()) emptyList() else TaughtMessageFormatCodec.decode(saved)
        cached = saved to formats
        return formats
    }

    /** Call only after the person has seen the preview and said the account is theirs. */
    fun save(format: TaughtMessageFormat): TaughtSaveResult = synchronized(CanonicalStoreLock.monitor) {
        val account = TaughtMessages.account(format.sender, format.accountType) ?: return TaughtSaveResult.NOT_SAVED
        val understanding = FinancialUnderstandingStore.get(app)
        // A second lesson must not move the sender to a new account and split its history.
        val confirmedId = understanding.entityByKey(account.entityKey)?.confirmedAccountId
        val confirmed = AccountStore.get(app).listAccounts(enabledOnly = false).find { it.id == confirmedId }
        if (account.providerKey == null && confirmed != null && confirmed.type != account.accountTypeHint) {
            return TaughtSaveResult.ACCOUNT_DIFFERS
        }
        understanding.observeEntity(account, System.currentTimeMillis())
        understanding.confirmEntityOwned(account.entityKey) ?: return TaughtSaveResult.NOT_SAVED
        if (!persist(list().filterNot { it.id == format.id } + format)) return TaughtSaveResult.NOT_SAVED
        val approved = FinancialSmsSenderApprovalStore(app).listApproved()
        if (FinancialSmsSenderPolicy.isTrusted(format.sender, approved)) TaughtSaveResult.SAVED
        else TaughtSaveResult.SAVED_SENDER_NOT_APPROVED
    }

    /** Stops future matching. Payments already recorded stay, because removing them is the person's choice. */
    fun forget(id: String): Boolean = synchronized(CanonicalStoreLock.monitor) {
        persist(list().filterNot { it.id == id })
    }

    /** Lets the message engine use what is saved here. */
    fun connect() { TaughtMessages.source = ::list }

    private fun persist(formats: List<TaughtMessageFormat>): Boolean =
        preferences.edit().putString(FORMATS, TaughtMessageFormatCodec.encode(formats)).commit()

    private companion object { const val FORMATS = "formats" }
}
