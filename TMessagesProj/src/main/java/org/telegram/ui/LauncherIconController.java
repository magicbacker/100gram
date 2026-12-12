package org.telegram.ui;

import android.content.ComponentName;
import android.content.Context;
import android.content.pm.PackageManager;

import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.R;

public class LauncherIconController {
    public static void tryFixLauncherIconIfNeeded() {
        for (LauncherIcon icon : LauncherIcon.values()) {
            if (isEnabled(icon)) {
                disableLegacyIcons(ApplicationLoader.applicationContext); // 100gram
                return;
            }
        }

        setIcon(LauncherIcon.DEFAULT);
    }

    public static boolean isEnabled(LauncherIcon icon) {
        Context ctx = ApplicationLoader.applicationContext;
        int i = ctx.getPackageManager().getComponentEnabledSetting(icon.getComponentName(ctx));
        return i == PackageManager.COMPONENT_ENABLED_STATE_ENABLED || i == PackageManager.COMPONENT_ENABLED_STATE_DEFAULT && icon == LauncherIcon.DEFAULT;
    }

    // 100gram: Telegram-branded aliases that are still declared in the manifest but no longer offered.
    private static final String[] LEGACY_ICON_KEYS = {
            "NoxIcon", "MerioIcon", "RainbowIcon", "OldSchoolIcon", "MusheenIcon", "SpaceIcon", "CloudIcon", "NeonIcon", "MaterialIcon"
    };

    public static void setIcon(LauncherIcon icon) {
        Context ctx = ApplicationLoader.applicationContext;
        PackageManager pm = ctx.getPackageManager();
        // enable the target first so the launcher never has zero entries
        pm.setComponentEnabledSetting(icon.getComponentName(ctx), PackageManager.COMPONENT_ENABLED_STATE_ENABLED, PackageManager.DONT_KILL_APP);
        for (LauncherIcon i : LauncherIcon.values()) {
            if (i != icon) {
                pm.setComponentEnabledSetting(i.getComponentName(ctx), PackageManager.COMPONENT_ENABLED_STATE_DISABLED, PackageManager.DONT_KILL_APP);
            }
        }
        disableLegacyIcons(ctx);
    }

    private static void disableLegacyIcons(Context ctx) {
        PackageManager pm = ctx.getPackageManager();
        for (String key : LEGACY_ICON_KEYS) {
            try {
                ComponentName component = new ComponentName(ctx.getPackageName(), "org.telegram.messenger." + key);
                if (pm.getComponentEnabledSetting(component) == PackageManager.COMPONENT_ENABLED_STATE_ENABLED) {
                    pm.setComponentEnabledSetting(component, PackageManager.COMPONENT_ENABLED_STATE_DISABLED, PackageManager.DONT_KILL_APP);
                }
            } catch (Exception ignore) {
            }
        }
    }

    public enum LauncherIcon {
        // 100gram: only the four 100gram glasses (they re-skin these upstream aliases).
        DEFAULT("DefaultIcon", R.drawable.hg_icon_bg_classic, R.drawable.hg_icon_fg_classic, R.string.HgIconClassic),
        AQUA("AquaIcon", R.drawable.hg_icon_bg_frost, R.drawable.hg_icon_fg_frost, R.string.HgIconFrost),
        PREMIUM("PremiumIcon", R.drawable.hg_icon_bg_black, R.drawable.hg_icon_fg_black, R.string.HgIconBlack),
        TURBO("TurboIcon", R.drawable.hg_icon_bg_silver, R.drawable.hg_icon_fg_silver, R.string.HgIconSilver);

        public final String key;
        public final int background;
        public final int foreground;
        public final int title;
        public final boolean premium;

        private ComponentName componentName;

        public ComponentName getComponentName(Context ctx) {
            if (componentName == null) {
                componentName = new ComponentName(ctx.getPackageName(), "org.telegram.messenger." + key);
            }
            return componentName;
        }

        LauncherIcon(String key, int background, int foreground, int title) {
            this(key, background, foreground, title, false);
        }

        LauncherIcon(String key, int background, int foreground, int title, boolean premium) {
            this.key = key;
            this.background = background;
            this.foreground = foreground;
            this.title = title;
            this.premium = premium;
        }
    }
}
