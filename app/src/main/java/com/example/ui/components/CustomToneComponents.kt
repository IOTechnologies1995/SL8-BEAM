package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.dispatch.CustomToneHelper
import com.example.data.dispatch.DiscoveredAudioApp
import com.example.model.BeamCustomizationConfig
import com.example.ui.theme.LocalBeamCustomization
import com.example.ui.theme.TealSignal
import com.example.ui.theme.WarningAmber
import com.example.ui.theme.cardShape
import com.example.ui.theme.chipShape

@Composable
fun NotificationAlertAudioCard(
    customization: BeamCustomizationConfig,
    isImportingTone: Boolean,
    hasSknDetected: Boolean,
    onPickFromStorage: () -> Unit,
    onPickSystemTone: () -> Unit,
    onOpenSknBridge: () -> Unit,
    onPreviewTone: () -> Unit,
    onResetToSynth: () -> Unit,
    modifier: Modifier = Modifier
) {
    val custom = LocalBeamCustomization.current
    val chipShape = custom.shapeStyle.chipShape(6.dp)
    val accentPrimary = MaterialTheme.colorScheme.primary
    val accentSoft = MaterialTheme.colorScheme.onPrimaryContainer
    val surf = MaterialTheme.colorScheme.surface
    val onSurf = MaterialTheme.colorScheme.onSurface
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val outline = MaterialTheme.colorScheme.outline
    val hasCustomTone = !customization.notificationRingtoneUri.isNullOrBlank()
    val sknLinked = hasSknDetected || !customization.sknPackageName.isNullOrBlank()

    CyberSurfaceCard(
        modifier = modifier.fillMaxWidth(),
        containerColor = surf,
        borderColor = if (hasCustomTone) accentPrimary.copy(alpha = 0.5f) else outline
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Notification Alert Audio",
                        style = MaterialTheme.typography.titleSmall,
                        color = onSurf,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = if (!hasCustomTone) {
                            "Active: BEAM Synth Chimes (${customization.toneStyle.label})"
                        } else {
                            "Active Custom Tone: ${customization.notificationRingtoneTitle}"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = accentSoft,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (isImportingTone) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        strokeWidth = 2.dp,
                        color = accentPrimary
                    )
                }
            }

            // Primary row: pick audio from device storage or Android system ringtones
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onPickFromStorage,
                    enabled = !isImportingTone,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("customizer_pick_storage_tone_button"),
                    shape = chipShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = accentPrimary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    )
                ) {
                    Icon(
                        imageVector = Icons.Filled.AudioFile,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "FROM STORAGE",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                }

                OutlinedButton(
                    onClick = onPickSystemTone,
                    enabled = !isImportingTone,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("customizer_pick_system_tone_button"),
                    shape = chipShape,
                    border = BorderStroke(1.dp, accentPrimary.copy(alpha = 0.6f))
                ) {
                    Icon(
                        imageVector = Icons.Filled.MusicNote,
                        contentDescription = null,
                        tint = accentPrimary,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "SYSTEM TONES",
                        color = accentPrimary,
                        style = MaterialTheme.typography.labelSmall,
                        maxLines = 1
                    )
                }
            }

            // Secondary row: SKN direct bridge + Preview / Reset controls
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = onOpenSknBridge,
                    enabled = !isImportingTone,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("customizer_skn_connect_button"),
                    shape = chipShape,
                    border = BorderStroke(
                        1.dp,
                        if (sknLinked) TealSignal.copy(alpha = 0.8f) else outline
                    )
                ) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(if (sknLinked) TealSignal else WarningAmber)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = if (sknLinked) "SKN LINKED" else "SKN APP LINK",
                        color = if (sknLinked) TealSignal else onSurf,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                }

                if (hasCustomTone) {
                    OutlinedButton(
                        onClick = onPreviewTone,
                        enabled = !isImportingTone,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("customizer_preview_custom_tone_button"),
                        shape = chipShape,
                        border = BorderStroke(1.dp, accentPrimary.copy(alpha = 0.6f))
                    ) {
                        Icon(
                            imageVector = Icons.Filled.PlayArrow,
                            contentDescription = "Preview active custom notification tone",
                            tint = accentPrimary,
                            modifier = Modifier.size(18.dp)
                        )
                    }

                    OutlinedButton(
                        onClick = onResetToSynth,
                        enabled = !isImportingTone,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("customizer_reset_synth_tone_button"),
                        shape = chipShape,
                        border = BorderStroke(1.dp, TealSignal.copy(alpha = 0.6f))
                    ) {
                        Text(
                            text = "SYNTH",
                            color = TealSignal,
                            style = MaterialTheme.typography.labelSmall,
                            maxLines = 1
                        )
                    }
                }
            }

            Text(
                text = "Supports MP3, WAV, OGG, M4A, FLAC from device storage, or share any sound directly from SKN to \"Set as BEAM Tone\".",
                style = MaterialTheme.typography.bodySmall,
                color = muted
            )
        }
    }
}

