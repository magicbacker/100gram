package org.hundredgram

import android.view.Window
import android.widget.Toast
import org.telegram.messenger.FlagSecureReason
import org.telegram.messenger.LocaleController
import org.telegram.messenger.MessagesController
import org.telegram.messenger.NotificationCenter
import org.telegram.messenger.NotificationsController
import org.telegram.messenger.R
import org.telegram.messenger.UserConfig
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
