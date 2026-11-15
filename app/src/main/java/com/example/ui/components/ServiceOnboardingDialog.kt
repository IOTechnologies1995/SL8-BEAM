package com.example.ui.components

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Message
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Hub
import androidx.compose.material.icons.filled.Mail
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.Sms
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import com.example.data.dispatch.BeamPermissionStatus
import com.example.data.dispatch.PermissionHelper
import com.example.model.EmailBridgeConfig
import com.example.model.EmailPreset
import com.example.ui.theme.CoolGrey
import com.example.ui.theme.CyanDeepContainer
import com.example.ui.theme.CyanPulse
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

@Composable
fun ServiceOnboardingDialog(
    permissionStatus: BeamPermissionStatus,
    emailLinked: Boolean,
    discordLinked: Boolean,
    messengerLinked: Boolean,
    feedbackMessage: String?,
    onBuildDefaultSmsIntent: () -> Intent,
    onRefreshPermissions: () -> Unit,
    onQuickLinkEmail: (EmailBridgeConfig) -> Unit,
    onQuickLinkDiscord: (String) -> Unit,
    onQuickLinkMessenger: (String) -> Unit,
    onOpenFullNexus: () -> Unit,
    onDismiss: () -> Unit
) {
    var step by remember { mutableIntStateOf(0) }
    var preset by remember { mutableStateOf(EmailPreset.GMAIL) }
    var emailInput by remember { mutableStateOf("") }
    var emailPassInput by remember { mutableStateOf("") }
    var smtpHostInput by remember { mutableStateOf(EmailPreset.GMAIL.smtpHost) }
    var imapHostInput by remember { mutableStateOf(EmailPreset.GMAIL.imapHost) }
    var webhookInput by remember { mutableStateOf("") }
    var messengerHandleInput by remember { mutableStateOf("") }

    val defaultSmsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) {
        onRefreshPermissions()
    }

    val permLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) {
        onRefreshPermissions()
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = GunmetalCard,
        shape = CutCornerShape(topStart = 14.dp, bottomEnd = 14.dp),
        titleContentColor = PureWhite,
        textContentColor = TitaniumWhite,
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Filled.Bolt, contentDescription = null, tint = CyanPulse)
                    Text(
                        text = "BEAM LINK PROTOCOL",
                        style = MaterialTheme.typography.titleLarge,
                        color = PureWhite
                    )
                }
                LinearProgressIndicator(
                    progress = { (step + 1) / 4f },
                    modifier = Modifier.fillMaxWidth(),
                    color = CyanPulse,
                    trackColor = SteelHairline
                )
                Text(
                    text = "STEP ${step + 1} OF 4 • SYSTEM CALIBRATION",
                    style = MaterialTheme.typography.labelSmall,
                    color = CyanPulse
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                when (step) {
                    0 -> {
                        Text(
                            text = "Activate your unified communication bridges. BEAM operates as your full Default SMS/MMS/RCS handler plus Email, Discord, and Messenger.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = TitaniumWhite
                        )
                        StatusSummaryRow(
                            icon = Icons.Filled.Sms,
                            accent = CyanPulse,
                            title = "Default Messaging App (SMS/MMS/RCS)",
                            subtitle = if (permissionStatus.isDefaultSmsApp) {
                                "Active — BEAM holds ROLE_SMS"
                            } else {
                                "Set BEAM as default for direct send & receive"
                            },
                            active = permissionStatus.isDefaultSmsApp
                        )
                        StatusSummaryRow(
                            icon = Icons.Filled.Mail,
                            accent = ProtocolEmailColor,
                            title = "Email Bridge (IMAP & SMTP)",
                            subtitle = if (emailLinked) "Email mailbox connected" else "Link Gmail, Outlook, or custom SMTP/IMAP",
                            active = emailLinked
                        )
                        StatusSummaryRow(
                            icon = Icons.Filled.Hub,
                            accent = ProtocolDiscordColor,
                            title = "Discord Bridge",
                            subtitle = if (discordLinked) "Discord linked" else "Paste Webhook URL or Bot Token",
                            active = discordLinked
                        )
                        StatusSummaryRow(
                            icon = Icons.AutoMirrored.Filled.Message,
                            accent = ProtocolMessengerColor,
                            title = "Facebook Messenger",
                            subtitle = if (messengerLinked) "Messenger active" else "Configure Meta Page Token or m.me handle",
                            active = messengerLinked
                        )
                    }

                    1 -> {
                        Text(
                            text = "Set BEAM as Android's Default Messaging Service so SMS, MMS, and RCS flow directly through BEAM with custom telemetry chimes.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = TitaniumWhite
                        )
                        CyberSurfaceCard(
                            modifier = Modifier.fillMaxWidth(),
                            containerColor = ObsidianSurface,
                            borderColor = if (permissionStatus.isDefaultSmsApp) TealSignal else CyanPulse
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = if (permissionStatus.isDefaultSmsApp) {
                                        "DEFAULT SMS ROLE: ACTIVE"
                                    } else {
                                        "DEFAULT SMS ROLE: STANDBY"
                                    },
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (permissionStatus.isDefaultSmsApp) TealSignal else CyanPulse
                                )
                                Button(
                                    onClick = { defaultSmsLauncher.launch(onBuildDefaultSmsIntent()) },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("onboarding_default_sms_button"),
                                    shape = CutCornerShape(6.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = CyanPulse,
                                        contentColor = VoidBlack
                                    )
                                ) {
                                    Text(
                                        if (permissionStatus.isDefaultSmsApp) {
                                            "DEFAULT SMS HANDLER ACTIVE"
                                        } else {
                                            "SET BEAM AS DEFAULT SMS APP"
                                        }
                                    )
                                }
                                OutlinedButton(
                                    onClick = { permLauncher.launch(PermissionHelper.requiredSmsPermissions) },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("onboarding_grant_perms_button"),
                                    shape = CutCornerShape(6.dp),
                                    border = BorderStroke(1.dp, CyanPulse.copy(alpha = 0.65f))
                                ) {
                                    Text(
                                        if (permissionStatus.allCoreSmsGranted && permissionStatus.notificationsGranted) {
                                            "SMS & NOTIFICATIONS GRANTED"
                                        } else {
                                            "GRANT SMS & NOTIFICATION PERMISSIONS"
                                        },
                                        color = PureWhite
                                    )
                                }
                            }
                        }
                    }

                    2 -> {
                        Text(
                            text = "Link an Email account via SMTP & IMAP using an App Password for direct encrypted mail send and inbox sync.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = TitaniumWhite
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            EmailPreset.entries.forEach { option ->
                                FilterChip(
                                    selected = preset == option,
                                    onClick = {
                                        preset = option
                                        if (option != EmailPreset.CUSTOM) {
                                            smtpHostInput = option.smtpHost
                                            imapHostInput = option.imapHost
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
                        OutlinedTextField(
                            value = emailInput,
                            onValueChange = { emailInput = it },
                            label = { Text("Email Address") },
                            singleLine = true,
                            colors = beamFieldColors(),
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = emailPassInput,
                            onValueChange = { emailPassInput = it },
                            label = { Text("App Password / SMTP Password") },
                            visualTransformation = PasswordVisualTransformation(),
                            singleLine = true,
                            colors = beamFieldColors(),
                            modifier = Modifier.fillMaxWidth()
                        )
                        if (preset == EmailPreset.CUSTOM) {
                            OutlinedTextField(
                                value = smtpHostInput,
                                onValueChange = { smtpHostInput = it },
                                label = { Text("SMTP Host") },
                                singleLine = true,
                                colors = beamFieldColors(),
                                modifier = Modifier.fillMaxWidth()
                            )
                            OutlinedTextField(
                                value = imapHostInput,
                                onValueChange = { imapHostInput = it },
                                label = { Text("IMAP Host") },
                                singleLine = true,
                                colors = beamFieldColors(),
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                        Button(
                            onClick = {
                                onQuickLinkEmail(
                                    EmailBridgeConfig(
                                        emailAddress = emailInput.trim(),
                                        password = emailPassInput,
                                        smtpHost = smtpHostInput.trim(),
                                        smtpPort = preset.smtpPort,
                                        smtpUseImplicitTls = preset.smtpImplicitTls,
                                        imapHost = imapHostInput.trim(),
                                        imapPort = preset.imapPort
                                    )
                                )
                            },
                            modifier = Modifier.fillMaxWidth(),
                            shape = CutCornerShape(6.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = CyanPulse,
                                contentColor = VoidBlack
                            )
                        ) {
                            Text("VERIFY & LINK EMAIL")
                        }
                    }

                    3 -> {
                        Text(
                            text = "Quick-link Discord (Channel -> Integrations -> Webhooks) or set your Messenger handle. Full Bot/Meta API controls live in Nexus.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = TitaniumWhite
                        )
                        OutlinedTextField(
                            value = webhookInput,
                            onValueChange = { webhookInput = it },
                            label = { Text("Discord Webhook URL") },
                            placeholder = { Text("https://discord.com/api/webhooks/...") },
                            singleLine = true,
                            colors = beamFieldColors(),
                            modifier = Modifier.fillMaxWidth()
                        )
                        Button(
                            onClick = { onQuickLinkDiscord(webhookInput) },
                            modifier = Modifier.fillMaxWidth(),
                            shape = CutCornerShape(6.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = CyanDeepContainer,
                                contentColor = CyanPulse
                            )
                        ) {
                            Text("VERIFY DISCORD WEBHOOK")
                        }
                        OutlinedTextField(
                            value = messengerHandleInput,
                            onValueChange = { messengerHandleInput = it },
                            label = { Text("Messenger m.me Handle (optional)") },
                            placeholder = { Text("e.g., alex.mercer") },
                            singleLine = true,
                            colors = beamFieldColors(),
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedButton(
                            onClick = { onQuickLinkMessenger(messengerHandleInput) },
                            modifier = Modifier.fillMaxWidth(),
                            shape = CutCornerShape(6.dp),
                            border = BorderStroke(1.dp, SteelHairline)
                        ) {
                            Text("SAVE MESSENGER HANDLE", color = PureWhite)
                        }
                        TextButton(
                            onClick = {
                                onDismiss()
                                onOpenFullNexus()
                            },
                            modifier = Modifier.align(Alignment.CenterHorizontally)
                        ) {
                            Text("Open Full Nexus Bridge Console ->", color = CyanPulse)
                        }
                    }
                }

                if (!feedbackMessage.isNullOrBlank()) {
                    CyberSurfaceCard(
                        modifier = Modifier.fillMaxWidth(),
                        containerColor = CyanDeepContainer,
                        borderColor = CyanPulse
                    ) {
                        Text(
                            text = feedbackMessage,
                            style = MaterialTheme.typography.bodySmall,
                            color = PureWhite,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (step > 0) {
                    TextButton(onClick = { step -= 1 }) {
                        Text("BACK", color = CoolGrey)
                    }
                }
                Button(
                    onClick = {
                        if (step < 3) step += 1 else onDismiss()
                    },
                    modifier = Modifier.testTag("onboarding_next_button"),
                    shape = CutCornerShape(6.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = CyanPulse,
                        contentColor = VoidBlack
                    )
                ) {
                    Text(if (step < 3) "NEXT" else "LAUNCH GRID")
                }
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("onboarding_skip_button")
            ) {
                Text("SKIP FOR NOW", color = CoolGrey)
            }
        }
    )
}

@Composable
private fun StatusSummaryRow(
    icon: ImageVector,
    accent: Color,
    title: String,
    subtitle: String,
    active: Boolean
) {
    CyberSurfaceCard(
        modifier = Modifier.fillMaxWidth(),
        containerColor = ObsidianSurface,
        borderColor = if (active) TealSignal.copy(alpha = 0.65f) else SteelHairline
    ) {
        Row(
            modifier = Modifier.padding(10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(20.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleSmall, color = PureWhite, fontWeight = FontWeight.SemiBold)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = CoolGrey)
            }
            Icon(
                imageVector = if (active) Icons.Filled.CheckCircle else Icons.Filled.RadioButtonUnchecked,
                contentDescription = null,
                tint = if (active) TealSignal else CoolGrey,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}
