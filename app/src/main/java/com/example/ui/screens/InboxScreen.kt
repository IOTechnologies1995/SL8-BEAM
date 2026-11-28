package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddComment
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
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
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.local.ConversationEntity
import com.example.model.BeamUiDensity
import com.example.model.ChannelType
import com.example.model.InboxFilter
import com.example.ui.components.BeamHudBackground
import com.example.ui.components.BeamSignalOrb
import com.example.ui.components.CyberSurfaceCard
import com.example.ui.components.NewConversationSheet
import com.example.ui.components.ProtocolBadge
import com.example.ui.components.ServiceOnboardingDialog
import com.example.ui.components.accentColor
import com.example.ui.components.beamFieldColors
import com.example.ui.components.formatRelativeTimestamp
import com.example.ui.components.iconVector
import com.example.ui.theme.CoolGrey
import com.example.ui.theme.ErrorContainerDark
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
import com.example.ui.theme.cardShape
import com.example.ui.theme.chipShape
import com.example.ui.viewmodel.InboxViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun InboxScreen(
    viewModel: InboxViewModel,
    selectedConversationId: String?,
    onOpenConversation: (String) -> Unit,
    onOpenNexus: () -> Unit,
    onOpenCustomizer: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val custom = LocalBeamCustomization.current
    val accentPrimary = MaterialTheme.colorScheme.primary
    val accentSoft = MaterialTheme.colorScheme.onPrimaryContainer
    val accentContainer = MaterialTheme.colorScheme.primaryContainer
    val surf = MaterialTheme.colorScheme.surface
    val card = MaterialTheme.colorScheme.surfaceVariant
    val onSurf = MaterialTheme.colorScheme.onSurface
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val outline = MaterialTheme.colorScheme.outline
    val chipShape = custom.shapeStyle.chipShape(5.dp)
    var showNewSheet by remember { mutableStateOf(false) }
    val snackbarHostState = remember { SnackbarHostState() }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        viewModel.refreshPermissionStatus()
    }

    val defaultSmsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) {
        viewModel.refreshPermissionStatus()
    }

    LaunchedEffect(uiState.statusBanner) {
        val msg = uiState.statusBanner ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        viewModel.clearBanner()
    }

    BeamHudBackground(modifier = modifier) {
        Scaffold(
            containerColor = Color.Transparent,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            floatingActionButton = {
                ExtendedFloatingActionButton(
                    onClick = { showNewSheet = true },
                    modifier = Modifier.testTag("new_beam_fab"),
                    shape = custom.shapeStyle.cardShape(10.dp),
                    containerColor = accentPrimary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    icon = { Icon(Icons.Filled.AddComment, contentDescription = null) },
                    text = {
                        Text(
                            text = stringResource(R.string.action_new_beam).uppercase(),
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                )
            }
        ) { innerPadding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                // Futuristic BEAM Header Banner
                CyberSurfaceCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    containerColor = surf,
                    borderColor = accentPrimary.copy(alpha = 0.45f)
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.img_beam_hub_banner),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .matchParentSize()
                            .alpha(if (custom.colorTheme.isLight) 0.10f else 0.24f)
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                BeamSignalOrb(size = 12.dp, color = accentPrimary)
                                Text(
                                    text = stringResource(R.string.beam_wordmark),
                                    style = MaterialTheme.typography.headlineMedium,
                                    color = onSurf
                                )
                                Surface(
                                    shape = chipShape,
                                    color = accentContainer,
                                    border = BorderStroke(1.dp, accentPrimary.copy(alpha = 0.55f))
                                ) {
                                    Text(
                                        text = "${uiState.activeBridgesCount} ONLINE",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = accentSoft,
                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                    )
                                }
                            }
                            Spacer(Modifier.height(3.dp))
                            Text(
                                text = stringResource(R.string.beam_subtitle),
                                style = MaterialTheme.typography.labelSmall,
                                color = muted
                            )
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                            IconButton(
                                onClick = { viewModel.syncAllSignals() },
                                enabled = !uiState.isSyncing,
                                modifier = Modifier.testTag("sync_all_signals_button")
                            ) {
                                if (uiState.isSyncing) {
                                    CircularProgressIndicator(
                                        color = accentPrimary,
                                        strokeWidth = 2.dp,
                                        modifier = Modifier.size(18.dp)
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.Filled.Sync,
                                        contentDescription = "Sync all message channels",
                                        tint = accentPrimary
                                    )
                                }
                            }
                            IconButton(
                                onClick = onOpenCustomizer,
                                modifier = Modifier.testTag("open_customizer_header_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Tune,
                                    contentDescription = "Customize BEAM interface",
                                    tint = accentSoft
                                )
                            }
                            IconButton(
                                onClick = onOpenNexus,
                                modifier = Modifier.testTag("open_nexus_header_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Shield,
                                    contentDescription = "Open Nexus Bridges",
                                    tint = if (uiState.permissionStatus.isDefaultSmsApp) MaterialTheme.colorScheme.secondary else onSurf
                                )
                            }
                        }
                    }
                }

                // Default SMS App Callout Strip when not yet holding ROLE_SMS
                if (!uiState.permissionStatus.isDefaultSmsApp) {
                    CyberSurfaceCard(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 4.dp),
                        containerColor = accentContainer.copy(alpha = 0.72f),
                        borderColor = accentPrimary.copy(alpha = 0.75f)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "DEFAULT SMS HANDLER STANDBY",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = accentSoft,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "Activate BEAM to send/receive SMS & MMS natively",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = onSurf
                                )
                            }
                            Spacer(Modifier.width(8.dp))
                            Button(
                                onClick = { defaultSmsLauncher.launch(viewModel.buildDefaultSmsIntent()) },
                                modifier = Modifier.testTag("inbox_set_default_sms_button"),
                                shape = chipShape,
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = accentPrimary,
                                    contentColor = MaterialTheme.colorScheme.onPrimary
                                )
                            ) {
                                Text("ACTIVATE", style = MaterialTheme.typography.labelMedium)
                            }
                        }
                    }
                }

                // Search Bar
                OutlinedTextField(
                    value = uiState.searchQuery,
                    onValueChange = viewModel::onSearchQueryChanged,
                    placeholder = { Text("Search threads, subjects, contacts, payloads...") },
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null, tint = accentPrimary) },
                    trailingIcon = {
                        if (uiState.searchQuery.isNotEmpty()) {
                            IconButton(onClick = { viewModel.onSearchQueryChanged("") }) {
                                Icon(Icons.Filled.Close, contentDescription = "Clear search", tint = muted)
                            }
                        }
                    },
                    singleLine = true,
                    shape = custom.shapeStyle.cardShape(8.dp),
                    colors = beamFieldColors(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp)
                        .testTag("inbox_search_input")
                )

                // Protocol Filter Chips
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    InboxFilter.entries.forEach { filter ->
                        val isSelected = uiState.selectedFilter == filter
                        FilterChip(
                            selected = isSelected,
                            onClick = { viewModel.onFilterSelected(filter) },
                            modifier = Modifier.testTag("filter_${filter.name.lowercase()}"),
                            shape = chipShape,
                            label = {
                                Text(filter.label, style = MaterialTheme.typography.labelMedium)
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                containerColor = card,
                                labelColor = onSurf,
                                selectedContainerColor = accentContainer,
                                selectedLabelColor = accentPrimary
                            ),
                            border = FilterChipDefaults.filterChipBorder(
                                enabled = true,
                                selected = isSelected,
                                borderColor = outline,
                                selectedBorderColor = accentPrimary
                            )
                        )
                    }
                }

                if (uiState.conversations.isEmpty()) {
                    EmptySignalGridCard(
                        selectedFilter = uiState.selectedFilter,
                        onNewBeam = { showNewSheet = true },
                        onOpenNexus = onOpenNexus
                    )
                } else {
                    val cardSpacing = when (custom.uiDensity) {
                        BeamUiDensity.COMPACT -> 6.dp
                        BeamUiDensity.STANDARD -> 10.dp
                        BeamUiDensity.SPACIOUS -> 14.dp
                    }
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxSize()
                            .testTag("inbox_conversation_list"),
                        contentPadding = PaddingValues(
                            start = 16.dp,
                            end = 16.dp,
                            top = 4.dp,
                            bottom = 96.dp
                        ),
                        verticalArrangement = Arrangement.spacedBy(cardSpacing)
                    ) {
                        items(uiState.conversations, key = { it.id }) { conv ->
                            val dismissState = rememberSwipeToDismissBoxState(
                                confirmValueChange = { value ->
                                    if (value == SwipeToDismissBoxValue.EndToStart) {
                                        viewModel.deleteConversation(conv.id)
                                        true
                                    } else {
                                        false
                                    }
                                }
                            )
                            SwipeToDismissBox(
                                state = dismissState,
                                enableDismissFromStartToEnd = false,
                                backgroundContent = {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .clip(custom.shapeStyle.cardShape(10.dp))
                                            .background(ErrorContainerDark)
                                            .padding(horizontal = 20.dp),
                                        contentAlignment = Alignment.CenterEnd
                                    ) {
                                        Icon(
                                            Icons.Filled.DeleteOutline,
                                            contentDescription = "Delete conversation",
                                            tint = ErrorCrimson
                                        )
                                    }
                                }
                            ) {
                                ConversationRowCard(
                                    conversation = conv,
                                    isSelected = conv.id == selectedConversationId,
                                    onClick = { onOpenConversation(conv.id) },
                                    onLongClick = { viewModel.togglePin(conv) }
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (uiState.shouldShowOnboarding) {
        ServiceOnboardingDialog(
            permissionStatus = uiState.permissionStatus,
            emailLinked = uiState.emailLinked,
            discordLinked = uiState.discordLinked,
            messengerLinked = uiState.messengerLinked,
            feedbackMessage = uiState.onboardingFeedback,
            onBuildDefaultSmsIntent = viewModel::buildDefaultSmsIntent,
            onRefreshPermissions = viewModel::refreshPermissionStatus,
            onQuickLinkEmail = viewModel::quickLinkEmail,
            onQuickLinkDiscord = viewModel::quickLinkDiscordWebhook,
            onQuickLinkMessenger = viewModel::quickSaveMessengerHandle,
            onOpenFullNexus = onOpenNexus,
            onDismiss = viewModel::dismissOnboarding
        )
    }

    if (showNewSheet) {
        NewConversationSheet(
            onDismiss = { showNewSheet = false },
            onResolveContact = viewModel::resolveContactFromUri,
            onCreateConversation = { title, channel, recipients, externalId, subject, rcsEnabled ->
                showNewSheet = false
                viewModel.createConversation(
                    title = title,
                    channelType = channel,
                    recipients = recipients,
                    externalTargetId = externalId,
                    subject = subject,
                    rcsEnabled = rcsEnabled
                ) { createdId ->
                    onOpenConversation(createdId)
                }
            }
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ConversationRowCard(
    conversation: ConversationEntity,
    isSelected: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit
) {
    val custom = LocalBeamCustomization.current
    val accentPrimary = MaterialTheme.colorScheme.primary
    val accentSoft = MaterialTheme.colorScheme.onPrimaryContainer
    val cardColor = MaterialTheme.colorScheme.surfaceVariant
    val elevated = MaterialTheme.colorScheme.surfaceContainerHigh
    val onSurf = MaterialTheme.colorScheme.onSurface
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val outline = MaterialTheme.colorScheme.outline
    val cardPad = when (custom.uiDensity) {
        BeamUiDensity.COMPACT -> 10.dp
        BeamUiDensity.STANDARD -> 14.dp
        BeamUiDensity.SPACIOUS -> 18.dp
    }
    val accent = if (custom.colorTheme.isLight) accentPrimary else conversation.channelType.accentColor()
    val borderColor = when {
        isSelected -> accentPrimary
        conversation.unreadCount > 0 -> accentPrimary.copy(alpha = 0.6f)
        else -> outline
    }

    CyberSurfaceCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("conversation_card_${conversation.id}")
            .combinedClickable(onClick = onClick, onLongClick = onLongClick),
        containerColor = if (isSelected) elevated else cardColor,
        borderColor = borderColor,
        bracketColor = accent
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(cardPad),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Surface(
                modifier = Modifier.size(46.dp),
                shape = custom.shapeStyle.cardShape(8.dp),
                color = accent.copy(alpha = 0.14f),
                border = BorderStroke(1.dp, accent.copy(alpha = 0.65f))
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = if (conversation.isGroup) Icons.Filled.Group else conversation.channelType.iconVector(),
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (conversation.isPinned) {
                            Icon(
                                Icons.Filled.PushPin,
                                contentDescription = "Pinned",
                                tint = accentPrimary,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                        Text(
                            text = conversation.title,
                            style = MaterialTheme.typography.titleMedium,
                            color = onSurf,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Text(
                        text = formatRelativeTimestamp(conversation.lastMessageTimestamp),
                        style = MaterialTheme.typography.labelSmall,
                        color = if (conversation.unreadCount > 0) accentPrimary else muted
                    )
                }

                if (conversation.channelType == ChannelType.EMAIL && conversation.subject.isNotBlank()) {
                    Text(
                        text = "SUBJ: ${conversation.subject}",
                        style = MaterialTheme.typography.labelSmall,
                        color = accentSoft,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Text(
                    text = conversation.lastMessagePreview.ifBlank { "Channel initialized" },
                    style = MaterialTheme.typography.bodySmall,
                    color = onSurf.copy(alpha = 0.86f),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ProtocolBadge(channelType = conversation.channelType, compact = true)
                    if (conversation.isGroup) {
                        Text(
                            text = "GROUP • ${conversation.recipients.size}",
                            style = MaterialTheme.typography.labelSmall,
                            color = muted
                        )
                    }
                    if (conversation.rcsCapabilitiesActive || conversation.channelType == ChannelType.RCS) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp)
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
                    Spacer(Modifier.weight(1f))
                    if (conversation.unreadCount > 0) {
                        Surface(
                            shape = custom.shapeStyle.chipShape(4.dp),
                            color = accentPrimary
                        ) {
                            Text(
                                text = "${conversation.unreadCount}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onPrimary,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EmptySignalGridCard(
    selectedFilter: InboxFilter,
    onNewBeam: () -> Unit,
    onOpenNexus: () -> Unit
) {
    val custom = LocalBeamCustomization.current
    val accentPrimary = MaterialTheme.colorScheme.primary
    val cardColor = MaterialTheme.colorScheme.surfaceVariant
    val elevated = MaterialTheme.colorScheme.surfaceContainerHigh
    val onSurf = MaterialTheme.colorScheme.onSurface
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val chipShape = custom.shapeStyle.chipShape(6.dp)
    val isUnimplemented = selectedFilter == InboxFilter.DISCORD || selectedFilter == InboxFilter.MESSENGER
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        CyberSurfaceCard(
            modifier = Modifier.fillMaxWidth(),
            containerColor = cardColor,
            borderColor = accentPrimary.copy(alpha = 0.5f)
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                BeamSignalOrb(size = 20.dp, color = accentPrimary)
                Text(
                    text = if (isUnimplemented) {
                        "Feature not implemented yet"
                    } else {
                        stringResource(R.string.empty_inbox_title)
                    },
                    style = MaterialTheme.typography.titleLarge,
                    color = onSurf
                )
                Text(
                    text = if (isUnimplemented) {
                        "${selectedFilter.label} integration is currently unavailable in BEAM."
                    } else {
                        stringResource(R.string.empty_inbox_body)
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = muted
                )
                if (!isUnimplemented) {
                    Spacer(Modifier.height(4.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(
                            onClick = onNewBeam,
                            shape = chipShape,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = accentPrimary,
                                contentColor = MaterialTheme.colorScheme.onPrimary
                            )
                        ) {
                            Text("START BEAM")
                        }
                        Button(
                            onClick = onOpenNexus,
                            shape = chipShape,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = elevated,
                                contentColor = onSurf
                            )
                        ) {
                            Text("LINK NEXUS")
                        }
                    }
                }
            }
        }
    }
}
