package com.example.ui.components

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.model.BeamCustomizationConfig
import com.example.model.BeamWallpaperPreset
import com.example.model.ChannelType
import com.example.ui.theme.cardShape
import com.example.ui.theme.chipShape

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ChannelWallpaperCustomizerContent(
    customization: BeamCustomizationConfig,
    onSelectPreset: (ChannelType, BeamWallpaperPreset) -> Unit,
    onPickPhoto: (ChannelType, Uri) -> Unit,
    onDimChanged: (ChannelType, Float) -> Unit,
    onReset: (ChannelType) -> Unit
) {
    var selectedChannelName by rememberSaveable { mutableStateOf(ChannelType.SMS.name) }
    val selectedChannel = runCatching { ChannelType.valueOf(selectedChannelName) }.getOrDefault(ChannelType.SMS)
    val activeWallpaper = customization.wallpaperFor(selectedChannel)

    val accent = MaterialTheme.colorScheme.primary
    val accentContainer = MaterialTheme.colorScheme.primaryContainer
    val onSurf = MaterialTheme.colorScheme.onSurface
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val elevated = MaterialTheme.colorScheme.surfaceContainerHigh
    val outline = MaterialTheme.colorScheme.outline
    val chipShape = customization.shapeStyle.chipShape(6.dp)

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            onPickPhoto(selectedChannel, uri)
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            text = "SELECT CHAT CHANNEL",
            style = MaterialTheme.typography.labelSmall,
            color = muted
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            ChannelType.entries.forEach { channel ->
                val selected = channel == selectedChannel
                val hasCustom = customization.channelWallpapers.containsKey(channel)
                val channelAccent = channel.accentColor()
                FilterChip(
                    selected = selected,
                    onClick = { selectedChannelName = channel.name },
                    modifier = Modifier.testTag("customizer_wp_channel_${channel.name.lowercase()}"),
                    shape = chipShape,
                    leadingIcon = {
                        Icon(
                            imageVector = channel.iconVector(),
                            contentDescription = null,
                            tint = if (selected) accent else channelAccent,
                            modifier = Modifier.size(14.dp)
                        )
                    },
                    label = {
                        Text(
                            text = if (hasCustom) "${channel.protocolTag} •" else channel.protocolTag,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                        )
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        containerColor = elevated,
                        labelColor = onSurf,
                        selectedContainerColor = accentContainer,
                        selectedLabelColor = accent
                    ),
                    border = FilterChipDefaults.filterChipBorder(
                        enabled = true,
                        selected = selected,
                        borderColor = outline,
                        selectedBorderColor = accent
                    )
                )
            }
        }

        // Live Channel Preview Canvas
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(116.dp)
                .clip(customization.shapeStyle.cardShape(8.dp))
                .border(
                    BorderStroke(1.dp, accent.copy(alpha = 0.55f)),
                    customization.shapeStyle.cardShape(8.dp)
                )
        ) {
            WallpaperSurfaceLayer(
                wallpaper = activeWallpaper,
                accentColor = accent,
                secondaryColor = MaterialTheme.colorScheme.onPrimaryContainer,
                baseBackground = MaterialTheme.colorScheme.background,
                surfaceColor = MaterialTheme.colorScheme.surface,
                gridColor = MaterialTheme.colorScheme.outlineVariant,
                isLightTheme = customization.colorTheme.isLight,
                modifier = Modifier.fillMaxSize()
            )
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(10.dp),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    ProtocolBadge(channelType = selectedChannel, compact = true)
                    Box(
                        modifier = Modifier
                            .clip(chipShape)
                            .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.85f))
                            .border(BorderStroke(1.dp, outline), chipShape)
                            .padding(horizontal = 7.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = activeWallpaper.preset.label.uppercase(),
                            style = MaterialTheme.typography.labelSmall,
                            color = accent,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Bottom
                ) {
                    Box(
                        modifier = Modifier
                            .clip(chipShape)
                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.92f))
                            .border(BorderStroke(1.dp, outline), chipShape)
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = "Channel link nominal",
                            style = MaterialTheme.typography.labelSmall,
                            color = onSurf
                        )
                    }
                    Box(
                        modifier = Modifier
                            .clip(chipShape)
                            .background(accentContainer.copy(alpha = 0.94f))
                            .border(BorderStroke(1.dp, accent.copy(alpha = 0.65f)), chipShape)
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = "Copy that 🚀",
                            style = MaterialTheme.typography.labelSmall,
                            color = onSurf
                        )
                    }
                }
            }
        }

        // Preset Wallpaper Tiles
        Text(
            text = "${selectedChannel.protocolTag} WALLPAPER PRESETS",
            style = MaterialTheme.typography.labelSmall,
            color = muted
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            BeamWallpaperPreset.entries
                .filter { it != BeamWallpaperPreset.CUSTOM_PHOTO }
                .forEach { preset ->
                    WallpaperPresetMiniChip(
                        preset = preset,
                        selected = activeWallpaper.preset == preset,
                        onClick = { onSelectPreset(selectedChannel, preset) },
                        modifier = Modifier.testTag("customizer_wp_preset_${preset.name.lowercase()}")
                    )
                }
        }

        // Photo Picker & Reset Actions
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Button(
                onClick = {
                    photoPicker.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                    )
                },
                modifier = Modifier
                    .weight(1f)
                    .testTag("customizer_wp_pick_photo_button"),
                shape = chipShape,
                colors = ButtonDefaults.buttonColors(
                    containerColor = accent,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                )
            ) {
                Icon(Icons.Filled.Image, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text(
                    text = if (activeWallpaper.preset == BeamWallpaperPreset.CUSTOM_PHOTO) {
                        "CHANGE ${selectedChannel.protocolTag} PHOTO"
                    } else {
                        "PICK ${selectedChannel.protocolTag} PHOTO"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold
                )
            }
            OutlinedButton(
                onClick = { onReset(selectedChannel) },
                modifier = Modifier.testTag("customizer_wp_reset_button"),
                shape = chipShape,
                border = BorderStroke(1.dp, outline)
            ) {
                Icon(
                    Icons.Filled.RestartAlt,
                    contentDescription = "Reset channel wallpaper",
                    tint = onSurf,
                    modifier = Modifier.size(16.dp)
                )
            }
        }

        // Readability Scrim Slider
        if (activeWallpaper.preset != BeamWallpaperPreset.DEFAULT_HUD) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "${selectedChannel.protocolTag} DIM OVERLAY",
                        style = MaterialTheme.typography.labelSmall,
                        color = muted
                    )
                    Text(
                        text = "${(activeWallpaper.dimAlpha * 100).toInt()}%",
                        style = MaterialTheme.typography.labelSmall,
                        color = accent,
                        fontWeight = FontWeight.Bold
                    )
                }
                Slider(
                    value = activeWallpaper.dimAlpha,
                    onValueChange = { onDimChanged(selectedChannel, it) },
                    valueRange = 0.12f..0.82f,
                    modifier = Modifier.testTag("customizer_wp_dim_slider"),
                    colors = SliderDefaults.colors(
                        thumbColor = accent,
                        activeTrackColor = accent
                    )
                )
            }
        }
    }
}
