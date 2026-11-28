package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.ContactPhone
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.ConversationEntity
import com.example.model.ChannelType
import com.example.model.RecipientInfo
import com.example.ui.theme.LocalBeamCustomization
import com.example.ui.theme.cardShape
import com.example.ui.theme.chipShape

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ContactInfoSheet(
    conversation: ConversationEntity,
    initialFocusContact: RecipientInfo? = null,
    onDismiss: () -> Unit,
    onCallContact: (String) -> Unit,
    onCopyAddress: (String) -> Unit,
    onOpenSystemContact: (displayName: String, address: String) -> Unit,
    onSaveAlias: (address: String, displayName: String) -> Unit,
    onManageGroup: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val custom = LocalBeamCustomization.current
    val accentPrimary = MaterialTheme.colorScheme.primary
    val accentSoft = MaterialTheme.colorScheme.onPrimaryContainer
    val accentContainer = MaterialTheme.colorScheme.primaryContainer
    val surf = MaterialTheme.colorScheme.surface
    val cardSurf = MaterialTheme.colorScheme.surfaceVariant
    val elevated = MaterialTheme.colorScheme.surfaceContainerHigh
    val onSurf = MaterialTheme.colorScheme.onSurface
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val outline = MaterialTheme.colorScheme.outline
    val cardShape = custom.shapeStyle.cardShape(10.dp)
    val chipShape = custom.shapeStyle.chipShape(6.dp)

    val allRecipients = remember(conversation) {
        conversation.recipients.ifEmpty {
            conversation.externalTargetId.trim().takeIf { it.isNotBlank() }?.let {
                listOf(RecipientInfo(name = conversation.title.ifBlank { it }, address = it))
            }.orEmpty()
        }
    }

    var focusedContact by remember(initialFocusContact, allRecipients) {
        mutableStateOf(
            initialFocusContact ?: if (!conversation.isGroup && allRecipients.size == 1) {
                allRecipients.first()
            } else {
                null
            }
        )
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = cardSurf,
        contentColor = onSurf,
        shape = custom.shapeStyle.cardShape(14.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp)
                .testTag("contact_info_sheet"),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            val activeContact = focusedContact
            if (activeContact != null) {
                SingleContactDetailContent(
                    contact = activeContact,
                    channelType = conversation.channelType,
                    showBackToGroup = conversation.isGroup && allRecipients.size > 1,
                    onBackToGroup = { focusedContact = null },
                    onCall = { onCallContact(activeContact.address) },
                    onCopy = { onCopyAddress(activeContact.address) },
                    onOpenSystemContact = {
                        onOpenSystemContact(activeContact.name, activeContact.address)
                    },
                    onSaveAlias = { newAlias ->
                        onSaveAlias(activeContact.address, newAlias)
                        focusedContact = activeContact.copy(name = newAlias)
                    }
                )
            } else {
                // Group overview + participant list
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(52.dp)
                            .clip(CircleShape)
                            .background(accentContainer)
                            .border(BorderStroke(1.5.dp, accentPrimary), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Group,
                            contentDescription = "Group conversation",
                            tint = accentPrimary,
                            modifier = Modifier.size(26.dp)
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = conversation.title,
                            style = MaterialTheme.typography.titleLarge,
                            color = onSurf,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            ProtocolBadge(channelType = conversation.channelType, compact = true)
                            Text(
                                text = "${allRecipients.size} PARTICIPANTS",
                                style = MaterialTheme.typography.labelSmall,
                                color = accentSoft
                            )
                        }
                    }
                }

                if (conversation.channelType == ChannelType.SMS ||
                    conversation.channelType == ChannelType.MMS ||
                    conversation.channelType == ChannelType.RCS
                ) {
                    CyberSurfaceCard(
                        modifier = Modifier.fillMaxWidth(),
                        containerColor = surf,
                        borderColor = accentPrimary.copy(alpha = 0.4f)
                    ) {
                        Text(
                            text = "Group MMS active: replies stay unified in this thread for all ${allRecipients.size} participants.",
                            style = MaterialTheme.typography.bodySmall,
                            color = muted,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }

                Text(
                    text = "TAP ANY PERSON FOR CONTACT INFO",
                    style = MaterialTheme.typography.labelSmall,
                    color = accentPrimary
                )

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    allRecipients.forEachIndexed { idx, person ->
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(cardShape)
                                .clickable { focusedContact = person }
                                .testTag("group_member_row_$idx"),
                            shape = cardShape,
                            color = surf,
                            border = BorderStroke(1.dp, outline)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                ContactAvatarMonogram(name = person.name.ifBlank { person.address })
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = person.name.ifBlank { person.address },
                                        style = MaterialTheme.typography.titleSmall,
                                        color = onSurf,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = person.address,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = muted,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Icon(
                                    imageVector = Icons.Filled.ChevronRight,
                                    contentDescription = "Inspect ${person.name}",
                                    tint = muted
                                )
                            }
                        }
                    }
                }

                OutlinedButton(
                    onClick = {
                        onDismiss()
                        onManageGroup()
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("contact_info_manage_group_button"),
                    shape = chipShape,
                    border = BorderStroke(1.dp, accentPrimary.copy(alpha = 0.65f))
                ) {
                    Icon(Icons.Filled.Group, contentDescription = null, tint = accentPrimary, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("ADD OR EDIT GROUP MEMBERS", color = accentPrimary)
                }
            }
        }
    }
}

