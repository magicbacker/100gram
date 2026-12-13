package org.hundredgram

import android.content.Context
import android.text.Editable
import org.hundredgram.features.LocalCommands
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
