package org.hundredgram.features.applock

import android.app.Activity
import android.content.Intent
import android.util.Base64
import org.hundredgram.HundredGramConfig
import org.hundredgram.features.duress.Duress
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/** PIN / biometric app lock with an optional duress PIN. */
object AppLock {
    enum class Result { OK, DURESS, WRONG, LOCKED_OUT }

    private const val ITERATIONS = 120_000
    /** Free attempts before the first lockout; then 30 s, doubling up to an hour. */
    private const val FREE_ATTEMPTS = 5
    private const val FIRST_LOCKOUT_MS = 30_000L
    private const val MAX_LOCKOUT_MS = 60 * 60_000L
    @Volatile
    private var locked = false
    private var backgroundAt = 0L

    val isEnabled: Boolean get() = HundredGramConfig.appLockEnabled && HundredGramConfig.pinHash != null

    fun onProcessStart() {
        locked = isEnabled
    }

    fun onBackground() {
        backgroundAt = System.currentTimeMillis()
    }

    fun onActivityResumed(activity: Activity) {
        if (!isEnabled || activity is LockActivity) return
        if (!locked && backgroundAt > 0 &&
            System.currentTimeMillis() - backgroundAt > HundredGramConfig.appLockTimeoutSec * 1000L
        ) locked = true
        backgroundAt = 0
        if (locked) {
            activity.startActivity(
                Intent(activity, LockActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NO_ANIMATION)
            )
        }
    }

    fun verify(pin: String): Result {
        if (lockoutRemainingMs() > 0) return Result.LOCKED_OUT
        val real = HundredGramConfig.pinHash
        val realSalt = HundredGramConfig.pinSalt
        if (real != null && realSalt != null && constantEq(hash(pin, realSalt), real)) {
            if (HundredGramConfig.pinLength == 0) HundredGramConfig.pinLength = pin.length
            resetFailures()
            locked = false
            Duress.setActive(false)
            return Result.OK
        }
        val duress = HundredGramConfig.duressHash
        val duressSalt = HundredGramConfig.duressSalt
        if (duress != null && duressSalt != null && constantEq(hash(pin, duressSalt), duress)) {
            if (HundredGramConfig.duressLength == 0) HundredGramConfig.duressLength = pin.length
            resetFailures()
            locked = false
            Duress.setActive(true)
            return Result.DURESS
        }
        return Result.WRONG
    }

    /** Milliseconds until PIN entry is allowed again (0 = not locked out). */
    fun lockoutRemainingMs(now: Long = System.currentTimeMillis()): Long {
        val until = HundredGramConfig.pinLockoutUntil
        if (until <= 0L) return 0L
        val left = until - now
        if (left <= 0L) return 0L
        // clock moved backwards: never wait longer than the longest lockout
        if (left > MAX_LOCKOUT_MS) {
            HundredGramConfig.pinLockoutUntil = now + MAX_LOCKOUT_MS
            return MAX_LOCKOUT_MS
        }
        return left
    }

    /** Counts a fully entered wrong PIN; returns the lockout it started (0 = none yet). */
    fun registerFailure(now: Long = System.currentTimeMillis()): Long {
        val failures = HundredGramConfig.pinFailures + 1
        HundredGramConfig.pinFailures = failures
        val lockout = lockoutFor(failures)
        if (lockout == 0L) return 0L
        HundredGramConfig.pinLockoutUntil = now + lockout
        return lockout
    }

    /** Pause after [failures] wrong PINs in a row: none for the first 4, then 30 s doubling up to 1 h. */
    fun lockoutFor(failures: Int): Long {
        if (failures < FREE_ATTEMPTS) return 0L
        val step = (failures - FREE_ATTEMPTS).coerceAtMost(7)
        return (FIRST_LOCKOUT_MS shl step).coerceAtMost(MAX_LOCKOUT_MS)
    }

    /** Wrong PINs left before the next lockout. */
    fun attemptsLeft(): Int = (FREE_ATTEMPTS - HundredGramConfig.pinFailures).coerceAtLeast(1)

    private fun resetFailures() {
        HundredGramConfig.pinFailures = 0
        HundredGramConfig.pinLockoutUntil = 0L
    }

    /** Side-effect-free checks used by the settings screen to keep the two PINs distinct. */
    fun isRealPin(pin: String): Boolean {
        val real = HundredGramConfig.pinHash ?: return false
        val salt = HundredGramConfig.pinSalt ?: return false
        return constantEq(hash(pin, salt), real)
    }

    fun isDuressPin(pin: String): Boolean {
        val duress = HundredGramConfig.duressHash ?: return false
        val salt = HundredGramConfig.duressSalt ?: return false
        return constantEq(hash(pin, salt), duress)
    }

    /** Biometric success never reveals hidden chats if duress mode is already active. */
    fun unlockWithBiometric() {
        resetFailures()
        locked = false
    }

    fun setPin(pin: String) {
        val salt = newSalt()
        HundredGramConfig.pinSalt = salt
        HundredGramConfig.pinHash = hash(pin, salt)
        HundredGramConfig.pinLength = pin.length
        resetFailures()
    }

    fun setDuressPin(pin: String?) {
        if (pin.isNullOrEmpty()) {
            HundredGramConfig.duressHash = null
            HundredGramConfig.duressSalt = null
            HundredGramConfig.duressLength = 0
            return
        }
        val salt = newSalt()
        HundredGramConfig.duressSalt = salt
        HundredGramConfig.duressHash = hash(pin, salt)
        HundredGramConfig.duressLength = pin.length
    }

    fun clear() {
        HundredGramConfig.pinHash = null
        HundredGramConfig.pinSalt = null
        HundredGramConfig.pinLength = 0
        HundredGramConfig.appLockEnabled = false
        resetFailures()
        locked = false
    }

    private fun newSalt(): String =
        Base64.encodeToString(ByteArray(16).also { SecureRandom().nextBytes(it) }, Base64.NO_WRAP)

    internal fun hash(pin: String, salt: String): String {
        val spec = PBEKeySpec(pin.toCharArray(), Base64.decode(salt, Base64.NO_WRAP), ITERATIONS, 256)
        val bytes = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA1").generateSecret(spec).encoded
        return Base64.encodeToString(bytes, Base64.NO_WRAP)
    }

    private fun constantEq(a: String, b: String) = MessageDigest.isEqual(a.toByteArray(), b.toByteArray())
}
