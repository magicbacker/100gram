package org.hundredgram.features.applock

import android.animation.ObjectAnimator
import android.app.Activity
import android.graphics.Canvas
import android.graphics.Paint
import android.hardware.biometrics.BiometricPrompt
import android.os.Build
import android.os.Bundle
import android.os.CancellationSignal
import android.os.Handler
import android.os.Looper
import android.util.TypedValue
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import org.hundredgram.HundredGramConfig
import org.telegram.messenger.AndroidUtilities
import org.telegram.messenger.LocaleController
import org.telegram.messenger.R
import org.telegram.ui.ActionBar.Theme
import java.util.concurrent.Executors

/**
 * Full-screen 100gram lock, laid out like Telegram's own passcode screen: app icon, title,
 * PIN dots, round keypad with a fingerprint key. Colours come from the current Telegram theme.
 * Back sends the task to the background.
 */
class LockActivity : Activity() {

    private val pin = StringBuilder()
    private lateinit var title: TextView
    private lateinit var dots: DotsView
    private val verifier = Executors.newSingleThreadExecutor { r -> Thread(r, "100gram-lock") }
    @Volatile
    private var attempt = 0
    private var finished = false
    private var showingLockout = false
    private val handler = Handler(Looper.getMainLooper())
    private val lockoutTicker = object : Runnable {
        override fun run() = updateLockout()
    }

    private val textColor by lazy { Theme.getColor(Theme.key_windowBackgroundWhiteBlackText) }
    private val grayColor by lazy { Theme.getColor(Theme.key_windowBackgroundWhiteGrayText) }
    private val accentColor by lazy { Theme.getColor(Theme.key_featuredStickers_addButton) }
    private val redColor by lazy { Theme.getColor(Theme.key_text_RedRegular) }
    private val bgColor by lazy { Theme.getColor(Theme.key_windowBackgroundWhite) }

