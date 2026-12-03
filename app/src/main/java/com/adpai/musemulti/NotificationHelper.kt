package com.adpai.musemulti

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat

object NotificationHelper {
    private const val CHANNEL_ID = "muse_reply"
    private const val CHANNEL_NAME = "Muse selesai menjawab"

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (manager.getNotificationChannel(CHANNEL_ID) != null) return
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, CHANNEL_NAME, NotificationManager.IMPORTANCE_DEFAULT)
        )
    }

    /** Dipanggil JS bridge saat Muse selesai menjawab di satu slot. */
    fun notifyReplyDone(context: Context, slotId: String, accountName: String, snippet: String) {
        ensureChannel(context)
        val slot = AccountRegistry.slotById(slotId) ?: return
        val intent = Intent(context, slot.activity).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pending = PendingIntent.getActivity(
            context, slotId.hashCode(), intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle(context.getString(R.string.reply_done) + " • " + accountName)
            .setContentText(snippet.ifBlank { null })
            .setContentIntent(pending)
            .setAutoCancel(true)
            .build()
        try {
            NotificationManagerCompat.from(context).notify(slotId.hashCode(), notification)
        } catch (_: SecurityException) {
            // Izin POST_NOTIFICATIONS belum diberikan: diam saja.
        }
    }
}
