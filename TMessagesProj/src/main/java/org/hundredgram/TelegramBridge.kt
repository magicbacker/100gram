package org.hundredgram

import android.view.Window
import android.widget.Toast
import org.telegram.messenger.AndroidUtilities
import org.telegram.messenger.FileLog
import org.telegram.messenger.FlagSecureReason
import org.telegram.messenger.LocaleController
import org.telegram.messenger.MessageObject
import org.telegram.messenger.MessagesController
import org.telegram.messenger.MessagesStorage
import org.telegram.messenger.NotificationCenter
import org.telegram.messenger.NotificationsController
import org.telegram.messenger.R
import org.telegram.messenger.UserConfig
import org.telegram.tgnet.TLRPC
import org.telegram.ui.Components.BulletinFactory

/**
 * The only Kotlin engine file that touches Telegram/Nekogram classes. Keeping the coupling here
 * makes upstream merges cheap: if a signature changes, only this file breaks.
 * (UI code in org.hundredgram.ui is Java and talks to Telegram UI classes directly.)
 */
internal object TelegramBridge {

    fun string(res: Int): String = LocaleController.getString(res)

    fun format(res: Int, vararg args: Any?): String = LocaleController.formatString(res, *args)

    fun reloadDialogs(account: Int) {
        if (account < 0 || account >= UserConfig.MAX_ACCOUNT_COUNT) return
        HundredGram.runOnUi {
            NotificationCenter.getInstance(account).postNotificationName(NotificationCenter.dialogsNeedReload)
        }
    }

    /** Only activated accounts: NotificationCenter has exactly MAX_ACCOUNT_COUNT slots. */
    fun reloadAllDialogs() {
        for (account in 0 until UserConfig.MAX_ACCOUNT_COUNT) {
            if (UserConfig.getInstance(account).isClientActivated()) reloadDialogs(account)
        }
    }

    /** True when Telegram itself keeps FLAG_SECURE on this window (secret chat, protected content...). */
    fun isSecuredByTelegram(window: Window): Boolean = FlagSecureReason.isSecuredNow(window)

    /** Drops already-shown notifications of a chat that just got hidden or frozen. */
    fun clearNotifications(account: Int, dialogId: Long) {
        if (account < 0 || account >= UserConfig.MAX_ACCOUNT_COUNT) return
        HundredGram.runOnUi {
            NotificationsController.getInstance(account).removeNotificationsForDialog(dialogId)
        }
    }

    /** Recomputes the launcher badge after chats were hidden/frozen or came back. */
    fun updateBadges() {
        HundredGram.runOnUi {
            for (account in 0 until UserConfig.MAX_ACCOUNT_COUNT) {
                if (UserConfig.getInstance(account).isClientActivated()) {
                    NotificationsController.getInstance(account).updateBadge()
                }
            }
        }
    }

    /** Plain copy of a stored message, for the encrypted Anti-Recall table. */
    class MessageSnapshot(
        val dialogId: Long,
        val messageId: Int,
        val senderId: Long,
        val date: Int,
        val text: String?,
        val mediaType: String?,
    )

