package org.hundredgram.features.soberlock

import org.hundredgram.HundredGram
import org.hundredgram.HundredGramConfig
import org.hundredgram.TelegramBridge
import org.hundredgram.db.HundredGramDatabase
import org.hundredgram.ui.SoberQuizAlert
import org.telegram.messenger.R
import java.util.Calendar

/**
 * «Трезвый режим». Blocks outgoing messages / voice / calls to selected chats either manually
 * or inside a time window (which may cross midnight). Early unlock requires [SoberQuiz].
 */
object SoberLock {
    const val EARLY_UNLOCK_MS = 30 * 60 * 1000L

    fun isWithin(minuteOfDay: Int, start: Int, end: Int): Boolean = when {
        start == end -> false
        start < end -> minuteOfDay in start until end
        else -> minuteOfDay >= start || minuteOfDay < end // crosses midnight, e.g. 23:00-07:00
    }

    private fun nowMinute(cal: Calendar = Calendar.getInstance()) =
        cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)

    /** Monday = bit 0 ... Sunday = bit 6 */
    private fun dayBit(cal: Calendar): Int = 1 shl ((cal.get(Calendar.DAY_OF_WEEK) + 5) % 7)

    fun isActiveFor(dialogId: Long, now: Long = System.currentTimeMillis()): Boolean {
        if (now < HundredGramConfig.soberUnlockedUntil) return false
        val cal = Calendar.getInstance().apply { timeInMillis = now }
        // per-chat rule wins
        HundredGramDatabase.instanceOrNull?.soberRules?.get(dialogId)?.let { rule ->
            if (rule.enabled && (rule.daysMask and dayBit(cal)) != 0 &&
                isWithin(nowMinute(cal), rule.startMinute, rule.endMinute)
            ) return true
        }
        val targeted = HundredGramConfig.soberDialogs.let { it.isEmpty() || dialogId in it }
        if (!targeted) return false
        if (HundredGramConfig.soberManual) return true
        return HundredGramConfig.soberScheduleEnabled &&
            isWithin(nowMinute(cal), HundredGramConfig.soberStartMinute, HundredGramConfig.soberEndMinute)
    }

    /** Global switch state (manual or inside the schedule window), regardless of chat targeting. */
    fun isActiveNow(now: Long = System.currentTimeMillis()): Boolean {
        if (now < HundredGramConfig.soberUnlockedUntil) return false
        if (HundredGramConfig.soberManual) return true
        val cal = Calendar.getInstance().apply { timeInMillis = now }
        return HundredGramConfig.soberScheduleEnabled &&
            isWithin(nowMinute(cal), HundredGramConfig.soberStartMinute, HundredGramConfig.soberEndMinute)
    }

    fun blockOutgoing(dialogId: Long): Boolean {
        if (!isActiveFor(dialogId)) return false
        notifyBlocked(TelegramBridge.string(R.string.HgSoberBlockedSend))
        return true
    }

    fun blockCall(userId: Long): Boolean {
        if (!HundredGramConfig.soberBlockCalls || !isActiveFor(userId)) return false
        notifyBlocked(TelegramBridge.string(R.string.HgSoberBlockedCall))
        return true
    }

    fun unlockEarly(durationMs: Long = EARLY_UNLOCK_MS) {
        HundredGramConfig.soberUnlockedUntil = System.currentTimeMillis() + durationMs
    }

    @Volatile
    private var lastNoticeAt = 0L

    private fun notifyBlocked(text: String) {
        // a forward with a comment hits both the text and the forward check: one alert is enough
        val now = System.currentTimeMillis()
        if (now - lastNoticeAt < 1_500L) return
        lastNoticeAt = now
        HundredGram.runOnUi {
            if (!SoberQuizAlert.showBlocked(text)) TelegramBridge.showBulletin(text, error = true)
        }
    }
}
