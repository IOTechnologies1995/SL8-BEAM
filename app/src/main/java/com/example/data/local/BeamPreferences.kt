package com.example.data.local

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.model.BeamAccentPreset
import com.example.model.BeamCustomizationConfig
import com.example.model.BeamNotificationStyle
import com.example.model.BeamShapeStyle
import com.example.model.BeamToneStyle
import com.example.model.BeamUiDensity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.beamDataStore by preferencesDataStore(name = "beam_preferences")

class BeamPreferences(private val context: Context) {

    private object Keys {
        val ONBOARDING_DISMISSED = booleanPreferencesKey("onboarding_dismissed")
        val SOUND_EFFECTS_ENABLED = booleanPreferencesKey("sound_effects_enabled")
        val ROUTE_RCS_VIA_GOOGLE_MESSAGES = booleanPreferencesKey("route_rcs_via_google_messages")
        val ACCENT_PRESET = stringPreferencesKey("custom_accent_preset")
        val SHAPE_STYLE = stringPreferencesKey("custom_shape_style")
        val UI_DENSITY = stringPreferencesKey("custom_ui_density")
        val SHOW_HUD_GRID = booleanPreferencesKey("custom_show_hud_grid")
        val TONE_STYLE = stringPreferencesKey("custom_tone_style")
        val NOTIFICATION_STYLE = stringPreferencesKey("custom_notification_style")
        val NOTIFICATION_VIBRATE = booleanPreferencesKey("custom_notification_vibrate")
        val NOTIFICATION_QUICK_REPLY = booleanPreferencesKey("custom_notification_quick_reply")
        val NOTIFICATION_RINGTONE_URI = stringPreferencesKey("custom_notification_ringtone_uri")
        val NOTIFICATION_RINGTONE_TITLE = stringPreferencesKey("custom_notification_ringtone_title")
    }

    val onboardingDismissed: Flow<Boolean> = context.beamDataStore.data.map { prefs ->
        prefs[Keys.ONBOARDING_DISMISSED] ?: false
    }

    val soundEffectsEnabled: Flow<Boolean> = context.beamDataStore.data.map { prefs ->
        prefs[Keys.SOUND_EFFECTS_ENABLED] ?: true
    }

    val routeRcsViaGoogleMessages: Flow<Boolean> = context.beamDataStore.data.map { prefs ->
        prefs[Keys.ROUTE_RCS_VIA_GOOGLE_MESSAGES] ?: false
    }

    val customizationConfig: Flow<BeamCustomizationConfig> = context.beamDataStore.data.map { prefs ->
        val accent = prefs[Keys.ACCENT_PRESET]?.let {
            runCatching { BeamAccentPreset.valueOf(it) }.getOrNull()
        } ?: BeamAccentPreset.ELECTRIC_CYAN
        val shape = prefs[Keys.SHAPE_STYLE]?.let {
            runCatching { BeamShapeStyle.valueOf(it) }.getOrNull()
        } ?: BeamShapeStyle.SHARP_CUT
        val density = prefs[Keys.UI_DENSITY]?.let {
            runCatching { BeamUiDensity.valueOf(it) }.getOrNull()
        } ?: BeamUiDensity.STANDARD
        val tone = prefs[Keys.TONE_STYLE]?.let {
            runCatching { BeamToneStyle.valueOf(it) }.getOrNull()
        } ?: BeamToneStyle.CYBER_CHIRP
        val notifStyle = prefs[Keys.NOTIFICATION_STYLE]?.let {
            runCatching { BeamNotificationStyle.valueOf(it) }.getOrNull()
        } ?: BeamNotificationStyle.HUD_TACTICAL

        BeamCustomizationConfig(
            accentPreset = accent,
            shapeStyle = shape,
            uiDensity = density,
            showHudGrid = prefs[Keys.SHOW_HUD_GRID] ?: true,
            toneStyle = tone,
            notificationStyle = notifStyle,
            notificationVibrate = prefs[Keys.NOTIFICATION_VIBRATE] ?: true,
            notificationQuickReplyEnabled = prefs[Keys.NOTIFICATION_QUICK_REPLY] ?: true,
            notificationRingtoneUri = prefs[Keys.NOTIFICATION_RINGTONE_URI]?.takeIf { it.isNotBlank() },
            notificationRingtoneTitle = prefs[Keys.NOTIFICATION_RINGTONE_TITLE]
                ?.takeIf { it.isNotBlank() }
                ?: "BEAM Synth Chimes"
        )
    }

    suspend fun setOnboardingDismissed(dismissed: Boolean) {
        context.beamDataStore.edit { prefs ->
            prefs[Keys.ONBOARDING_DISMISSED] = dismissed
        }
    }

    suspend fun setSoundEffectsEnabled(enabled: Boolean) {
        context.beamDataStore.edit { prefs ->
            prefs[Keys.SOUND_EFFECTS_ENABLED] = enabled
        }
    }

    suspend fun setRouteRcsViaGoogleMessages(enabled: Boolean) {
        context.beamDataStore.edit { prefs ->
            prefs[Keys.ROUTE_RCS_VIA_GOOGLE_MESSAGES] = enabled
        }
    }

    suspend fun setAccentPreset(preset: BeamAccentPreset) {
        context.beamDataStore.edit { prefs -> prefs[Keys.ACCENT_PRESET] = preset.name }
    }

    suspend fun setShapeStyle(style: BeamShapeStyle) {
        context.beamDataStore.edit { prefs -> prefs[Keys.SHAPE_STYLE] = style.name }
    }

    suspend fun setUiDensity(density: BeamUiDensity) {
        context.beamDataStore.edit { prefs -> prefs[Keys.UI_DENSITY] = density.name }
    }

    suspend fun setShowHudGrid(show: Boolean) {
        context.beamDataStore.edit { prefs -> prefs[Keys.SHOW_HUD_GRID] = show }
    }

    suspend fun setToneStyle(style: BeamToneStyle) {
        context.beamDataStore.edit { prefs ->
            prefs[Keys.TONE_STYLE] = style.name
            prefs[Keys.SOUND_EFFECTS_ENABLED] = style != BeamToneStyle.SILENT
        }
    }

    suspend fun setNotificationStyle(style: BeamNotificationStyle) {
        context.beamDataStore.edit { prefs -> prefs[Keys.NOTIFICATION_STYLE] = style.name }
    }

    suspend fun setNotificationVibrate(enabled: Boolean) {
        context.beamDataStore.edit { prefs -> prefs[Keys.NOTIFICATION_VIBRATE] = enabled }
    }

    suspend fun setNotificationQuickReplyEnabled(enabled: Boolean) {
        context.beamDataStore.edit { prefs -> prefs[Keys.NOTIFICATION_QUICK_REPLY] = enabled }
    }

    suspend fun setNotificationRingtone(uri: String?, title: String) {
        context.beamDataStore.edit { prefs ->
            if (uri.isNullOrBlank()) {
                prefs.remove(Keys.NOTIFICATION_RINGTONE_URI)
                prefs[Keys.NOTIFICATION_RINGTONE_TITLE] = "BEAM Synth Chimes"
            } else {
                prefs[Keys.NOTIFICATION_RINGTONE_URI] = uri
                prefs[Keys.NOTIFICATION_RINGTONE_TITLE] = title.ifBlank { "Custom System Tone" }
            }
        }
    }
}