    private val biometricAvailable: Boolean
        get() = HundredGramConfig.appLockBiometric && Build.VERSION.SDK_INT >= 28

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        window.statusBarColor = bgColor
        window.navigationBarColor = bgColor
        if (Build.VERSION.SDK_INT >= 23 && !Theme.isCurrentThemeDark()) {
            @Suppress("DEPRECATION")
            window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or
                (if (Build.VERSION.SDK_INT >= 26) View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR else 0)
        }

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setBackgroundColor(bgColor)
        }

        root.addView(View(this), LinearLayout.LayoutParams(1, 0, 1f))

        root.addView(ImageView(this).apply {
            setImageResource(R.mipmap.ic_launcher)
        }, LinearLayout.LayoutParams(dp(76), dp(76)))

        title = TextView(this).apply {
            text = LocaleController.getString(R.string.HgLockEnterPin)
            setTextColor(textColor)
            setTextSize(TypedValue.COMPLEX_UNIT_DIP, 18f)
            typeface = AndroidUtilities.bold()
            gravity = Gravity.CENTER
        }
        root.addView(title, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
            topMargin = dp(20)
        })

        dots = DotsView()
        root.addView(dots, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(24)).apply {
            topMargin = dp(22)
        })

        root.addView(View(this), LinearLayout.LayoutParams(1, 0, 0.6f))
        root.addView(createKeypad(), LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
            bottomMargin = dp(36)
        })
        setContentView(root)
    }

    override fun onPostCreate(savedInstanceState: Bundle?) {
        super.onPostCreate(savedInstanceState)
        if (biometricAvailable) biometric()
    }

    override fun onResume() {
        super.onResume()
        updateLockout()
    }

    override fun onPause() {
        super.onPause()
        handler.removeCallbacks(lockoutTicker)
    }

    override fun onDestroy() {
        super.onDestroy()
        handler.removeCallbacks(lockoutTicker)
        verifier.shutdownNow()
    }

    // ---- keypad -------------------------------------------------------------------------------

    private fun createKeypad(): View {
        val grid = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val letters = arrayOf("", "ABC", "DEF", "GHI", "JKL", "MNO", "PQRS", "TUV", "WXYZ")
        for (row in 0 until 4) {
            val line = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            for (col in 0 until 3) {
                val key: View = when {
                    row < 3 -> digitKey(row * 3 + col + 1, letters[row * 3 + col])
                    col == 1 -> digitKey(0, "+")
                    col == 0 -> if (biometricAvailable) iconKey(R.drawable.fingerprint) { biometric() } else View(this)
                    else -> iconKey(R.drawable.filled_clear) { backspace() }.also {
                        it.setOnLongClickListener { pin.setLength(0); dots.setCount(0, true); true }
                    }
                }
                line.addView(key, LinearLayout.LayoutParams(dp(KEY), dp(KEY)).apply {
                    leftMargin = dp(GAP_H); rightMargin = dp(GAP_H); topMargin = dp(GAP_V); bottomMargin = dp(GAP_V)
                })
            }
            grid.addView(line)
        }
        return grid
    }

    private fun keyBackground() = Theme.createSimpleSelectorCircleDrawable(
        dp(KEY), Theme.multAlpha(textColor, 0.06f), Theme.multAlpha(textColor, 0.16f)
    )

    private fun digitKey(digit: Int, sub: String): View {
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            background = keyBackground()
            isClickable = true
            contentDescription = digit.toString()
            setOnClickListener {
                it.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                type(digit)
            }
        }
        box.addView(TextView(this).apply {
            text = digit.toString()
            setTextColor(textColor)
            setTextSize(TypedValue.COMPLEX_UNIT_DIP, 30f)
            gravity = Gravity.CENTER
        })
        box.addView(TextView(this).apply {
            text = sub
            setTextColor(grayColor)
            setTextSize(TypedValue.COMPLEX_UNIT_DIP, 10f)
            letterSpacing = 0.12f
            gravity = Gravity.CENTER
        })
        return box
    }

    private fun iconKey(icon: Int, onClick: () -> Unit): View = FrameLayout(this).apply {
        background = keyBackground()
        isClickable = true
        setOnClickListener {
            it.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
            onClick()
        }
        addView(ImageView(this@LockActivity).apply {
            setImageResource(icon)
            setColorFilter(textColor)
            scaleType = ImageView.ScaleType.CENTER_INSIDE
        }, FrameLayout.LayoutParams(dp(28), dp(28), Gravity.CENTER))
    }

    // ---- input & verification -----------------------------------------------------------------

    private fun type(digit: Int) {
        if (finished || pin.length >= MAX_LEN) return
        if (AppLock.lockoutRemainingMs() > 0) {
            updateLockout()
            return
        }
        pin.append(digit)
        dots.setCount(pin.length, true)
        resetTitle()
        maybeVerify()
    }

    private fun backspace() {
        if (finished || pin.isEmpty()) return
        pin.setLength(pin.length - 1)
        dots.setCount(pin.length, true)
        resetTitle()
    }

    /**
     * Confirms automatically once the entered length matches the real or duress PIN. PINs set
     * before the length was stored are checked at every length from 4 digits on.
     */
    private fun maybeVerify() {
        val len = pin.length
        if (len < 4) return
        val realLen = HundredGramConfig.pinLength
        val duressLen = if (HundredGramConfig.duressHash != null) HundredGramConfig.duressLength else -1
        val lengthsKnown = realLen > 0 && duressLen != 0
        if (lengthsKnown && len != realLen && len != duressLen) {
            if (len >= maxOf(realLen, duressLen)) wrong()
            return
        }
        val candidate = pin.toString()
        val myAttempt = ++attempt
        verifier.execute {
            val result = AppLock.verify(candidate)
            runOnUiThread {
                if (finished) return@runOnUiThread
                // a correct PIN always unlocks, even if more digits were typed meanwhile
                if (result == AppLock.Result.OK || result == AppLock.Result.DURESS) {
                    finishUnlocked()
                } else if (result == AppLock.Result.LOCKED_OUT) {
                    pin.setLength(0)
                    dots.setCount(0, true)
                    updateLockout()
                } else if (myAttempt == attempt) {
                    if (lengthsKnown && len >= maxOf(realLen, duressLen)) wrong()
                    else if (!lengthsKnown && len >= MAX_LEN) wrong()
                }
            }
        }
    }

    private fun wrong() {
        attempt++
        val lockout = AppLock.registerFailure()
        val left = AppLock.attemptsLeft()
        title.text = if (lockout == 0L && left <= 2) {
            LocaleController.formatString(R.string.HgLockWrongPinLeft, left)
        } else {
            LocaleController.getString(R.string.HgLockWrongPin)
        }
        title.setTextColor(redColor)
        dots.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
        ObjectAnimator.ofFloat(dots, View.TRANSLATION_X, 0f, -dp(10).toFloat(), dp(10).toFloat(), -dp(7).toFloat(), dp(7).toFloat(), -dp(3).toFloat(), 0f)
            .setDuration(380).start()
        pin.setLength(0)
        dots.setCount(0, true)
        if (lockout > 0L) handler.postDelayed(lockoutTicker, 700)
    }

    /** Shows the brute-force countdown and keeps it ticking; restores the prompt when it ends. */
    private fun updateLockout() {
        handler.removeCallbacks(lockoutTicker)
        if (finished) return
        val left = AppLock.lockoutRemainingMs()
        if (left <= 0L) {
            if (showingLockout) {
                showingLockout = false
                resetTitle()
            }
            return
        }
        showingLockout = true
        val sec = (left + 999) / 1000
        val time = String.format(java.util.Locale.US, "%d:%02d", sec / 60, sec % 60)
        title.text = LocaleController.formatString(R.string.HgLockTooManyAttempts, time)
        title.setTextColor(redColor)
        handler.postDelayed(lockoutTicker, 1000)
    }

    private fun resetTitle() {
        title.text = LocaleController.getString(R.string.HgLockEnterPin)
        title.setTextColor(textColor)
    }

    private fun biometric() {
        if (Build.VERSION.SDK_INT < 28 || finished) return
        try {
            BiometricPrompt.Builder(this)
                .setTitle(LocaleController.getString(R.string.HgLockBiometricTitle))
                .setNegativeButton(LocaleController.getString(R.string.Cancel), mainExecutor) { _, _ -> }
                .build()
                .authenticate(CancellationSignal(), mainExecutor, object : BiometricPrompt.AuthenticationCallback() {
                    override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult?) {
                        AppLock.unlockWithBiometric()
                        finishUnlocked()
                    }
                })
        } catch (t: Throwable) {
            title.text = LocaleController.getString(R.string.HgLockBiometricUnavailable)
        }
    }

    private fun finishUnlocked() {
        if (finished) return
        finished = true
        finish()
        overridePendingTransition(0, android.R.anim.fade_out)
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        moveTaskToBack(true)
    }

    private fun dp(v: Int) = AndroidUtilities.dp(v.toFloat())

    /** Telegram-like PIN dots: filled for typed digits, a few hollow ones as a hint. */
    private inner class DotsView : View(this@LockActivity) {
        private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = accentColor }
        private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = AndroidUtilities.dp(1.5f).toFloat()
            color = grayColor
        }
        private var count = 0

        fun setCount(value: Int, animate: Boolean) {
            count = value
            invalidate()
        }

        override fun onDraw(canvas: Canvas) {
            val hint = HundredGramConfig.pinLength.takeIf { it in 4..MAX_LEN } ?: 4
            val total = maxOf(count, hint)
            val r = dp(6).toFloat()
            val step = dp(22).toFloat()
            var x = width / 2f - (total - 1) * step / 2f
            val y = height / 2f
            for (i in 0 until total) {
                if (i < count) canvas.drawCircle(x, y, r, fill) else canvas.drawCircle(x, y, r - stroke.strokeWidth / 2, stroke)
                x += step
            }
        }
    }

    private companion object {
        const val KEY = 76
        const val GAP_H = 14
        const val GAP_V = 8
        const val MAX_LEN = 12
    }
}
