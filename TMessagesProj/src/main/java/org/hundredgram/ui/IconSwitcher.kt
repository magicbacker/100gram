package org.hundredgram.ui

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import org.hundredgram.HundredGramConfig

/**
 * Launcher icon variants. 100gram re-skins four of the existing upstream <activity-alias>
 * entries, so no manifest conflicts with Telegram's LauncherIconController are introduced.
 */
object IconSwitcher {
    data class Variant(val id: String, val title: String, val alias: String)

    val variants = listOf(
        Variant("classic", "100g Classic (гранёная рюмка)", "org.telegram.messenger.DefaultIcon"),
        Variant("frost", "Crystal Frost", "org.telegram.messenger.AquaIcon"),
        Variant("black", "Black Label", "org.telegram.messenger.PremiumIcon"),
        Variant("silver", "Silver Shot", "org.telegram.messenger.TurboIcon"),
    )

    fun apply(context: Context, id: String) {
        val target = variants.firstOrNull { it.id == id } ?: return
        val pm = context.packageManager
        // enable target first so the app never has zero launcher entries
        pm.setComponentEnabledSetting(
            ComponentName(context.packageName, target.alias),
            PackageManager.COMPONENT_ENABLED_STATE_ENABLED, PackageManager.DONT_KILL_APP
        )
        variants.filter { it.id != id }.forEach {
            pm.setComponentEnabledSetting(
                ComponentName(context.packageName, it.alias),
                PackageManager.COMPONENT_ENABLED_STATE_DISABLED, PackageManager.DONT_KILL_APP
            )
        }
        HundredGramConfig.launcherIcon = id
    }
}
