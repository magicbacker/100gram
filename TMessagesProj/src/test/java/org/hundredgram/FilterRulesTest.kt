package org.hundredgram

import org.hundredgram.features.filters.FilterRules
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FilterRulesTest {

    @Test
    fun emptySourceMatchesNothing() {
        assertTrue(FilterRules.parse(null).isEmpty)
        assertTrue(FilterRules.parse("  \n\n").isEmpty)
        assertFalse(FilterRules.parse("").matches("anything"))
    }

    @Test
    fun wordsMatchWholeWordsIgnoringCase() {
        val rules = FilterRules.parse("casino\nКазино")
        assertTrue(rules.matches("Best CASINO in town"))
        assertTrue(rules.matches("заходи в казино!"))
        assertTrue(rules.matches("КАЗИНО"))
        assertFalse(rules.matches("casinos are open"))
        assertFalse(rules.matches("суперказино"))
    }

    @Test
    fun phrasesAndSpecialCharactersAreLiteral() {
        val rules = FilterRules.parse("free money\nc++")
        assertTrue(rules.matches("get FREE money now"))
        assertFalse(rules.matches("free  money"))
        assertTrue(rules.matches("I write c++ daily"))
        assertFalse(rules.matches("I write c daily"))
    }

    @Test
    fun regexLines() {
        val rules = FilterRules.parse("/крипт.*бонус/")
        assertTrue(rules.matches("Криптовалюта и бонус"))
        assertFalse(rules.matches("просто бонус"))
    }

    @Test
    fun commentsAreSkippedAndInvalidRegexIsReported() {
        val rules = FilterRules.parse("# comment\n/[unclosed/\nspam")
        assertEquals(1, rules.size)
        assertEquals(listOf("/[unclosed/"), rules.invalidLines)
        assertTrue(rules.matches("spam"))
        assertFalse(rules.matches("comment"))
    }
}
