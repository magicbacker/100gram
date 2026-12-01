package org.hundredgram.features.quickshot

import org.hundredgram.HundredGram
import org.hundredgram.HundredGramConfig

/**
 * «Шот»: send-then-burn. Telegram has no per-message TTL for ordinary text in regular chats,
 * so Quick Shot schedules a "delete for everyone" after the chosen delay; for photos/videos in
 * private chats the native media TTL can be used instead. The deleter is injected by the
 * ChatActivityEnterView long-press hook (Sprint 3) so this engine stays Telegram-agnostic.
 */
object QuickShot {
    val OPTIONS_SEC = intArrayOf(5, 15, 60)

    fun interface Deleter {
        fun deleteForEveryone(account: Int, dialogId: Long, messageIds: List<Int>)
    }

    @Volatile
    var deleter: Deleter? = null

    fun defaultTtl(): Int = HundredGramConfig.quickShotTtl.takeIf { it in OPTIONS_SEC } ?: 15

    /** Call once the server has assigned real message ids. */
    fun arm(account: Int, dialogId: Long, messageIds: List<Int>, ttlSec: Int = defaultTtl()) {
        if (messageIds.isEmpty()) return
        HundredGram.mainHandler.postDelayed({
            deleter?.deleteForEveryone(account, dialogId, messageIds)
        }, ttlSec * 1000L)
    }
}
