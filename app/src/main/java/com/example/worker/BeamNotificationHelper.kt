package com.example.worker

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.RemoteInput
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.model.BeamNotificationStyle
import com.example.receiver.NotificationReplyReceiver

object BeamNotificationHelper {
    const val CHANNEL_SCHEDULED_ID = "beam_scheduled_synth_v2"
    const val CHANNEL_INCOMING_ID = "beam_incoming_synth_v2"
    const val CHANNEL_SILENT_ID = "beam_stealth_channel_v2"

    const val EXTRA_CONVERSATION_ID = "extra_conversation_id"
    const val EXTRA_SCHEDULED_ID = "extra_scheduled_id"
    const val EXTRA_NOTIFICATION_ID = "extra_notification_id"
    const val EXTRA_SENDER_TITLE = "extra_sender_title"

    const val ACTION_QUICK_REPLY = "com.example.action.NOTIFICATION_QUICK_REPLY"
    const val ACTION_MARK_READ = "com.example.action.NOTIFICATION_MARK_READ"
    const val KEY_TEXT_REPLY = "key_beam_quick_reply"

    const val TEST_CONVERSATION_ID = "__beam_test_preview__"
    const val TEST_NOTIFICATION_ID = 9001

    @Volatile
    var activeNotificationStyle: BeamNotificationStyle = BeamNotificationStyle.HUD_TACTICAL

    @Volatile
    var vibrateEnabled: Boolean = true

    @Volatile
    var accentArgb: Int = 0xFF00E5FF.toInt()

    @Volatile
    var quickReplyEnabled: Boolean = true

    @Volatile
    var customRingtoneUri: String? = null

    fun shouldPlaySynthOnIncomingNotification(): Boolean = customRingtoneUri.isNullOrBlank()

