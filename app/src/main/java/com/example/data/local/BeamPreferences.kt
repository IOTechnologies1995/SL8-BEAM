package com.example.data.local

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.beamDataStore by preferencesDataStore(name = "beam_preferences")

class BeamPreferences(private val context: Context) {

    private object Keys {
        val ONBOARDING_DISMISSED = booleanPreferencesKey("onboarding_dismissed")
        val SOUND_EFFECTS_ENABLED = booleanPreferencesKey("sound_effects_enabled")
        val ROUTE_RCS_VIA_GOOGLE_MESSAGES = booleanPreferencesKey("route_rcs_via_google_messages")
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
}
