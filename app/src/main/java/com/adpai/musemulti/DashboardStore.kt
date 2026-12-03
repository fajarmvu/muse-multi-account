package com.adpai.musemulti

import android.content.Context
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Statistik per slot untuk dashboard. Disimpan di SharedPreferences `muse_dashboard`. */
class DashboardStore(context: Context) {

    data class Stats(
        val loggedIn: Boolean = false,
        val unread: Int = 0,
        val repliesToday: Int = 0,
        val lastOpenedAt: Long = 0L,
        val muted: Boolean = false,
        val colorIndex: Int = 0,
    )

    private val prefs = context.getSharedPreferences("muse_dashboard", Context.MODE_PRIVATE)

    fun getStats(slotId: String): Stats = Stats(
        loggedIn = prefs.getBoolean("${slotId}_logged_in", false),
        unread = prefs.getInt("${slotId}_unread", 0),
        repliesToday = prefs.getInt("${slotId}_replies_${todayString()}", 0),
        lastOpenedAt = prefs.getLong("${slotId}_last_opened", 0L),
        muted = prefs.getBoolean("${slotId}_muted", false),
        colorIndex = prefs.getInt("${slotId}_color", 0),
    )

    private fun saveStats(slotId: String, s: Stats) {
        prefs.edit()
            .putBoolean("${slotId}_logged_in", s.loggedIn)
            .putInt("${slotId}_unread", s.unread)
            .putInt("${slotId}_replies_${todayString()}", s.repliesToday)
            .putLong("${slotId}_last_opened", s.lastOpenedAt)
            .putBoolean("${slotId}_muted", s.muted)
            .putInt("${slotId}_color", s.colorIndex)
            .apply()
    }

    fun markOpened(slotId: String) {
        val s = getStats(slotId)
        saveStats(slotId, s.copy(lastOpenedAt = System.currentTimeMillis(), unread = 0))
    }

    fun recordReply(slotId: String) {
        val s = getStats(slotId)
        saveStats(slotId, s.copy(unread = s.unread + 1, repliesToday = s.repliesToday + 1))
    }

    fun setLoggedIn(slotId: String, value: Boolean) {
        val s = getStats(slotId)
        saveStats(slotId, s.copy(loggedIn = value))
    }

    fun setMuted(slotId: String, value: Boolean) {
        val s = getStats(slotId)
        saveStats(slotId, s.copy(muted = value))
    }

    fun setColorIndex(slotId: String, index: Int) {
        val s = getStats(slotId)
        saveStats(slotId, s.copy(colorIndex = index))
    }

    fun clearSlot(slotId: String) {
        val keys = prefs.all.keys.filter { it.startsWith(slotId) }
        prefs.edit().apply { keys.forEach { remove(it) } }.apply()
    }

    fun todayString(): String =
        SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
}

/** Total badge "belum dibaca" di dashboard — akun yang dibisukan tidak dihitung. */
object BadgeHelper {
    fun totalUnreadUnmuted(store: DashboardStore, slotIds: List<String>): Int =
        slotIds.sumOf { id ->
            val s = store.getStats(id)
            if (s.muted) 0 else s.unread
        }
}