    /**
     * Server deletions that Anti-Recall intercepted. On Telegram's storage queue every stored
     * message is either kept ([keep] returns true: snapshot + re-bind with the "deleted" mark)
     * or deleted for real exactly as Telegram would have done (own messages, bots, unknown ids).
     */
    fun recallMessages(
        account: Int,
        peerKey: Long,
        ids: List<Int>,
        keep: (out: Boolean, fromBot: Boolean) -> Boolean,
        kept: (List<MessageSnapshot>) -> Unit,
    ) {
        if (account < 0 || account >= UserConfig.MAX_ACCOUNT_COUNT || ids.isEmpty()) return
        val storage = MessagesStorage.getInstance(account)
        val controller = MessagesController.getInstance(account)
        storage.storageQueue.postRunnable {
            val snapshots = ArrayList<MessageSnapshot>()
            val refresh = HashMap<Long, ArrayList<MessageObject>>()
            val keptIds = HashSet<Int>()
            val inList = ids.joinToString(",")
            val sql = if (peerKey != 0L) {
                "SELECT uid, data FROM messages_v2 WHERE uid = $peerKey AND mid IN ($inList)"
            } else {
                "SELECT uid, data FROM messages_v2 WHERE mid IN ($inList)"
            }
            var cursor: org.telegram.SQLite.SQLiteCursor? = null
            try {
                cursor = storage.database.queryFinalized(sql)
                while (cursor.next()) {
                    val uid = cursor.longValue(0)
                    val data = cursor.byteBufferValue(1) ?: continue
                    val message = TLRPC.Message.TLdeserialize(data, data.readInt32(false), false)
                    data.reuse()
                    if (message == null) continue
                    // private chats and basic groups share one id space per account; channels don't
                    if (peerKey == 0L && (message.peer_id?.channel_id ?: 0L) != 0L) continue
                    val fromId = MessageObject.getFromChatId(message)
                    val fromBot = fromId > 0 && controller.getUser(fromId)?.bot == true
                    if (!keep(message.out, fromBot)) continue
                    message.dialog_id = uid
                    keptIds.add(message.id)
                    snapshots.add(
                        MessageSnapshot(uid, message.id, fromId, message.date, message.message, message.media?.javaClass?.simpleName)
                    )
                    refresh.getOrPut(uid) { ArrayList() }.add(MessageObject(account, message, true, true))
                }
            } catch (t: Throwable) {
                FileLog.e(t)
            } finally {
                cursor?.dispose()
            }
            kept(snapshots)

            val apply = ArrayList<Int>()
            ids.forEach { if (it !in keptIds) apply.add(it) }
            if (apply.isNotEmpty()) {
                try {
                    val dialogIds = storage.markMessagesAsDeleted(peerKey, apply, false, true, 0, 0)
                    storage.updateDialogsWithDeletedMessages(peerKey, -peerKey, apply, dialogIds)
                } catch (t: Throwable) {
                    FileLog.e(t)
                }
            }
            AndroidUtilities.runOnUIThread {
                val center = NotificationCenter.getInstance(account)
                for ((dialogId, objects) in refresh) {
                    center.postNotificationName(NotificationCenter.replaceMessagesObjects, dialogId, objects)
                }
                if (apply.isNotEmpty()) {
                    center.postNotificationName(NotificationCenter.messagesDeleted, apply, -peerKey, false)
                    // as MessagesController does: dialog previews must not show these any more
                    if (peerKey == 0L) {
                        apply.forEach { controller.dialogMessagesByIds.get(it)?.deleted = true }
                    } else {
                        controller.dialogMessage.get(peerKey)?.forEach { obj ->
                            if (obj != null && obj.id in apply) obj.deleted = true
                        }
                    }
                    val deleted = androidx.collection.LongSparseArray<ArrayList<Int>>()
                    deleted.put(peerKey, apply)
                    NotificationsController.getInstance(account).removeDeletedMessagesFromNotifications(deleted, false)
                }
            }
        }
    }

    /** Stored text of a message (null if unknown), read on Telegram's storage queue. */
    fun loadMessageText(account: Int, dialogId: Long, messageId: Int, done: (String?) -> Unit) {
        if (account < 0 || account >= UserConfig.MAX_ACCOUNT_COUNT) return
        val storage = MessagesStorage.getInstance(account)
        storage.storageQueue.postRunnable {
            var text: String? = null
            var cursor: org.telegram.SQLite.SQLiteCursor? = null
            try {
                cursor = storage.database.queryFinalized(
                    "SELECT data FROM messages_v2 WHERE uid = $dialogId AND mid = $messageId LIMIT 1"
                )
                if (cursor.next()) {
                    val data = cursor.byteBufferValue(0)
                    if (data != null) {
                        text = TLRPC.Message.TLdeserialize(data, data.readInt32(false), false)?.message
                        data.reuse()
                    }
                }
            } catch (t: Throwable) {
                FileLog.e(t)
            } finally {
                cursor?.dispose()
            }
            done(text)
        }
    }

    /** Re-issues a read receipt that Ghost Mode deferred (used by "read on reply"). */
    fun replayReadReceipt(account: Int, dialogId: Long, maxId: Int) {
        HundredGram.runOnUi {
            MessagesController.getInstance(account)
                .markDialogAsRead(dialogId, maxId, maxId, 0, false, 0, 0, true, 0)
        }
    }

    /** Telegram-style bulletin at the bottom of the current screen; Toast if there is no UI. */
    fun showBulletin(text: CharSequence, error: Boolean = false) {
        HundredGram.runOnUi {
            try {
                val factory = BulletinFactory.global()
                if (error) {
                    factory.createErrorBulletin(text).show()
                } else {
                    factory.createSimpleBulletin(R.raw.info, text).show()
                }
            } catch (t: Throwable) {
                Toast.makeText(HundredGram.context, text, Toast.LENGTH_SHORT).show()
            }
        }
    }
}
