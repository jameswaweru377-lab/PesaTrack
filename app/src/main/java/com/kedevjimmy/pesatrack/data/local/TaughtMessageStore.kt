package com.kedevjimmy.pesatrack.data.local

import android.content.Context
import com.kedevjimmy.pesatrack.domain.interpretation.TaughtMessageFormat
import com.kedevjimmy.pesatrack.domain.interpretation.TaughtMessageFormatCodec
import com.kedevjimmy.pesatrack.domain.interpretation.TaughtMessages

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
    fun save(format: TaughtMessageFormat): Boolean = synchronized(CanonicalStoreLock.monitor) {
        val account = TaughtMessages.account(format.sender, format.accountType) ?: return false
        val understanding = FinancialUnderstandingStore.get(app)
        understanding.observeEntity(account, System.currentTimeMillis())
        understanding.confirmEntityOwned(account.entityKey) ?: return false
        persist(list().filterNot { it.id == format.id } + format)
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
