package org.hundredgram

import android.content.Context
import android.text.Editable
import androidx.collection.LongSparseArray
import org.hundredgram.features.LocalCommands
import org.hundredgram.features.antirecall.AntiRecall
import org.hundredgram.features.duress.Duress
import org.hundredgram.features.ghost.GhostMode
import org.hundredgram.features.icebox.Icebox
import org.hundredgram.features.soberlock.SoberLock
import org.hundredgram.features.toast.ToastEngine

/**
 * The ONLY surface upstream Java code talks to. Every method is a single-line call site
 * in Nekogram/Telegram sources, is @JvmStatic, never throws, and fails open.
 */
object HundredGramHooks {

    fun interface DialogIdExtractor<T> {
        fun idOf(item: T): Long
    }

    /** ApplicationLoader.onCreate() */
    @JvmStatic
    fun init(context: Context) = safe(Unit) { HundredGram.init(context) }

    /** MessagesController.sendTyping() */
    @JvmStatic
    fun shouldBlockTyping(dialogId: Long): Boolean = safe(false) { GhostMode.blockTyping(dialogId) }

    /** MessagesController.updateTimerProc(): suppress "online" pings. */
    @JvmStatic
    fun isOnlineBlocked(): Boolean = safe(false) { GhostMode.blockOnline() }

    /** MessagesController.completeReadTask() */
    @JvmStatic
    fun shouldBlockReadReceipt(account: Int, dialogId: Long, maxId: Int): Boolean =
        safe(false) { GhostMode.blockRead(account, dialogId, maxId) }

    /** StoriesController.markStoryAsRead() / StoriesList.markAsRead() (incrementStoryViews) */
    @JvmStatic
    fun shouldBlockStoryRead(dialogId: Long): Boolean = safe(false) { GhostMode.blockStoryView(dialogId) }

    /**
     * MessagesController.markMessageContentAsRead / markMentionMessageAsRead / markMessageAsRead2:
     * the "listened" / "viewed" mark on voice, round videos and view-once media.
     */
    @JvmStatic
    fun shouldBlockContentRead(dialogId: Long): Boolean = safe(false) { GhostMode.blockContentRead(dialogId) }

    /**
     * MessagesController.processUpdateArray: deletions that came from the server, keyed by 0
     * (private chats / basic groups) or -channelId. Returns what Telegram should still delete:
     * nothing while Anti-Recall is on.
     */
    @JvmStatic
    fun interceptDeletedMessages(account: Int, deleted: LongSparseArray<ArrayList<Int>>?): LongSparseArray<ArrayList<Int>>? =
        safe(deleted) {
            if (deleted == null || !AntiRecall.enabled) return@safe deleted
            for (i in 0 until deleted.size()) {
                val ids = deleted.valueAt(i) ?: continue
                AntiRecall.onRecalled(account, deleted.keyAt(i), ids)
            }
            null
        }

    /**
     * MessagesStorage.overwriteChannel() / clearLocalDatabase(): these wipe a chat's local
     * messages (a channel that was offline too long, "clear local database"). Messages kept by
     * Anti-Recall are not on the server any more, so they are left in place:
     * returns " AND mid NOT IN (...)" for the DELETE, or "".
     */
    @JvmStatic
    fun keepRecalledSql(account: Int, dialogId: Long): String = safe("") {
        val ids = AntiRecall.keptIds(account, dialogId, TelegramBridge.isChannel(account, dialogId))
        if (ids.isEmpty()) "" else ids.joinToString(",", " AND mid NOT IN (", ")")
    }

    /** MessageFilterHelper.shouldBlockMessage(): incoming message text matches a 100gram filter. */
    @JvmStatic
    fun isFilteredText(out: Boolean, text: CharSequence?): Boolean =
        safe(false) { org.hundredgram.features.filters.MessageFilters.isFiltered(out, text) }

    /** MessagesController.processUpdateArray, TL_updateEditMessage / TL_updateEditChannelMessage. */
    @JvmStatic
    fun onMessageEdited(account: Int, dialogId: Long, messageId: Int, editDate: Int, newText: String?) =
        safe(Unit) { AntiRecall.onEdited(account, dialogId, messageId, editDate, newText) }

