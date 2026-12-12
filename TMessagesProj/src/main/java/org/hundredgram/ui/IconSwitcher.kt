package org.hundredgram.ui

import org.hundredgram.HundredGramConfig
import org.telegram.ui.LauncherIconController

/**
 * Launcher icon variants. 100gram re-skins four of the existing upstream <activity-alias>
 * entries (see LauncherIconController.LauncherIcon), so the native Telegram icon picker
 * (Appearance → App icon, and the 100gram screen) switches them. This object only maps the
 * old 100gram ids onto that controller, so there is a single source of truth and the launcher
 * never ends up with two icons.
 */
object IconSwitcher {
    private val byId = mapOf(
        "classic" to LauncherIconController.LauncherIcon.DEFAULT,
        "frost" to LauncherIconController.LauncherIcon.AQUA,
        "black" to LauncherIconController.LauncherIcon.PREMIUM,
        "silver" to LauncherIconController.LauncherIcon.TURBO,
    )

    fun apply(id: String) {
        val icon = byId[id] ?: return
        LauncherIconController.setIcon(icon)
        HundredGramConfig.launcherIcon = id
    }
}