@Composable
fun SknToneBridgeDialog(
    savedSknPackage: String?,
    discoveredApps: List<DiscoveredAudioApp>,
    onDismiss: () -> Unit,
    onRefreshApps: () -> Unit,
    onLaunchDirectAppPicker: (DiscoveredAudioApp) -> Unit,
    onLaunchAudioChooser: () -> Unit,
    onSaveSknPackage: (String?) -> Unit,
    onLaunchSavedSknApp: (String) -> Unit,
    onCopyDirectIntentSpec: () -> Unit
) {
    val custom = LocalBeamCustomization.current
    val dialogShape = custom.shapeStyle.cardShape(14.dp)
    val chipShape = custom.shapeStyle.chipShape(6.dp)
    val accentPrimary = MaterialTheme.colorScheme.primary
    val accentContainer = MaterialTheme.colorScheme.primaryContainer
    val surf = MaterialTheme.colorScheme.surface
    val cardBg = MaterialTheme.colorScheme.surfaceVariant
    val onSurf = MaterialTheme.colorScheme.onSurface
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val outline = MaterialTheme.colorScheme.outline

    var packageInput by remember(savedSknPackage) {
        mutableStateOf(savedSknPackage.orEmpty())
    }
    val sknMatches = remember(discoveredApps) { discoveredApps.filter { it.isSknMatch } }
    val otherAudioApps = remember(discoveredApps) { discoveredApps.filterNot { it.isSknMatch } }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 24.dp),
            shape = dialogShape,
            color = cardBg,
            border = BorderStroke(1.5.dp, accentPrimary.copy(alpha = 0.7f))
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Link,
                            contentDescription = null,
                            tint = accentPrimary,
                            modifier = Modifier.size(22.dp)
                        )
                        Column {
                            Text(
                                text = "SKN DIRECT TONE BRIDGE",
                                style = MaterialTheme.typography.titleMedium,
                                color = onSurf,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Set BEAM alerts directly from SKN or audio apps",
                                style = MaterialTheme.typography.bodySmall,
                                color = muted
                            )
                        }
                    }
                    IconButton(
                        onClick = onRefreshApps,
                        modifier = Modifier.testTag("skn_refresh_apps_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Refresh,
                            contentDescription = "Refresh discovered audio apps",
                            tint = accentPrimary
                        )
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("skn_close_dialog_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = "Close SKN bridge dialog",
                            tint = muted
                        )
                    }
                }

                HorizontalDivider(color = outline.copy(alpha = 0.6f))

                // 1. Auto-discovered SKN or audio-picker apps
                Text(
                    text = "1. PICK DIRECTLY FROM SKN / AUDIO APPS",
                    style = MaterialTheme.typography.labelSmall,
                    color = accentPrimary,
                    fontWeight = FontWeight.Bold
                )

                if (sknMatches.isNotEmpty()) {
                    sknMatches.forEach { sknApp ->
                        Button(
                            onClick = { onLaunchDirectAppPicker(sknApp) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("skn_direct_pick_button"),
                            shape = chipShape,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = TealSignal,
                                contentColor = MaterialTheme.colorScheme.onPrimary
                            )
                        ) {
                            Icon(Icons.Filled.AudioFile, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "PICK TONE FROM ${sknApp.label.uppercase()}",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                } else {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = chipShape,
                        color = surf,
                        border = BorderStroke(1.dp, outline)
                    ) {
                        Text(
                            text = "SKN did not expose an Android audio-picker activity yet. Use the Audio App Chooser below, Share any tone from SKN to \"Set as BEAM Tone\", or link SKN's package ID.",
                            style = MaterialTheme.typography.bodySmall,
                            color = muted,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }

                OutlinedButton(
                    onClick = onLaunchAudioChooser,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("skn_audio_chooser_button"),
                    shape = chipShape,
                    border = BorderStroke(1.dp, accentPrimary.copy(alpha = 0.7f))
                ) {
                    Icon(
                        Icons.Filled.MusicNote,
                        contentDescription = null,
                        tint = accentPrimary,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "OPEN AUDIO APP CHOOSER (SKN / FILES)",
                        color = accentPrimary,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold
                    )
                }

                if (otherAudioApps.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "DETECTED AUDIO PROVIDERS",
                            style = MaterialTheme.typography.labelSmall,
                            color = muted
                        )
                        otherAudioApps.take(4).forEach { app ->
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(chipShape)
                                    .clickable { onLaunchDirectAppPicker(app) },
                                shape = chipShape,
                                color = surf,
                                border = BorderStroke(1.dp, outline)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = app.label,
                                            style = MaterialTheme.typography.titleSmall,
                                            color = onSurf,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = app.packageName,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = muted,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Icon(
                                        imageVector = Icons.Filled.OpenInNew,
                                        contentDescription = "Pick tone from ${app.label}",
                                        tint = accentPrimary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                HorizontalDivider(color = outline.copy(alpha = 0.6f))

                // 2. Link SKN package ID & Share-to-BEAM flow
                Text(
                    text = "2. PUSH FROM SKN TO BEAM (SHARE OR PACKAGE LINK)",
                    style = MaterialTheme.typography.labelSmall,
                    color = accentPrimary,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "Open SKN, tap Share on any audio clip, and select \"Set as BEAM Tone\". BEAM imports and activates it immediately.",
                    style = MaterialTheme.typography.bodySmall,
                    color = onSurf
                )

                OutlinedTextField(
                    value = packageInput,
                    onValueChange = { packageInput = it },
                    label = { Text("SKN Package ID (optional)") },
                    placeholder = { Text("e.g. com.example.skn") },
                    singleLine = true,
                    colors = beamFieldColors(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("skn_package_input")
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = { onSaveSknPackage(packageInput.trim().ifBlank { null }) },
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("skn_save_package_button"),
                        shape = chipShape,
                        border = BorderStroke(1.dp, accentPrimary.copy(alpha = 0.7f))
                    ) {
                        Text(
                            text = if (packageInput.isBlank()) "CLEAR LINK" else "SAVE LINK",
                            color = accentPrimary,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    Button(
                        onClick = { onLaunchSavedSknApp(packageInput.trim()) },
                        enabled = packageInput.isNotBlank(),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("skn_open_app_button"),
                        shape = chipShape,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = accentPrimary,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        )
                    ) {
                        Icon(Icons.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "OPEN SKN",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                HorizontalDivider(color = outline.copy(alpha = 0.6f))

                // 3. Direct Intent API for wiring SKN directly to BEAM
                Text(
                    text = "3. DIRECT ONE-TAP INTENT CONTRACT (FOR SKN APP)",
                    style = MaterialTheme.typography.labelSmall,
                    color = accentPrimary,
                    fontWeight = FontWeight.Bold
                )
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = chipShape,
                    color = accentContainer.copy(alpha = 0.35f),
                    border = BorderStroke(1.dp, accentPrimary.copy(alpha = 0.4f))
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "Action: ${CustomToneHelper.ACTION_SET_NOTIFICATION_TONE}",
                            style = MaterialTheme.typography.bodySmall,
                            fontFamily = FontFamily.Monospace,
                            color = onSurf
                        )
                        Text(
                            text = "Extra: android.intent.extra.STREAM (audio Uri)\nExtra: ${CustomToneHelper.EXTRA_TONE_TITLE} (optional String)",
                            style = MaterialTheme.typography.bodySmall,
                            fontFamily = FontFamily.Monospace,
                            color = muted
                        )
                    }
                }

                OutlinedButton(
                    onClick = onCopyDirectIntentSpec,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("skn_copy_spec_button"),
                    shape = chipShape,
                    border = BorderStroke(1.dp, TealSignal.copy(alpha = 0.7f))
                ) {
                    Icon(
                        imageVector = Icons.Filled.ContentCopy,
                        contentDescription = null,
                        tint = TealSignal,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "COPY SKN INTEGRATION SPEC",
                        color = TealSignal,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold
                    )
                }

                Spacer(Modifier.height(2.dp))
            }
        }
    }
}
