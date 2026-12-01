package org.hundredgram.features.antirecall

import org.hundredgram.HundredGramConfig
import org.hundredgram.db.DeletedMessage
import org.hundredgram.db.HundredGramDatabase
import org.hundredgram.db.MessageEdit
import java.util.concurrent.Executors

/**
 * Anti-Recall (reference: NullcoreGram). Upstream code passes plain values captured from the
 * MessageObject right before Telegram removes/updates it; all writes happen off the UI thread.
 */
object AntiRecall {
    private val io = Executors.newSingleThreadExecutor { r -> Thread(r, "100gram-antirecall") }

    fun onMessageDeleted(account: Int, dialogId: Long, messageId: Int, senderId: Long, date: Int, text: String?, mediaType: String?) {
        if (!HundredGramConfig.antiRecall) return
        io.execute {
            HundredGramDatabase.instanceOrNull?.deletedMessages?.insert(
                DeletedMessage(0, account, dialogId, messageId, senderId, date, System.currentTimeMillis(), text, mediaType)
            )
        }
    }

    fun onMessageEdited(account: Int, dialogId: Long, messageId: Int, editDate: Int, oldText: String?, newText: String?) {
        if (!HundredGramConfig.keepEditHistory || oldText == newText) return
        io.execute {
            HundredGramDatabase.instanceOrNull?.messageEdits?.insert(
                MessageEdit(0, account, dialogId, messageId, editDate, oldText, newText)
            )
        }
    }

    fun isDeleted(account: Int, dialogId: Long, messageId: Int): Boolean =
        HundredGramDatabase.instanceOrNull?.deletedMessages?.isDeleted(account, dialogId, messageId) ?: false
}
