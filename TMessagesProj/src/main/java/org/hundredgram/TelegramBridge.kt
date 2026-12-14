package org.hundredgram

import android.view.Window
import android.widget.Toast
import org.telegram.messenger.AndroidUtilities
import java.io.File
import org.telegram.tgnet.TLObject
import org.telegram.messenger.ImageLocation
import org.telegram.messenger.FileLoader
import org.telegram.messenger.ChatObject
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
        /** Where the photo / file is (being) saved, or null. */
        val mediaPath: String?,
    )

    /**
     * Server deletions that Anti-Recall intercepted. On Telegram's storage queue every stored
     * message is either kept ([keep] returns true: snapshot + re-bind with the "deleted" mark)
     * or deleted for real exactly as Telegram would have done (own messages, bots, unknown ids).
     * With [mediaDir], photos and files of kept messages (up to [maxMediaBytes]) are copied there,
     * downloading them first if needed.
     */
    fun recallMessages(
        account: Int,
        peerKey: Long,
        ids: List<Int>,
        keep: (out: Boolean, fromBot: Boolean) -> Boolean,
        mediaDir: File?,
        maxMediaBytes: Long,
        kept: (List<MessageSnapshot>) -> Unit,
    ) {
        if (account < 0 || account >= UserConfig.MAX_ACCOUNT_COUNT || ids.isEmpty()) return
        val storage = MessagesStorage.getInstance(account)
        val controller = MessagesController.getInstance(account)
        storage.storageQueue.postRunnable {
            val snapshots = ArrayList<MessageSnapshot>()
            val refresh = HashMap<Long, ArrayList<MessageObject>>()
            val media = ArrayList<Pair<MessageObject, File>>()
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
                    val obj = MessageObject(account, message, true, true)
                    val target = mediaDir?.let { mediaTarget(it, account, peerKey, obj, maxMediaBytes) }
                    if (target != null) media.add(obj to target)
                    snapshots.add(
                        MessageSnapshot(
                            uid, message.id, fromId, message.date, message.message,
                            message.media?.javaClass?.simpleName, target?.absolutePath
                        )
                    )
                    refresh.getOrPut(uid) { ArrayList() }.add(obj)
                }
            } catch (t: Throwable) {
                FileLog.e(t)
            } finally {
                cursor?.dispose()
            }
            kept(snapshots)

            val apply = ArrayList<Int>()
            ids.forEach { if (it !in keptIds) apply.add(it) }
            deleteStoredMessages(account, peerKey, apply)
            AndroidUtilities.runOnUIThread {
                val center = NotificationCenter.getInstance(account)
                for ((dialogId, objects) in refresh) {
                    center.postNotificationName(NotificationCenter.replaceMessagesObjects, dialogId, objects)
                }
                notifyDeleted(account, peerKey, apply)
                media.forEach { (obj, target) -> RecalledMedia.save(account, obj, target) }
            }
        }
    }

    /**
     * Deletes messages for real, as MessagesController does for a server deletion: used for the
     * deletions Anti-Recall lets through and for kept messages whose retention time is over.
     */
    fun applyDeletions(account: Int, peerKey: Long, ids: List<Int>) {
        if (account < 0 || account >= UserConfig.MAX_ACCOUNT_COUNT || ids.isEmpty()) return
        val list = ArrayList(ids)
        MessagesStorage.getInstance(account).storageQueue.postRunnable {
            deleteStoredMessages(account, peerKey, list)
            AndroidUtilities.runOnUIThread { notifyDeleted(account, peerKey, list) }
        }
    }

    /** Storage queue only. */
    private fun deleteStoredMessages(account: Int, peerKey: Long, ids: ArrayList<Int>) {
        if (ids.isEmpty()) return
        try {
            val storage = MessagesStorage.getInstance(account)
            val dialogIds = storage.markMessagesAsDeleted(peerKey, ids, false, true, 0, 0)
            storage.updateDialogsWithDeletedMessages(peerKey, -peerKey, ids, dialogIds)
        } catch (t: Throwable) {
            FileLog.e(t)
        }
    }

    /** UI thread only. */
    private fun notifyDeleted(account: Int, peerKey: Long, ids: ArrayList<Int>) {
        if (ids.isEmpty()) return
        val controller = MessagesController.getInstance(account)
        NotificationCenter.getInstance(account).postNotificationName(NotificationCenter.messagesDeleted, ids, -peerKey, false)
        // as MessagesController does: dialog previews must not show these any more
        if (peerKey == 0L) {
            ids.forEach { controller.dialogMessagesByIds.get(it)?.deleted = true }
        } else {
            controller.dialogMessage.get(peerKey)?.forEach { obj ->
                if (obj != null && obj.id in ids) obj.deleted = true
            }
        }
        val deleted = androidx.collection.LongSparseArray<ArrayList<Int>>()
        deleted.put(peerKey, ids)
        NotificationsController.getInstance(account).removeDeletedMessagesFromNotifications(deleted, false)
    }

    /** true / false, or null when the chat is not known yet. */
    fun isChannel(account: Int, dialogId: Long): Boolean? {
        if (dialogId >= 0) return false
        if (account < 0 || account >= UserConfig.MAX_ACCOUNT_COUNT) return null
        val chat = MessagesController.getInstance(account).getChat(-dialogId) ?: return null
        return ChatObject.isChannel(chat)
    }

    /** The photo size / document Telegram would download for [obj], or null. */
    private fun mediaAttach(obj: MessageObject, maxBytes: Long): TLObject? = when (val media = obj.messageOwner.media) {
        is TLRPC.TL_messageMediaPhoto -> media.photo?.let {
            FileLoader.getClosestPhotoSizeWithSize(it.sizes, AndroidUtilities.getPhotoSize())
        }
        is TLRPC.TL_messageMediaDocument -> media.document?.takeIf { it.size in 1..maxBytes }
        else -> null
    }

    /** File the media of [obj] goes to, or null if it has no photo / file worth saving. */
    private fun mediaTarget(dir: File, account: Int, peerKey: Long, obj: MessageObject, maxBytes: Long): File? {
        val name = mediaAttach(obj, maxBytes)?.let { FileLoader.getAttachFileName(it) }
        if (name.isNullOrEmpty()) return null
        return File(dir, "${account}_${-peerKey}_${obj.id}_$name")
    }

    /**
     * Copies media of recalled messages to app-private storage. A file that is not downloaded
     * yet is requested from Telegram first; right after a deletion its file reference usually
     * still works.
     */
    private object RecalledMedia : NotificationCenter.NotificationCenterDelegate {
        private val io = java.util.concurrent.Executors.newSingleThreadExecutor { r -> Thread(r, "100gram-recall-media") }
        /** attach file name -> targets; UI thread only. */
        private val pending = HashMap<String, MutableList<File>>()
        private val observing = HashSet<Int>()

        fun save(account: Int, obj: MessageObject, target: File) {
            val loader = FileLoader.getInstance(account)
            val src = loader.getPathToMessage(obj.messageOwner)
            if (src != null && src.exists()) {
                copy(src, target)
                return
            }
            val attach = mediaAttach(obj, Long.MAX_VALUE) ?: return
            val name = FileLoader.getAttachFileName(attach)
            if (name.isNullOrEmpty()) return
            if (observing.add(account)) {
                NotificationCenter.getInstance(account).addObserver(this, NotificationCenter.fileLoaded)
                NotificationCenter.getInstance(account).addObserver(this, NotificationCenter.fileLoadFailed)
            }
            pending.getOrPut(name) { ArrayList() }.add(target)
            val media = obj.messageOwner.media
            if (attach is TLRPC.PhotoSize && media is TLRPC.TL_messageMediaPhoto) {
                loader.loadFile(ImageLocation.getForPhoto(attach, media.photo), obj, "jpg", FileLoader.PRIORITY_NORMAL, 0)
            } else if (attach is TLRPC.Document) {
                loader.loadFile(attach, obj, FileLoader.PRIORITY_NORMAL, 0)
            }
        }

        override fun didReceivedNotification(id: Int, account: Int, vararg args: Any?) {
            val name = args.getOrNull(0) as? String ?: return
            val targets = pending.remove(name) ?: return
            if (id == NotificationCenter.fileLoaded) {
                val file = args.getOrNull(1) as? File ?: return
                targets.forEach { copy(file, it) }
            }
        }

        private fun copy(src: File, target: File) {
            io.execute {
                try {
                    target.parentFile?.mkdirs()
                    if (!target.exists() || target.length() != src.length()) src.copyTo(target, overwrite = true)
                } catch (t: Throwable) {
                    FileLog.e(t)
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
