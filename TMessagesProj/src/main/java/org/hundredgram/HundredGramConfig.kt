package org.hundredgram

import android.content.Context
import android.content.SharedPreferences
import kotlin.properties.ReadWriteProperty
import kotlin.reflect.KProperty

/** Persistent 100gram settings (separate prefs file, never mixed with NekoConfig). */
object HundredGramConfig {
    private const val PREFS = "hundredgram_config"

    @Volatile
    internal var prefs: SharedPreferences? = null
        private set

    fun init(context: Context) {
        if (prefs == null) prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    }

    /** Bumped when prefs are replaced underneath (settings import): in-memory caches re-read. */
    @Volatile
    internal var generation = 0
        private set

    internal fun reloadCaches() {
        keepViewOnceCache = null
        generation++
    }

    // --- Ghost Mode (NullcoreGram-style) ---
    var ghostMode by BoolPref("ghost_mode", false)
    var ghostHideOnline by BoolPref("ghost_hide_online", true)
    var ghostHideTyping by BoolPref("ghost_hide_typing", true)
    var ghostHideRead by BoolPref("ghost_hide_read", true)
    var ghostHideStoryViews by BoolPref("ghost_hide_story_views", true)
    var ghostReadOnReply by BoolPref("ghost_read_on_reply", true)
    var ghostWhitelist by LongSetPref("ghost_whitelist")

    // --- Anti-Recall ---
    var antiRecall by BoolPref("anti_recall", true)
    var keepEditHistory by BoolPref("keep_edit_history", true)
    /** Apply deletions of my own messages (other devices) and of bot messages as usual. */
    var antiRecallSkipOwn by BoolPref("anti_recall_skip_own", true)
    var antiRecallSkipBots by BoolPref("anti_recall_skip_bots", true)
    /** Copy photos and files of deleted messages (up to 50 MB each) to app-private storage. */
    var antiRecallSaveMedia by BoolPref("anti_recall_save_media", true)
    /** How long deleted messages are kept, in days; 0 = forever. Older ones are deleted for real. */
    var antiRecallKeepDays by IntPref("anti_recall_keep_days", 0)

    /**
     * View-once / timed photos, videos, voice and round messages behave like normal media
     * (AyuGram-style). Checked while messages are drawn, so the value is cached in memory.
     */
    @Volatile
    private var keepViewOnceCache: Boolean? = null
    var keepViewOnce: Boolean
        get() = keepViewOnceCache ?: prefs?.getBoolean("keep_view_once", true)?.also { keepViewOnceCache = it } ?: false
        set(value) {
            keepViewOnceCache = value
            prefs?.edit()?.putBoolean("keep_view_once", value)?.apply()
        }

    // --- Device protection (Novagram-style) ---
    var streamerMode by BoolPref("streamer_mode", false)
    var secureScreen by BoolPref("secure_screen", false)
    var appLockEnabled by BoolPref("app_lock_enabled", false)
    var appLockBiometric by BoolPref("app_lock_biometric", true)
    var appLockTimeoutSec by IntPref("app_lock_timeout_sec", 60)
    var pinHash by StringPref("pin_hash")
    var pinSalt by StringPref("pin_salt")
    var duressHash by StringPref("duress_hash")
    var duressSalt by StringPref("duress_salt")
    /** Digit counts let the lock keypad confirm automatically (0 = unknown, set before 1.0.2). */
    var pinLength by IntPref("pin_length", 0)
    var duressLength by IntPref("duress_length", 0)
    /** Brute-force protection: consecutive wrong PINs and the wall-clock end of the lockout. */
    var pinFailures by IntPref("pin_failures", 0)
    var pinLockoutUntil by LongPref("pin_lockout_until", 0L)
    /** true while the app was unlocked with the duress PIN; cleared by the real PIN. */
    var duressActive by BoolPref("duress_active", false)

    // --- Updates (GitHub Releases) ---
    var updateAutoCheck by BoolPref("update_auto_check", true)
    var updateLastCheck by LongPref("update_last_check", 0L)
    var updateSkippedVersion by StringPref("update_skipped_version")

