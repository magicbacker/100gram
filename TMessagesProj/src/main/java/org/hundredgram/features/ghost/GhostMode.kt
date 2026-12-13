package org.hundredgram.features.ghost

import org.hundredgram.HundredGramConfig
import org.hundredgram.TelegramBridge
import java.util.concurrent.ConcurrentHashMap

/**
 * Ghost Mode (reference: NullcoreGram). Network-level suppression only: the local UI still
 * marks chats as read, the server just never hears about it.
 */
object GhostMode {
    private const val BYPASS_WINDOW_MS = 15_000L

    /** account:dialog -> deferred max read id */
    private val deferredReads = ConcurrentHashMap<String, Int>()
    private val bypassUntil = ConcurrentHashMap<String, Long>()

    private fun key(account: Int, dialogId: Long) = "$account:$dialogId"

    private fun activeFor(dialogId: Long): Boolean =
        HundredGramConfig.ghostMode && dialogId !in HundredGramConfig.ghostWhitelist

    fun blockTyping(dialogId: Long): Boolean = activeFor(dialogId) && HundredGramConfig.ghostHideTyping

    fun blockOnline(): Boolean = HundredGramConfig.ghostMode && HundredGramConfig.ghostHideOnline

    fun blockStoryView(dialogId: Long): Boolean = activeFor(dialogId) && HundredGramConfig.ghostHideStoryViews

    /** "Listened"/"viewed" marks on voice, round video and view-once media follow "hide read". */
    fun blockContentRead(dialogId: Long): Boolean = activeFor(dialogId) && HundredGramConfig.ghostHideRead

    fun blockRead(account: Int, dialogId: Long, maxId: Int): Boolean {
        if (!activeFor(dialogId) || !HundredGramConfig.ghostHideRead) return false
        val k = key(account, dialogId)
        val until = bypassUntil[k]
        if (until != null && until >= System.currentTimeMillis()) {
            bypassUntil.remove(k)
            deferredReads.remove(k)
            return false
        }
        if (maxId > 0) deferredReads.merge(k, maxId) { a, b -> maxOf(a, b) }
        return true
    }

    /** "Send read receipt when I reply": replays the deferred receipt for this chat only. */
    fun onOutgoingMessage(account: Int, dialogId: Long) {
        if (!HundredGramConfig.ghostMode || !HundredGramConfig.ghostReadOnReply) return
        val k = key(account, dialogId)
        val maxId = deferredReads[k] ?: return
        bypassUntil[k] = System.currentTimeMillis() + BYPASS_WINDOW_MS
        TelegramBridge.replayReadReceipt(account, dialogId, maxId)
    }

    fun toggleWhitelist(dialogId: Long): Boolean {
        val set = HundredGramConfig.ghostWhitelist.toMutableSet()
        val nowWhitelisted = if (dialogId in set) { set.remove(dialogId); false } else { set.add(dialogId); true }
        HundredGramConfig.ghostWhitelist = set
        return nowWhitelisted
    }
}
