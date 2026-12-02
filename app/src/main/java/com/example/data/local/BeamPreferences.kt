package com.example.data.local

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.model.BeamAccentPreset
import com.example.model.BeamColorTheme
import com.example.model.BeamCustomizationConfig
import com.example.model.BeamNotificationStyle
import com.example.model.BeamShapeStyle
import com.example.model.BeamToneStyle
import com.example.model.BeamUiDensity
import com.example.model.BeamWallpaperPreset
import com.example.model.ChannelType
import com.example.model.ChannelWallpaperConfig
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json

private val Context.beamDataStore by preferencesDataStore(name = "beam_preferences")

class BeamPreferences(private val context: Context) {

    private val wallpaperJson = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private val wallpaperMapSerializer = MapSerializer(
        String.serializer(),
        ChannelWallpaperConfig.serializer()
    )

    private object Keys {
        val ONBOARDING_DISMISSED = booleanPreferencesKey("onboarding_dismissed")
        val SOUND_EFFECTS_ENABLED = booleanPreferencesKey("sound_effects_enabled")
        val ROUTE_RCS_VIA_GOOGLE_MESSAGES = booleanPreferencesKey("external_rcs_handoff_v2")
        val COLOR_THEME = stringPreferencesKey("custom_color_theme")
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
        val SKN_PACKAGE_NAME = stringPreferencesKey("custom_skn_package_name")
        val CHANNEL_WALLPAPERS_JSON = stringPreferencesKey("custom_channel_wallpapers_json")
        val SIGNATURE_ENABLED = booleanPreferencesKey("custom_signature_enabled")
        val SIGNATURE_TEXT = stringPreferencesKey("custom_signature_text")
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
        val colorTheme = prefs[Keys.COLOR_THEME]?.let {
            runCatching { BeamColorTheme.valueOf(it) }.getOrNull()
        } ?: BeamColorTheme.OBSIDIAN_CYBER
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
        val wallpapers = decodeWallpapers(prefs[Keys.CHANNEL_WALLPAPERS_JSON])

        BeamCustomizationConfig(
            colorTheme = colorTheme,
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
                ?: "BEAM Synth Chimes",
            sknPackageName = prefs[Keys.SKN_PACKAGE_NAME]?.takeIf { it.isNotBlank() },
            channelWallpapers = wallpapers,
            signatureEnabled = prefs[Keys.SIGNATURE_ENABLED] ?: false,
            signatureText = prefs[Keys.SIGNATURE_TEXT]?.takeIf { it.isNotBlank() } ?: "Sent via BEAM"
        )
    }

    private fun decodeWallpapers(raw: String?): Map<ChannelType, ChannelWallpaperConfig> {
        if (raw.isNullOrBlank()) return emptyMap()
        return runCatching {
            val decoded = wallpaperJson.decodeFromString(wallpaperMapSerializer, raw)
            buildMap {
                decoded.forEach { (key, value) ->
                    runCatching { ChannelType.valueOf(key) }.getOrNull()?.let { channel ->
                        put(channel, value.copy(dimAlpha = value.dimAlpha.coerceIn(0.10f, 0.85f)))
                    }
                }
            }
        }.getOrDefault(emptyMap())
    }

    private fun encodeWallpapers(map: Map<ChannelType, ChannelWallpaperConfig>): String {
        val stringMap = map.entries.associate { (k, v) -> k.name to v }
        return wallpaperJson.encodeToString(wallpaperMapSerializer, stringMap)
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

    suspend fun setColorTheme(theme: BeamColorTheme, syncRecommendedAccent: Boolean = true) {
        context.beamDataStore.edit { prefs ->
            prefs[Keys.COLOR_THEME] = theme.name
            if (syncRecommendedAccent) {
                prefs[Keys.ACCENT_PRESET] = theme.recommendedAccent.name
            }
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

    suspend fun setSknPackageName(packageName: String?) {
        context.beamDataStore.edit { prefs ->
            val clean = packageName?.trim().orEmpty()
            if (clean.isEmpty()) {
                prefs.remove(Keys.SKN_PACKAGE_NAME)
            } else {
                prefs[Keys.SKN_PACKAGE_NAME] = clean
            }
        }
    }

    suspend fun setChannelWallpaper(channel: ChannelType, config: ChannelWallpaperConfig) {
        context.beamDataStore.edit { prefs ->
            val current = decodeWallpapers(prefs[Keys.CHANNEL_WALLPAPERS_JSON]).toMutableMap()
            val sanitized = config.copy(dimAlpha = config.dimAlpha.coerceIn(0.10f, 0.85f))
            if (sanitized.preset == BeamWallpaperPreset.DEFAULT_HUD && sanitized.customImageUri.isNullOrBlank()) {
                current.remove(channel)
            } else {
                current[channel] = sanitized
            }
            prefs[Keys.CHANNEL_WALLPAPERS_JSON] = encodeWallpapers(current)
        }
    }

    suspend fun clearChannelWallpaper(channel: ChannelType) {
        context.beamDataStore.edit { prefs ->
            val current = decodeWallpapers(prefs[Keys.CHANNEL_WALLPAPERS_JSON]).toMutableMap()
            current.remove(channel)
            prefs[Keys.CHANNEL_WALLPAPERS_JSON] = encodeWallpapers(current)
        }
    }

    suspend fun setSignatureEnabled(enabled: Boolean) {
        context.beamDataStore.edit { prefs ->
            prefs[Keys.SIGNATURE_ENABLED] = enabled
        }
    }

    suspend fun setSignatureText(text: String) {
        context.beamDataStore.edit { prefs ->
            prefs[Keys.SIGNATURE_TEXT] = text.trim().ifBlank { "Sent via BEAM" }
        }
    }
}
