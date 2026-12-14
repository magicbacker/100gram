package org.hundredgram.features.backup

import org.hundredgram.HundredGram
import org.hundredgram.HundredGramConfig
import org.hundredgram.db.HundredGramDatabase
import org.hundredgram.db.Snippet
import org.json.JSONArray
import org.json.JSONObject

/**
 * Export / import of 100gram settings as a JSON file, so they survive a reinstall or a new
 * phone. PIN codes, the hidden chats of the duress PIN, lock state and timers are never exported:
 * a backup file must not unlock anything.
 */
object SettingsBackup {
    private const val FORMAT = "100gram-settings"
    private const val VERSION = 1

    /** Keys that stay on this device. */
    private val PRIVATE_KEYS = setOf(
        "pin_hash", "pin_salt", "pin_length", "pin_failures", "pin_lockout_until",
        "duress_hash", "duress_salt", "duress_length", "duress_active",
        "app_lock_enabled", "sober_unlocked_until",
        "update_last_check", "update_skipped_version",
    )

    fun export(): String {
        val prefs = JSONObject()
        HundredGramConfig.prefs?.all?.toSortedMap()?.forEach { (key, value) ->
            if (key in PRIVATE_KEYS || value == null) return@forEach
            val entry = JSONObject()
            when (value) {
                is Boolean -> entry.put("t", "b").put("v", value)
                is Int -> entry.put("t", "i").put("v", value)
                is Long -> entry.put("t", "l").put("v", value)
                is String -> entry.put("t", "s").put("v", value)
                is Set<*> -> entry.put("t", "ss").put("v", JSONArray(value.filterIsInstance<String>().sorted()))
                else -> return@forEach
            }
            prefs.put(key, entry)
        }
        val snippets = JSONArray()
        HundredGramDatabase.instanceOrNull?.snippets?.all()?.forEach {
            snippets.put(JSONObject().put("trigger", it.trigger).put("template", it.template).put("markdown", it.isMarkdown))
        }
        return JSONObject()
            .put("format", FORMAT)
            .put("version", VERSION)
            .put("app", HundredGram.currentVersion)
            .put("prefs", prefs)
            .put("snippets", snippets)
            .toString(2)
    }

    /** Returns the number of restored settings + snippets; throws IllegalArgumentException on a foreign file. */
    fun importSettings(json: String): Int {
        val root = try {
            JSONObject(json)
        } catch (e: Exception) {
            throw IllegalArgumentException("not JSON", e)
        }
        require(root.optString("format") == FORMAT) { "not a 100gram settings file" }
        var count = 0
        val editor = HundredGramConfig.prefs?.edit() ?: return 0
        root.optJSONObject("prefs")?.let { prefs ->
            for (key in prefs.keys()) {
                if (key in PRIVATE_KEYS) continue
                val entry = prefs.optJSONObject(key) ?: continue
                when (entry.optString("t")) {
                    "b" -> editor.putBoolean(key, entry.getBoolean("v"))
                    "i" -> editor.putInt(key, entry.getInt("v"))
                    "l" -> editor.putLong(key, entry.getLong("v"))
                    "s" -> editor.putString(key, entry.getString("v"))
                    "ss" -> {
                        val array = entry.getJSONArray("v")
                        editor.putStringSet(key, (0 until array.length()).map { array.getString(it) }.toSet())
                    }
                    else -> continue
                }
                count++
            }
        }
        editor.commit()
        HundredGramConfig.reloadCaches()
        val dao = HundredGramDatabase.instanceOrNull?.snippets
        root.optJSONArray("snippets")?.let { array ->
            for (i in 0 until array.length()) {
                val o = array.optJSONObject(i) ?: continue
                val trigger = o.optString("trigger")
                if (trigger.isEmpty() || dao == null) continue
                dao.delete(trigger)
                dao.upsert(Snippet(trigger = trigger, template = o.optString("template"), isMarkdown = o.optBoolean("markdown")))
                count++
            }
        }
        return count
    }
}