@Composable
private fun SingleContactDetailContent(
    contact: RecipientInfo,
    channelType: ChannelType,
    showBackToGroup: Boolean,
    onBackToGroup: () -> Unit,
    onCall: () -> Unit,
    onCopy: () -> Unit,
    onOpenSystemContact: () -> Unit,
    onSaveAlias: (String) -> Unit
) {
    val custom = LocalBeamCustomization.current
    val accentPrimary = MaterialTheme.colorScheme.primary
    val accentContainer = MaterialTheme.colorScheme.primaryContainer
    val surf = MaterialTheme.colorScheme.surface
    val onSurf = MaterialTheme.colorScheme.onSurface
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val outline = MaterialTheme.colorScheme.outline
    val chipShape = custom.shapeStyle.chipShape(6.dp)

    var editingAlias by remember(contact) { mutableStateOf(false) }
    var aliasInput by remember(contact) {
        mutableStateOf(if (contact.name != contact.address) contact.name else "")
    }

    val isEmail = contact.address.contains("@")
    val canDial = !isEmail && contact.address.any { it.isDigit() }

    if (showBackToGroup) {
        Row(
            modifier = Modifier
                .clip(chipShape)
                .clickable(onClick = onBackToGroup)
                .padding(vertical = 4.dp, horizontal = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = "Back to group members",
                tint = accentPrimary,
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = "ALL GROUP PARTICIPANTS",
                style = MaterialTheme.typography.labelSmall,
                color = accentPrimary,
                fontWeight = FontWeight.Bold
            )
        }
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        ContactAvatarMonogram(
            name = contact.name.ifBlank { contact.address },
            sizeDp = 56
        )
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = contact.name.ifBlank { contact.address },
                style = MaterialTheme.typography.titleLarge,
                color = onSurf,
                fontWeight = FontWeight.Bold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = contact.address,
                style = MaterialTheme.typography.bodyMedium,
                color = muted
            )
            Spacer(Modifier.height(2.dp))
            ProtocolBadge(channelType = channelType, compact = true)
        }
    }

    // Quick action tiles
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (canDial) {
            ContactQuickActionTile(
                icon = Icons.Filled.Call,
                label = "CALL",
                onClick = onCall,
                modifier = Modifier
                    .weight(1f)
                    .testTag("contact_info_call_button")
            )
        }
        ContactQuickActionTile(
            icon = Icons.Filled.ContentCopy,
            label = "COPY",
            onClick = onCopy,
            modifier = Modifier
                .weight(1f)
                .testTag("contact_info_copy_button")
        )
        ContactQuickActionTile(
            icon = Icons.Filled.ContactPhone,
            label = "CONTACTS",
            onClick = onOpenSystemContact,
            modifier = Modifier
                .weight(1f)
                .testTag("contact_info_system_contacts_button")
        )
    }

    // Link / rename alias inside BEAM
    CyberSurfaceCard(
        modifier = Modifier.fillMaxWidth(),
        containerColor = surf,
        borderColor = outline
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "BEAM CONTACT LINK",
                        style = MaterialTheme.typography.labelSmall,
                        color = accentPrimary
                    )
                    Text(
                        text = if (contact.name != contact.address) {
                            "Linked as \"${contact.name}\""
                        } else {
                            "Tap edit to link a display name to this address"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = muted
                    )
                }
                IconButton(
                    onClick = { editingAlias = !editingAlias },
                    modifier = Modifier.testTag("contact_info_edit_alias_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Edit,
                        contentDescription = "Edit contact name",
                        tint = accentPrimary
                    )
                }
            }

            if (editingAlias) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = aliasInput,
                        onValueChange = { aliasInput = it },
                        label = { Text("Display Name") },
                        singleLine = true,
                        colors = beamFieldColors(),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("contact_info_alias_input")
                    )
                    Button(
                        onClick = {
                            val clean = aliasInput.trim()
                            if (clean.isNotEmpty()) {
                                onSaveAlias(clean)
                                editingAlias = false
                            }
                        },
                        enabled = aliasInput.isNotBlank(),
                        shape = chipShape,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = accentPrimary,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        ),
                        modifier = Modifier
                            .height(52.dp)
                            .testTag("contact_info_save_alias_button")
                    ) {
                        Icon(Icons.Filled.Check, contentDescription = "Save name")
                    }
                }
            }
        }
    }
}

