package org.hundredgram.features.filters

import java.util.regex.Pattern
import java.util.regex.PatternSyntaxException

/**
 * Message filter rules, one per line (no Android dependencies, unit-tested):
 *  - `word` or `a phrase`: matched as a whole word / phrase, case-insensitive (any alphabet);
 *  - `/regex/`: a Java regular expression, case-insensitive;
 *  - empty lines and lines starting with `#` are ignored.
 */
class FilterRules private constructor(private val patterns: List<Pattern>, val invalidLines: List<String>) {

    val isEmpty: Boolean get() = patterns.isEmpty()
    val size: Int get() = patterns.size

    fun matches(text: CharSequence?): Boolean {
        if (text.isNullOrEmpty() || patterns.isEmpty()) return false
        return patterns.any { it.matcher(text).find() }
    }

    companion object {
        private const val FLAGS = Pattern.CASE_INSENSITIVE or Pattern.UNICODE_CASE
        private const val WORD = "[\\p{L}\\p{N}_]"

        val EMPTY = FilterRules(emptyList(), emptyList())

        fun parse(source: String?): FilterRules {
            if (source.isNullOrBlank()) return EMPTY
            val patterns = ArrayList<Pattern>()
            val invalid = ArrayList<String>()
            for (raw in source.lines()) {
                val line = raw.trim()
                if (line.isEmpty() || line.startsWith("#")) continue
                try {
                    patterns += if (line.length > 2 && line.startsWith("/") && line.endsWith("/")) {
                        Pattern.compile(line.substring(1, line.length - 1), FLAGS)
                    } else {
                        Pattern.compile("(?<!$WORD)" + Pattern.quote(line) + "(?!$WORD)", FLAGS)
                    }
                } catch (e: PatternSyntaxException) {
                    invalid += line
                }
            }
            return FilterRules(patterns, invalid)
        }
    }
}
