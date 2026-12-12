package org.hundredgram.features.soberlock

import org.hundredgram.TelegramBridge
import org.telegram.messenger.R
import kotlin.random.Random

/** Three small tasks; all must be solved to unlock early. */
class SoberQuiz(private val random: Random = Random.Default) {

    data class Task(val question: String, val answer: String)

    val tasks: List<Task> = List(3) { index ->
        when (index) {
            0 -> arithmetic()
            1 -> sequence()
            else -> typing()
        }
    }

    private fun arithmetic(): Task {
        val a = random.nextInt(12, 49)
        val b = random.nextInt(3, 9)
        val c = random.nextInt(10, 99)
        return Task(TelegramBridge.format(R.string.HgQuizArithmetic, a, b, c), (a * b - c).toString())
    }

    private fun sequence(): Task {
        val start = random.nextInt(2, 9)
        val step = random.nextInt(3, 8)
        val seq = List(4) { start + it * step }
        return Task(TelegramBridge.format(R.string.HgQuizSequence, seq.joinToString(", ")), (start + 4 * step).toString())
    }

    private fun typing(): Task {
        val alphabet = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
        val code = String(CharArray(7) { alphabet[random.nextInt(alphabet.length)] })
        return Task(TelegramBridge.format(R.string.HgQuizTyping, code), code)
    }

    fun check(answers: List<String>): Boolean =
        answers.size == tasks.size && tasks.zip(answers).all { (t, a) -> t.answer == a.trim() }
}
