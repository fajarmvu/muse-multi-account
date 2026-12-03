package com.adpai.musemulti

import android.app.Application
import android.os.Build
import android.webkit.WebView

/**
 * Kunci isolasi multi-akun: tiap proses `:acc_xxx` mendapat WebView data
 * directory suffix sendiri (`app_webview_<slotId>`), jadi cookie /
 * localStorage muse.ai tiap akun terpisah. Harus dipanggil sebelum WebView
 * pertama dibuat — makanya di Application.onCreate.
 */
class MuseApplication : Application() {

    override fun onCreate() {
        super.onCreate()
        suffixForProcess(processName())?.let { suffix ->
            try {
                WebView.setDataDirectorySuffix(suffix)
            } catch (_: Exception) {
                // Sudah terlanjur ada WebView di proses ini: abaikan, suffix
                // hanya efektif bila dipasang sebelum WebView pertama.
            }
        }
    }

    /** ":acc_dhy" -> "acc_dhy", proses utama (tanpa suffix) -> null. */
    fun suffixForProcess(processName: String?): String? {
        if (processName.isNullOrBlank()) return null
        val idx = processName.indexOf(':')
        if (idx < 0) return null
        return processName.substring(idx + 1).takeIf { it.isNotBlank() }
    }

    private fun processName(): String? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            Application.getProcessName()
        } else {
            null
        }
}
