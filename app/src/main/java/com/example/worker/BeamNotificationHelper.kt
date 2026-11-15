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
import com.example.MainActivity
import com.example.R

object BeamNotificationHelper {
    const val CHANNEL_SCHEDULED_ID = "beam_scheduled_channel"
    const val CHANNEL_INCOMING_ID = "beam_incoming_channel"
    const val EXTRA_CONVERSATION_ID = "extra_conversation_id"
    const val EXTRA_SCHEDULED_ID = "extra_scheduled_id"

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val scheduledChannel = NotificationChannel(
                CHANNEL_SCHEDULED_ID,
                "Scheduled Beams",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Notifications for scheduled SMS, MMS, RCS, Email, Discord, and Messenger beams"
            }
            val incomingChannel = NotificationChannel(
                CHANNEL_INCOMING_ID,
                "Incoming Messages",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Real-time notifications for incoming SMS, MMS, Email, Discord, and Messenger signals"
            }
            manager.createNotificationChannel(scheduledChannel)
            manager.createNotificationChannel(incomingChannel)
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
        postNotification(
            context = context,
            channelId = CHANNEL_SCHEDULED_ID,
            notificationId = notificationId,
            title = title,
            body = body,
            conversationId = conversationId,
            scheduledId = scheduledId
        )
    }

    fun showIncomingMessageNotification(
        context: Context,
        notificationId: Int,
        title: String,
        body: String,
        conversationId: String
    ) {
        postNotification(
            context = context,
            channelId = CHANNEL_INCOMING_ID,
            notificationId = notificationId,
            title = title,
            body = body,
            conversationId = conversationId,
            scheduledId = null
        )
    }

    private fun postNotification(
        context: Context,
        channelId: String,
        notificationId: Int,
        title: String,
        body: String,
        conversationId: String,
        scheduledId: String?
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
            putExtra(EXTRA_CONVERSATION_ID, conversationId)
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

        val notification = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        NotificationManagerCompat.from(context).notify(notificationId, notification)
    }
}
