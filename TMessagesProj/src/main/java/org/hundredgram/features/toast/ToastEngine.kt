package org.hundredgram.features.toast

import android.text.Editable
import org.hundredgram.HundredGramConfig
import org.hundredgram.db.HundredGramDatabase
import org.hundredgram.db.Snippet
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * «Тост»: inline snippet expansion. Typing a trigger (e.g. "/ш") followed by a space or
 * newline replaces it with the template. Templates support {date}, {time} and {clipboard-free}
 * placeholders only - no network, no scripting.
 */
object ToastEngine {
    @Volatile
    private var cache: List<Snippet>? = null
    private var expanding = false

    fun invalidate() {
        cache = null
    }

    private fun snippets(): List<Snippet> =
        cache ?: (HundredGramDatabase.instanceOrNull?.snippets?.all() ?: emptyList()).also { cache = it }

    /** @return true if the editable was modified. */
    fun expandIfNeeded(editable: Editable): Boolean {
        if (expanding || !HundredGramConfig.toastEnabled || editable.length < 2) return false
        val last = editable[editable.length - 1]
        if (last != ' ' && last != '\n') return false
        val body = editable.subSequence(0, editable.length - 1)
        val tokenStart = body.indexOfLast { it == ' ' || it == '\n' } + 1
        val token = body.subSequence(tokenStart, body.length).toString()
        if (token.isEmpty()) return false
        val snippet = snippets().firstOrNull { it.trigger == token } ?: return false
        val expanded = render(snippet.template)
        expanding = true
        try {
            editable.replace(tokenStart, editable.length, expanded + last)
        } finally {
            expanding = false
        }
        HundredGramDatabase.instanceOrNull?.snippets?.bumpUse(snippet.trigger)
        return true
    }

    fun render(template: String, now: Date = Date()): String = template
        .replace("{date}", SimpleDateFormat("dd.MM.yyyy", Locale.getDefault()).format(now))
        .replace("{time}", SimpleDateFormat("HH:mm", Locale.getDefault()).format(now))
}
