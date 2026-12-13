package org.hundredgram.features.icebox

import org.hundredgram.HundredGram
import org.hundredgram.HundredGramConfig
import org.hundredgram.TelegramBridge
import org.hundredgram.db.HundredGramDatabase
import org.hundredgram.db.IceboxEntry
import java.util.concurrent.ConcurrentHashMap

/**
 * «Заморозка»: a purely local shelf. No messages.toggleDialogPin / folders / archive requests
 * are sent; the chat is only filtered out of the list until [IceboxEntry.unfreezeAt].
 */
object Icebox {
    /** "account:dialog" -> unfreezeAt */
    private val frozen = ConcurrentHashMap<String, Long>()
    private val scheduled = ConcurrentHashMap<String, Runnable>()

    private fun key(account: Int, dialogId: Long) = "$account:$dialogId"

    fun load() {
        val db = HundredGramDatabase.instanceOrNull ?: return
        val now = System.currentTimeMillis()
        db.icebox.deleteExpired(now)
        frozen.clear()
        db.icebox.all().forEach {
            frozen[key(it.account, it.dialogId)] = it.unfreezeAt
            scheduleReturn(it.account, it.dialogId, it.unfreezeAt)
        }
    }

    fun hasEntries(account: Int): Boolean =
        HundredGramConfig.iceboxEnabled && frozen.keys.any { it.startsWith("$account:") }

    fun isFrozen(account: Int, dialogId: Long): Boolean {
        if (!HundredGramConfig.iceboxEnabled) return false
        val until = frozen[key(account, dialogId)] ?: return false
        if (until > System.currentTimeMillis()) return true
        unfreeze(account, dialogId)
        return false
    }

    fun freeze(account: Int, dialogId: Long, durationMs: Long, note: String? = null) {
        val now = System.currentTimeMillis()
        val until = now + durationMs
        HundredGramDatabase.instanceOrNull?.icebox?.freeze(IceboxEntry(account, dialogId, now, until, note))
        frozen[key(account, dialogId)] = until
        scheduleReturn(account, dialogId, until)
        TelegramBridge.reloadDialogs(account)
        if (HundredGramConfig.iceboxEnabled) {
            TelegramBridge.clearNotifications(account, dialogId)
            TelegramBridge.updateBadges()
        }
    }

    fun unfreeze(account: Int, dialogId: Long) {
        val k = key(account, dialogId)
        frozen.remove(k)
        scheduled.remove(k)?.let { HundredGram.mainHandler.removeCallbacks(it) }
        HundredGramDatabase.instanceOrNull?.icebox?.unfreeze(account, dialogId)
        TelegramBridge.reloadDialogs(account)
        TelegramBridge.updateBadges()
    }

    /** Turning the filter on/off must redraw every account's chat list. */
    fun setEnabled(enabled: Boolean) {
        HundredGramConfig.iceboxEnabled = enabled
        TelegramBridge.reloadAllDialogs()
        if (enabled) {
            for (k in frozen.keys) {
                val account = k.substringBefore(':').toIntOrNull() ?: continue
                val dialogId = k.substringAfter(':').toLongOrNull() ?: continue
                TelegramBridge.clearNotifications(account, dialogId)
            }
        }
        TelegramBridge.updateBadges()
    }

    fun entries(): List<IceboxEntry> = HundredGramDatabase.instanceOrNull?.icebox?.all() ?: emptyList()

    private fun scheduleReturn(account: Int, dialogId: Long, at: Long) {
        val k = key(account, dialogId)
        scheduled.remove(k)?.let { HundredGram.mainHandler.removeCallbacks(it) }
        val r = Runnable { unfreeze(account, dialogId) }
        scheduled[k] = r
        HundredGram.mainHandler.postDelayed(r, (at - System.currentTimeMillis()).coerceAtLeast(0L))
    }

    /** Parses "30m", "2h", "1d", "45s". */
    fun parseDuration(text: String): Long? {
        val m = Regex("""^(\d{1,4})\s*([smhdсмчд])$""", RegexOption.IGNORE_CASE).find(text.trim()) ?: return null
        val n = m.groupValues[1].toLong()
        return when (m.groupValues[2].lowercase()) {
            "s", "с" -> n * 1_000L
            "m", "м" -> n * 60_000L
            "h", "ч" -> n * 3_600_000L
            "d", "д" -> n * 86_400_000L
            else -> null
        }
    }
}
