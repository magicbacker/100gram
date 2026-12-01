package org.hundredgram.features.soberlock

import android.app.Activity
import android.app.AlertDialog
import android.text.InputType
import android.util.TypedValue
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast

object SoberQuizDialog {
    fun show(activity: Activity, reason: String) {
        if (activity.isFinishing) return
        AlertDialog.Builder(activity)
            .setTitle("🥃 Трезвый режим")
            .setMessage("$reason.\n\nРазблокировать досрочно на 30 минут можно после мини-проверки.")
            .setPositiveButton("Пройти проверку") { _, _ -> showQuiz(activity) }
            .setNegativeButton("Не сейчас", null)
            .show()
    }

    fun showQuiz(activity: Activity, onUnlocked: (() -> Unit)? = null) {
        val quiz = SoberQuiz()
        val pad = dp(activity, 20)
        val root = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad / 2, pad, 0)
        }
        val inputs = quiz.tasks.mapIndexed { i, task ->
            root.addView(TextView(activity).apply {
                text = "${i + 1}. ${task.question}"
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
                setPadding(0, pad / 2, 0, 0)
            })
            EditText(activity).apply {
                inputType = if (i < 2) InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_SIGNED
                else InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS or InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD
                isSingleLine = true
                root.addView(this)
            }
        }
        AlertDialog.Builder(activity)
            .setTitle("Мини-проверка")
            .setView(root)
            .setPositiveButton("Проверить") { _, _ ->
                if (quiz.check(inputs.map { it.text.toString() })) {
                    SoberLock.unlockEarly()
                    Toast.makeText(activity, "Разблокировано на 30 минут", Toast.LENGTH_SHORT).show()
                    onUnlocked?.invoke()
                } else {
                    Toast.makeText(activity, "Неверно. Попробуйте позже 🙂", Toast.LENGTH_LONG).show()
                }
            }
            .setNegativeButton("Отмена", null)
            .show()
    }

    private fun dp(activity: Activity, v: Int) =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v.toFloat(), activity.resources.displayMetrics).toInt()
}
