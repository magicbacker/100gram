package org.hundredgram.features

import org.hundredgram.HundredGramConfig
import org.hundredgram.TelegramBridge
import org.hundredgram.features.duress.Duress
import org.hundredgram.features.ghost.GhostMode
import org.hundredgram.features.icebox.Icebox
import org.telegram.messenger.R
import java.text.DateFormat
import java.util.Date

/**
 * Local "..commands" typed into any chat. They are intercepted before sending and never
 * leave the device:
 *   ..ice 2h     — freeze this chat into Icebox for 2 hours (s/m/h/d)
 *   ..sober      — add/remove this chat to the Sober Lock list
 *   ..ghost      — add/remove this chat to the Ghost Mode whitelist
 *   ..secret     — hide/show this chat when the duress PIN is used
 */
object LocalCommands {
    private const val PREFIX = ".."

    fun isCommand(message: CharSequence?): Boolean {
        val text = message?.toString()?.trim() ?: return false
        return text.startsWith(PREFIX) && text.length <= 64
    }

    fun handle(account: Int, dialogId: Long, message: String?): Boolean {
        val text = message?.trim() ?: return false
        if (!text.startsWith(PREFIX) || text.length > 64) return false
        val parts = text.removePrefix(PREFIX).split(Regex("\\s+"), limit = 2)
        val reply: String = when (parts[0].lowercase()) {
            "ice", "лёд", "лед" -> {
                val duration = parts.getOrNull(1)?.let { Icebox.parseDuration(it) } ?: 3_600_000L
                Icebox.freeze(account, dialogId, duration)
                val until = DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT)
                    .format(Date(System.currentTimeMillis() + duration))
                TelegramBridge.format(R.string.HgCmdIce, until)
            }
            "sober", "трезв" -> {
                val set = HundredGramConfig.soberDialogs.toMutableSet()
                val added = if (dialogId in set) { set.remove(dialogId); false } else { set.add(dialogId); true }
                HundredGramConfig.soberDialogs = set
                TelegramBridge.string(if (added) R.string.HgCmdSoberOn else R.string.HgCmdSoberOff)
            }
            "ghost", "призрак" -> TelegramBridge.string(
                if (GhostMode.toggleWhitelist(dialogId)) R.string.HgCmdGhostOn else R.string.HgCmdGhostOff
            )
            "secret", "секрет" -> TelegramBridge.string(
                if (Duress.toggleSecret(account, dialogId)) R.string.HgCmdSecretOn else R.string.HgCmdSecretOff
            )
            else -> return false
        }
        TelegramBridge.showBulletin(reply)
        return true
    }
}
