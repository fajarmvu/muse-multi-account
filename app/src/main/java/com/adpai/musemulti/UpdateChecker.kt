package com.adpai.musemulti

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/**
 * Cek update ke GitHub Releases repo AdPai.
 * GANTI `REPO` dengan repo rilis Bos sebelum publish pertama.
 */
object UpdateChecker {

    private const val REPO = "fajarmvu/muse-multi-account"
    private const val API_URL = "https://api.github.com/repos/$REPO/releases/latest"
    private const val CHECK_INTERVAL_MS = 24L * 60 * 60 * 1000

    data class UpdateInfo(val tag: String, val apkUrl: String?, val htmlUrl: String?)

    sealed class CheckResult {
        object NotDue : CheckResult()
        object UpToDate : CheckResult()
        data class UpdateAvailable(val info: UpdateInfo) : CheckResult()
        data class Failed(val reason: String) : CheckResult()
    }

    private fun prefs(context: Context) =
        context.getSharedPreferences("muse_update_check", Context.MODE_PRIVATE)

    suspend fun check(context: Context, force: Boolean = false): CheckResult {
        val last = prefs(context).getLong("last_check_ms", 0L)
        if (!force && System.currentTimeMillis() - last < CHECK_INTERVAL_MS) {
            return CheckResult.NotDue
        }
        return try {
            val info = withContext(Dispatchers.IO) { fetchLatest() }
            prefs(context).edit().putLong("last_check_ms", System.currentTimeMillis()).apply()
            val current = "v" + BuildConfig.VERSION_NAME
            if (info.tag.isNotBlank() && info.tag != current) {
                CheckResult.UpdateAvailable(info)
            } else {
                CheckResult.UpToDate
            }
        } catch (e: Exception) {
            CheckResult.Failed(e.message ?: "gagal memeriksa update")
        }
    }

    private fun fetchLatest(): UpdateInfo {
        val conn = (URL(API_URL).openConnection() as HttpURLConnection).apply {
            setRequestProperty("Accept", "application/vnd.github+json")
            connectTimeout = 10_000
            readTimeout = 10_000
        }
        try {
            if (conn.responseCode != HttpURLConnection.HTTP_OK) {
                throw IllegalStateException("GitHub: HTTP ${conn.responseCode}")
            }
            val json = JSONObject(conn.inputStream.bufferedReader().readText())
            val assets = json.optJSONArray("assets")
            var apkUrl: String? = null
            if (assets != null) {
                for (i in 0 until assets.length()) {
                    val name = assets.optJSONObject(i)?.optString("name").orEmpty()
                    if (name.endsWith(".apk")) {
                        apkUrl = assets.optJSONObject(i)?.optString("browser_download_url")
                        break
                    }
                }
            }
            return UpdateInfo(
                tag = json.optString("tag_name"),
                apkUrl = apkUrl,
                htmlUrl = json.optString("html_url").takeIf { it.isNotBlank() },
            )
        } finally {
            conn.disconnect()
        }
    }
}
