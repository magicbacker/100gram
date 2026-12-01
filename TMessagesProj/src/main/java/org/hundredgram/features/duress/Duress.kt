package org.hundredgram.features.duress

import org.hundredgram.HundredGramConfig
import org.hundredgram.TelegramBridge
import org.hundredgram.db.HundredGramDatabase
import java.util.concurrent.ConcurrentHashMap

/** Duress PIN (reference: Novagram): chats marked "secret" disappear while duress is active. */
object Duress {
    private val hidden: MutableSet<String> = ConcurrentHashMap.newKeySet()
    @Volatile
    private var loaded = false

    private fun key(account: Int, dialogId: Long) = "$account:$dialogId"

    private fun ensureLoaded() {
        if (loaded) return
        HundredGramDatabase.instanceOrNull?.duressHidden?.all()?.forEach { hidden.add(key(it.first, it.second)) }
        loaded = true
    }

    fun hasHiddenDialogs(account: Int): Boolean {
        if (!HundredGramConfig.duressActive) return false
        ensureLoaded()
        return hidden.any { it.startsWith("$account:") }
    }

    fun isHidden(account: Int, dialogId: Long): Boolean =
        HundredGramConfig.duressActive && hidden.contains(key(account, dialogId))

    fun toggleSecret(account: Int, dialogId: Long): Boolean {
        ensureLoaded()
        val db = HundredGramDatabase.instanceOrNull ?: return false
        val k = key(account, dialogId)
        return if (hidden.remove(k)) {
            db.duressHidden.remove(account, dialogId); false
        } else {
            hidden.add(k); db.duressHidden.add(account, dialogId); true
        }
    }

    fun setActive(active: Boolean) {
        if (HundredGramConfig.duressActive == active) return
        HundredGramConfig.duressActive = active
        for (account in 0 until 16) TelegramBridge.reloadDialogs(account)
    }
}
