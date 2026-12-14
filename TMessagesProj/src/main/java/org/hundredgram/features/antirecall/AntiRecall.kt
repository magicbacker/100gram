package org.hundredgram.features.antirecall

import org.hundredgram.HundredGram
import org.hundredgram.HundredGramConfig
import org.hundredgram.TelegramBridge
import org.hundredgram.db.DeletedMessage
import org.hundredgram.db.HundredGramDatabase
import org.hundredgram.db.MessageEdit
import java.io.File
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

    private const val MAX_MEDIA_BYTES = 50L * 1024 * 1024
    private const val DAY_MS = 24L * 60 * 60 * 1000

    /** App-private folder with copies of photos / files of deleted messages. */
    val mediaDir: File get() = File(HundredGram.context.filesDir, "100gram/recalled")

    fun load() {
        io.execute {
            val db = HundredGramDatabase.instanceOrNull ?: return@execute
            db.deletedMessages.allKeys().forEach { (a, p, m) -> recalled.add(recalledKey(a, p, m)) }
            db.messageEdits.allKeys().forEach { (a, d, m) -> edited.add(editKey(a, d, m)) }
            purgeExpired()
        }
    }

    /**
     * Applies the retention setting: kept messages older than it are deleted for real (from the
     * chat, the journal and the saved media). Call on [runIo].
     */
    fun purgeExpired() {
        val days = HundredGramConfig.antiRecallKeepDays
        if (days <= 0) return
        val db = HundredGramDatabase.instanceOrNull ?: return
        val rows = db.deletedMessages.purgeOlderThan(System.currentTimeMillis() - days * DAY_MS)
        if (rows.isEmpty()) return
        rows.forEach { row ->
            recalled.remove(recalledKey(row.account, row.peerKey, row.messageId))
            row.mediaPath?.let { File(it).delete() }
        }
        rows.groupBy { row -> row.account to row.peerKey }.forEach { (key, list) ->
            TelegramBridge.applyDeletions(key.first, key.second, list.map { it.messageId })
        }
    }

    /**
     * Server deletions for [peerKey]. Kept ones get the mark and an encrypted copy; my own
     * messages (usually deleted from my other device) and bot messages (bots delete and resend
     * status messages all the time) are deleted for real unless the filters are switched off.
     */
    fun onRecalled(account: Int, peerKey: Long, messageIds: List<Int>) {
        if (messageIds.isEmpty()) return
        val skipOwn = HundredGramConfig.antiRecallSkipOwn
        val skipBots = HundredGramConfig.antiRecallSkipBots
        TelegramBridge.recallMessages(
            account, peerKey, messageIds,
            keep = { out, fromBot -> !(skipOwn && out) && !(skipBots && fromBot) },
            mediaDir = if (HundredGramConfig.antiRecallSaveMedia) mediaDir else null,
            maxMediaBytes = MAX_MEDIA_BYTES,
        ) { snapshots ->
            // before the chat re-binds the messages, so the mark is there on the first draw;
            // a deletion the server sends twice is stored once
            val fresh = snapshots.filter { recalled.add(recalledKey(account, peerKey, it.messageId)) }
            if (fresh.isEmpty()) return@recallMessages
            io.execute {
                val db = HundredGramDatabase.instanceOrNull ?: return@execute
                val now = System.currentTimeMillis()
                fresh.forEach {
                    db.deletedMessages.insert(
                        DeletedMessage(0, account, it.dialogId, it.messageId, it.senderId, it.date, now, it.text, it.mediaType, peerKey, it.mediaPath)
                    )
                }
            }
        }
    }

    /**
     * Ids of kept messages in [dialogId]. Private chats and basic groups share the per-account
     * id space (peerKey 0); [isChannel] null = unknown, then both kinds are returned, which only
     * means a few more rows survive a wipe.
     */
    fun keptIds(account: Int, dialogId: Long, isChannel: Boolean?): List<Int> {
        if (recalled.isEmpty()) return emptyList()
        val prefixes = ArrayList<String>(2)
        if (isChannel != false && dialogId < 0) prefixes.add("$account:$dialogId:")
        if (isChannel != true) prefixes.add("$account:0:")
        val out = ArrayList<Int>()
        for (key in recalled) {
            val prefix = prefixes.firstOrNull { key.startsWith(it) } ?: continue
            key.substring(prefix.length).toIntOrNull()?.let(out::add)
        }
        return out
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

    /** Journal of kept deletions, newest first. Reads the database: call on [runIo]. */
    fun journal(limit: Int): List<DeletedMessage> =
        HundredGramDatabase.instanceOrNull?.deletedMessages?.recent(limit) ?: emptyList()

    /**
     * Deletes every kept message for real: from the chats, the journal and the saved media.
     * Reads the database: call on [runIo].
     */
    fun clearJournal() {
        val db = HundredGramDatabase.instanceOrNull ?: return
        val keys = db.deletedMessages.allKeys()
        db.deletedMessages.clear()
        recalled.clear()
        mediaDir.deleteRecursively()
        keys.groupBy { (a, p, _) -> a to p }.forEach { (key, list) ->
            TelegramBridge.applyDeletions(key.first, key.second, list.map { it.third })
        }
    }

    fun runIo(block: Runnable) = io.execute(block)
}
