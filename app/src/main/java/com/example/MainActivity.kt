package com.example

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import com.example.data.dispatch.CustomToneHelper
import com.example.model.BeamCustomizationConfig
import com.example.model.ChannelType
import com.example.ui.navigation.BeamAppShell
import com.example.ui.theme.BeamTheme
import com.example.worker.BeamNotificationHelper
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    private var deepLinkConversationId by mutableStateOf<String?>(null)
    private var deepLinkDraftBody by mutableStateOf<String?>(null)
    private var openCustomizerNonce by mutableIntStateOf(0)
    private var incomingToneBanner by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT)
        )
        handleIncomingIntent(intent)
        val app = application as BeamApplication

        setContent {
            val customization by app.container.repository.customizationConfig
                .collectAsStateWithLifecycle(initialValue = BeamCustomizationConfig())
            LaunchedEffect(customization.colorTheme.isLight) {
                val barStyle = if (customization.colorTheme.isLight) {
                    SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                } else {
                    SystemBarStyle.dark(Color.TRANSPARENT)
                }
                enableEdgeToEdge(
                    statusBarStyle = barStyle,
                    navigationBarStyle = barStyle
                )
            }
            BeamTheme(customization = customization) {
                BeamAppShell(
                    repository = app.container.repository,
                    initialConversationId = deepLinkConversationId,
                    initialDraftBody = deepLinkDraftBody,
                    openCustomizerNonce = openCustomizerNonce,
                    externalToneBanner = incomingToneBanner,
                    onConsumeExternalToneBanner = { incomingToneBanner = null }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingIntent(intent)
    }

    private fun handleIncomingIntent(intent: Intent?) {
        if (intent == null) return

        val incomingTone = CustomToneHelper.extractIncomingToneIntent(intent)
        if (incomingTone != null) {
            val app = application as BeamApplication
            lifecycleScope.launch {
                val result = app.container.repository.importCustomNotificationTone(
                    sourceUri = incomingTone.uri,
                    preferredTitle = incomingTone.title
                )
                result.fold(
                    onSuccess = { imported ->
                        app.container.repository.previewCustomNotificationTone(imported.uriString)
                        val fromTag = incomingTone.sourceLabel?.takeIf { it.isNotBlank() }?.let { " from $it" } ?: ""
                        incomingToneBanner = "BEAM alert tone set$fromTag: ${imported.title}"
                        openCustomizerNonce += 1
                    },
                    onFailure = { err ->
                        app.container.repository.playErrorSound()
                        incomingToneBanner = err.message ?: "Could not import custom audio tone"
                        openCustomizerNonce += 1
                    }
                )
            }
            return
        }

        val notifConvId = intent.getStringExtra(BeamNotificationHelper.EXTRA_CONVERSATION_ID)
        if (!notifConvId.isNullOrBlank()) {
            deepLinkConversationId = notifConvId
            return
        }

        val action = intent.action
        val data = intent.data
        if ((action == Intent.ACTION_SENDTO || action == Intent.ACTION_SEND) && data != null) {
            val scheme = data.scheme?.lowercase().orEmpty()
            val target = data.schemeSpecificPart?.substringBefore('?')?.trim().orEmpty()
            val bodyExtra = intent.getStringExtra("sms_body")
                ?: intent.getStringExtra(Intent.EXTRA_TEXT)
            if (target.isNotBlank()) {
                val app = application as BeamApplication
                val channel = when (scheme) {
                    "mailto" -> ChannelType.EMAIL
                    "mms", "mmsto" -> ChannelType.MMS
                    else -> ChannelType.SMS
                }
                lifecycleScope.launch {
                    val convId = app.container.repository.createOrFindExternalConversation(channel, target)
                    deepLinkDraftBody = bodyExtra
                    deepLinkConversationId = convId
                }
            }
        }
    }
}
