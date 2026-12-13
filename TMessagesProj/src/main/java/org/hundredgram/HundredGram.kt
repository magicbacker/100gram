package org.hundredgram

import android.app.Activity
import android.app.Application
import android.content.Context
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.WindowManager
import org.hundredgram.db.HundredGramDatabase
import org.hundredgram.features.applock.AppLock
import org.hundredgram.features.icebox.Icebox
import java.lang.ref.WeakReference

/**
 * 100gram entry point. Everything 100gram-specific lives under org.hundredgram.*;
 * upstream (Nekogram / Telegram) sources only call [HundredGramHooks].
 *
 * Author: Tool Exe. Licensed under GPLv3 (inherits Nekogram / Telegram-Android licensing).
 */
object HundredGram {
    const val APP_NAME = "100gram"
    const val AUTHOR = "Tool Exe"
    const val REPO_URL = "https://github.com/magicbacker/100gram"

    @Volatile
    private var appContext: Context? = null
    private var currentActivity: WeakReference<Activity>? = null
    private var startedActivities = 0

    val mainHandler: Handler by lazy { Handler(Looper.getMainLooper()) }

    val context: Context
        get() = appContext ?: error("HundredGram.init() was not called")

    val isInitialized: Boolean
        get() = appContext != null

    val topActivity: Activity?
        get() = currentActivity?.get()?.takeUnless { it.isFinishing }

    @Synchronized
    fun init(context: Context) {
        if (appContext != null) return
        val app = context.applicationContext ?: context
        appContext = app
        HundredGramConfig.init(app)
        HundredGramDatabase.get(app)
        Icebox.load()
        org.hundredgram.features.antirecall.AntiRecall.load()
        AppLock.onProcessStart()
        (app as? Application)?.registerActivityLifecycleCallbacks(Lifecycle)
    }

    fun runOnUi(block: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) block() else mainHandler.post(block)
    }

    /**
     * Streamer Mode / "secure screen" forbid screenshots. App lock does NOT: it only hides the
     * app's thumbnail in Recents (API 33+ natively, older devices get FLAG_SECURE while paused).
     * FLAG_SECURE that Telegram itself set (secret chats, protected content, passcode) is kept.
     */
    fun applyWindowPolicy(activity: Activity) {
        val window = activity.window ?: return
        if (wantsSecure()) {
            window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        } else if (!TelegramBridge.isSecuredByTelegram(window)) {
            window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
        }
        if (Build.VERSION.SDK_INT >= 33) {
            activity.setRecentsScreenshotEnabled(!AppLock.isEnabled)
        }
    }

    private fun wantsSecure() = HundredGramConfig.streamerMode || HundredGramConfig.secureScreen

    /** Pre-33: the Recents snapshot is taken after onPause, so blank it only while we are away. */
    private fun hideFromRecents(activity: Activity) {
        if (Build.VERSION.SDK_INT >= 33 || !AppLock.isEnabled || wantsSecure()) return
        activity.window?.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
    }

    private object Lifecycle : Application.ActivityLifecycleCallbacks {
        override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) {
            applyWindowPolicy(activity)
        }

        override fun onActivityStarted(activity: Activity) {
            startedActivities++
        }

        override fun onActivityResumed(activity: Activity) {
            currentActivity = WeakReference(activity)
            applyWindowPolicy(activity)
            AppLock.onActivityResumed(activity)
            if (activity !is org.hundredgram.features.applock.LockActivity) {
                mainHandler.postDelayed({ org.hundredgram.features.update.Updater.maybeAutoCheck() }, 5_000)
            }
        }

        override fun onActivityPaused(activity: Activity) {
            hideFromRecents(activity)
        }

        override fun onActivityStopped(activity: Activity) {
            startedActivities = maxOf(0, startedActivities - 1)
            if (startedActivities == 0) AppLock.onBackground()
        }

        override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit

        override fun onActivityDestroyed(activity: Activity) {
            if (currentActivity?.get() === activity) currentActivity = null
        }
    }
}
