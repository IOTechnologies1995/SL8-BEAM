package com.example.ui.components

import android.content.Intent
import android.net.Uri
import android.provider.ContactsContract
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Contacts
import androidx.compose.material.icons.filled.GroupAdd
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.InputChip
import androidx.compose.material3.InputChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.model.ChannelType
import com.example.model.RecipientInfo
import com.example.ui.theme.CoolGrey
import com.example.ui.theme.CyanDeepContainer
import com.example.ui.theme.CyanPulse
import com.example.ui.theme.GunmetalCard
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.PureWhite
import com.example.ui.theme.SlateSurface
import com.example.ui.theme.SteelHairline
import com.example.ui.theme.TitaniumWhite
import com.example.ui.theme.VoidBlack

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun NewConversationSheet(
    onDismiss: () -> Unit,
    onResolveContact: (Uri) -> RecipientInfo?,
    onCreateConversation: (
        title: String,
        channelType: ChannelType,
        recipients: List<RecipientInfo>,
        externalTargetId: String,
        subject: String,
        rcsEnabled: Boolean
    ) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var selectedChannel by remember { mutableStateOf(ChannelType.SMS) }
    var titleInput by remember { mutableStateOf("") }
    var recipientAddressInput by remember { mutableStateOf("") }
    var recipientNameInput by remember { mutableStateOf("") }
    var subjectInput by remember { mutableStateOf("") }
    var externalTargetInput by remember { mutableStateOf("") }
    var rcsRichMedia by remember { mutableStateOf(true) }
    val recipients = remember { mutableStateListOf<RecipientInfo>() }

    val contactPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val uri = result.data?.data ?: return@rememberLauncherForActivityResult
        onResolveContact(uri)?.let { info ->
            if (recipients.none { it.address.equals(info.address, ignoreCase = true) }) {
                recipients.add(info)
            }
        }
    }

    val primary = MaterialTheme.colorScheme.primary
    val onPrimary = MaterialTheme.colorScheme.onPrimary
    val primaryContainer = MaterialTheme.colorScheme.primaryContainer
    val surf = MaterialTheme.colorScheme.surface
    val cardSurf = MaterialTheme.colorScheme.surfaceVariant
    val elevated = MaterialTheme.colorScheme.surfaceContainerHigh
    val onSurf = MaterialTheme.colorScheme.onSurface
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val outline = MaterialTheme.colorScheme.outline

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = cardSurf,
        contentColor = onSurf,
        shape = CutCornerShape(topStart = 14.dp, topEnd = 14.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Filled.GroupAdd, contentDescription = null, tint = primary)
                Text(
                    text = "INITIALIZE NEW BEAM",
                    style = MaterialTheme.typography.titleLarge,
                    color = onSurf
                )
            }

            Text(
                text = "PROTOCOL",
                style = MaterialTheme.typography.labelSmall,
                color = primary
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ChannelType.entries.forEach { channel ->
                    val accent = channel.accentColor()
                    FilterChip(
                        selected = selectedChannel == channel,
                        onClick = { selectedChannel = channel },
                        modifier = Modifier.testTag("new_channel_${channel.name.lowercase()}"),
                        shape = CutCornerShape(6.dp),
                        label = {
                            Text(
                                text = channel.displayName,
                                style = MaterialTheme.typography.labelMedium
                            )
                        },
                        leadingIcon = {
                            Icon(
                                imageVector = channel.iconVector(),
                                contentDescription = null,
                                tint = accent,
                                modifier = Modifier.size(16.dp)
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            containerColor = elevated,
                            labelColor = onSurf,
                            selectedContainerColor = accent.copy(alpha = 0.2f),
                            selectedLabelColor = onSurf
                        ),
                        border = FilterChipDefaults.filterChipBorder(
                            enabled = true,
                            selected = selectedChannel == channel,
                            borderColor = outline,
                            selectedBorderColor = accent
                        )
                    )
                }
            }

            val isUnimplementedChannel = selectedChannel == ChannelType.DISCORD ||
                selectedChannel == ChannelType.MESSENGER

            if (!isUnimplementedChannel) {
                OutlinedTextField(
                    value = titleInput,
                    onValueChange = { titleInput = it },
                    label = { Text("Channel / Group Name (Optional)") },
                    placeholder = {
                        Text(
                            when (selectedChannel) {
                                ChannelType.EMAIL -> "e.g., Design Ops Briefing"
                                else -> "e.g., Core Squad"
                            }
                        )
                    },
                    singleLine = true,
                    colors = beamFieldColors(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("new_thread_title_input")
                )
            }

            when (selectedChannel) {
                ChannelType.EMAIL -> {
                    OutlinedTextField(
                        value = subjectInput,
                        onValueChange = { subjectInput = it },
                        label = { Text("Email Subject Line") },
                        placeholder = { Text("e.g., Q4 Telemetry Update") },
                        singleLine = true,
                        colors = beamFieldColors(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("new_email_subject_input")
                    )
                }
                ChannelType.RCS -> {
                    CyberSurfaceCard(
                        modifier = Modifier.fillMaxWidth(),
                        containerColor = surf,
                        borderColor = primary.copy(alpha = 0.4f)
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
                                    text = "RCS Rich Chat Capabilities",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = onSurf
                                )
                                Text(
                                    text = "High-res attachments, group MMS & direct carrier delivery inside BEAM",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = muted
                                )
                            }
                            Switch(
                                checked = rcsRichMedia,
                                onCheckedChange = { rcsRichMedia = it },
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = onPrimary,
                                    checkedTrackColor = primary
                                )
                            )
                        }
                    }
                }
                ChannelType.DISCORD, ChannelType.MESSENGER -> {
                    CyberSurfaceCard(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("feature_not_implemented_banner"),
                        containerColor = surf,
                        borderColor = selectedChannel.accentColor().copy(alpha = 0.6f)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Info,
                                contentDescription = null,
                                tint = selectedChannel.accentColor()
                            )
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = "Feature not implemented yet",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = onSurf
                                )
                                Text(
                                    text = "${selectedChannel.displayName} integration is currently unavailable in BEAM.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = muted
                                )
                            }
                        }
                    }
                }
                ChannelType.SMS, ChannelType.MMS -> Unit
            }

            if (selectedChannel == ChannelType.SMS ||
                selectedChannel == ChannelType.MMS ||
                selectedChannel == ChannelType.RCS ||
                selectedChannel == ChannelType.EMAIL
            ) {
                Text(
                    text = if (selectedChannel == ChannelType.EMAIL) {
                        "EMAIL RECIPIENTS (ADD MULTIPLE FOR GROUP)"
                    } else {
                        "RECIPIENTS (ADD MULTIPLE FOR GROUP)"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = primary
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = recipientAddressInput,
                        onValueChange = { recipientAddressInput = it },
                        label = {
                            Text(if (selectedChannel == ChannelType.EMAIL) "Email address" else "Phone / Address")
                        },
                        placeholder = {
                            Text(if (selectedChannel == ChannelType.EMAIL) "alex@domain.com" else "+1 555 014 8820")
                        },
                        singleLine = true,
                        colors = beamFieldColors(),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("recipient_address_input")
                    )
                    Button(
                        onClick = {
                            val cleanAddr = recipientAddressInput.trim()
                            if (cleanAddr.isNotEmpty()) {
                                val displayName = recipientNameInput.trim().ifBlank { cleanAddr }
                                if (recipients.none { it.address.equals(cleanAddr, ignoreCase = true) }) {
                                    recipients.add(RecipientInfo(name = displayName, address = cleanAddr))
                                }
                                recipientAddressInput = ""
                                recipientNameInput = ""
                            }
                        },
                        modifier = Modifier.testTag("add_recipient_button"),
                        shape = CutCornerShape(6.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = primaryContainer,
                            contentColor = primary
                        )
                    ) {
                        Icon(Icons.Filled.Add, contentDescription = "Add recipient")
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = recipientNameInput,
                        onValueChange = { recipientNameInput = it },
                        label = { Text("Alias (Optional)") },
                        singleLine = true,
                        colors = beamFieldColors(),
                        modifier = Modifier.weight(1f)
                    )
                    if (selectedChannel != ChannelType.EMAIL) {
                        OutlinedButton(
                            onClick = {
                                val pickIntent = Intent(Intent.ACTION_PICK).apply {
                                    type = ContactsContract.CommonDataKinds.Phone.CONTENT_TYPE
                                }
                                contactPicker.launch(pickIntent)
                            },
                            modifier = Modifier.testTag("pick_contact_button"),
                            shape = CutCornerShape(6.dp),
                            border = BorderStroke(1.dp, primary.copy(alpha = 0.6f))
                        ) {
                            Icon(
                                Icons.Filled.Contacts,
                                contentDescription = null,
                                tint = primary,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.size(6.dp))
                            Text("Contacts", color = onSurf, style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }

                if (recipients.isNotEmpty()) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        recipients.forEach { rec ->
                            InputChip(
                                selected = true,
                                onClick = { recipients.remove(rec) },
                                label = { Text(rec.name, style = MaterialTheme.typography.labelMedium) },
                                trailingIcon = {
                                    Icon(
                                        Icons.Filled.Close,
                                        contentDescription = "Remove ${rec.name}",
                                        modifier = Modifier.size(14.dp)
                                    )
                                },
                                shape = CutCornerShape(5.dp),
                                colors = InputChipDefaults.inputChipColors(
                                    selectedContainerColor = elevated,
                                    selectedLabelColor = onSurf
                                )
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(4.dp))

            Button(
                onClick = {
                    val finalRecipients = recipients.toMutableList()
                    val pendingAddr = recipientAddressInput.trim()
                    if (pendingAddr.isNotEmpty() &&
                        finalRecipients.none { it.address.equals(pendingAddr, ignoreCase = true) }
                    ) {
                        finalRecipients.add(
                            RecipientInfo(
                                name = recipientNameInput.trim().ifBlank { pendingAddr },
                                address = pendingAddr
                            )
                        )
                    }
                    onCreateConversation(
                        titleInput,
                        selectedChannel,
                        finalRecipients,
                        externalTargetInput,
                        subjectInput,
                        rcsRichMedia && selectedChannel == ChannelType.RCS
                    )
                },
                enabled = !isUnimplementedChannel,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("create_beam_button"),
                shape = CutCornerShape(topStart = 8.dp, bottomEnd = 8.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = primary,
                    contentColor = onPrimary,
                    disabledContainerColor = elevated,
                    disabledContentColor = muted
                )
            ) {
                Text(
                    if (isUnimplementedChannel) {
                        "FEATURE NOT IMPLEMENTED YET"
                    } else {
                        "CREATE ${selectedChannel.protocolTag} CHANNEL"
                    }
                )
            }
        }
    }
}