    // --- Sober Lock ---
    var soberManual by BoolPref("sober_manual", false)
    var soberScheduleEnabled by BoolPref("sober_schedule", false)
    var soberStartMinute by IntPref("sober_start_minute", 23 * 60)
    var soberEndMinute by IntPref("sober_end_minute", 7 * 60)
    var soberBlockCalls by BoolPref("sober_block_calls", true)
    /** Empty = every chat is locked while Sober Lock is active. */
    var soberDialogs by LongSetPref("sober_dialogs")
    var soberUnlockedUntil by LongPref("sober_unlocked_until", 0L)
    var soberQuizType by IntPref("sober_quiz_type", 0)

    // --- Quick Shot ---
    var quickShotTtl by IntPref("quick_shot_ttl", 15)

    // --- Toast snippets ---
    var toastEnabled by BoolPref("toast_enabled", true)

    // --- Icebox ---
    var iceboxEnabled by BoolPref("icebox_enabled", true)

    // --- Message filters (AyuGram-style) ---
    var messageFiltersEnabled by BoolPref("message_filters_enabled", false)
    /** One word, phrase or /regex/ per line. */
    var messageFilters by StringPref("message_filters", "")

    // --- Appearance ---
    var launcherIcon by StringPref("launcher_icon", "classic")
}

private class BoolPref(private val key: String, private val def: Boolean) : ReadWriteProperty<Any?, Boolean> {
    override fun getValue(thisRef: Any?, property: KProperty<*>): Boolean =
        HundredGramConfig.prefs?.getBoolean(key, def) ?: def

    override fun setValue(thisRef: Any?, property: KProperty<*>, value: Boolean) {
        HundredGramConfig.prefs?.edit()?.putBoolean(key, value)?.apply()
    }
}

private class IntPref(private val key: String, private val def: Int) : ReadWriteProperty<Any?, Int> {
    override fun getValue(thisRef: Any?, property: KProperty<*>): Int =
        HundredGramConfig.prefs?.getInt(key, def) ?: def

    override fun setValue(thisRef: Any?, property: KProperty<*>, value: Int) {
        HundredGramConfig.prefs?.edit()?.putInt(key, value)?.apply()
    }
}

private class LongPref(private val key: String, private val def: Long) : ReadWriteProperty<Any?, Long> {
    override fun getValue(thisRef: Any?, property: KProperty<*>): Long =
        HundredGramConfig.prefs?.getLong(key, def) ?: def

    override fun setValue(thisRef: Any?, property: KProperty<*>, value: Long) {
        HundredGramConfig.prefs?.edit()?.putLong(key, value)?.apply()
    }
}

private class StringPref(private val key: String, private val def: String? = null) : ReadWriteProperty<Any?, String?> {
    override fun getValue(thisRef: Any?, property: KProperty<*>): String? =
        HundredGramConfig.prefs?.getString(key, def) ?: def

    override fun setValue(thisRef: Any?, property: KProperty<*>, value: String?) {
        HundredGramConfig.prefs?.edit()?.putString(key, value)?.apply()
    }
}

private class LongSetPref(private val key: String) : ReadWriteProperty<Any?, Set<Long>> {
    @Volatile
    private var cache: Set<Long>? = null
    @Volatile
    private var cacheGeneration = -1

    override fun getValue(thisRef: Any?, property: KProperty<*>): Set<Long> {
        if (cacheGeneration == HundredGramConfig.generation) cache?.let { return it }
        val raw = HundredGramConfig.prefs?.getStringSet(key, emptySet()) ?: emptySet()
        cacheGeneration = HundredGramConfig.generation
        return raw.mapNotNull { it.toLongOrNull() }.toSet().also { cache = it }
    }

    override fun setValue(thisRef: Any?, property: KProperty<*>, value: Set<Long>) {
        cache = value.toSet()
        cacheGeneration = HundredGramConfig.generation
        HundredGramConfig.prefs?.edit()?.putStringSet(key, value.map { it.toString() }.toSet())?.apply()
    }
}
