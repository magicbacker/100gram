package org.hundredgram.features

import android.widget.Toast
import org.hundredgram.HundredGram
import org.hundredgram.features.duress.Duress
import org.hundredgram.features.ghost.GhostMode
import org.hundredgram.features.icebox.Icebox
import org.hundredgram.HundredGramConfig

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

    fun handle(account: Int, dialogId: Long, message: String?): Boolean {
        val text = message?.trim() ?: return false
        if (!text.startsWith(PREFIX) || text.length > 64) return false
        val parts = text.removePrefix(PREFIX).split(Regex("\\s+"), limit = 2)
        val reply: String = when (parts[0].lowercase()) {
            "ice", "лёд", "лед" -> {
                val duration = parts.getOrNull(1)?.let { Icebox.parseDuration(it) } ?: 3_600_000L
                Icebox.freeze(account, dialogId, duration)
                "❄️ Чат заморожен до автоматического возврата"
            }
            "sober", "трезв" -> {
                val set = HundredGramConfig.soberDialogs.toMutableSet()
                val added = if (dialogId in set) { set.remove(dialogId); false } else { set.add(dialogId); true }
                HundredGramConfig.soberDialogs = set
                if (added) "🥃 Чат добавлен в Трезвый режим" else "Чат убран из Трезвого режима"
            }
            "ghost", "призрак" -> if (GhostMode.toggleWhitelist(dialogId)) "👻 Чат в белом списке Ghost Mode" else "Чат убран из белого списка"
            "secret", "секрет" -> if (Duress.toggleSecret(account, dialogId)) "🔒 Чат будет скрыт при ложном PIN" else "Чат больше не скрывается"
            else -> return false
        }
        HundredGram.runOnUi { Toast.makeText(HundredGram.context, reply, Toast.LENGTH_SHORT).show() }
        return true
    }
}
