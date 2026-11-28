package com.example.ui.screens

import android.content.Intent
import android.provider.ContactsContract
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Draw
import androidx.compose.material.icons.filled.EmojiEmotions
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.Wallpaper
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.data.local.MessageEntity
import com.example.model.AttachmentItem
import com.example.model.BeamShapeStyle
import com.example.model.BeamUiDensity
import com.example.model.ChannelType
import com.example.model.MessageDeliveryStatus
import com.example.model.RecipientInfo
import com.example.ui.components.AttachmentChip
import com.example.ui.components.ChannelWallpaperBackground
import com.example.ui.components.ChannelWallpaperPickerDialog
import com.example.ui.components.ContactInfoSheet
import com.example.ui.components.EmojiEmoticonTray
import com.example.ui.components.MessageActionSheet
import com.example.ui.components.PhotoLightboxDialog
import com.example.ui.components.ProtocolBadge
import com.example.ui.components.ScheduleBeamDialog
import com.example.ui.components.VideoPlayerDialog
import com.example.ui.components.accentColor
import com.example.ui.components.beamFieldColors
import com.example.ui.components.formatMessageTime
import com.example.ui.components.iconVector
import com.example.ui.components.rememberVideoThumbnail
import com.example.ui.theme.CoolGrey
import com.example.ui.theme.ErrorCrimson
import com.example.ui.theme.GunmetalCard
import com.example.ui.theme.LocalBeamCustomization
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.PureWhite
import com.example.ui.theme.SlateSurface
import com.example.ui.theme.SteelHairline
import com.example.ui.theme.TealSignal
import com.example.ui.theme.TitaniumWhite
import com.example.ui.theme.VoidBlack
import com.example.ui.theme.WarningAmber
import com.example.ui.theme.cardShape
import com.example.ui.theme.chipShape
import com.example.ui.viewmodel.ChatViewModel

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ConversationScreen(
    viewModel: ChatViewModel,
    showBackButton: Boolean,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val custom = LocalBeamCustomization.current
    val accentPrimary = MaterialTheme.colorScheme.primary
    val accentSoft = MaterialTheme.colorScheme.onPrimaryContainer
    val surf = MaterialTheme.colorScheme.surface
    val cardColor = MaterialTheme.colorScheme.surfaceVariant
    val elevated = MaterialTheme.colorScheme.surfaceContainerHigh
    val onSurf = MaterialTheme.colorScheme.onSurface
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val outline = MaterialTheme.colorScheme.outline
    val chipShape = custom.shapeStyle.chipShape(5.dp)
    val conv = uiState.conversation
    val activeChannel = conv?.channelType ?: ChannelType.SMS
    val snackbarHostState = remember { SnackbarHostState() }
    val listState = rememberLazyListState()
    val keyboardController = LocalSoftwareKeyboardController.current

    var showAttachMenu by remember { mutableStateOf(false) }
    var showScheduleDialog by remember { mutableStateOf(false) }
    var showRecipientsDialog by remember { mutableStateOf(false) }
    var showWallpaperDialog by remember { mutableStateOf(false) }
    var showEmojiTray by remember { mutableStateOf(false) }
    var showContactInfoSheet by remember { mutableStateOf(false) }
    var focusedContactInfo by remember { mutableStateOf<RecipientInfo?>(null) }
    var activeActionMessage by remember { mutableStateOf<MessageEntity?>(null) }
    var previewPhotoAttachment by remember { mutableStateOf<AttachmentItem?>(null) }
    var previewVideoAttachment by remember { mutableStateOf<AttachmentItem?>(null) }

    val isUnimplementedChannel = activeChannel == ChannelType.DISCORD || activeChannel == ChannelType.MESSENGER

    if (showEmojiTray) {
        BackHandler { showEmojiTray = false }
    } else if (showBackButton) {
        BackHandler(onBack = onBack)
    }

    val mediaPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 5)
    ) { uris ->
        viewModel.addAttachmentsFromUris(uris)
    }

    val documentPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        viewModel.addAttachmentsFromUris(uris)
    }

    LaunchedEffect(uiState.statusBanner) {
        val msg = uiState.statusBanner ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        viewModel.clearBanner()
    }

    LaunchedEffect(uiState.messages.size) {
        if (uiState.messages.isNotEmpty()) {
            listState.animateScrollToItem(uiState.messages.lastIndex)
        }
    }

    ChannelWallpaperBackground(
        channelType = activeChannel,
        modifier = modifier
    ) {
        Scaffold(
            containerColor = Color.Transparent,
            snackbarHost = { SnackbarHost(snackbarHostState) }
        ) { innerPadding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .imePadding()
            ) {
                // Top Sharp HUD Header
                Surface(
                    color = surf.copy(alpha = 0.94f),
                    border = BorderStroke(1.dp, outline)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            if (showBackButton) {
                                IconButton(
                                    onClick = onBack,
                                    modifier = Modifier.testTag("chat_back_button")
                                ) {
                                    Icon(
                                        Icons.AutoMirrored.Filled.ArrowBack,
                                        contentDescription = "Back to Inbox",
                                        tint = accentPrimary
                                    )
                                }
                            }
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(chipShape)
                                    .clickable(enabled = conv != null) {
                                        focusedContactInfo = null
                                        showContactInfoSheet = true
                                    }
                                    .padding(horizontal = 4.dp, vertical = 2.dp)
                                    .testTag("chat_header_contact_button")
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Text(
                                        text = conv?.title ?: "Loading channel...",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = onSurf,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false)
                                    )
                                    if (conv != null) {
                                        Icon(
                                            imageVector = Icons.Filled.ChevronRight,
                                            contentDescription = "Open contact info",
                                            tint = muted,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                                if (conv != null) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Text(
                                            text = if (conv.isGroup) {
                                                val groupLabel = if (activeChannel == ChannelType.SMS ||
                                                    activeChannel == ChannelType.MMS ||
                                                    activeChannel == ChannelType.RCS
                                                ) {
                                                    "GROUP MMS • ${conv.recipients.size} PEOPLE"
                                                } else {
                                                    "GROUP • ${conv.recipients.size} PEOPLE"
                                                }
                                                groupLabel
                                            } else {
                                                conv.recipients.firstOrNull()?.address
                                                    ?.ifBlank { conv.externalTargetId }
                                                    ?: conv.externalTargetId.ifBlank { conv.channelType.displayName }
                                            },
                                            style = MaterialTheme.typography.labelSmall,
                                            color = muted,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        if (conv.channelType == ChannelType.RCS || conv.rcsCapabilitiesActive) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(2.dp)
                                            ) {
                                                Icon(
                                                    Icons.Filled.Bolt,
                                                    contentDescription = null,
                                                    tint = accentSoft,
                                                    modifier = Modifier.size(12.dp)
                                                )
                                                Text(
                                                    text = "RCS",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = accentSoft
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            if (conv != null) {
                                IconButton(
                                    onClick = { showWallpaperDialog = true },
                                    modifier = Modifier.testTag("chat_wallpaper_button")
                                ) {
                                    Icon(
                                        Icons.Filled.Wallpaper,
                                        contentDescription = "Channel wallpaper settings",
                                        tint = accentSoft
                                    )
                                }
                                IconButton(
                                    onClick = viewModel::syncActiveChannel,
                                    modifier = Modifier.testTag("sync_channel_button")
                                ) {
                                    Icon(
                                        Icons.Filled.Sync,
                                        contentDescription = "Sync incoming messages",
                                        tint = accentPrimary
                                    )
                                }
                                IconButton(
                                    onClick = { showRecipientsDialog = true },
                                    modifier = Modifier.testTag("edit_recipients_button")
                                ) {
                                    Icon(
                                        Icons.Filled.Group,
                                        contentDescription = "Manage group recipients",
                                        tint = onSurf
                                    )
                                }
                            }
                        }

                        // Live 6-Protocol Switcher Bar
                        if (conv != null) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                ChannelType.entries.forEach { channel ->
                                    val selected = conv.channelType == channel
                                    val accent = if (custom.colorTheme.isLight) accentPrimary else channel.accentColor()
                                    FilterChip(
                                        selected = selected,
                                        onClick = { viewModel.switchChannel(channel) },
                                        modifier = Modifier.testTag("switch_channel_${channel.name.lowercase()}"),
                                        shape = chipShape,
                                        label = {
                                            Text(channel.protocolTag, style = MaterialTheme.typography.labelSmall)
                                        },
                                        leadingIcon = {
                                            Icon(
                                                imageVector = channel.iconVector(),
                                                contentDescription = null,
                                                tint = accent,
                                                modifier = Modifier.size(14.dp)
                                            )
                                        },
                                        colors = FilterChipDefaults.filterChipColors(
                                            containerColor = cardColor,
                                            labelColor = muted,
                                            selectedContainerColor = accent.copy(alpha = 0.2f),
                                            selectedLabelColor = onSurf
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
                        }

                        // Email Subject Bar
                        if (conv?.channelType == ChannelType.EMAIL) {
                            OutlinedTextField(
                                value = uiState.draftSubject,
                                onValueChange = viewModel::onSubjectChanged,
                                label = { Text("Email Subject") },
                                singleLine = true,
                                colors = beamFieldColors(),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("chat_email_subject_input")
                            )
                        }
                    }
                }

                // Messages Feed
                val feedSpacing = when (custom.uiDensity) {
                    BeamUiDensity.COMPACT -> 6.dp
                    BeamUiDensity.STANDARD -> 10.dp
                    BeamUiDensity.SPACIOUS -> 14.dp
                }
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .testTag("message_list"),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(feedSpacing)
                ) {
                    if (uiState.messages.isEmpty()) {
                        item {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 32.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "Channel encrypted & idle. Compose below or attach files.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = CoolGrey
                                )
                            }
                        }
                    }
                    items(uiState.messages, key = { it.id }) { msg ->
                        MessageBubbleRow(
                            message = msg,
                            onPhotoPreview = { att -> previewPhotoAttachment = att },
                            onVideoPreview = { att -> previewVideoAttachment = att },
                            onAttachmentClick = viewModel::openAttachment,
                            onRetryClick = { viewModel.retryMessage(msg) },
                            onLongPress = { activeActionMessage = msg },
                            onReactionClick = { emoji -> viewModel.toggleReaction(msg.id, emoji) },
                            onSenderClick = {
                                if (conv != null) {
                                    focusedContactInfo = findContactForSender(conv.recipients, msg.senderName)
                                    showContactInfoSheet = true
                                }
                            }
                        )
                    }
                }

                if (isUnimplementedChannel) {
                    Surface(
                        color = cardColor.copy(alpha = 0.96f),
                        border = BorderStroke(1.dp, WarningAmber.copy(alpha = 0.65f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("chat_unimplemented_banner")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Info,
                                contentDescription = null,
                                tint = WarningAmber,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "${activeChannel.displayName}: Feature not implemented yet",
                                style = MaterialTheme.typography.bodySmall,
                                color = onSurf,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                } else if (custom.signatureEnabled && custom.signatureText.isNotBlank()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(surf.copy(alpha = 0.88f))
                            .padding(horizontal = 14.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Draw,
                            contentDescription = null,
                            tint = accentPrimary,
                            modifier = Modifier.size(13.dp)
                        )
                        Text(
                            text = "SIGNATURE: ${custom.signatureText.trim()}",
                            style = MaterialTheme.typography.labelSmall,
                            color = accentSoft,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                // Pending Attachments Tray
                if (uiState.pendingAttachments.isNotEmpty()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(surf.copy(alpha = 0.92f))
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        uiState.pendingAttachments.forEach { item ->
                            AttachmentChip(
                                attachment = item,
                                onClick = {
                                    when {
                                        item.isImage -> previewPhotoAttachment = item
                                        item.isVideo -> previewVideoAttachment = item
                                        else -> viewModel.openAttachment(item)
                                    }
                                },
                                onRemove = { viewModel.removeAttachment(item.uriString) }
                            )
                        }
                    }
                }

                // Sharp Composer Dock
                Surface(
                    color = surf.copy(alpha = 0.96f),
                    border = BorderStroke(1.dp, outline)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.Bottom,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Box {
                            IconButton(
                                onClick = { showAttachMenu = true },
                                modifier = Modifier.testTag("attach_button")
                            ) {
                                Icon(
                                    Icons.Filled.AttachFile,
                                    contentDescription = "Attach file or media",
                                    tint = accentPrimary
                                )
                            }
                            DropdownMenu(
                                expanded = showAttachMenu,
                                onDismissRequest = { showAttachMenu = false },
                                containerColor = cardColor
                            ) {
                                DropdownMenuItem(
                                    text = { Text("Photo / Video (Photo Picker)", color = onSurf) },
                                    leadingIcon = { Icon(Icons.Filled.Image, contentDescription = null, tint = accentPrimary) },
                                    onClick = {
                                        showAttachMenu = false
                                        mediaPicker.launch(
                                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)
                                        )
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("Document / File", color = onSurf) },
                                    leadingIcon = { Icon(Icons.Filled.AttachFile, contentDescription = null, tint = TealSignal) },
                                    onClick = {
                                        showAttachMenu = false
                                        documentPicker.launch(arrayOf("*/*"))
                                    }
                                )
                            }
                        }

                        IconButton(
                            onClick = { showScheduleDialog = true },
                            enabled = !isUnimplementedChannel,
                            modifier = Modifier.testTag("schedule_beam_button")
                        ) {
                            Icon(
                                Icons.Filled.Schedule,
                                contentDescription = "Schedule beam",
                                tint = if (isUnimplementedChannel) muted else accentSoft
                            )
                        }

                        OutlinedTextField(
                            value = uiState.draftText,
                            onValueChange = viewModel::onDraftChanged,
                            enabled = !isUnimplementedChannel,
                            placeholder = {
                                Text(
                                    if (isUnimplementedChannel) {
                                        "Feature not implemented yet"
                                    } else {
                                        "Transmit via ${conv?.channelType?.protocolTag ?: "BEAM"}..."
                                    }
                                )
                            },
                            trailingIcon = {
                                IconButton(
                                    onClick = {
                                        val next = !showEmojiTray
                                        showEmojiTray = next
                                        if (next) {
                                            keyboardController?.hide()
                                        }
                                    },
                                    enabled = !isUnimplementedChannel,
                                    modifier = Modifier.testTag("emoji_picker_button")
                                ) {
                                    Icon(
                                        imageVector = if (showEmojiTray) Icons.Filled.Keyboard else Icons.Filled.EmojiEmotions,
                                        contentDescription = if (showEmojiTray) "Close emoji and emoticon picker" else "Insert emoji or emoticon",
                                        tint = if (showEmojiTray) accentPrimary else accentSoft
                                    )
                                }
                            },
                            maxLines = 4,
                            shape = custom.shapeStyle.cardShape(8.dp),
                            colors = beamFieldColors(),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("composer_input")
                        )

                        Button(
                            onClick = {
                                showEmojiTray = false
                                viewModel.sendNow()
                            },
                            enabled = !isUnimplementedChannel && !uiState.isBusy && (uiState.draftText.isNotBlank() || uiState.pendingAttachments.isNotEmpty()),
                            modifier = Modifier
                                .height(52.dp)
                                .testTag("send_beam_button"),
                            shape = custom.shapeStyle.cardShape(8.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = accentPrimary,
                                contentColor = MaterialTheme.colorScheme.onPrimary,
                                disabledContainerColor = elevated,
                                disabledContentColor = muted
                            )
                        ) {
                            if (uiState.isBusy) {
                                CircularProgressIndicator(
                                    color = MaterialTheme.colorScheme.onPrimary,
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(18.dp)
                                )
                            } else {
                                Icon(
                                    Icons.AutoMirrored.Filled.Send,
                                    contentDescription = "Send beam"
                                )
                            }
                        }
                    }
                }

                // Inline Emoji & Emoticon Picker Tray
                AnimatedVisibility(
                    visible = showEmojiTray,
                    enter = expandVertically(),
                    exit = shrinkVertically()
                ) {
                    EmojiEmoticonTray(
                        onInsert = viewModel::insertIntoDraft,
                        onBackspace = viewModel::backspaceDraft,
                        onClose = { showEmojiTray = false }
                    )
                }
            }
        }
    }

    if (showWallpaperDialog && conv != null) {
        ChannelWallpaperPickerDialog(
            channelType = conv.channelType,
            currentConfig = custom.wallpaperFor(conv.channelType),
            onSelectPreset = { preset -> viewModel.setChannelWallpaperPreset(conv.channelType, preset) },
            onPickCustomPhoto = { uri -> viewModel.setChannelWallpaperFromUri(conv.channelType, uri) },
            onDimChanged = { dim -> viewModel.setChannelWallpaperDim(conv.channelType, dim) },
            onReset = { viewModel.resetChannelWallpaper(conv.channelType) },
            onDismiss = { showWallpaperDialog = false }
        )
    }

    if (showScheduleDialog) {
        ScheduleBeamDialog(
            onDismiss = { showScheduleDialog = false },
            onConfirm = { targetMillis ->
                showScheduleDialog = false
                viewModel.scheduleBeam(targetMillis)
            }
        )
    }

    if (showRecipientsDialog && conv != null) {
        GroupRecipientsDialog(
            currentRecipients = conv.recipients,
            onResolveContact = viewModel::resolveContact,
            onDismiss = { showRecipientsDialog = false },
            onSave = { updated ->
                showRecipientsDialog = false
                viewModel.updateRecipients(updated)
            }
        )
    }

    previewPhotoAttachment?.let { photo ->
        PhotoLightboxDialog(
            attachment = photo,
            onDismiss = { previewPhotoAttachment = null },
            onOpenExternal = { viewModel.openAttachment(photo) }
        )
    }

    previewVideoAttachment?.let { video ->
        VideoPlayerDialog(
            attachment = video,
            onDismiss = { previewVideoAttachment = null },
            onOpenExternal = { viewModel.openAttachment(video) }
        )
    }

    if (showContactInfoSheet && conv != null) {
        ContactInfoSheet(
            conversation = conv,
            initialFocusContact = focusedContactInfo,
            onDismiss = {
                showContactInfoSheet = false
                focusedContactInfo = null
            },
            onCallContact = { phone -> viewModel.openDialer(phone) },
            onCopyAddress = { addr -> viewModel.copyMessageText(addr, label = "BEAM Contact") },
            onOpenSystemContact = { name, addr -> viewModel.openSystemContact(name, addr) },
            onSaveAlias = { addr, newName -> viewModel.linkContactName(addr, newName) },
            onManageGroup = { showRecipientsDialog = true }
        )
    }

    activeActionMessage?.let { msg ->
        MessageActionSheet(
            message = msg,
            onDismiss = { activeActionMessage = null },
            onReact = { emoji -> viewModel.toggleReaction(msg.id, emoji) },
            onCopy = {
                val copyText = if (msg.channelType == ChannelType.EMAIL && msg.subject.isNotBlank()) {
                    "${msg.subject}\n${msg.body}".trim()
                } else {
                    msg.body
                }
                viewModel.copyMessageText(copyText)
            },
            onViewContactInfo = if (!msg.isFromMe && conv != null) {
                {
                    focusedContactInfo = findContactForSender(conv.recipients, msg.senderName)
                    showContactInfoSheet = true
                }
            } else {
                null
            },
            onRetry = if (msg.status == MessageDeliveryStatus.FAILED) {
                { viewModel.retryMessage(msg) }
            } else {
                null
            },
            onDelete = { viewModel.deleteMessage(msg.id) }
        )
    }
}