    /** ChatMessageCell.measureTime(): "deleted" mark in front of the time, or null. */
    @JvmStatic
    fun recalledMark(account: Int, channelId: Long, messageId: Int): CharSequence? = safe(null) {
        if (messageId > 0 && AntiRecall.isRecalled(account, channelId, messageId)) {
            TelegramBridge.string(org.telegram.messenger.R.string.HgRecalledMark)
        } else {
            null
        }
    }

    /**
     * MessageObject.isSecretMedia / needDrawBluredPreview / isVoiceOnce / isRoundOnce and
     * FileLoader.getPathToMessage (regular chats only): view-once media is kept like normal media.
     */
    @JvmStatic
    fun keepViewOnce(): Boolean = try {
        HundredGramConfig.keepViewOnce
    } catch (t: Throwable) {
        false
    }

    /** ChatActivity message menu: show "Edit history". */
    @JvmStatic
    fun hasEditHistory(account: Int, dialogId: Long, messageId: Int): Boolean =
        safe(false) { AntiRecall.hasEdits(account, dialogId, messageId) }

    /** NotificationsController: duress-hidden and frozen chats never notify or count in the badge. */
    @JvmStatic
    fun shouldMuteDialog(account: Int, dialogId: Long): Boolean = safe(false) {
        Duress.isHidden(account, dialogId) || Icebox.isFrozen(account, dialogId)
    }

    /**
     * SendMessagesHelper.sendMessage(SendMessageParams). Returns true when the message
     * must NOT be sent (Sober Lock, or a local 100gram "..command").
     */
    @JvmStatic
    fun shouldBlockSend(account: Int, dialogId: Long, message: String?): Boolean = safe(false) {
        when {
            LocalCommands.handle(account, dialogId, message) -> true
            SoberLock.blockOutgoing(dialogId) -> true
            else -> {
                GhostMode.onOutgoingMessage(account, dialogId)
                false
            }
        }
    }

    /** SendMessagesHelper.sendMessage(ArrayList<MessageObject>, peer, ...): forwards. */
    @JvmStatic
    fun shouldBlockForward(peer: Long): Boolean = safe(false) { SoberLock.blockOutgoing(peer) }

    /**
     * ChatActivityEnterView.sendMessageInternal(), before the composer is cleared: Sober Mode
     * stops the send here so the typed text (or recorded voice) stays. "..commands" pass through.
     */
    @JvmStatic
    fun shouldBlockComposerSend(dialogId: Long, text: CharSequence?): Boolean = safe(false) {
        !LocalCommands.isCommand(text) && SoberLock.blockOutgoing(dialogId)
    }

    /** VoIPHelper.startCall() */
    @JvmStatic
    fun shouldBlockCall(userId: Long): Boolean = safe(false) { SoberLock.blockCall(userId) }

    /** ChatActivityEnterView TextWatcher.afterTextChanged(): "Тост" snippets. */
    @JvmStatic
    fun onComposerTextChanged(editable: Editable?): Boolean = safe(false) {
        editable != null && ToastEngine.expandIfNeeded(editable)
    }

    /** DialogsAdapter: Icebox + duress-hidden chats are removed from the visible list. */
    @JvmStatic
    fun <T> filterDialogs(list: ArrayList<T>, account: Int, extractor: DialogIdExtractor<T>): ArrayList<T> =
        safe(list) {
            if (!Icebox.hasEntries(account) && !Duress.hasHiddenDialogs(account)) return@safe list
            val filtered = ArrayList<T>(list.size)
            for (item in list) {
                val id = extractor.idOf(item)
                if (!Icebox.isFrozen(account, id) && !Duress.isHidden(account, id)) filtered.add(item)
            }
            if (filtered.size == list.size) list else filtered
        }

    private inline fun <R> safe(fallback: R, block: () -> R): R = try {
        block()
    } catch (t: Throwable) {
        android.util.Log.e("100gram", "hook failed", t)
        fallback
    }
}
