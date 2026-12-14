package org.hundredgram.features.filters

import org.hundredgram.HundredGramConfig

/** Hides incoming messages that match the user's rules (collapsed like Nekogram's blocked users). */
object MessageFilters {
    @Volatile
    private var source: String? = null

    @Volatile
    private var rules: FilterRules = FilterRules.EMPTY

    fun current(): FilterRules {
        val src = HundredGramConfig.messageFilters ?: ""
        if (src != source) {
            rules = FilterRules.parse(src)
            source = src
        }
        return rules
    }

    fun isFiltered(out: Boolean, text: CharSequence?): Boolean {
        if (out || text.isNullOrEmpty() || !HundredGramConfig.messageFiltersEnabled) return false
        return current().matches(text)
    }
}
