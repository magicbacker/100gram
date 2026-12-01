package org.hundredgram.features.applock

import android.app.Activity
import android.graphics.Color
import android.hardware.biometrics.BiometricPrompt
import android.os.Build
import android.os.Bundle
import android.os.CancellationSignal
import android.text.InputType
import android.util.TypedValue
import android.view.Gravity
import android.view.WindowManager
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import org.hundredgram.HundredGramConfig

/** Full-screen lock. Black Label palette; Back sends the task to background. */
class LockActivity : Activity() {

    private lateinit var input: EditText
    private lateinit var status: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        val pad = dp(28)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setBackgroundColor(Color.BLACK)
            setPadding(pad, pad, pad, pad)
        }
        root.addView(TextView(this).apply {
            text = "100g"
            setTextColor(Color.parseColor("#DDEFFF"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 44f)
            gravity = Gravity.CENTER
        })
        status = TextView(this).apply {
            text = "Введите PIN"
            setTextColor(Color.parseColor("#9FB4C7"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
            gravity = Gravity.CENTER
            setPadding(0, dp(12), 0, dp(12))
        }
        root.addView(status)
        input = EditText(this).apply {
            inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_VARIATION_PASSWORD
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 24f)
        }
        root.addView(input, LinearLayout.LayoutParams(dp(220), LinearLayout.LayoutParams.WRAP_CONTENT))
        root.addView(Button(this).apply {
            text = "Открыть"
            setOnClickListener { submit() }
        })
        if (HundredGramConfig.appLockBiometric && Build.VERSION.SDK_INT >= 28) {
            root.addView(Button(this).apply {
                text = "Биометрия"
                setOnClickListener { biometric() }
            })
        }
        setContentView(root)
    }

    override fun onPostCreate(savedInstanceState: Bundle?) {
        super.onPostCreate(savedInstanceState)
        if (HundredGramConfig.appLockBiometric && Build.VERSION.SDK_INT >= 28) biometric()
    }

    private fun submit() {
        when (AppLock.verify(input.text.toString())) {
            AppLock.Result.OK, AppLock.Result.DURESS -> finishUnlocked()
            AppLock.Result.WRONG -> {
                status.text = "Неверный PIN"
                input.setText("")
            }
        }
    }

    private fun biometric() {
        if (Build.VERSION.SDK_INT < 28) return
        try {
            BiometricPrompt.Builder(this)
                .setTitle("100gram")
                .setNegativeButton("PIN", mainExecutor) { _, _ -> }
                .build()
                .authenticate(CancellationSignal(), mainExecutor, object : BiometricPrompt.AuthenticationCallback() {
                    override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult?) {
                        AppLock.unlockWithBiometric()
                        finishUnlocked()
                    }
                })
        } catch (t: Throwable) {
            status.text = "Биометрия недоступна"
        }
    }

    private fun finishUnlocked() {
        finish()
        overridePendingTransition(0, 0)
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        moveTaskToBack(true)
    }

    private fun dp(v: Int) =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v.toFloat(), resources.displayMetrics).toInt()
}
