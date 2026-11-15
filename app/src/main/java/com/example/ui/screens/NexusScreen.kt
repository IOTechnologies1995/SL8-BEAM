package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Message
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Hub
import androidx.compose.material.icons.filled.Mail
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Sms
import androidx.compose.material.icons.filled.Sync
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.local.BeamJson
import com.example.data.dispatch.PermissionHelper
import com.example.model.ChannelType
import com.example.model.EmailBridgeConfig
import com.example.model.EmailPreset
import com.example.ui.components.BeamHudBackground
import com.example.ui.components.CyberSurfaceCard
import com.example.ui.components.beamFieldColors
import com.example.ui.theme.CoolGrey
import com.example.ui.theme.CyanDeepContainer
import com.example.ui.theme.CyanLaser
import com.example.ui.theme.CyanPulse
import com.example.ui.theme.ErrorCrimson
import com.example.ui.theme.GunmetalCard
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
import com.example.ui.viewmodel.NexusViewModel

@Composable
fun NexusScreen(
    viewModel: NexusViewModel,
    modifier: Modifier = Modifier
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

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

    var discordWebhook by remember(discordCfg) {
        mutableStateOf(discordCfg?.primarySecretOrUrl.orEmpty())
    }
    var discordBotToken by remember(discordCfg) {
        mutableStateOf(discordCfg?.secondarySecret.orEmpty())
    }
    var discordChannelId by remember(discordCfg) {
        mutableStateOf(discordCfg?.targetChannelId.orEmpty())
    }

    var messengerHandle by remember(messengerCfg) {
        mutableStateOf(messengerCfg?.secondarySecret.orEmpty())
    }
    var messengerPageToken by remember(messengerCfg) {
        mutableStateOf(messengerCfg?.primarySecretOrUrl.orEmpty())
    }
    var messengerPsid by remember(messengerCfg) {
        mutableStateOf(messengerCfg?.targetChannelId.orEmpty())
    }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        viewModel.refreshDiagnostics()
    }

    val defaultSmsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) {
        viewModel.refreshDiagnostics()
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
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                item {
                    CyberSurfaceCard(
                        modifier = Modifier.fillMaxWidth(),
                        containerColor = ObsidianSurface,
                        borderColor = CyanPulse.copy(alpha = 0.5f)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(
                                Icons.Filled.Shield,
                                contentDescription = null,
                                tint = CyanPulse,
                                modifier = Modifier.size(28.dp)
                            )
                            Column {
                                Text(
                                    text = "NEXUS PROTOCOL BRIDGES",
                                    style = MaterialTheme.typography.titleLarge,
                                    color = PureWhite
                                )
                                Text(
                                    text = "Default SMS Role • RCS Engine • Email SMTP/IMAP • Discord • Messenger",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = CyanLaser
                                )
                            }
                        }
                    }
                }

                // 1. Default Messaging Service & Carrier RCS Diagnostics
                item {
                    val diag = uiState.carrierDiagnostics
                    val perm = uiState.permissionStatus
                    BridgeSectionCard(
                        title = "SMS / MMS / RCS ENGINE",
                        icon = Icons.Filled.Sms,
                        accent = CyanPulse,
                        statusText = if (perm.isDefaultSmsApp) "DEFAULT SMS HANDLER ACTIVE" else "DEFAULT ROLE STANDBY",
                        isOnline = perm.isDefaultSmsApp
                    ) {
                        TelemetryRow("Telephony Radio", if (diag.hasTelephony) "ONLINE" else "UNAVAILABLE", diag.hasTelephony)
                        TelemetryRow("Carrier Network", diag.carrierName, diag.hasTelephony)
                        TelemetryRow("Default SMS Role", if (diag.isDefaultSmsApp) "BEAM (ACTIVE)" else (diag.defaultSmsPackage ?: "Not set"), diag.isDefaultSmsApp)
                        TelemetryRow("Carrier RCS Flag", if (diag.rcsCarrierSupported) "SUPPORTED" else "SMS/MMS FALLBACK", diag.rcsCarrierSupported)
                        TelemetryRow("SMS Permissions", if (perm.allCoreSmsGranted) "GRANTED" else "ACTION REQUIRED", perm.allCoreSmsGranted)
                        TelemetryRow("Notifications", if (perm.notificationsGranted) "GRANTED" else "ACTION REQUIRED", perm.notificationsGranted)

                        Spacer(Modifier.height(4.dp))

                        Button(
                            onClick = { defaultSmsLauncher.launch(viewModel.buildDefaultSmsIntent()) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("nexus_set_default_sms_button"),
                            shape = CutCornerShape(6.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = CyanPulse,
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
                                shape = CutCornerShape(6.dp),
                                border = BorderStroke(1.dp, CyanPulse.copy(alpha = 0.6f))
                            ) {
                                Text("PERMISSIONS", color = PureWhite, style = MaterialTheme.typography.labelMedium)
                            }
                            OutlinedButton(
                                onClick = viewModel::syncDeviceSms,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("nexus_sync_sms_button"),
                                shape = CutCornerShape(6.dp),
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
                                        text = "Route RCS via Google Messages",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = PureWhite
                                    )
                                    Text(
                                        text = "When enabled, RCS beams delegate rich chat handoff to Google Messages if installed",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = CoolGrey
                                    )
                                }
                                Switch(
                                    checked = uiState.routeRcsViaGoogleMessages,
                                    onCheckedChange = viewModel::setRouteRcsViaGoogleMessages,
                                    colors = SwitchDefaults.colors(
                                        checkedThumbColor = VoidBlack,
                                        checkedTrackColor = CyanPulse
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
                                shape = CutCornerShape(6.dp),
                                border = BorderStroke(1.dp, SteelHairline)
                            ) {
                                Icon(Icons.Filled.Bolt, contentDescription = null, tint = CyanLaser, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.size(4.dp))
                                Text("GOOGLE MSGS", color = PureWhite, style = MaterialTheme.typography.labelSmall)
                            }
                            OutlinedButton(
                                onClick = viewModel::openDefaultAppsSettings,
                                modifier = Modifier.weight(1f),
                                shape = CutCornerShape(6.dp),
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
                                    shape = CutCornerShape(4.dp),
                                    colors = FilterChipDefaults.filterChipColors(
                                        containerColor = SlateSurface,
                                        selectedContainerColor = CyanDeepContainer,
                                        selectedLabelColor = CyanPulse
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
                                    checkedTrackColor = CyanPulse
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
                                shape = CutCornerShape(6.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = CyanPulse,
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
                                    shape = CutCornerShape(6.dp),
                                    border = BorderStroke(1.dp, CyanLaser.copy(alpha = 0.6f))
                                ) {
                                    Icon(Icons.Filled.Sync, contentDescription = null, tint = CyanLaser, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.size(4.dp))
                                    Text("SYNC", color = CyanLaser)
                                }
                                OutlinedButton(
                                    onClick = { viewModel.disconnect(ChannelType.EMAIL) },
                                    shape = CutCornerShape(6.dp),
                                    border = BorderStroke(1.dp, ErrorCrimson.copy(alpha = 0.55f))
                                ) {
                                    Text("OFF", color = ErrorCrimson)
                                }
                            }
                        }
                    }
                }

                // 3. Discord Bridge
                item {
                    BridgeSectionCard(
                        title = "DISCORD BRIDGE",
                        icon = Icons.Filled.Hub,
                        accent = ProtocolDiscordColor,
                        statusText = discordCfg?.lastStatusText ?: "Not configured",
                        isOnline = discordCfg?.isEnabled == true
                    ) {
                        OutlinedTextField(
                            value = discordWebhook,
                            onValueChange = { discordWebhook = it },
                            label = { Text("Discord Webhook URL") },
                            placeholder = { Text("https://discord.com/api/webhooks/...") },
                            singleLine = true,
                            colors = beamFieldColors(),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("nexus_discord_webhook_input")
                        )
                        OutlinedTextField(
                            value = discordBotToken,
                            onValueChange = { discordBotToken = it },
                            label = { Text("Discord Bot Token (Optional, for history sync)") },
                            visualTransformation = PasswordVisualTransformation(),
                            singleLine = true,
                            colors = beamFieldColors(),
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = discordChannelId,
                            onValueChange = { discordChannelId = it },
                            label = { Text("Default Channel ID (Optional)") },
                            singleLine = true,
                            colors = beamFieldColors(),
                            modifier = Modifier.fillMaxWidth()
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = {
                                    viewModel.saveAndVerifyDiscord(discordWebhook, discordBotToken, discordChannelId)
                                },
                                enabled = !uiState.isVerifyingDiscord,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("verify_discord_button"),
                                shape = CutCornerShape(6.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = CyanPulse,
                                    contentColor = VoidBlack
                                )
                            ) {
                                if (uiState.isVerifyingDiscord) {
                                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = VoidBlack)
                                } else {
                                    Text("VERIFY & LINK DISCORD")
                                }
                            }
                            if (discordCfg?.isEnabled == true) {
                                OutlinedButton(
                                    onClick = { viewModel.disconnect(ChannelType.DISCORD) },
                                    shape = CutCornerShape(6.dp),
                                    border = BorderStroke(1.dp, ErrorCrimson.copy(alpha = 0.55f))
                                ) {
                                    Text("OFF", color = ErrorCrimson)
                                }
                            }
                        }
                    }
                }

                // 4. Facebook Messenger Bridge
                item {
                    BridgeSectionCard(
                        title = "FACEBOOK MESSENGER BRIDGE",
                        icon = Icons.AutoMirrored.Filled.Message,
                        accent = ProtocolMessengerColor,
                        statusText = messengerCfg?.lastStatusText ?: "Not configured",
                        isOnline = messengerCfg?.isEnabled == true
                    ) {
                        OutlinedTextField(
                            value = messengerHandle,
                            onValueChange = { messengerHandle = it },
                            label = { Text("Default m.me Username (Instant Deep Link)") },
                            placeholder = { Text("e.g., your.page.or.handle") },
                            singleLine = true,
                            colors = beamFieldColors(),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("nexus_messenger_handle_input")
                        )
                        OutlinedTextField(
                            value = messengerPageToken,
                            onValueChange = { messengerPageToken = it },
                            label = { Text("Meta Page Access Token (Graph API)") },
                            visualTransformation = PasswordVisualTransformation(),
                            singleLine = true,
                            colors = beamFieldColors(),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("nexus_messenger_token_input")
                        )
                        OutlinedTextField(
                            value = messengerPsid,
                            onValueChange = { messengerPsid = it },
                            label = { Text("Default Recipient PSID (Optional)") },
                            singleLine = true,
                            colors = beamFieldColors(),
                            modifier = Modifier.fillMaxWidth()
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = {
                                    viewModel.saveAndVerifyMessenger(messengerPageToken, messengerPsid, messengerHandle)
                                },
                                enabled = !uiState.isVerifyingMessenger,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("verify_messenger_button"),
                                shape = CutCornerShape(6.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = CyanPulse,
                                    contentColor = VoidBlack
                                )
                            ) {
                                if (uiState.isVerifyingMessenger) {
                                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = VoidBlack)
                                } else {
                                    Text("LINK MESSENGER")
                                }
                            }
                            if (messengerCfg?.isEnabled == true) {
                                if (messengerCfg.primarySecretOrUrl.isNotBlank()) {
                                    OutlinedButton(
                                        onClick = viewModel::syncMessengerInbox,
                                        shape = CutCornerShape(6.dp),
                                        border = BorderStroke(1.dp, CyanLaser.copy(alpha = 0.6f))
                                    ) {
                                        Text("SYNC", color = CyanLaser)
                                    }
                                }
                                OutlinedButton(
                                    onClick = { viewModel.disconnect(ChannelType.MESSENGER) },
                                    shape = CutCornerShape(6.dp),
                                    border = BorderStroke(1.dp, ErrorCrimson.copy(alpha = 0.55f))
                                ) {
                                    Text("OFF", color = ErrorCrimson)
                                }
                            }
                        }
                    }
                }

                // 5. Acoustic Signal FX
                item {
                    BridgeSectionCard(
                        title = "ACOUSTIC SIGNAL FX",
                        icon = Icons.Filled.GraphicEq,
                        accent = TealSignal,
                        statusText = if (uiState.soundEffectsEnabled) "Synthesized chimes active" else "Muted",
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
                                    checkedTrackColor = CyanPulse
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
                                shape = CutCornerShape(6.dp),
                                border = BorderStroke(1.dp, CyanPulse.copy(alpha = 0.6f))
                            ) {
                                Text("SEND", color = CyanPulse, style = MaterialTheme.typography.labelSmall)
                            }
                            OutlinedButton(
                                onClick = { viewModel.testSound("receive") },
                                modifier = Modifier.weight(1f),
                                shape = CutCornerShape(6.dp),
                                border = BorderStroke(1.dp, TealSignal.copy(alpha = 0.6f))
                            ) {
                                Text("RECEIVE", color = TealSignal, style = MaterialTheme.typography.labelSmall)
                            }
                            OutlinedButton(
                                onClick = { viewModel.testSound("error") },
                                modifier = Modifier.weight(1f),
                                shape = CutCornerShape(6.dp),
                                border = BorderStroke(1.dp, WarningAmber.copy(alpha = 0.6f))
                            ) {
                                Text("FAULT", color = WarningAmber, style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                }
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
    CyberSurfaceCard(
        modifier = Modifier.fillMaxWidth(),
        containerColor = GunmetalCard,
        borderColor = if (isOnline) accent.copy(alpha = 0.65f) else SteelHairline,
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
                            color = PureWhite,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = statusText,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (isOnline) TealSignal else CoolGrey
                        )
                    }
                }
                if (isOnline) {
                    Icon(
                        Icons.Filled.CheckCircle,
                        contentDescription = "Connected",
                        tint = TealSignal,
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
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(text = label, style = MaterialTheme.typography.bodySmall, color = CoolGrey)
        Surface(
            shape = CutCornerShape(4.dp),
            color = if (healthy) CyanDeepContainer else SlateSurface,
            border = BorderStroke(1.dp, if (healthy) CyanPulse.copy(alpha = 0.5f) else SteelHairline)
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.labelSmall,
                color = if (healthy) CyanLaser else TitaniumWhite,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
            )
        }
    }
}