private fun findContactForSender(
    recipients: List<RecipientInfo>,
    senderName: String
): RecipientInfo? {
    if (recipients.isEmpty()) return null
    if (recipients.size == 1) return recipients.first()
    val trimmed = senderName.trim()
    val normSender = com.example.data.local.ContactDirectoryHelper.normalizePhoneKey(trimmed)
    return recipients.firstOrNull { rec ->
        rec.name.equals(trimmed, ignoreCase = true) ||
            rec.address.equals(trimmed, ignoreCase = true) ||
            (normSender.isNotBlank() &&
                com.example.data.local.ContactDirectoryHelper.normalizePhoneKey(rec.address) == normSender)
    } ?: RecipientInfo(name = trimmed.ifBlank { "Contact" }, address = trimmed)
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalFoundationApi::class)
@Composable
private fun MessageBubbleRow(
    message: MessageEntity,
    onPhotoPreview: (AttachmentItem) -> Unit,
    onVideoPreview: (AttachmentItem) -> Unit,
    onAttachmentClick: (AttachmentItem) -> Unit,
    onRetryClick: () -> Unit,
    onLongPress: () -> Unit,
    onReactionClick: (String) -> Unit,
    onSenderClick: () -> Unit
) {
    val custom = LocalBeamCustomization.current
    val accentPrimary = MaterialTheme.colorScheme.primary
    val accentSoft = MaterialTheme.colorScheme.onPrimaryContainer
    val accentContainer = MaterialTheme.colorScheme.primaryContainer
    val cardColor = MaterialTheme.colorScheme.surfaceVariant
    val onSurf = MaterialTheme.colorScheme.onSurface
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val outline = MaterialTheme.colorScheme.outline
    val isMe = message.isFromMe
    val accent = if (custom.colorTheme.isLight) accentPrimary else message.channelType.accentColor()
    val shape = when (custom.shapeStyle) {
        BeamShapeStyle.SHARP_CUT -> if (isMe) {
            CutCornerShape(topStart = 10.dp, bottomStart = 10.dp, topEnd = 2.dp, bottomEnd = 10.dp)
        } else {
            CutCornerShape(topStart = 2.dp, topEnd = 10.dp, bottomEnd = 10.dp, bottomStart = 10.dp)
        }
        BeamShapeStyle.ROUNDED_ORBIT -> custom.shapeStyle.cardShape(12.dp)
        BeamShapeStyle.BRUTAL_SQUARE -> custom.shapeStyle.cardShape(2.dp)
    }

    val bubblePadV = when (custom.uiDensity) {
        BeamUiDensity.COMPACT -> 7.dp
        BeamUiDensity.STANDARD -> 9.dp
        BeamUiDensity.SPACIOUS -> 12.dp
    }
    val bubblePadH = when (custom.uiDensity) {
        BeamUiDensity.COMPACT -> 10.dp
        BeamUiDensity.STANDARD -> 12.dp
        BeamUiDensity.SPACIOUS -> 15.dp
    }

    val containerColor = (if (isMe) accentContainer else cardColor).copy(alpha = 0.94f)
    val borderColor = when {
        message.status == MessageDeliveryStatus.FAILED -> ErrorCrimson.copy(alpha = 0.8f)
        isMe -> accentPrimary.copy(alpha = 0.65f)
        else -> outline
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = if (isMe) Alignment.End else Alignment.Start
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 310.dp)
                .clip(shape)
                .background(containerColor)
                .border(BorderStroke(1.dp, borderColor), shape)
                .combinedClickable(
                    onClick = {},
                    onLongClick = onLongPress
                )
                .padding(horizontal = bubblePadH, vertical = bubblePadV)
                .testTag("message_bubble_${message.id}"),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (!isMe) {
                Text(
                    text = message.senderName,
                    style = MaterialTheme.typography.labelSmall,
                    color = accent,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier
                        .clip(custom.shapeStyle.chipShape(4.dp))
                        .clickable(onClick = onSenderClick)
                        .padding(vertical = 1.dp)
                        .testTag("message_sender_${message.id}")
                )
            }

            if (message.channelType == ChannelType.EMAIL && message.subject.isNotBlank()) {
                Text(
                    text = "SUBJ: ${message.subject}",
                    style = MaterialTheme.typography.labelSmall,
                    color = accentSoft
                )
            }

            if (message.body.isNotBlank()) {
                Text(
                    text = message.body,
                    style = MaterialTheme.typography.bodyMedium,
                    color = onSurf
                )
            }

            val visualAttachments = message.attachments.filter { it.isImage || it.isVideo }
            val otherAttachments = message.attachments.filterNot { it.isImage || it.isVideo }

            if (visualAttachments.isNotEmpty()) {
                val context = LocalContext.current
                val mediaShape = custom.shapeStyle.cardShape(8.dp)
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    visualAttachments.forEach { att ->
                        if (att.isImage) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 120.dp, max = 230.dp)
                                    .clip(mediaShape)
                                    .background(ObsidianSurface)
                                    .border(BorderStroke(1.dp, accent.copy(alpha = 0.55f)), mediaShape)
                                    .clickable { onPhotoPreview(att) }
                                    .testTag("photo_preview_card")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Image,
                                    contentDescription = null,
                                    tint = accent.copy(alpha = 0.4f),
                                    modifier = Modifier
                                        .size(36.dp)
                                        .align(Alignment.Center)
                                )
                                AsyncImage(
                                    model = ImageRequest.Builder(context)
                                        .data(att.uriString)
                                        .crossfade(true)
                                        .build(),
                                    contentDescription = att.displayName,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .align(Alignment.BottomCenter)
                                        .background(VoidBlack.copy(alpha = 0.72f))
                                        .padding(horizontal = 8.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = att.displayName,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = PureWhite,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        text = "VIEW",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = accentPrimary,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        } else {
                            val videoFrame = rememberVideoThumbnail(att.uriString)
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(180.dp)
                                    .clip(mediaShape)
                                    .background(ObsidianSurface)
                                    .border(BorderStroke(1.dp, accent.copy(alpha = 0.65f)), mediaShape)
                                    .clickable { onVideoPreview(att) }
                                    .testTag("video_preview_card")
                            ) {
                                if (videoFrame != null) {
                                    Image(
                                        bitmap = videoFrame.asImageBitmap(),
                                        contentDescription = att.displayName,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.Filled.Videocam,
                                        contentDescription = null,
                                        tint = accent.copy(alpha = 0.38f),
                                        modifier = Modifier
                                            .size(44.dp)
                                            .align(Alignment.Center)
                                    )
                                }
                                Surface(
                                    modifier = Modifier
                                        .size(52.dp)
                                        .align(Alignment.Center),
                                    shape = CircleShape,
                                    color = VoidBlack.copy(alpha = 0.76f),
                                    border = BorderStroke(1.5.dp, accentPrimary)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = Icons.Filled.PlayArrow,
                                            contentDescription = "Play video",
                                            tint = accentPrimary,
                                            modifier = Modifier.size(30.dp)
                                        )
                                    }
                                }
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .align(Alignment.BottomCenter)
                                        .background(VoidBlack.copy(alpha = 0.76f))
                                        .padding(horizontal = 8.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = att.displayName,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = PureWhite,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        text = "PLAY VIDEO",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = accentPrimary,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (otherAttachments.isNotEmpty()) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    otherAttachments.forEach { att ->
                        AttachmentChip(
                            attachment = att,
                            onClick = { onAttachmentClick(att) }
                        )
                    }
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                ProtocolBadge(channelType = message.channelType, compact = true)
                Text(
                    text = formatMessageTime(message.timestamp),
                    style = MaterialTheme.typography.labelSmall,
                    color = muted
                )
                if (isMe || message.status == MessageDeliveryStatus.FAILED || message.status == MessageDeliveryStatus.SENDING) {
                    val statusColor = when (message.status) {
                        MessageDeliveryStatus.DELIVERED -> TealSignal
                        MessageDeliveryStatus.FAILED -> ErrorCrimson
                        MessageDeliveryStatus.SENDING -> WarningAmber
                        else -> accentSoft
                    }
                    val statusLabel = if (!isMe && message.status == MessageDeliveryStatus.SENDING) {
                        "DOWNLOADING"
                    } else {
                        message.status.label
                    }
                    Text(
                        text = "• $statusLabel",
                        style = MaterialTheme.typography.labelSmall,
                        color = statusColor
                    )
                    if (message.status == MessageDeliveryStatus.FAILED) {
                        TextButton(
                            onClick = onRetryClick,
                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                            modifier = Modifier
                                .height(26.dp)
                                .testTag("retry_message_button")
                        ) {
                            Text(
                                text = "RETRY",
                                style = MaterialTheme.typography.labelSmall,
                                color = accentPrimary,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }

            if (message.status == MessageDeliveryStatus.FAILED && message.statusDetail.isNotBlank()) {
                Text(
                    text = message.statusDetail,
                    style = MaterialTheme.typography.labelSmall,
                    color = ErrorCrimson.copy(alpha = 0.92f)
                )
            }
        }

        // Reaction pills strip (Google Messages / iMessage style)
        val reactions = message.reactions
        if (reactions.isNotEmpty()) {
            val grouped = remember(reactions) {
                reactions.groupBy { it.emoji }
                    .map { (emoji, list) ->
                        Triple(emoji, list.size, list.any { it.isFromMe })
                    }
            }
            FlowRow(
                modifier = Modifier
                    .padding(top = 3.dp, start = 6.dp, end = 6.dp)
                    .testTag("reaction_pills_${message.id}"),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                grouped.forEach { (emoji, count, isMine) ->
                    Surface(
                        modifier = Modifier
                            .clip(CircleShape)
                            .clickable { onReactionClick(emoji) },
                        shape = CircleShape,
                        color = if (isMine) accentContainer else cardColor.copy(alpha = 0.96f),
                        border = BorderStroke(
                            1.dp,
                            if (isMine) accentPrimary else outline
                        )
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Text(
                                text = emoji,
                                style = MaterialTheme.typography.bodySmall
                            )
                            if (count > 1) {
                                Text(
                                    text = count.toString(),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (isMine) accentPrimary else onSurf,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun GroupRecipientsDialog(
    currentRecipients: List<RecipientInfo>,
    onResolveContact: (android.net.Uri) -> RecipientInfo?,
    onDismiss: () -> Unit,
    onSave: (List<RecipientInfo>) -> Unit
) {
    val custom = LocalBeamCustomization.current
    val accentPrimary = MaterialTheme.colorScheme.primary
    val editable = remember(currentRecipients) {
        mutableStateListOf<RecipientInfo>().apply { addAll(currentRecipients) }
    }
    var newAddress by remember { mutableStateOf("") }
    var newAlias by remember { mutableStateOf("") }
    val contactPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { res ->
        val uri = res.data?.data ?: return@rememberLauncherForActivityResult
        onResolveContact(uri)?.let { info ->
            val existingIdx = editable.indexOfFirst { it.address.equals(info.address, ignoreCase = true) }
            if (existingIdx >= 0) {
                editable[existingIdx] = info
            } else {
                editable.add(info)
            }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = GunmetalCard,
        shape = custom.shapeStyle.cardShape(12.dp),
        title = { Text("CONTACTS & GROUP NODES (${editable.size})", color = PureWhite) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    editable.forEach { rec ->
                        FilterChip(
                            selected = true,
                            onClick = {
                                newAddress = rec.address
                                newAlias = if (rec.name != rec.address) rec.name else ""
                                editable.remove(rec)
                            },
                            label = {
                                val text = if (rec.name != rec.address) {
                                    "${rec.name} (${rec.address}) ✕"
                                } else {
                                    "${rec.address} ✕"
                                }
                                Text(text, style = MaterialTheme.typography.labelSmall)
                            },
                            shape = custom.shapeStyle.chipShape(4.dp),
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = SlateSurface,
                                selectedLabelColor = PureWhite
                            )
                        )
                    }
                }
                OutlinedTextField(
                    value = newAlias,
                    onValueChange = { newAlias = it },
                    label = { Text("Contact Name / Alias") },
                    singleLine = true,
                    colors = beamFieldColors(),
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = newAddress,
                        onValueChange = { newAddress = it },
                        label = { Text("Phone or Email") },
                        singleLine = true,
                        colors = beamFieldColors(),
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(
                        onClick = {
                            val cleanAddr = newAddress.trim()
                            if (cleanAddr.isNotEmpty()) {
                                val cleanAlias = newAlias.trim().ifBlank { cleanAddr }
                                val existingIdx = editable.indexOfFirst { it.address.equals(cleanAddr, ignoreCase = true) }
                                if (existingIdx >= 0) {
                                    editable[existingIdx] = RecipientInfo(cleanAlias, cleanAddr)
                                } else {
                                    editable.add(RecipientInfo(cleanAlias, cleanAddr))
                                }
                                newAddress = ""
                                newAlias = ""
                            }
                        }
                    ) {
                        Icon(Icons.Filled.PersonAdd, contentDescription = "Save node", tint = accentPrimary)
                    }
                }
                TextButton(
                    onClick = {
                        contactPicker.launch(
                            Intent(Intent.ACTION_PICK).apply {
                                type = ContactsContract.CommonDataKinds.Phone.CONTENT_TYPE
                            }
                        )
                    }
                ) {
                    Text("+ Link from Phone Contacts", color = accentPrimary)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val pendingAddr = newAddress.trim()
                    if (pendingAddr.isNotEmpty()) {
                        val pendingAlias = newAlias.trim().ifBlank { pendingAddr }
                        val idx = editable.indexOfFirst { it.address.equals(pendingAddr, ignoreCase = true) }
                        if (idx >= 0) {
                            editable[idx] = RecipientInfo(pendingAlias, pendingAddr)
                        } else {
                            editable.add(RecipientInfo(pendingAlias, pendingAddr))
                        }
                    }
                    onSave(editable.toList())
                },
                shape = custom.shapeStyle.chipShape(6.dp),
                colors = ButtonDefaults.buttonColors(containerColor = accentPrimary, contentColor = VoidBlack)
            ) {
                Text("SAVE NODES")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("CANCEL", color = CoolGrey)
            }
        }
    )
}
