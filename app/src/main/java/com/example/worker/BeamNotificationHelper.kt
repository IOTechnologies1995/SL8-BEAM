package com.example.worker

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.BeamApplication
import com.example.MainActivity
import com.example.R
import com.example.model.BeamNotificationStyle

object BeamNotificationHelper {
    const val CHANNEL_SCHEDULED_ID = "beam_scheduled_channel"
    const val CHANNEL_INCOMING_ID = "beam_incoming_channel"
    const val CHANNEL_SILENT_ID = "beam_stealth_channel"
    const val EXTRA_CONVERSATION_ID = "extra_conversation_id"
    const val EXTRA_SCHEDULED_ID = "extra_scheduled_id"

    @Volatile
    var activeNotificationStyle: BeamNotificationStyle = BeamNotificationStyle.HUD_TACTICAL

    @Volatile
    var vibrateEnabled: Boolean = true

    @Volatile
    var accentArgb: Int = 0xFF00E5FF.toInt()

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val scheduledChannel = NotificationChannel(
                CHANNEL_SCHEDULED_ID,
                "Scheduled Beams",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Notifications for scheduled SMS, MMS, RCS, Email, Discord, and Messenger beams"
                enableVibration(vibrateEnabled)
            }
            val incomingChannel = NotificationChannel(
                CHANNEL_INCOMING_ID,
                "Incoming Messages",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Real-time notifications for incoming SMS, MMS, Email, Discord, and Messenger signals"
                enableVibration(vibrateEnabled)
            }
            val stealthChannel = NotificationChannel(
                CHANNEL_SILENT_ID,
                "Stealth & Minimal Alerts",
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = "Low-intrusion or private notification style alerts"
                enableVibration(false)
            }
            manager.createNotificationChannel(scheduledChannel)
            manager.createNotificationChannel(incomingChannel)
            manager.createNotificationChannel(stealthChannel)
        }
    }

    fun showScheduledNotification(
        context: Context,
        notificationId: Int,
        title: String,
        body: String,
        conversationId: String,
        scheduledId: String
    ) {
        val style = activeNotificationStyle
        val channel = if (style == BeamNotificationStyle.HUD_TACTICAL) {
            CHANNEL_SCHEDULED_ID
        } else {
            CHANNEL_SILENT_ID
        }
        postNotification(
            context = context,
            channelId = channel,
            notificationId = notificationId,
            title = title,
            body = body,
            conversationId = conversationId,
            scheduledId = scheduledId,
            style = style
        )
    }

    fun showIncomingMessageNotification(
        context: Context,
        notificationId: Int,
        title: String,
        body: String,
        conversationId: String
    ) {
        val style = activeNotificationStyle
        val channel = if (style == BeamNotificationStyle.HUD_TACTICAL) {
            CHANNEL_INCOMING_ID
        } else {
            CHANNEL_SILENT_ID
        }
        postNotification(
            context = context,
            channelId = channel,
            notificationId = notificationId,
            title = title,
            body = body,
            conversationId = conversationId,
            scheduledId = null,
            style = style
        )
    }

    fun showTestNotification(context: Context): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return false
        }
        val style = activeNotificationStyle
        val channel = if (style == BeamNotificationStyle.HUD_TACTICAL) {
            CHANNEL_INCOMING_ID
        } else {
            CHANNEL_SILENT_ID
        }
        postNotification(
            context = context,
            channelId = channel,
            notificationId = 9001,
            title = "BEAM Signal Preview • ${style.label}",
            body = "Sample transmission alert demonstrating your active notification presentation and privacy setting.",
            conversationId = "",
            scheduledId = null,
            style = style
        )
        return true
    }

    private fun postNotification(
        context: Context,
        channelId: String,
        notificationId: Int,
        title: String,
        body: String,
        conversationId: String,
        scheduledId: String?,
        style: BeamNotificationStyle
    ) {
        ensureChannel(context)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return
        }

        val launchIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            if (conversationId.isNotBlank()) {
                putExtra(EXTRA_CONVERSATION_ID, conversationId)
            }
            if (!scheduledId.isNullOrBlank()) {
                putExtra(EXTRA_SCHEDULED_ID, scheduledId)
            }
        }

        val pendingIntent = PendingIntent.getActivity(
            context,
            notificationId,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val builder = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setColor(accentArgb)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)

        when (style) {
            BeamNotificationStyle.HUD_TACTICAL -> {
                builder
                    .setContentTitle(title)
                    .setContentText(body)
                    .setStyle(NotificationCompat.BigTextStyle().bigText(body))
                    .setPriority(NotificationCompat.PRIORITY_HIGH)
                    .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
                if (!vibrateEnabled) builder.setVibrate(longArrayOf(0L))
            }

            BeamNotificationStyle.COMPACT_BANNER -> {
                builder
                    .setContentTitle(title)
                    .setContentText(body)
                    .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                    .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
                if (!vibrateEnabled) builder.setVibrate(longArrayOf(0L))
            }

            BeamNotificationStyle.STEALTH_PRIVATE -> {
                builder
                    .setContentTitle("BEAM Signal Encrypted")
                    .setContentText("New incoming transmission • Tap to open")
                    .setPriority(NotificationCompat.PRIORITY_LOW)
                    .setVisibility(NotificationCompat.VISIBILITY_SECRET)
                    .setSilent(true)
            }
        }

        NotificationManagerCompat.from(context).notify(notificationId, builder.build())
        runCatching { (context.applicationContext as? BeamApplication)?.container }
    }
}
