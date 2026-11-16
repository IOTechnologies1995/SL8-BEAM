package com.example

import android.app.Application
import com.example.audio.BeamSoundPlayer
import com.example.data.local.BeamDatabase
import com.example.data.local.BeamPreferences
import com.example.data.remote.DiscordBridgeService
import com.example.data.remote.EmailBridgeService
import com.example.data.remote.MessengerBridgeService
import com.example.data.repository.BeamRepository
import com.example.worker.BeamNotificationHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import java.util.concurrent.TimeUnit

class BeamAppContainer(context: Application) {
    val database: BeamDatabase by lazy { BeamDatabase.getInstance(context) }
    val preferences: BeamPreferences by lazy { BeamPreferences(context) }
    val soundPlayer: BeamSoundPlayer by lazy { BeamSoundPlayer() }

    val okHttpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(25, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)
            .addInterceptor(
                HttpLoggingInterceptor().apply {
                    level = HttpLoggingInterceptor.Level.BASIC
                }
            )
            .build()
    }

    val discordBridge: DiscordBridgeService by lazy { DiscordBridgeService(okHttpClient) }
    val messengerBridge: MessengerBridgeService by lazy { MessengerBridgeService(okHttpClient) }
    val emailBridge: EmailBridgeService by lazy { EmailBridgeService() }

    val repository: BeamRepository by lazy {
        BeamRepository(
            appContext = context,
            database = database,
            preferences = preferences,
            soundPlayer = soundPlayer,
            discordBridge = discordBridge,
            messengerBridge = messengerBridge,
            emailBridge = emailBridge
        )
    }
}

class BeamApplication : Application() {
    lateinit var container: BeamAppContainer
        private set

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    override fun onCreate() {
        super.onCreate()
        container = BeamAppContainer(this)
        BeamNotificationHelper.ensureChannel(this)
        appScope.launch {
            container.preferences.soundEffectsEnabled.collect { enabled ->
                container.soundPlayer.isEnabled = enabled
            }
        }
        appScope.launch {
            container.preferences.customizationConfig.collect { cfg ->
                container.soundPlayer.toneStyle = cfg.toneStyle
                BeamNotificationHelper.activeNotificationStyle = cfg.notificationStyle
                BeamNotificationHelper.vibrateEnabled = cfg.notificationVibrate
                BeamNotificationHelper.accentArgb = cfg.accentPreset.primaryHex.toInt()
                BeamNotificationHelper.quickReplyEnabled = cfg.notificationQuickReplyEnabled
                BeamNotificationHelper.customRingtoneUri = cfg.notificationRingtoneUri
            }
        }
    }
}
