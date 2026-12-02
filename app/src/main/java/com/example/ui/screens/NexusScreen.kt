package com.example.ui.screens

import android.app.Activity
import android.content.Intent
import android.media.RingtoneManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.IntentCompat
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Message
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Draw
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Hub
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Mail
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Sms
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Wallpaper
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.dispatch.CustomToneHelper
import com.example.data.dispatch.PermissionHelper
import com.example.data.local.BeamJson
import com.example.model.BeamAccentPreset
import com.example.model.BeamColorTheme
import com.example.model.BeamCustomizationConfig
import com.example.model.BeamNotificationStyle
import com.example.model.BeamShapeStyle
import com.example.model.BeamToneStyle
import com.example.model.BeamUiDensity
import com.example.model.ChannelType
import com.example.model.EmailBridgeConfig
import com.example.model.EmailPreset
import com.example.ui.components.BeamHudBackground
import com.example.ui.components.ChannelWallpaperCustomizerContent
import com.example.ui.components.CyberSurfaceCard
import com.example.ui.components.NotificationAlertAudioCard
import com.example.ui.components.ProtocolBadge
import com.example.ui.components.SknToneBridgeDialog
import com.example.ui.components.beamFieldColors
import com.example.ui.theme.CoolGrey
import com.example.ui.theme.ErrorCrimson
import com.example.ui.theme.GunmetalCard
import com.example.ui.theme.LocalBeamCustomization
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.ProtocolDiscordColor
import com.example.ui.theme.ProtocolEmailColor
import com.example.ui.theme.ProtocolMessengerColor
import com.example.ui.theme.PureWhite
import com.example.ui.theme.SlateSurface
import com.example.ui.theme.SteelHairline
import com.example.ui.theme.TealSignal
import com.example.ui.theme.TitaniumWhite
import com.example.ui.theme.VoidBlack
import com.example.ui.theme.WarningAmber
import com.example.ui.theme.cardShape
import com.example.ui.theme.chipShape
import com.example.ui.viewmodel.NexusViewModel

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun NexusScreen(
    viewModel: NexusViewModel,
    initialSection: String = "BRIDGES",
    modifier: Modifier = Modifier
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val custom = LocalBeamCustomization.current
    val accentPrimary = MaterialTheme.colorScheme.primary
    val accentSoft = MaterialTheme.colorScheme.onPrimaryContainer
    val accentContainer = MaterialTheme.colorScheme.primaryContainer
    val surf = MaterialTheme.colorScheme.surface
    val elevated = MaterialTheme.colorScheme.surfaceContainerHigh
    val onSurf = MaterialTheme.colorScheme.onSurface
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val outline = MaterialTheme.colorScheme.outline
    val snackbarHostState = remember { SnackbarHostState() }

    var activeSection by rememberSaveable { mutableStateOf(initialSection) }
    LaunchedEffect(initialSection) {
        activeSection = initialSection
    }

    val existingEmailCfg = uiState.configs[ChannelType.EMAIL.name]?.extraConfigJson
        ?.let { BeamJson.decodeEmailConfig(it) }
    val discordCfg = uiState.configs[ChannelType.DISCORD.name]
    val messengerCfg = uiState.configs[ChannelType.MESSENGER.name]
    val emailCfg = uiState.configs[ChannelType.EMAIL.name]

    var emailPreset by remember { mutableStateOf(EmailPreset.GMAIL) }
    var emailDisplayName by remember(existingEmailCfg) {
        mutableStateOf(existingEmailCfg?.displayName ?: "BEAM")
    }
    var emailAddress by remember(existingEmailCfg) {
        mutableStateOf(existingEmailCfg?.emailAddress.orEmpty())
    }
    var emailPassword by remember(existingEmailCfg) {
        mutableStateOf(existingEmailCfg?.password.orEmpty())
    }
    var smtpHost by remember(existingEmailCfg) {
        mutableStateOf(existingEmailCfg?.smtpHost ?: EmailPreset.GMAIL.smtpHost)
    }
    var smtpPort by remember(existingEmailCfg) {
        mutableStateOf((existingEmailCfg?.smtpPort ?: EmailPreset.GMAIL.smtpPort).toString())
    }
    var smtpImplicitTls by remember(existingEmailCfg) {
        mutableStateOf(existingEmailCfg?.smtpUseImplicitTls ?: false)
    }
    var imapHost by remember(existingEmailCfg) {
        mutableStateOf(existingEmailCfg?.imapHost ?: EmailPreset.GMAIL.imapHost)
    }
    var imapPort by remember(existingEmailCfg) {
        mutableStateOf((existingEmailCfg?.imapPort ?: EmailPreset.GMAIL.imapPort).toString())
    }

    var signatureDraft by remember(uiState.customization.signatureText) {
        mutableStateOf(uiState.customization.signatureText)
    }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        viewModel.refreshDiagnostics()
    }

    val context = LocalContext.current

    var showSknBridgeDialog by rememberSaveable { mutableStateOf(false) }

    val defaultSmsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) {
        viewModel.refreshDiagnostics()
    }

    val ringtonePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val pickedUri = result.data?.let { data ->
                IntentCompat.getParcelableExtra(data, RingtoneManager.EXTRA_RINGTONE_PICKED_URI, Uri::class.java)
            }
            if (pickedUri == null) {
                viewModel.setNotificationRingtone(null, "BEAM Synth Chimes")
            } else {
                val title = runCatching {
                    RingtoneManager.getRingtone(context, pickedUri)?.getTitle(context)
                }.getOrNull().orEmpty().ifBlank { "Custom System Tone" }
                viewModel.setNotificationRingtone(pickedUri.toString(), title)
            }
        }
    }

    val storageAudioToneLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { pickedUri ->
        if (pickedUri != null) {
            viewModel.importNotificationToneFromUri(pickedUri, "Device Storage")
        }
    }

    val externalAudioAppLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val data = result.data
            val pickedUri = data?.let {
                IntentCompat.getParcelableExtra(it, RingtoneManager.EXTRA_RINGTONE_PICKED_URI, Uri::class.java)
                    ?: it.data
                    ?: it.clipData?.takeIf { clip -> clip.itemCount > 0 }?.getItemAt(0)?.uri
            }
            if (pickedUri != null) {
                showSknBridgeDialog = false
                viewModel.importNotificationToneFromUri(pickedUri, "SKN / Audio App")
            }
        }
    }

    val permLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) {
        viewModel.refreshDiagnostics()
    }

    LaunchedEffect(uiState.statusBanner) {
        val msg = uiState.statusBanner ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        viewModel.clearBanner()
    }

    val chipShape = custom.shapeStyle.chipShape(6.dp)
    val itemSpacing = when (custom.uiDensity) {
        BeamUiDensity.COMPACT -> 10.dp
        BeamUiDensity.STANDARD -> 14.dp
        BeamUiDensity.SPACIOUS -> 18.dp
    }

    BeamHudBackground(modifier = modifier) {
        Scaffold(
            containerColor = Color.Transparent,
            snackbarHost = { SnackbarHost(snackbarHostState) }
        ) { innerPadding ->
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .testTag("nexus_scroll_list"),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(itemSpacing)
            ) {
                item {
                    CyberSurfaceCard(
                        modifier = Modifier.fillMaxWidth(),
                        containerColor = surf,
                        borderColor = accentPrimary.copy(alpha = 0.5f)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Icon(
                                    imageVector = if (activeSection == "CUSTOMIZER") Icons.Filled.Tune else Icons.Filled.Shield,
                                    contentDescription = null,
                                    tint = accentPrimary,
                                    modifier = Modifier.size(28.dp)
                                )
                                Column {
                                    Text(
                                        text = if (activeSection == "CUSTOMIZER") {
                                            "BEAM INTERFACE CUSTOMIZER"
                                        } else {
                                            "NEXUS PROTOCOL BRIDGES"
                                        },
                                        style = MaterialTheme.typography.titleLarge,
                                        color = onSurf
                                    )
                                    Text(
                                        text = if (activeSection == "CUSTOMIZER") {
                                            "Color Themes • Wallpapers • Signatures • Tones • Alerts"
                                        } else {
                                            "Default SMS Role • Group MMS • RCS • Email SMTP/IMAP"
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = accentSoft
                                    )
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                val bridgesSelected = activeSection != "CUSTOMIZER"
                                FilterChip(
                                    selected = bridgesSelected,
                                    onClick = { activeSection = "BRIDGES" },
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("nexus_tab_bridges"),
                                    shape = chipShape,
                                    leadingIcon = {
                                        Icon(
                                            Icons.Filled.Shield,
                                            contentDescription = null,
                                            tint = if (bridgesSelected) accentPrimary else muted,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    },
                                    label = {
                                        Text(
                                            "BRIDGES",
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.Bold
                                        )
                                    },
                                    colors = FilterChipDefaults.filterChipColors(
                                        containerColor = elevated,
                                        labelColor = onSurf,
                                        selectedContainerColor = accentContainer,
                                        selectedLabelColor = accentPrimary
                                    ),
                                    border = FilterChipDefaults.filterChipBorder(
                                        enabled = true,
                                        selected = bridgesSelected,
                                        borderColor = outline,
                                        selectedBorderColor = accentPrimary
                                    )
                                )
                                FilterChip(
                                    selected = !bridgesSelected,
                                    onClick = { activeSection = "CUSTOMIZER" },
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("nexus_tab_customizer"),
                                    shape = chipShape,
                                    leadingIcon = {
                                        Icon(
                                            Icons.Filled.Tune,
                                            contentDescription = null,
                                            tint = if (!bridgesSelected) accentPrimary else muted,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    },
                                    label = {
                                        Text(
                                            "CUSTOMIZER",
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.Bold
                                        )
                                    },
                                    colors = FilterChipDefaults.filterChipColors(
                                        containerColor = elevated,
                                        labelColor = onSurf,
                                        selectedContainerColor = accentContainer,
                                        selectedLabelColor = accentPrimary
                                    ),
                                    border = FilterChipDefaults.filterChipBorder(
                                        enabled = true,
                                        selected = !bridgesSelected,
                                        borderColor = outline,
                                        selectedBorderColor = accentPrimary
                                    )
                                )
                            }
                        }
                    }
                }

                if (activeSection == "CUSTOMIZER") {
                    // Live HUD Preview
                    item {
                        BridgeSectionCard(
                            title = "LIVE HUD PREVIEW",
                            icon = Icons.Filled.Palette,
                            accent = accentPrimary,
                            statusText = "${custom.colorTheme.label} • ${custom.accentPreset.label} • ${custom.shapeStyle.label}",
                            isOnline = true
                        ) {
                            LiveCustomizerPreviewCard(custom = uiState.customization)
                        }
                    }

                    // Color Themes & UI Geometry
                    item {
                        val cfg = uiState.customization
                        BridgeSectionCard(
                            title = "COLOR THEMES & UI APPEARANCE",
                            icon = Icons.Filled.Palette,
                            accent = accentPrimary,
                            statusText = "${cfg.colorTheme.label} (${if (cfg.colorTheme.isLight) "Light" else "Dark"})",
                            isOnline = true
                        ) {
                            Text(
                                text = "COLOR THEMES",
                                style = MaterialTheme.typography.labelSmall,
                                color = muted
                            )
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                BeamColorTheme.entries.forEach { themeOption ->
                                    val selected = cfg.colorTheme == themeOption
                                    val themeBg = Color(themeOption.backgroundHex)
                                    val themeCard = Color(themeOption.cardHex)
                                    val themeAccent = Color(themeOption.recommendedAccent.primaryHex)
                                    Surface(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(chipShape)
                                            .clickable { viewModel.setColorTheme(themeOption) }
                                            .testTag("customizer_theme_${themeOption.name.lowercase()}"),
                                        shape = chipShape,
                                        color = if (selected) accentContainer else surf,
                                        border = BorderStroke(
                                            if (selected) 1.5.dp else 1.dp,
                                            if (selected) accentPrimary else outline
                                        )
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 12.dp, vertical = 10.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                                        ) {
                                            // Dual-tone surface + accent palette swatch
                                            Box(
                                                modifier = Modifier
                                                    .size(38.dp)
                                                    .clip(chipShape)
                                                    .background(themeBg)
                                                    .border(BorderStroke(1.dp, themeAccent.copy(alpha = 0.8f)), chipShape),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(22.dp)
                                                        .clip(CircleShape)
                                                        .background(themeCard)
                                                        .border(BorderStroke(2.dp, themeAccent), CircleShape)
                                                )
                                            }
                                            Column(modifier = Modifier.weight(1f)) {
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                                ) {
                                                    Text(
                                                        text = themeOption.label,
                                                        style = MaterialTheme.typography.titleSmall,
                                                        color = if (selected) accentPrimary else onSurf,
                                                        fontWeight = FontWeight.Bold
                                                    )
                                                    Text(
                                                        text = if (themeOption.isLight) "LIGHT" else "DARK",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = muted
                                                    )
                                                }
                                                Text(
                                                    text = themeOption.subtitle,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = muted
                                                )
                                            }
                                            if (selected) {
                                                Icon(
                                                    Icons.Filled.CheckCircle,
                                                    contentDescription = "Selected color theme",
                                                    tint = accentPrimary,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = "HUD ACCENT OVERRIDE",
                                style = MaterialTheme.typography.labelSmall,
                                color = muted
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                BeamAccentPreset.entries.forEach { preset ->
                                    val selected = cfg.accentPreset == preset
                                    val swatchColor = Color(preset.primaryHex)
                                    FilterChip(
                                        selected = selected,
                                        onClick = { viewModel.setAccentPreset(preset) },
                                        modifier = Modifier.testTag("customizer_accent_${preset.name.lowercase()}"),
                                        shape = chipShape,
                                        leadingIcon = {
                                            Box(
                                                modifier = Modifier
                                                    .size(12.dp)
                                                    .clip(CircleShape)
                                                    .background(swatchColor)
                                                    .border(BorderStroke(0.5.dp, outline), CircleShape)
                                            )
                                        },
                                        label = {
                                            Text(preset.label, style = MaterialTheme.typography.labelSmall)
                                        },
                                        colors = FilterChipDefaults.filterChipColors(
                                            containerColor = elevated,
                                            labelColor = onSurf,
                                            selectedContainerColor = accentContainer,
                                            selectedLabelColor = accentPrimary
                                        ),
                                        border = FilterChipDefaults.filterChipBorder(
                                            enabled = true,
                                            selected = selected,
                                            borderColor = outline,
                                            selectedBorderColor = accentPrimary
                                        )
                                    )
                                }
                            }

                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = "CORNER GEOMETRY",
                                style = MaterialTheme.typography.labelSmall,
                                color = muted
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                BeamShapeStyle.entries.forEach { style ->
                                    val selected = cfg.shapeStyle == style
                                    FilterChip(
                                        selected = selected,
                                        onClick = { viewModel.setShapeStyle(style) },
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("customizer_shape_${style.name.lowercase()}"),
                                        shape = style.chipShape(5.dp),
                                        label = {
                                            Text(style.label, style = MaterialTheme.typography.labelSmall)
                                        },
                                        colors = FilterChipDefaults.filterChipColors(
                                            containerColor = elevated,
                                            labelColor = onSurf,
                                            selectedContainerColor = accentContainer,
                                            selectedLabelColor = accentPrimary
                                        ),
                                        border = FilterChipDefaults.filterChipBorder(
                                            enabled = true,
                                            selected = selected,
                                            borderColor = outline,
                                            selectedBorderColor = accentPrimary
                                        )
                                    )
                                }
                            }

                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = "LAYOUT DENSITY",
                                style = MaterialTheme.typography.labelSmall,
                                color = muted
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                BeamUiDensity.entries.forEach { density ->
                                    val selected = cfg.uiDensity == density
                                    FilterChip(
                                        selected = selected,
                                        onClick = { viewModel.setUiDensity(density) },
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("customizer_density_${density.name.lowercase()}"),
                                        shape = chipShape,
                                        label = {
                                            Text(density.label, style = MaterialTheme.typography.labelSmall)
                                        },
                                        colors = FilterChipDefaults.filterChipColors(
                                            containerColor = elevated,
                                            labelColor = onSurf,
                                            selectedContainerColor = accentContainer,
                                            selectedLabelColor = accentPrimary
                                        ),
                                        border = FilterChipDefaults.filterChipBorder(
                                            enabled = true,
                                            selected = selected,
                                            borderColor = outline,
                                            selectedBorderColor = accentPrimary
                                        )
                                    )
                                }
                            }

                            CyberSurfaceCard(
                                modifier = Modifier.fillMaxWidth(),
                                containerColor = surf,
                                borderColor = outline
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
                                            text = "HUD Tactical Matrix Grid",
                                            style = MaterialTheme.typography.titleSmall,
                                            color = onSurf
                                        )
                                        Text(
                                            text = "Render precision wireframe grid and atmospheric glow behind feeds",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = muted
                                        )
                                    }
                                    Switch(
                                        checked = cfg.showHudGrid,
                                        onCheckedChange = viewModel::setShowHudGrid,
                                        modifier = Modifier.testTag("customizer_hud_grid_switch"),
                                        colors = SwitchDefaults.colors(
                                            checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
                                            checkedTrackColor = accentPrimary
                                        )
                                    )
                                }
                            }
                        }
                    }

                    // Per-Channel Wallpapers
                    item {
                        val cfg = uiState.customization
                        val customCount = cfg.channelWallpapers.size
                        BridgeSectionCard(
                            title = "CHAT CHANNEL WALLPAPERS",
                            icon = Icons.Filled.Wallpaper,
                            accent = accentPrimary,
                            statusText = if (customCount == 0) {
                                "Customize SMS, MMS, RCS, Email, Discord & Messenger separately"
                            } else {
                                "$customCount channel(s) using custom wallpaper"
                            },
                            isOnline = customCount > 0
                        ) {
                            ChannelWallpaperCustomizerContent(
                                customization = cfg,
                                onSelectPreset = viewModel::setChannelWallpaperPreset,
                                onPickPhoto = viewModel::setChannelWallpaperFromUri,
                                onDimChanged = viewModel::setChannelWallpaperDim,
                                onReset = viewModel::resetChannelWallpaper
                            )
                        }
                    }

                    // Outgoing Message Signature
                    item {
                        val cfg = uiState.customization
                        val signaturePresets = listOf(
                            "Sent via BEAM",
                            "— BEAM",
                            "// Sent via BEAM",
                            "Transmitted via BEAM"
                        )
                        BridgeSectionCard(
                            title = "MESSAGE SIGNATURE",
                            icon = Icons.Filled.Draw,
                            accent = accentPrimary,
                            statusText = if (cfg.signatureEnabled && cfg.signatureText.isNotBlank()) {
                                "Active: \"${cfg.signatureText.trim()}\""
                            } else {
                                "Disabled — toggle on to append a signature to outgoing messages"
                            },
                            isOnline = cfg.signatureEnabled && cfg.signatureText.isNotBlank()
                        ) {
                            CyberSurfaceCard(
                                modifier = Modifier.fillMaxWidth(),
                                containerColor = surf,
                                borderColor = outline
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
                                            text = "Auto-Append Signature",
                                            style = MaterialTheme.typography.titleSmall,
                                            color = onSurf
                                        )
                                        Text(
                                            text = "Automatically adds your signature line to outgoing SMS, MMS, RCS & Email messages",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = muted
                                        )
                                    }
                                    Switch(
                                        checked = cfg.signatureEnabled,
                                        onCheckedChange = viewModel::setSignatureEnabled,
                                        modifier = Modifier.testTag("customizer_signature_switch"),
                                        colors = SwitchDefaults.colors(
                                            checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
                                            checkedTrackColor = accentPrimary
                                        )
                                    )
                                }
                            }

                            OutlinedTextField(
                                value = signatureDraft,
                                onValueChange = { updated ->
                                    signatureDraft = updated
                                    viewModel.setSignatureText(updated)
                                },
                                label = { Text("Signature Text") },
                                placeholder = { Text("Sent via BEAM") },
                                singleLine = true,
                                colors = beamFieldColors(),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("customizer_signature_input")
                            )

                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                signaturePresets.forEach { preset ->
                                    val selected = signatureDraft.trim() == preset
                                    FilterChip(
                                        selected = selected,
                                        onClick = {
                                            signatureDraft = preset
                                            viewModel.setSignatureText(preset)
                                            if (!cfg.signatureEnabled) {
                                                viewModel.setSignatureEnabled(true)
                                            }
                                        },
                                        shape = chipShape,
                                        label = {
                                            Text(preset, style = MaterialTheme.typography.labelSmall)
                                        },
                                        colors = FilterChipDefaults.filterChipColors(
                                            containerColor = elevated,
                                            labelColor = onSurf,
                                            selectedContainerColor = accentContainer,
                                            selectedLabelColor = accentPrimary
                                        ),
                                        border = FilterChipDefaults.filterChipBorder(
                                            enabled = true,
                                            selected = selected,
                                            borderColor = outline,
                                            selectedBorderColor = accentPrimary
                                        )
                                    )
                                }
                            }
                        }
                    }

                    // Tone Style Selector
                    item {
                        val cfg = uiState.customization
                        BridgeSectionCard(
                            title = "TONE STYLE & ACOUSTIC FX",
                            icon = Icons.Filled.GraphicEq,
                            accent = TealSignal,
                            statusText = "${cfg.toneStyle.label} • ${cfg.toneStyle.description}",
                            isOnline = cfg.toneStyle != BeamToneStyle.SILENT
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                BeamToneStyle.entries.forEach { tone ->
                                    val selected = cfg.toneStyle == tone
                                    Surface(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(chipShape)
                                            .clickable { viewModel.setToneStyle(tone) }
                                            .testTag("customizer_tone_${tone.name.lowercase()}"),
                                        shape = chipShape,
                                        color = if (selected) accentContainer else surf,
                                        border = BorderStroke(
                                            1.dp,
                                            if (selected) accentPrimary else outline
                                        )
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
                                                    text = tone.label,
                                                    style = MaterialTheme.typography.titleSmall,
                                                    color = if (selected) accentPrimary else onSurf,
                                                    fontWeight = FontWeight.Bold
                                                )
                                                Text(
                                                    text = tone.description,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = muted
                                                )
                                            }
                                            if (selected) {
                                                Icon(
                                                    Icons.Filled.CheckCircle,
                                                    contentDescription = "Selected tone",
                                                    tint = accentPrimary,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(
                                    onClick = { viewModel.testSound("send") },
                                    modifier = Modifier.weight(1f),
                                    shape = chipShape,
                                    border = BorderStroke(1.dp, accentPrimary.copy(alpha = 0.6f))
                                ) {
                                    Text("SEND", color = accentPrimary, style = MaterialTheme.typography.labelSmall)
                                }
                                OutlinedButton(
                                    onClick = { viewModel.testSound("receive") },
                                    modifier = Modifier.weight(1f),
                                    shape = chipShape,
                                    border = BorderStroke(1.dp, TealSignal.copy(alpha = 0.6f))
                                ) {
                                    Text("NOTIFY", color = TealSignal, style = MaterialTheme.typography.labelSmall)
                                }
                                OutlinedButton(
                                    onClick = { viewModel.testSound("error") },
                                    modifier = Modifier.weight(1f),
                                    shape = chipShape,
                                    border = BorderStroke(1.dp, WarningAmber.copy(alpha = 0.6f))
                                ) {
                                    Text("FAULT", color = WarningAmber, style = MaterialTheme.typography.labelSmall)
                                }
                            }
                        }
                    }

                    // Notification Style Selector
                    item {
                        val cfg = uiState.customization
                        BridgeSectionCard(
                            title = "NOTIFICATION STYLE",
                            icon = Icons.Filled.NotificationsActive,
                            accent = accentPrimary,
                            statusText = "${cfg.notificationStyle.label} mode",
                            isOnline = uiState.permissionStatus.notificationsGranted
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                BeamNotificationStyle.entries.forEach { style ->
                                    val selected = cfg.notificationStyle == style
                                    Surface(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(chipShape)
                                            .clickable { viewModel.setNotificationStyle(style) }
                                            .testTag("customizer_notif_${style.name.lowercase()}"),
                                        shape = chipShape,
                                        color = if (selected) accentContainer else surf,
                                        border = BorderStroke(
                                            1.dp,
                                            if (selected) accentPrimary else outline
                                        )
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
                                                    text = style.label,
                                                    style = MaterialTheme.typography.titleSmall,
                                                    color = if (selected) accentPrimary else onSurf,
                                                    fontWeight = FontWeight.Bold
                                                )
                                                Text(
                                                    text = style.description,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = muted
                                                )
                                            }
                                            if (selected) {
                                                Icon(
                                                    Icons.Filled.CheckCircle,
                                                    contentDescription = "Selected notification style",
                                                    tint = accentPrimary,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            CyberSurfaceCard(
                                modifier = Modifier.fillMaxWidth(),
                                containerColor = surf,
                                borderColor = outline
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
                                            text = "Inline Quick Reply",
                                            style = MaterialTheme.typography.titleSmall,
                                            color = onSurf
                                        )
                                        Text(
                                            text = "Reply directly from incoming notification banners without opening BEAM",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = muted
                                        )
                                    }
                                    Switch(
                                        checked = cfg.notificationQuickReplyEnabled,
                                        onCheckedChange = viewModel::setNotificationQuickReplyEnabled,
                                        modifier = Modifier.testTag("customizer_quick_reply_switch"),
                                        colors = SwitchDefaults.colors(
                                            checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
                                            checkedTrackColor = accentPrimary
                                        )
                                    )
                                }
                            }

                            NotificationAlertAudioCard(
                                customization = cfg,
                                isImportingTone = uiState.isImportingTone,
                                hasSknDetected = uiState.discoveredAudioApps.any { it.isSknMatch },
                                onPickFromStorage = {
                                    runCatching {
                                        storageAudioToneLauncher.launch(arrayOf("audio/*"))
                                    }.onFailure {
                                        viewModel.postStatusBanner("No document picker available for audio files")
                                    }
                                },
                                onPickSystemTone = {
                                    val pickerIntent = Intent(RingtoneManager.ACTION_RINGTONE_PICKER).apply {
                                        putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE, RingtoneManager.TYPE_NOTIFICATION)
                                        putExtra(RingtoneManager.EXTRA_RINGTONE_TITLE, "Select BEAM Notification Tone")
                                        putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT, true)
                                        putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_DEFAULT, true)
                                        cfg.notificationRingtoneUri?.let { existing ->
                                            putExtra(RingtoneManager.EXTRA_RINGTONE_EXISTING_URI, Uri.parse(existing))
                                        }
                                    }
                                    runCatching {
                                        ringtonePickerLauncher.launch(pickerIntent)
                                    }.onFailure {
                                        viewModel.postStatusBanner("System ringtone picker unavailable on this device")
                                    }
                                },
                                onOpenSknBridge = {
                                    viewModel.refreshAudioPickerApps()
                                    showSknBridgeDialog = true
                                },
                                onPreviewTone = viewModel::previewActiveCustomTone,
                                onResetToSynth = {
                                    viewModel.setNotificationRingtone(null, "BEAM Synth Chimes")
                                }
                            )

                            CyberSurfaceCard(
                                modifier = Modifier.fillMaxWidth(),
                                containerColor = surf,
                                borderColor = outline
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
                                            text = "Haptic Pulse Vibration",
                                            style = MaterialTheme.typography.titleSmall,
                                            color = onSurf
                                        )
                                        Text(
                                            text = "Trigger tactile vibration pattern on incoming banners",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = muted
                                        )
                                    }
                                    Switch(
                                        checked = cfg.notificationVibrate,
                                        onCheckedChange = viewModel::setNotificationVibrate,
                                        modifier = Modifier.testTag("customizer_vibrate_switch"),
                                        colors = SwitchDefaults.colors(
                                            checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
                                            checkedTrackColor = accentPrimary
                                        )
                                    )
                                }
                            }

                            Button(
                                onClick = viewModel::triggerTestNotification,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("customizer_test_notification_button"),
                                shape = chipShape,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = accentPrimary,
                                    contentColor = MaterialTheme.colorScheme.onPrimary
                                )
                            ) {
                                Icon(Icons.Filled.NotificationsActive, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("FIRE TEST NOTIFICATION")
                            }
                        }
                    }
                } else {
                    // 1. Default Messaging Service & Carrier RCS Diagnostics
                    item {
                        val diag = uiState.carrierDiagnostics
                        val perm = uiState.permissionStatus
                        BridgeSectionCard(
                            title = "SMS / MMS / RCS ENGINE",
                            icon = Icons.Filled.Sms,
                            accent = accentPrimary,
                            statusText = if (perm.isDefaultSmsApp) "DEFAULT SMS HANDLER ACTIVE" else "DEFAULT ROLE STANDBY",
                            isOnline = perm.isDefaultSmsApp
                        ) {
                            TelemetryRow("Telephony Radio", if (diag.hasTelephony) "ONLINE" else "UNAVAILABLE", diag.hasTelephony)
                            TelemetryRow("Carrier Network", diag.carrierName, diag.hasTelephony)
                            TelemetryRow("Default SMS Role", if (diag.isDefaultSmsApp) "BEAM (ACTIVE)" else (diag.defaultSmsPackage ?: "Not set"), diag.isDefaultSmsApp)
                            TelemetryRow("Carrier RCS Flag", if (diag.rcsCarrierSupported) "SUPPORTED" else "SMS/MMS FALLBACK", diag.rcsCarrierSupported)
                            TelemetryRow("SMS Permissions", if (perm.allCoreSmsGranted) "GRANTED" else "ACTION REQUIRED", perm.allCoreSmsGranted)
                            TelemetryRow("Contacts Directory", if (perm.readContactsGranted) "SYNCED" else "LOCAL CACHE", perm.readContactsGranted)
                            TelemetryRow("Notifications", if (perm.notificationsGranted) "GRANTED" else "ACTION REQUIRED", perm.notificationsGranted)

                            Spacer(Modifier.height(4.dp))

                            Button(
                                onClick = { defaultSmsLauncher.launch(viewModel.buildDefaultSmsIntent()) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("nexus_set_default_sms_button"),
                                shape = chipShape,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = accentPrimary,
                                    contentColor = VoidBlack
                                )
                            ) {
                                Text(
                                    if (perm.isDefaultSmsApp) {
                                        "BEAM IS DEFAULT MESSAGING APP"
                                    } else {
                                        "SET BEAM AS DEFAULT MESSAGING APP"
                                    }
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(
                                    onClick = { permLauncher.launch(PermissionHelper.requiredSmsPermissions) },
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("nexus_grant_permissions_button"),
                                    shape = chipShape,
                                    border = BorderStroke(1.dp, accentPrimary.copy(alpha = 0.6f))
                                ) {
                                    Text("PERMISSIONS", color = PureWhite, style = MaterialTheme.typography.labelMedium)
                                }
                                OutlinedButton(
                                    onClick = viewModel::syncDeviceSms,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("nexus_sync_sms_button"),
                                    shape = chipShape,
                                    border = BorderStroke(1.dp, TealSignal.copy(alpha = 0.6f))
                                ) {
                                    Icon(Icons.Filled.Sync, contentDescription = null, tint = TealSignal, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.size(6.dp))
                                    Text("IMPORT SMS", color = TealSignal, style = MaterialTheme.typography.labelMedium)
                                }
                            }

                            CyberSurfaceCard(
                                modifier = Modifier.fillMaxWidth(),
                                containerColor = ObsidianSurface,
                                borderColor = SteelHairline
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
                                            text = "Optional Google Messages Handoff",
                                            style = MaterialTheme.typography.titleSmall,
                                            color = PureWhite
                                        )
                                        Text(
                                            text = "Off (default): stays inside BEAM using carrier SMS/MMS. On: opens Google Messages when sending RCS.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = CoolGrey
                                        )
                                    }
                                    Switch(
                                        checked = uiState.routeRcsViaGoogleMessages,
                                        onCheckedChange = viewModel::setRouteRcsViaGoogleMessages,
                                        colors = SwitchDefaults.colors(
                                            checkedThumbColor = VoidBlack,
                                            checkedTrackColor = accentPrimary
                                        )
                                    )
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(
                                    onClick = viewModel::openGoogleMessages,
                                    modifier = Modifier.weight(1f),
                                    shape = chipShape,
                                    border = BorderStroke(1.dp, SteelHairline)
                                ) {
                                    Icon(Icons.Filled.Bolt, contentDescription = null, tint = accentSoft, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.size(4.dp))
                                    Text("GOOGLE MSGS", color = PureWhite, style = MaterialTheme.typography.labelSmall)
                                }
                                OutlinedButton(
                                    onClick = viewModel::openDefaultAppsSettings,
                                    modifier = Modifier.weight(1f),
                                    shape = chipShape,
                                    border = BorderStroke(1.dp, SteelHairline)
                                ) {
                                    Icon(Icons.Filled.Settings, contentDescription = null, tint = TitaniumWhite, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.size(4.dp))
                                    Text("DEFAULT APPS", color = PureWhite, style = MaterialTheme.typography.labelSmall)
                                }
                            }
                        }
                    }

                    // 2. Email Bridge (SMTP + IMAP)
                    item {
                        BridgeSectionCard(
                            title = "EMAIL BRIDGE (SMTP + IMAP)",
                            icon = Icons.Filled.Mail,
                            accent = ProtocolEmailColor,
                            statusText = emailCfg?.lastStatusText ?: "Not configured",
                            isOnline = emailCfg?.isEnabled == true
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                EmailPreset.entries.forEach { option ->
                                    FilterChip(
                                        selected = emailPreset == option,
                                        onClick = {
                                            emailPreset = option
                                            if (option != EmailPreset.CUSTOM) {
                                                smtpHost = option.smtpHost
                                                smtpPort = option.smtpPort.toString()
                                                smtpImplicitTls = option.smtpImplicitTls
                                                imapHost = option.imapHost
                                                imapPort = option.imapPort.toString()
                                            }
                                        },
                                        label = { Text(option.label, style = MaterialTheme.typography.labelSmall) },
                                        shape = chipShape,
                                        colors = FilterChipDefaults.filterChipColors(
                                            containerColor = SlateSurface,
                                            selectedContainerColor = accentContainer,
                                            selectedLabelColor = accentPrimary
                                        )
                                    )
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedTextField(
                                    value = emailDisplayName,
                                    onValueChange = { emailDisplayName = it },
                                    label = { Text("Sender Name") },
                                    singleLine = true,
                                    colors = beamFieldColors(),
                                    modifier = Modifier.weight(1f)
                                )
                                OutlinedTextField(
                                    value = emailAddress,
                                    onValueChange = { emailAddress = it },
                                    label = { Text("Email Address") },
                                    singleLine = true,
                                    colors = beamFieldColors(),
                                    modifier = Modifier
                                        .weight(1.5f)
                                        .testTag("nexus_email_address_input")
                                )
                            }

                            OutlinedTextField(
                                value = emailPassword,
                                onValueChange = { emailPassword = it },
                                label = { Text("App Password / SMTP Password") },
                                visualTransformation = PasswordVisualTransformation(),
                                singleLine = true,
                                colors = beamFieldColors(),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("nexus_email_password_input")
                            )

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedTextField(
                                    value = smtpHost,
                                    onValueChange = { smtpHost = it },
                                    label = { Text("SMTP Host") },
                                    singleLine = true,
                                    colors = beamFieldColors(),
                                    modifier = Modifier.weight(1.6f)
                                )
                                OutlinedTextField(
                                    value = smtpPort,
                                    onValueChange = { smtpPort = it.filter(Char::isDigit) },
                                    label = { Text("Port") },
                                    singleLine = true,
                                    colors = beamFieldColors(),
                                    modifier = Modifier.weight(0.8f)
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedTextField(
                                    value = imapHost,
                                    onValueChange = { imapHost = it },
                                    label = { Text("IMAP Host") },
                                    singleLine = true,
                                    colors = beamFieldColors(),
                                    modifier = Modifier.weight(1.6f)
                                )
                                OutlinedTextField(
                                    value = imapPort,
                                    onValueChange = { imapPort = it.filter(Char::isDigit) },
                                    label = { Text("Port") },
                                    singleLine = true,
                                    colors = beamFieldColors(),
                                    modifier = Modifier.weight(0.8f)
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "Use Implicit TLS on SMTP (Port 465)",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TitaniumWhite
                                )
                                Switch(
                                    checked = smtpImplicitTls,
                                    onCheckedChange = { smtpImplicitTls = it },
                                    colors = SwitchDefaults.colors(
                                        checkedThumbColor = VoidBlack,
                                        checkedTrackColor = accentPrimary
                                    )
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Button(
                                    onClick = {
                                        viewModel.saveAndVerifyEmail(
                                            EmailBridgeConfig(
                                                emailAddress = emailAddress.trim(),
                                                password = emailPassword,
                                                smtpHost = smtpHost.trim(),
                                                smtpPort = smtpPort.toIntOrNull() ?: 587,
                                                smtpUseImplicitTls = smtpImplicitTls,
                                                imapHost = imapHost.trim(),
                                                imapPort = imapPort.toIntOrNull() ?: 993,
                                                displayName = emailDisplayName.trim().ifBlank { "BEAM" }
                                            )
                                        )
                                    },
                                    enabled = !uiState.isVerifyingEmail,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("verify_email_button"),
                                    shape = chipShape,
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = accentPrimary,
                                        contentColor = VoidBlack
                                    )
                                ) {
                                    if (uiState.isVerifyingEmail) {
                                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = VoidBlack)
                                    } else {
                                        Text("VERIFY & LINK")
                                    }
                                }
                                if (emailCfg?.isEnabled == true) {
                                    OutlinedButton(
                                        onClick = viewModel::syncEmailInbox,
                                        shape = chipShape,
                                        border = BorderStroke(1.dp, accentSoft.copy(alpha = 0.6f))
                                    ) {
                                        Icon(Icons.Filled.Sync, contentDescription = null, tint = accentSoft, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.size(4.dp))
                                        Text("SYNC", color = accentSoft)
                                    }
                                    OutlinedButton(
                                        onClick = { viewModel.disconnect(ChannelType.EMAIL) },
                                        shape = chipShape,
                                        border = BorderStroke(1.dp, ErrorCrimson.copy(alpha = 0.55f))
                                    ) {
                                        Text("OFF", color = ErrorCrimson)
                                    }
                                }
                            }
                        }
                    }

                    // 3. Discord Bridge (Stubbed)
                    item {
                        BridgeSectionCard(
                            title = "DISCORD BRIDGE",
                            icon = Icons.Filled.Hub,
                            accent = ProtocolDiscordColor,
                            statusText = "Feature not implemented yet",
                            isOnline = false
                        ) {
                            CyberSurfaceCard(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("discord_not_implemented_card"),
                                containerColor = surf,
                                borderColor = outline
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Info,
                                        contentDescription = null,
                                        tint = ProtocolDiscordColor,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Text(
                                            text = "Feature not implemented yet",
                                            style = MaterialTheme.typography.titleSmall,
                                            color = onSurf,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = "Direct Discord sign-in and messaging integration is currently unavailable in BEAM.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = muted
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // 4. Facebook Messenger Bridge (Stubbed)
                    item {
                        BridgeSectionCard(
                            title = "FACEBOOK MESSENGER BRIDGE",
                            icon = Icons.AutoMirrored.Filled.Message,
                            accent = ProtocolMessengerColor,
                            statusText = "Feature not implemented yet",
                            isOnline = false
                        ) {
                            CyberSurfaceCard(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("messenger_not_implemented_card"),
                                containerColor = surf,
                                borderColor = outline
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Info,
                                        contentDescription = null,
                                        tint = ProtocolMessengerColor,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Text(
                                            text = "Feature not implemented yet",
                                            style = MaterialTheme.typography.titleSmall,
                                            color = onSurf,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = "Direct Facebook Messenger sign-in and messaging integration is currently unavailable in BEAM.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = muted
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // 5. Quick Link to Acoustic & Customizer
                    item {
                        BridgeSectionCard(
                            title = "ACOUSTIC & UI QUICK CONTROLS",
                            icon = Icons.Filled.GraphicEq,
                            accent = TealSignal,
                            statusText = "${uiState.customization.toneStyle.label} • ${uiState.customization.accentPreset.label}",
                            isOnline = uiState.soundEffectsEnabled
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "Play Send, Receive & Fault Chimes",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = TitaniumWhite
                                )
                                Switch(
                                    checked = uiState.soundEffectsEnabled,
                                    onCheckedChange = viewModel::setSoundEffectsEnabled,
                                    colors = SwitchDefaults.colors(
                                        checkedThumbColor = VoidBlack,
                                        checkedTrackColor = accentPrimary
                                    )
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(
                                    onClick = { viewModel.testSound("send") },
                                    modifier = Modifier.weight(1f),
                                    shape = chipShape,
                                    border = BorderStroke(1.dp, accentPrimary.copy(alpha = 0.6f))
                                ) {
                                    Text("SEND", color = accentPrimary, style = MaterialTheme.typography.labelSmall)
                                }
                                OutlinedButton(
                                    onClick = { viewModel.testSound("receive") },
                                    modifier = Modifier.weight(1f),
                                    shape = chipShape,
                                    border = BorderStroke(1.dp, TealSignal.copy(alpha = 0.6f))
                                ) {
                                    Text("RECEIVE", color = TealSignal, style = MaterialTheme.typography.labelSmall)
                                }
                                OutlinedButton(
                                    onClick = { activeSection = "CUSTOMIZER" },
                                    modifier = Modifier.weight(1.2f),
                                    shape = chipShape,
                                    border = BorderStroke(1.dp, accentSoft.copy(alpha = 0.6f))
                                ) {
                                    Text("CUSTOMIZE", color = accentSoft, style = MaterialTheme.typography.labelSmall)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showSknBridgeDialog) {
        SknToneBridgeDialog(
            savedSknPackage = uiState.customization.sknPackageName,
            discoveredApps = uiState.discoveredAudioApps,
            onDismiss = { showSknBridgeDialog = false },
            onRefreshApps = { viewModel.refreshAudioPickerApps() },
            onLaunchDirectAppPicker = { app ->
                runCatching {
                    externalAudioAppLauncher.launch(CustomToneHelper.buildDirectAppPickerIntent(app))
                }.onFailure {
                    viewModel.postStatusBanner("Could not open audio picker in ${app.label}")
                }
            },
            onLaunchAudioChooser = {
                runCatching {
                    externalAudioAppLauncher.launch(CustomToneHelper.buildAudioAppChooserIntent())
                }.onFailure {
                    viewModel.postStatusBanner("No audio picker app available on this device")
                }
            },
            onSaveSknPackage = { pkg ->
                viewModel.setSknPackageName(pkg)
            },
            onLaunchSavedSknApp = { pkg ->
                val cleanPkg = pkg.trim()
                if (cleanPkg.isNotEmpty()) {
                    viewModel.setSknPackageName(cleanPkg)
                    val directPicker = CustomToneHelper.buildPackageAudioPickerIntent(cleanPkg)
                    val launchedPicker = runCatching {
                        externalAudioAppLauncher.launch(directPicker)
                        true
                    }.getOrDefault(false)
                    if (!launchedPicker) {
                        val launchIntent = viewModel.buildSknLaunchIntent(cleanPkg)
                        if (launchIntent != null) {
                            runCatching {
                                context.startActivity(launchIntent)
                                showSknBridgeDialog = false
                                viewModel.postStatusBanner("Opened SKN — tap Share on any audio clip and choose \"Set as BEAM Tone\"")
                            }.onFailure {
                                viewModel.postStatusBanner("Could not open package $cleanPkg")
                            }
                        } else {
                            viewModel.postStatusBanner("App \"$cleanPkg\" not found or hidden. Open SKN and Share any sound to \"Set as BEAM Tone\".")
                        }
                    }
                }
            },
            onCopyDirectIntentSpec = {
                viewModel.copySknIntegrationSpec()
            }
        )
    }
}

@Composable
private fun LiveCustomizerPreviewCard(custom: BeamCustomizationConfig) {
    val accent = MaterialTheme.colorScheme.primary
    val deepContainer = MaterialTheme.colorScheme.primaryContainer
    val surf = MaterialTheme.colorScheme.surface
    val cardColor = MaterialTheme.colorScheme.surfaceVariant
    val outline = MaterialTheme.colorScheme.outline
    val onSurf = MaterialTheme.colorScheme.onSurface
    val bubbleShape = custom.shapeStyle.cardShape(10.dp)
    val bubblePaddingV = when (custom.uiDensity) {
        BeamUiDensity.COMPACT -> 6.dp
        BeamUiDensity.STANDARD -> 9.dp
        BeamUiDensity.SPACIOUS -> 13.dp
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(custom.shapeStyle.cardShape(8.dp))
            .background(surf)
            .border(BorderStroke(1.dp, outline), custom.shapeStyle.cardShape(8.dp))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Incoming sample bubble
        Column(
            modifier = Modifier
                .clip(bubbleShape)
                .background(cardColor)
                .border(BorderStroke(1.dp, outline), bubbleShape)
                .padding(horizontal = 12.dp, vertical = bubblePaddingV),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = "NODE ALPHA",
                style = MaterialTheme.typography.labelSmall,
                color = accent,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "Telemetry nominal. ${custom.colorTheme.label} synchronized.",
                style = MaterialTheme.typography.bodySmall,
                color = onSurf
            )
            ProtocolBadge(channelType = ChannelType.SMS, compact = true)
        }

        // Outgoing sample bubble
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End
        ) {
            Column(
                modifier = Modifier
                    .clip(bubbleShape)
                    .background(deepContainer)
                    .border(BorderStroke(1.dp, accent.copy(alpha = 0.7f)), bubbleShape)
                    .padding(horizontal = 12.dp, vertical = bubblePaddingV),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = custom.applySignature("Copy that 🚀 — transmitting on ${custom.toneStyle.label}."),
                    style = MaterialTheme.typography.bodySmall,
                    color = onSurf
                )
                Text(
                    text = "TRANSMITTED • ${custom.notificationStyle.label}",
                    style = MaterialTheme.typography.labelSmall,
                    color = accent
                )
            }
        }
    }
}

@Composable
private fun BridgeSectionCard(
    title: String,
    icon: ImageVector,
    accent: Color,
    statusText: String,
    isOnline: Boolean,
    content: @Composable () -> Unit
) {
    val cardColor = MaterialTheme.colorScheme.surfaceVariant
    val outline = MaterialTheme.colorScheme.outline
    val onSurf = MaterialTheme.colorScheme.onSurface
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val onlineAccent = MaterialTheme.colorScheme.secondary

    CyberSurfaceCard(
        modifier = Modifier.fillMaxWidth(),
        containerColor = cardColor,
        borderColor = if (isOnline) accent.copy(alpha = 0.65f) else outline,
        bracketColor = accent
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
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
                    Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(20.dp))
                    Column {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.titleSmall,
                            color = onSurf,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = statusText,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (isOnline) onlineAccent else muted
                        )
                    }
                }
                if (isOnline) {
                    Icon(
                        Icons.Filled.CheckCircle,
                        contentDescription = "Connected",
                        tint = onlineAccent,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
            content()
        }
    }
}

@Composable
private fun TelemetryRow(label: String, value: String, healthy: Boolean) {
    val custom = LocalBeamCustomization.current
    val accentPrimary = MaterialTheme.colorScheme.primary
    val accentSoft = MaterialTheme.colorScheme.onPrimaryContainer
    val accentContainer = MaterialTheme.colorScheme.primaryContainer
    val elevated = MaterialTheme.colorScheme.surfaceContainerHigh
    val outline = MaterialTheme.colorScheme.outline
    val onSurf = MaterialTheme.colorScheme.onSurface
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(text = label, style = MaterialTheme.typography.bodySmall, color = muted)
        Surface(
            shape = custom.shapeStyle.chipShape(4.dp),
            color = if (healthy) accentContainer else elevated,
            border = BorderStroke(1.dp, if (healthy) accentPrimary.copy(alpha = 0.5f) else outline)
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.labelSmall,
                color = if (healthy) accentSoft else onSurf,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
            )
        }
    }
}
