package org.hundredgram.features.antirecall

import org.hundredgram.HundredGramConfig
import org.hundredgram.TelegramBridge
import org.hundredgram.db.DeletedMessage
import org.hundredgram.db.HundredGramDatabase
import org.hundredgram.db.MessageEdit
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors

/**
 * Anti-Recall (references: AyuGram, NullcoreGram).
 *
 * Deletions that arrive as updates from the server (the other side, an admin, or one of my
 * other devices) are not applied: the message stays in the chat and in Telegram's own database,
 * and the bubble shows a "deleted" mark. A copy of the text goes to the encrypted 100gram
 * database too, so it survives a cache clear. Deletions made on this device are untouched.
 *
 * Edits keep every previous text; the message menu shows them as "Edit history".
 */
object AntiRecall {
    private val io = Executors.newSingleThreadExecutor { r -> Thread(r, "100gram-antirecall") }

    /** "account:peerKey:messageId"; peerKey = 0 or -channelId, the way updates name messages. */
    private val recalled: MutableSet<String> = ConcurrentHashMap.newKeySet()

    /** "account:dialogId:messageId" of messages with at least one saved edit. */
    private val edited: MutableSet<String> = ConcurrentHashMap.newKeySet()

    private fun recalledKey(account: Int, peerKey: Long, messageId: Int) = "$account:$peerKey:$messageId"
    private fun editKey(account: Int, dialogId: Long, messageId: Int) = "$account:$dialogId:$messageId"

    val enabled: Boolean get() = HundredGramConfig.antiRecall

    fun load() {
        io.execute {
            val db = HundredGramDatabase.instanceOrNull ?: return@execute
            db.deletedMessages.allKeys().forEach { (a, p, m) -> recalled.add(recalledKey(a, p, m)) }
            db.messageEdits.allKeys().forEach { (a, d, m) -> edited.add(editKey(a, d, m)) }
        }
    }

    /** Server deletions for [peerKey]: mark them, keep a copy, refresh the open chat. */
    fun onRecalled(account: Int, peerKey: Long, messageIds: List<Int>) {
        if (messageIds.isEmpty()) return
        messageIds.forEach { recalled.add(recalledKey(account, peerKey, it)) }
        TelegramBridge.snapshotMessages(account, peerKey, messageIds) { snapshots ->
            if (snapshots.isEmpty()) return@snapshotMessages
            io.execute {
                val db = HundredGramDatabase.instanceOrNull ?: return@execute
                val now = System.currentTimeMillis()
                snapshots.forEach {
                    db.deletedMessages.insert(
                        DeletedMessage(0, account, it.dialogId, it.messageId, it.senderId, it.date, now, it.text, it.mediaType, peerKey)
                    )
                }
            }
        }
    }

    fun isRecalled(account: Int, channelId: Long, messageId: Int): Boolean {
        if (recalled.isEmpty()) return false
        val peerKey = if (channelId != 0L) -channelId else 0L
        return recalled.contains(recalledKey(account, peerKey, messageId))
    }

    /** Called before Telegram stores an edited message: the stored text is still the old one. */
    fun onEdited(account: Int, dialogId: Long, messageId: Int, editDate: Int, newText: String?) {
        if (!HundredGramConfig.keepEditHistory || messageId <= 0) return
        TelegramBridge.loadMessageText(account, dialogId, messageId) { oldText ->
            if (oldText == null || oldText == (newText ?: "")) return@loadMessageText
            edited.add(editKey(account, dialogId, messageId))
            io.execute {
                HundredGramDatabase.instanceOrNull?.messageEdits?.insert(
                    MessageEdit(0, account, dialogId, messageId, editDate, oldText, newText)
                )
            }
        }
    }

    fun hasEdits(account: Int, dialogId: Long, messageId: Int): Boolean =
        edited.isNotEmpty() && edited.contains(editKey(account, dialogId, messageId))

    /** Oldest first. Reads the 100gram database; call off the UI thread when possible. */
    fun editHistory(account: Int, dialogId: Long, messageId: Int): List<MessageEdit> =
        HundredGramDatabase.instanceOrNull?.messageEdits?.history(account, dialogId, messageId) ?: emptyList()

    fun runIo(block: Runnable) = io.execute(block)
}
