package org.hundredgram.features.update

import android.os.Build
import org.hundredgram.HundredGram
import org.hundredgram.HundredGramConfig
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.Executors

/**
 * Update checker on GitHub Releases (references: exteraGram, Cherrygram). Reads the public
 * "latest release" of the 100gram repository; no account or token, nothing is sent but the
 * request itself. The APK is downloaded by the browser / system download manager.
 */
object Updater {
    private const val API = "https://api.github.com/repos/magicbacker/100gram/releases/latest"
    private const val AUTO_INTERVAL_MS = 24 * 60 * 60 * 1000L

    private val io = Executors.newSingleThreadExecutor { r -> Thread(r, "100gram-updater") }

    class Release(
        val version: String,
        val title: String,
        val notes: String,
        val pageUrl: String,
        /** APK that matches this device's ABI, or the universal one; null if the release has none. */
        val apkUrl: String?,
        val apkSize: Long,
    )

    sealed class Result {
        class Available(val release: Release) : Result()
        object UpToDate : Result()
        class Failed(val error: String) : Result()
    }

    /** Version of this build, e.g. "1.1.0" (APP_VERSION_NAME). */
    val currentVersion: String get() = org.telegram.messenger.BuildConfig.VERSION_NAME

    /** Once a day, after start: shows the update alert unless that version was skipped. */
    fun maybeAutoCheck() {
        if (!HundredGramConfig.updateAutoCheck) return
        val now = System.currentTimeMillis()
        if (autoInFlight || now - HundredGramConfig.updateLastCheck < AUTO_INTERVAL_MS) return
        autoInFlight = true
        check { result ->
            autoInFlight = false
            // offline / rate-limited: try again on the next start instead of in 24 h
            if (result !is Result.Failed) HundredGramConfig.updateLastCheck = System.currentTimeMillis()
            if (result is Result.Available && result.release.version != HundredGramConfig.updateSkippedVersion) {
                org.hundredgram.ui.UpdateAlert.show(result.release)
            }
        }
    }

    @Volatile
    private var autoInFlight = false

    /** Fetches the latest release off the UI thread; [done] runs on the UI thread. */
    fun check(done: (Result) -> Unit) {
        io.execute {
            val result = try {
                fetch()
            } catch (t: Throwable) {
                Result.Failed(t.message ?: t.javaClass.simpleName)
            }
            HundredGram.runOnUi { done(result) }
        }
    }

    private fun fetch(): Result {
        val connection = (URL(API).openConnection() as HttpURLConnection).apply {
            connectTimeout = 15_000
            readTimeout = 15_000
            setRequestProperty("Accept", "application/vnd.github+json")
            setRequestProperty("User-Agent", "100gram-updater")
        }
        try {
            val code = connection.responseCode
            if (code != HttpURLConnection.HTTP_OK) return Result.Failed("HTTP $code")
            val json = JSONObject(connection.inputStream.bufferedReader().use { it.readText() })
            val release = parse(json) ?: return Result.Failed("no release")
            return if (isNewer(release.version, currentVersion)) Result.Available(release) else Result.UpToDate
        } finally {
            connection.disconnect()
        }
    }

    private fun parse(json: JSONObject): Release? {
        if (json.optBoolean("draft") || json.optBoolean("prerelease")) return null
        val version = json.optString("tag_name").removePrefix("v").trim()
        if (version.isEmpty()) return null
        val abis = Build.SUPPORTED_ABIS.toList()
        var best: Pair<Int, JSONObject>? = null
        val assets = json.optJSONArray("assets")
        for (i in 0 until (assets?.length() ?: 0)) {
            val asset = assets!!.getJSONObject(i)
            val name = asset.optString("name")
            if (!name.endsWith(".apk")) continue
            // device ABIs in preference order, then universal
            val rank = abis.indexOfFirst { name.contains("-$it.") }.let { if (it >= 0) it else if (name.contains("universal")) abis.size else -1 }
            if (rank < 0) continue
            if (best == null || rank < best.first) best = rank to asset
        }
        return Release(
            version = version,
            title = json.optString("name").ifEmpty { "100gram $version" },
            notes = json.optString("body"),
            pageUrl = json.optString("html_url"),
            apkUrl = best?.second?.optString("browser_download_url")?.takeIf { it.isNotEmpty() },
            apkSize = best?.second?.optLong("size") ?: 0L,
        )
    }

    /** Numeric, dot-separated comparison: 1.10.0 > 1.9.3; missing parts count as 0. */
    fun isNewer(candidate: String, current: String): Boolean {
        val a = candidate.split('.', '-').map { it.toIntOrNull() ?: 0 }
        val b = current.split('.', '-').map { it.toIntOrNull() ?: 0 }
        for (i in 0 until maxOf(a.size, b.size)) {
            val x = a.getOrElse(i) { 0 }
            val y = b.getOrElse(i) { 0 }
            if (x != y) return x > y
        }
        return false
    }
}