@Composable
private fun ContactAvatarMonogram(
    name: String,
    sizeDp: Int = 42
) {
    val accentPrimary = MaterialTheme.colorScheme.primary
    val accentContainer = MaterialTheme.colorScheme.primaryContainer
    val initials = remember(name) {
        val parts = name.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
        val letters = when {
            parts.size >= 2 -> "${parts[0].first()}${parts[1].first()}"
            parts.size == 1 && parts[0].any { it.isLetter() } -> parts[0].filter { it.isLetter() }.take(2)
            else -> ""
        }.uppercase()
        letters
    }
    Box(
        modifier = Modifier
            .size(sizeDp.dp)
            .clip(CircleShape)
            .background(accentContainer)
            .border(BorderStroke(1.2.dp, accentPrimary.copy(alpha = 0.7f)), CircleShape),
        contentAlignment = Alignment.Center
    ) {
        if (initials.isNotEmpty()) {
            Text(
                text = initials,
                style = MaterialTheme.typography.titleMedium,
                color = accentPrimary,
                fontWeight = FontWeight.Bold
            )
        } else {
            Icon(
                imageVector = Icons.Filled.Person,
                contentDescription = null,
                tint = accentPrimary,
                modifier = Modifier.size((sizeDp * 0.5f).dp)
            )
        }
    }
}

@Composable
private fun ContactQuickActionTile(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val custom = LocalBeamCustomization.current
    val accentPrimary = MaterialTheme.colorScheme.primary
    val surf = MaterialTheme.colorScheme.surface
    val onSurf = MaterialTheme.colorScheme.onSurface
    val outline = MaterialTheme.colorScheme.outline
    val shape = custom.shapeStyle.chipShape(8.dp)

    Surface(
        modifier = modifier
            .height(68.dp)
            .clip(shape)
            .clickable(onClick = onClick),
        shape = shape,
        color = surf,
        border = BorderStroke(1.dp, outline)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = accentPrimary,
                modifier = Modifier.size(22.dp)
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = onSurf,
                fontWeight = FontWeight.Bold
            )
        }
    }
}
