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

    fun isHidden(account: Int, dialogId: Long): Boolean {
        if (!HundredGramConfig.duressActive) return false
        ensureLoaded() // may be the first caller (notifications run before the chat list)
        return hidden.contains(key(account, dialogId))
    }

    fun toggleSecret(account: Int, dialogId: Long): Boolean {
        val nowHidden = !isMarked(account, dialogId)
        setSecret(account, dialogId, nowHidden)
        return nowHidden
    }

    fun isMarked(account: Int, dialogId: Long): Boolean {
        ensureLoaded()
        return hidden.contains(key(account, dialogId))
    }

    fun setSecret(account: Int, dialogId: Long, secret: Boolean) {
        ensureLoaded()
        val db = HundredGramDatabase.instanceOrNull ?: return
        val k = key(account, dialogId)
        if (secret) {
            if (hidden.add(k)) db.duressHidden.add(account, dialogId)
        } else {
            if (hidden.remove(k)) db.duressHidden.remove(account, dialogId)
        }
        if (HundredGramConfig.duressActive) {
            if (secret) TelegramBridge.clearNotifications(account, dialogId)
            TelegramBridge.reloadDialogs(account)
            TelegramBridge.updateBadges()
        }
    }

    /** Dialog ids marked "secret" for [account], for the settings screen. */
    fun markedDialogs(account: Int): List<Long> {
        ensureLoaded()
        val prefix = "$account:"
        return hidden.filter { it.startsWith(prefix) }.mapNotNull { it.substring(prefix.length).toLongOrNull() }
    }

    fun setActive(active: Boolean) {
        if (HundredGramConfig.duressActive == active) return
        HundredGramConfig.duressActive = active
        // was `0 until 16`: Telegram has only UserConfig.MAX_ACCOUNT_COUNT (8) NotificationCenter
        // slots, so unlocking with/after the duress PIN crashed with ArrayIndexOutOfBounds.
        TelegramBridge.reloadAllDialogs()
        if (active) {
            ensureLoaded()
            // notifications that were already in the shade would still show the hidden chats
            for (k in hidden) {
                val account = k.substringBefore(':').toIntOrNull() ?: continue
                val dialogId = k.substringAfter(':').toLongOrNull() ?: continue
                TelegramBridge.clearNotifications(account, dialogId)
            }
        }
        TelegramBridge.updateBadges()
    }
}