    fun ensureChannel(context: Context): String {
        val ringtoneUriString = customRingtoneUri
        val activeCustomChannelId = if (!ringtoneUriString.isNullOrBlank()) {
            "beam_incoming_tone_${ringtoneUriString.hashCode().toUInt()}"
        } else {
            CHANNEL_INCOMING_ID
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

            val scheduledChannel = NotificationChannel(
                CHANNEL_SCHEDULED_ID,
                "Scheduled Beams",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Notifications for scheduled SMS, MMS, RCS, Email, Discord, and Messenger beams"
                enableVibration(vibrateEnabled)
                setSound(null, null)
            }

            // Default incoming channel keeps OS sound null so BEAM's active synthesized tone plays cleanly without overlapping dings.
            val incomingSynthChannel = NotificationChannel(
                CHANNEL_INCOMING_ID,
                "Incoming Messages (BEAM Synth)",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Real-time notifications paired with BEAM synthesized tone profiles"
                enableVibration(vibrateEnabled)
                setSound(null, null)
            }

            val stealthChannel = NotificationChannel(
                CHANNEL_SILENT_ID,
                "Stealth & Minimal Alerts",
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = "Low-intrusion or private notification style alerts"
                enableVibration(false)
                setSound(null, null)
            }

            manager.createNotificationChannel(scheduledChannel)
            manager.createNotificationChannel(incomingSynthChannel)
            manager.createNotificationChannel(stealthChannel)

            // Prune stale custom-tone channels so Android notification settings stay clean
            runCatching {
                manager.notificationChannels
                    .filter { it.id.startsWith("beam_incoming_tone_") && it.id != activeCustomChannelId }
                    .forEach { oldChannel -> manager.deleteNotificationChannel(oldChannel.id) }
            }

            if (!ringtoneUriString.isNullOrBlank()) {
                val parsedUri = runCatching { Uri.parse(ringtoneUriString) }.getOrNull()
                if (parsedUri != null) {
                    if (parsedUri.authority == "${context.packageName}.fileprovider") {
                        com.example.data.dispatch.CustomToneHelper.grantSystemUiReadPermission(context, parsedUri)
                    }
                    val audioAttrs = AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_NOTIFICATION)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                    val customToneChannel = NotificationChannel(
                        activeCustomChannelId,
                        "Incoming Messages (Custom Tone)",
                        NotificationManager.IMPORTANCE_HIGH
                    ).apply {
                        description = "Incoming notifications using your custom audio tone"
                        enableVibration(vibrateEnabled)
                        setSound(parsedUri, audioAttrs)
                    }
                    manager.createNotificationChannel(customToneChannel)
                }
            }
        }
        return activeCustomChannelId
    }

    fun showScheduledNotification(
        context: Context,
        notificationId: Int,
        title: String,
        body: String,
        conversationId: String,
        scheduledId: String
    ) {
        ensureChannel(context)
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
        val activeIncomingChannel = ensureChannel(context)
        val style = activeNotificationStyle
        val channel = if (style == BeamNotificationStyle.STEALTH_PRIVATE) {
            CHANNEL_SILENT_ID
        } else {
            activeIncomingChannel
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
        val activeIncomingChannel = ensureChannel(context)
        val style = activeNotificationStyle
        val channel = if (style == BeamNotificationStyle.STEALTH_PRIVATE) {
            CHANNEL_SILENT_ID
        } else {
            activeIncomingChannel
        }
        postNotification(
            context = context,
            channelId = channel,
            notificationId = TEST_NOTIFICATION_ID,
            title = "BEAM Signal Preview • ${style.label}",
            body = "Pull down & tap Quick Reply to test inline messaging and your active alert tone.",
            conversationId = TEST_CONVERSATION_ID,
            scheduledId = null,
            style = style
        )
        return true
    }

    fun showQuickReplyOutcomeNotification(
        context: Context,
        notificationId: Int,
        title: String,
        statusLine: String,
        conversationId: String,
        replyText: String,
        isError: Boolean = false
    ) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return
        }
        val activeIncomingChannel = ensureChannel(context)
        val channel = if (activeNotificationStyle == BeamNotificationStyle.STEALTH_PRIVATE) {
            CHANNEL_SILENT_ID
        } else {
            activeIncomingChannel
        }
        val launchIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            if (conversationId.isNotBlank() && conversationId != TEST_CONVERSATION_ID) {
                putExtra(EXTRA_CONVERSATION_ID, conversationId)
            }
        }
        val contentIntent = PendingIntent.getActivity(
            context,
            notificationId,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val displayTitle = if (activeNotificationStyle == BeamNotificationStyle.STEALTH_PRIVATE) {
            if (isError) "BEAM Transmission Fault" else "BEAM Reply Transmitted"
        } else {
            title
        }
        val displayBody = if (activeNotificationStyle == BeamNotificationStyle.STEALTH_PRIVATE) {
            if (isError) "Reply dispatch failed • Tap to inspect" else "Encrypted reply delivered"
        } else {
            statusLine
        }

        val builder = NotificationCompat.Builder(context, channel)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setColor(accentArgb)
            .setAutoCancel(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setContentIntent(contentIntent)
            .setContentTitle(displayTitle)
            .setContentText(displayBody)
            .setRemoteInputHistory(arrayOf(replyText))

        if (quickReplyEnabled && conversationId.isNotBlank()) {
            builder.addAction(buildQuickReplyAction(context, conversationId, notificationId, title))
        }

        NotificationManagerCompat.from(context).notify(notificationId, builder.build())
    }

    fun cancelNotification(context: Context, notificationId: Int) {
        NotificationManagerCompat.from(context).cancel(notificationId)
    }

    fun buildQuickReplyAction(
        context: Context,
        conversationId: String,
        notificationId: Int,
        senderTitle: String
    ): NotificationCompat.Action {
        val remoteInput = RemoteInput.Builder(KEY_TEXT_REPLY)
            .setLabel("Quick reply…")
            .build()

        val replyIntent = Intent(context, NotificationReplyReceiver::class.java).apply {
            action = ACTION_QUICK_REPLY
            putExtra(EXTRA_CONVERSATION_ID, conversationId)
            putExtra(EXTRA_NOTIFICATION_ID, notificationId)
            putExtra(EXTRA_SENDER_TITLE, senderTitle)
        }
        val mutableFlag = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
        } else {
            PendingIntent.FLAG_UPDATE_CURRENT
        }
        val replyPendingIntent = PendingIntent.getBroadcast(
            context,
            (notificationId * 31) + 1,
            replyIntent,
            mutableFlag
        )

        return NotificationCompat.Action.Builder(
            android.R.drawable.ic_menu_send,
            "Quick Reply",
            replyPendingIntent
        )
            .addRemoteInput(remoteInput)
            .setAllowGeneratedReplies(true)
            .setSemanticAction(NotificationCompat.Action.SEMANTIC_ACTION_REPLY)
            .build()
    }

    private fun buildMarkReadAction(
        context: Context,
        conversationId: String,
        notificationId: Int
    ): NotificationCompat.Action {
        val markReadIntent = Intent(context, NotificationReplyReceiver::class.java).apply {
            action = ACTION_MARK_READ
            putExtra(EXTRA_CONVERSATION_ID, conversationId)
            putExtra(EXTRA_NOTIFICATION_ID, notificationId)
        }
        val markReadPendingIntent = PendingIntent.getBroadcast(
            context,
            (notificationId * 31) + 2,
            markReadIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Action.Builder(
            android.R.drawable.ic_menu_view,
            "Mark Read",
            markReadPendingIntent
        )
            .setSemanticAction(NotificationCompat.Action.SEMANTIC_ACTION_MARK_AS_READ)
            .setShowsUserInterface(false)
            .build()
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
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return
        }

        val launchIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            if (conversationId.isNotBlank() && conversationId != TEST_CONVERSATION_ID) {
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

        if (quickReplyEnabled && conversationId.isNotBlank() && scheduledId.isNullOrBlank()) {
            builder.addAction(buildQuickReplyAction(context, conversationId, notificationId, title))
            if (conversationId != TEST_CONVERSATION_ID) {
                builder.addAction(buildMarkReadAction(context, conversationId, notificationId))
            }
        }

        NotificationManagerCompat.from(context).notify(notificationId, builder.build())
    }
}
