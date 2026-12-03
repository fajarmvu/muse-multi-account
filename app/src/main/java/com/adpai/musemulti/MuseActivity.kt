package com.adpai.musemulti

import android.annotation.SuppressLint
import android.app.DownloadManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.Environment
import android.view.MotionEvent
import android.view.View
import android.webkit.CookieManager
import android.webkit.DownloadListener
import android.webkit.JavascriptInterface
import android.webkit.URLUtil
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.button.MaterialButton
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.progressindicator.LinearProgressIndicator

/**
 * Base class semua slot akun. Satu instance = satu WebView ke https://muse.ai
 * di prosesnya sendiri, jadi sesi login terisolasi per slot.
 */
abstract class MuseActivity : AppCompatActivity() {

    abstract val slotId: String

    private lateinit var webView: WebView
    private lateinit var switchButton: MaterialButton
    private lateinit var progressBar: LinearProgressIndicator
    private lateinit var dashboard: DashboardStore
    private lateinit var accountStore: AccountStore
    private var fileChooserCallback: ValueCallback<Array<Uri>>? = null
    private var isForeground = false

    private val filePicker = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val uris = when {
            result.data?.clipData != null -> {
                val clip = result.data!!.clipData!!
                Array(clip.itemCount) { i -> clip.getItemAt(i).uri }
            }
            result.data?.data != null -> arrayOf(result.data!!.data!!)
            else -> null
        }
        fileChooserCallback?.onReceiveValue(uris)
        fileChooserCallback = null
    }

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_muse)
        dashboard = DashboardStore(this)
        accountStore = AccountStore(this)
        webView = findViewById(R.id.webView)
        switchButton = findViewById(R.id.switchButton)
        progressBar = findViewById(R.id.progressBar)

        webView.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            allowFileAccess = false
            allowContentAccess = true
        }
        webView.addJavascriptInterface(NotifyBridge(), "MuseNotifyBridge")
        webView.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                val url = request.url.toString()
                // Tetap di WebView untuk muse.ai; tautan luar dibuka di browser.
                return if (request.url.host?.endsWith("muse.ai") == true) {
                    false
                } else {
                    startActivity(Intent(Intent.ACTION_VIEW, request.url))
                    true
                }
            }

            override fun onPageFinished(view: WebView, url: String) {
                progressBar.visibility = View.GONE
                view.evaluateJavascript(NOTIFY_JS, null)
                val cookie = CookieManager.getInstance().getCookie("https://muse.ai")
                dashboard.setLoggedIn(slotId, !cookie.isNullOrBlank())
            }
        }
        webView.webChromeClient = object : WebChromeClient() {
            override fun onShowFileChooser(
                view: WebView, filePathCallback: ValueCallback<Array<Uri>>,
                fileChooserParams: FileChooserParams,
            ): Boolean {
                fileChooserCallback?.onReceiveValue(null)
                fileChooserCallback = filePathCallback
                val intent = Intent(Intent.ACTION_GET_CONTENT).apply {
                    type = "*/*"
                    addCategory(Intent.CATEGORY_OPENABLE)
                    putExtra(Intent.EXTRA_ALLOW_MULTIPLE, fileChooserParams.mode == FileChooserParams.MODE_OPEN_MULTIPLE)
                }
                filePicker.launch(Intent.createChooser(intent, getString(R.string.download_from_muse)))
                return true
            }
        }
        webView.setDownloadListener(DownloadListener { url, userAgent, contentDisposition, mimetype, _ ->
            startDownload(url, userAgent, contentDisposition, mimetype)
        })

        setupSwitchButton()
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (webView.canGoBack()) webView.goBack() else finish()
            }
        })

        if (savedInstanceState == null) {
            progressBar.visibility = View.VISIBLE
            webView.loadUrl("https://muse.ai")
        }
    }

    override fun onResume() {
        super.onResume()
        isForeground = true
        webView.onResume()
        dashboard.markOpened(slotId)
    }

    override fun onPause() {
        isForeground = false
        webView.onPause()
        super.onPause()
    }

    override fun onDestroy() {
        (webView.parent as? android.view.ViewGroup)?.removeView(webView)
        webView.destroy()
        super.onDestroy()
    }

    // ---- Tombol ganti akun mengambang (draggable, posisi tersimpan) ----

    @SuppressLint("ClickableViewAccessibility")
    private fun setupSwitchButton() {
        switchButton.text = accountName()
        restoreSwitchButtonPosition()
        switchButton.setOnClickListener { showSwitchMenu() }
        var downX = 0f; var downY = 0f; var moved = false
        switchButton.setOnTouchListener { v, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    downX = event.rawX - v.x; downY = event.rawY - v.y; moved = false
                }
                MotionEvent.ACTION_MOVE -> {
                    val nx = event.rawX - downX; val ny = event.rawY - downY
                    if (kotlin.math.abs(nx - v.x) > 8 || kotlin.math.abs(ny - v.y) > 8) moved = true
                    v.x = nx; v.y = ny
                }
                MotionEvent.ACTION_UP -> {
                    if (moved) saveSwitchButtonPosition(v.x, v.y) else v.performClick()
                }
            }
            true
        }
    }

    private fun accountName(): String =
        accountStore.load().firstOrNull { it.slotId == slotId }?.name
            ?: AccountRegistry.slotById(slotId)?.defaultName ?: slotId

    private fun prefs() = getSharedPreferences("muse_switch_pos", Context.MODE_PRIVATE)

    private fun saveSwitchButtonPosition(x: Float, y: Float) {
        prefs().edit().putFloat("${slotId}_x", x).putFloat("${slotId}_y", y).apply()
    }

    private fun restoreSwitchButtonPosition() {
        // Posisi default: bottom|end dari layout. Hanya timpa bila pernah disimpan.
        val x = prefs().getFloat("${slotId}_x", Float.NaN)
        val y = prefs().getFloat("${slotId}_y", Float.NaN)
        if (!x.isNaN() && !y.isNaN()) {
            switchButton.post { switchButton.x = x; switchButton.y = y }
        }
    }

    private fun showSwitchMenu() {
        val accounts = accountStore.load()
        val items = accounts.map { it.name }.toMutableList()
        items.add(getString(R.string.reload))
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.switch_account)
            .setItems(items.toTypedArray()) { _, which ->
                if (which < accounts.size) {
                    val target = accounts[which]
                    if (target.slotId != slotId) {
                        AccountRegistry.slotById(target.slotId)?.let {
                            startActivity(Intent(this, it.activity))
                        }
                    }
                } else {
                    webView.reload()
                }
            }
            .show()
    }

    // ---- Download via DownloadManager (cookie muse.ai ikut dikirim) ----

    private fun startDownload(url: String, userAgent: String, contentDisposition: String, mimetype: String) {
        val filename = URLUtil.guessFileName(url, contentDisposition, mimetype)
        val request = DownloadManager.Request(Uri.parse(url)).apply {
            setMimeType(mimetype)
            addRequestHeader("User-Agent", userAgent)
            addRequestHeader("Cookie", CookieManager.getInstance().getCookie(url).orEmpty())
            setTitle(filename)
            setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
            setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, filename)
        }
        try {
            (getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager).enqueue(request)
            Toast.makeText(this, getString(R.string.download_from_muse) + ": " + sanitizeFilename(filename), Toast.LENGTH_SHORT).show()
        } catch (_: Exception) {
            Toast.makeText(this, filename, Toast.LENGTH_SHORT).show()
        }
    }

    private fun sanitizeFilename(name: String): String =
        name.replace(Regex("[\\\\/:*?\"<>|]"), "_").take(120)

    // ---- JS bridge: deteksi Muse selesai menjawab ----

    inner class NotifyBridge {
        @JavascriptInterface
        fun onReplyStarted() {
            // Dipakai untuk membersihkan badge saat balasan baru mulai.
        }

        @JavascriptInterface
        fun onReplyFinished(snippet: String) {
            runOnUiThread {
                val stats = dashboard.getStats(slotId)
                dashboard.recordReply(slotId)
                if (!stats.muted) {
                    NotificationHelper.notifyReplyDone(this@MuseActivity, slotId, accountName(), snippet)
                }
            }
        }
    }

    companion object {
        /**
         * Logika deteksi (rekonstruksi dari APK asli, ditulis ulang):
         * - "Lagi generate" = ada tombol Stop (aria-label/title/teks: stop,
         *   berhenti, hentikan, stop generating, batalkan).
         * - "Selesai" = tombol Stop hilang + panjang teks halaman stabil 2x cek,
         *   atau teks tumbuh >20 karakter 2x (tanda mulai generate).
         * - Cek via MutationObserver + interval 1,5 detik, throttle 500 ms.
         * - Saat selesai, kirim 140 karakter balasan assistant terakhir.
         */
        private const val NOTIFY_JS = """
            (function() {
              if (window.__museNotifyBridge) return;
              window.__museNotifyBridge = true;
              var generating = false, stopSeen = false, lastLen = 0;
              var stableChecks = 0, growthChecks = 0, initialized = false, lastRun = 0, startedNotified = false;
              function notifyStarted() {
                if (startedNotified) return; startedNotified = true;
                try { window.MuseNotifyBridge.onReplyStarted(); } catch (e) {}
              }
              function rootTextLen() {
                try { var r = document.querySelector('main') || document.body;
                      return r ? (r.innerText || '').length : 0; } catch (e) { return 0; }
              }
              function stopPresent() {
                var sels = ['[aria-label*="Stop" i]', '[aria-label*="Berhenti" i]',
                            '[aria-label*="Hentikan" i]', '[title*="Stop" i]',
                            '[title*="Berhenti" i]', '[title*="Hentikan" i]'];
                for (var i = 0; i < sels.length; i++) {
                  try { if (document.querySelector(sels[i])) return true; } catch (e) {}
                }
                var els = document.querySelectorAll('button, [role="button"]');
                for (var j = 0; j < els.length; j++) {
                  var t = (els[j].innerText || '').trim().toLowerCase();
                  if (t === 'stop' || t === 'berhenti' || t === 'hentikan' ||
                      t === 'stop generating' || t === 'batalkan') return true;
                }
                return false;
              }
              function lastReplyText() {
                var sels = ['[data-message-author-role="assistant"]', '[data-role="assistant"]', '[class*="assistant"]'];
                for (var i = 0; i < sels.length; i++) {
                  var els = document.querySelectorAll(sels[i]);
                  for (var j = els.length - 1; j >= 0; j--) {
                    var t = (els[j].innerText || '').replace(/\s+/g, ' ').trim();
                    if (t.length > 10) return t;
                  }
                }
                return '';
              }
              function finish() {
                generating = false; stopSeen = false; stableChecks = 0;
                growthChecks = 0; lastLen = 0; startedNotified = false;
                try { window.MuseNotifyBridge.onReplyFinished(lastReplyText().slice(0, 140)); } catch (e) {}
              }
              function check() {
                var stop = stopPresent(), len = rootTextLen();
                if (!initialized) {
                  initialized = true; lastLen = len;
                  if (stop) { stopSeen = true; generating = true; }
                  return;
                }
                if (stop) {
                  stopSeen = true; generating = true; stableChecks = 0; growthChecks = 0;
                  lastLen = len; notifyStarted(); return;
                }
                if (generating && stopSeen) { finish(); return; }
                var growth = len - lastLen;
                if (growth > 0) {
                  lastLen = len; stableChecks = 0;
                  if (growth > 20) { growthChecks++; if (growthChecks >= 2) { generating = true; notifyStarted(); } }
                  return;
                }
                if (growth < 0) { lastLen = len; stableChecks = 0; return; }
                if (generating) { stableChecks++; if (stableChecks >= 2) finish(); }
                else { growthChecks = 0; }
              }
              function checkThrottled() {
                var now = Date.now();
                if (now - lastRun < 500) return; lastRun = now; check();
              }
              new MutationObserver(checkThrottled).observe(document.body, { childList: true, subtree: true, characterData: true });
              setInterval(check, 1500);
            })();
        """
    }
}
