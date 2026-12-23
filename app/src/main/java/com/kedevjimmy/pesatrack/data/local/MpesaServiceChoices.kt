package com.kedevjimmy.pesatrack.data.local

import android.content.Context
import com.kedevjimmy.pesatrack.domain.model.MpesaService

/**
 * Services the person uses that have no account to save, and the ones they said are not theirs.
 * A list only: nothing here is money. Saved with the other settings, so a backup keeps it.
 */
internal class MpesaServiceChoices(context: Context) {
    private val preferences = context.applicationContext.getSharedPreferences("mpesa_services", Context.MODE_PRIVATE)

    fun chosen(): Set<MpesaService> = read(CHOSEN)
    fun notMine(): Set<MpesaService> = read(NOT_MINE)

    fun set(service: MpesaService, uses: Boolean) = synchronized(lock) {
        val yes = ids(CHOSEN)
        val no = ids(NOT_MINE)
        check(preferences.edit().putStringSet(CHOSEN, if (uses) yes + service.id else yes - service.id)
            .putStringSet(NOT_MINE, if (uses) no - service.id else no + service.id).commit()) { "Could not save this service." }
        LedgerUpdateBus.requestPresentationRefresh()
    }

    private fun ids(key: String): Set<String> = preferences.getStringSet(key, emptySet()).orEmpty().toSet()
    private fun read(key: String): Set<MpesaService> = ids(key).mapNotNullTo(linkedSetOf(), MpesaService::byId)

    private companion object {
        const val CHOSEN = "chosen"
        const val NOT_MINE = "not_mine"
        val lock = Any()
    }
}
