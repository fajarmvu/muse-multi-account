package com.adpai.musemulti

import android.content.Context
import android.webkit.CookieManager
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/** Daftar akun yang ditambahkan pengguna. Disimpan di SharedPreferences `muse_accounts`. */
class AccountStore(context: Context) {

    data class Account(val slotId: String, val name: String)

    private val prefs = context.getSharedPreferences("muse_accounts", Context.MODE_PRIVATE)
    private val appContext = context.applicationContext

    fun load(): List<Account> {
        val raw = prefs.getString("account_list", null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            (0 until arr.length()).mapNotNull { i ->
                val o = arr.optJSONObject(i) ?: return@mapNotNull null
                val id = o.optString("id").takeIf { it.isNotBlank() } ?: return@mapNotNull null
                if (AccountRegistry.slotById(id) == null) return@mapNotNull null
                Account(id, o.optString("name", "").ifBlank { AccountRegistry.slotById(id)!!.defaultName })
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun save(accounts: List<Account>) {
        val arr = JSONArray()
        accounts.forEach { a ->
            arr.put(JSONObject().put("id", a.slotId).put("name", a.name))
        }
        prefs.edit().putString("account_list", arr.toString()).apply()
    }

    /** Slot pertama yang masih kosong, atau null kalau 10 slot sudah penuh. */
    fun firstFreeSlot(accounts: List<Account>): AccountRegistry.Slot? {
        val used = accounts.map { it.slotId }.toSet()
        return AccountRegistry.slots.firstOrNull { it.id !in used }
    }

    fun addAccount(name: String): Account? {
        val current = load().toMutableList()
        val slot = firstFreeSlot(current) ?: return null
        val account = Account(slot.id, sanitize(name).ifBlank { slot.defaultName })
        current.add(account)
        save(current)
        return account
    }

    fun removeAccount(slotId: String) {
        save(load().filter { it.slotId != slotId })
    }

    fun renameAccount(slotId: String, newName: String) {
        val clean = sanitize(newName)
        if (clean.isBlank()) return
        save(load().map { if (it.slotId == slotId) it.copy(name = clean) else it })
    }

    /** Hapus akun + sesi loginnya: direktori WebView slot itu + cookie. */
    fun deleteAccountData(slotId: String) {
        removeAccount(slotId)
        DashboardStore(appContext).clearSlot(slotId)
        try {
            File(appContext.dataDir, "app_webview_$slotId").deleteRecursively()
            File(appContext.dataDir, "app_webview").deleteRecursively()
        } catch (_: Exception) {
        }
        try {
            CookieManager.getInstance().removeAllCookies(null)
            CookieManager.getInstance().flush()
        } catch (_: Exception) {
        }
    }

    /** Nama aman untuk disimpan & ditampilkan: tanpa pemisah, maks 40 karakter. */
    fun sanitize(raw: String): String =
        raw.trim().replace(Regex("[|,\n\r]"), " ").replace(Regex(" +"), " ").take(40)
}
