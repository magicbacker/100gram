package org.hundredgram

import org.telegram.messenger.MessagesController
import org.telegram.messenger.NotificationCenter

/**
 * The only Kotlin file that touches Telegram/Nekogram classes. Keeping the coupling here
 * makes upstream merges cheap: if a signature changes, only this file breaks.
 */
internal object TelegramBridge {

    fun reloadDialogs(account: Int) {
        HundredGram.runOnUi {
            NotificationCenter.getInstance(account).postNotificationName(NotificationCenter.dialogsNeedReload)
        }
    }

    /** Re-issues a read receipt that Ghost Mode deferred (used by "read on reply"). */
    fun replayReadReceipt(account: Int, dialogId: Long, maxId: Int) {
        HundredGram.runOnUi {
            MessagesController.getInstance(account)
                .markDialogAsRead(dialogId, maxId, maxId, 0, false, 0, 0, true, 0)
        }
    }
}
