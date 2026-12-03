package com.neurasamu.build.neura_dub.media

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import com.neurasamu.build.neura_dub.MainActivity
import com.neurasamu.build.neura_dub.R

object StudioNotificationHelper {
    private const val CHANNEL_PROGRESS_ID = "neura_dub_saving_progress"
    private const val CHANNEL_COMPLETE_ID = "neura_dub_saving_complete"
    private const val NOTIF_PROGRESS_ID = 4101
    private const val NOTIF_COMPLETE_ID = 4102

    private fun canNotify(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    private fun ensureChannels(context: Context): NotificationManager? {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return null
        if (nm.getNotificationChannel(CHANNEL_PROGRESS_ID) == null) {
            val ch = NotificationChannel(
                CHANNEL_PROGRESS_ID,
                "Saving Progress",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Shows live progress while exporting or saving media"
                setShowBadge(false)
            }
            nm.createNotificationChannel(ch)
        }
        if (nm.getNotificationChannel(CHANNEL_COMPLETE_ID) == null) {
            val ch = NotificationChannel(
                CHANNEL_COMPLETE_ID,
                "Saved Complete",
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = "Notifies when export or saving finishes"
            }
            nm.createNotificationChannel(ch)
        }
        return nm
    }

    private fun openAppPendingIntent(context: Context): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        return PendingIntent.getActivity(context, 4100, intent, flags)
    }

    fun showSavingInProgress(
        context: Context,
        projectTitle: String,
        progressPercent: Int,
        stageText: String
    ) {
        if (!canNotify(context)) return
        try {
            val nm = ensureChannels(context) ?: return
            val pct = progressPercent.coerceIn(0, 100)
            val title = "Saving in progress ($pct%)"
            val body = if (stageText.isNotBlank()) "$projectTitle - $stageText" else projectTitle
            val notif = Notification.Builder(context, CHANNEL_PROGRESS_ID)
                .setSmallIcon(R.mipmap.ic_launcher)
                .setContentTitle(title)
                .setContentText(body)
                .setOnlyAlertOnce(true)
                .setOngoing(true)
                .setProgress(100, pct, false)
                .setContentIntent(openAppPendingIntent(context))
                .build()
            nm.notify(NOTIF_PROGRESS_ID, notif)
        } catch (_: Exception) {
        }
    }

    fun showSavedComplete(
        context: Context,
        projectTitle: String,
        outputLabel: String
    ) {
        if (!canNotify(context)) return
        try {
            val nm = ensureChannels(context) ?: return
            nm.cancel(NOTIF_PROGRESS_ID)
            val notif = Notification.Builder(context, CHANNEL_COMPLETE_ID)
                .setSmallIcon(R.mipmap.ic_launcher)
                .setContentTitle("Saved complete")
                .setContentText("$projectTitle ($outputLabel)")
                .setAutoCancel(true)
                .setContentIntent(openAppPendingIntent(context))
                .build()
            nm.notify(NOTIF_COMPLETE_ID, notif)
        } catch (_: Exception) {
        }
    }

    fun showSaveFailed(
        context: Context,
        projectTitle: String,
        reason: String
    ) {
        if (!canNotify(context)) return
        try {
            val nm = ensureChannels(context) ?: return
            nm.cancel(NOTIF_PROGRESS_ID)
            val notif = Notification.Builder(context, CHANNEL_COMPLETE_ID)
                .setSmallIcon(R.mipmap.ic_launcher)
                .setContentTitle("Saving failed")
                .setContentText("$projectTitle - $reason")
                .setAutoCancel(true)
                .setContentIntent(openAppPendingIntent(context))
                .build()
            nm.notify(NOTIF_COMPLETE_ID, notif)
        } catch (_: Exception) {
        }
    }

    fun cancelSavingProgress(context: Context) {
        try {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            nm.cancel(NOTIF_PROGRESS_ID)
        } catch (_: Exception) {
        }
    }
}
