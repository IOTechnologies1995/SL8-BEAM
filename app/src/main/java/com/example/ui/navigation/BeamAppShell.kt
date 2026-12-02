package com.example.ui.navigation

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.Hub
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.R
import com.example.data.repository.BeamRepository
import com.example.ui.components.BeamHudBackground
import com.example.ui.components.BeamSignalOrb
import com.example.ui.components.CyberSurfaceCard
import com.example.ui.screens.ConversationScreen
import com.example.ui.screens.InboxScreen
import com.example.ui.screens.NexusScreen
import com.example.ui.screens.ScheduledScreen
import com.example.ui.theme.CoolGrey
import com.example.ui.theme.GunmetalCard
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.PureWhite
import com.example.ui.theme.SteelHairline
import com.example.ui.viewmodel.ChatViewModel
import com.example.ui.viewmodel.InboxViewModel
import com.example.ui.viewmodel.NexusViewModel
import com.example.ui.viewmodel.ScheduledViewModel
import kotlinx.serialization.Serializable

@Serializable
sealed interface BeamRoute {
    @Serializable data object Inbox : BeamRoute
    @Serializable data object Scheduled : BeamRoute
    @Serializable data object Nexus : BeamRoute
}

private enum class TopDestination(
    val route: BeamRoute,
    val labelRes: Int,
    val icon: ImageVector,
    val tag: String
) {
    INBOX(BeamRoute.Inbox, R.string.nav_inbox, Icons.Filled.Forum, "nav_inbox"),
    SCHEDULED(BeamRoute.Scheduled, R.string.nav_scheduled, Icons.Filled.Schedule, "nav_scheduled"),
    NEXUS(BeamRoute.Nexus, R.string.nav_nexus, Icons.Filled.Hub, "nav_nexus")
}

@Composable
fun BeamAppShell(
    repository: BeamRepository,
    initialConversationId: String? = null,
    initialDraftBody: String? = null,
    openCustomizerNonce: Int = 0,
    externalToneBanner: String? = null,
    onConsumeExternalToneBanner: () -> Unit = {}
) {
    var activeTab by rememberSaveable { mutableStateOf("INBOX") }
    var nexusInitialSection by rememberSaveable { mutableStateOf("BRIDGES") }
    var selectedConversationId by rememberSaveable { mutableStateOf(initialConversationId) }

    LaunchedEffect(initialConversationId) {
        if (!initialConversationId.isNullOrBlank()) {
            selectedConversationId = initialConversationId
            activeTab = "INBOX"
        }
    }

    val inboxViewModel: InboxViewModel = viewModel(
        factory = remember(repository) { InboxViewModel.Factory(repository) }
    )
    val scheduledViewModel: ScheduledViewModel = viewModel(
        factory = remember(repository) { ScheduledViewModel.Factory(repository) }
    )
    val nexusViewModel: NexusViewModel = viewModel(
        factory = remember(repository) { NexusViewModel.Factory(repository) }
    )

    LaunchedEffect(openCustomizerNonce) {
        if (openCustomizerNonce > 0) {
            selectedConversationId = null
            nexusInitialSection = "CUSTOMIZER"
            activeTab = TopDestination.NEXUS.name
        }
    }

    LaunchedEffect(externalToneBanner) {
        val msg = externalToneBanner ?: return@LaunchedEffect
        nexusViewModel.postStatusBanner(msg)
        onConsumeExternalToneBanner()
    }

    val currentDest = TopDestination.valueOf(activeTab)
    val accentPrimary = MaterialTheme.colorScheme.primary
    val accentContainer = MaterialTheme.colorScheme.primaryContainer
    val surfaceColor = MaterialTheme.colorScheme.surface
    val cardColor = MaterialTheme.colorScheme.surfaceVariant
    val onSurf = MaterialTheme.colorScheme.onSurface
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val outline = MaterialTheme.colorScheme.outline

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val isExpanded = maxWidth >= 840.dp
        val showNavRail = maxWidth >= 600.dp

        if (showNavRail) {
            Row(modifier = Modifier.fillMaxSize()) {
                NavigationRail(
                    containerColor = surfaceColor,
                    contentColor = onSurf,
                    header = {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.padding(top = 12.dp, bottom = 8.dp)
                        ) {
                            BeamSignalOrb(size = 12.dp, color = accentPrimary)
                            Text(
                                text = "BEAM",
                                style = MaterialTheme.typography.labelSmall,
                                color = accentPrimary,
                                modifier = Modifier.padding(top = 4.dp)
                            )
                        }
                    }
                ) {
                    TopDestination.entries.forEach { dest ->
                        val selected = currentDest == dest
                        NavigationRailItem(
                            selected = selected,
                            onClick = {
                                if (dest == TopDestination.NEXUS) {
                                    nexusInitialSection = "BRIDGES"
                                }
                                activeTab = dest.name
                                if (dest != TopDestination.INBOX && !isExpanded) {
                                    selectedConversationId = null
                                }
                            },
                            modifier = Modifier.testTag(dest.tag),
                            icon = { Icon(dest.icon, contentDescription = stringResource(dest.labelRes)) },
                            label = { Text(stringResource(dest.labelRes)) },
                            colors = NavigationRailItemDefaults.colors(
                                selectedIconColor = accentPrimary,
                                selectedTextColor = accentPrimary,
                                indicatorColor = accentContainer,
                                unselectedIconColor = muted,
                                unselectedTextColor = muted
                            )
                        )
                    }
                }
                VerticalDivider(color = outline)

                Box(modifier = Modifier.weight(1f)) {
                    when (currentDest) {
                        TopDestination.INBOX -> {
                            if (isExpanded) {
                                Row(modifier = Modifier.fillMaxSize()) {
                                    InboxScreen(
                                        viewModel = inboxViewModel,
                                        selectedConversationId = selectedConversationId,
                                        onOpenConversation = { selectedConversationId = it },
                                        onOpenNexus = {
                                            nexusInitialSection = "BRIDGES"
                                            activeTab = TopDestination.NEXUS.name
                                        },
                                        onOpenCustomizer = {
                                            nexusInitialSection = "CUSTOMIZER"
                                            activeTab = TopDestination.NEXUS.name
                                        },
                                        modifier = Modifier.weight(0.44f)
                                    )
                                    VerticalDivider(color = outline)
                                    val convId = selectedConversationId
                                    if (convId != null) {
                                        val chatVm: ChatViewModel = viewModel(
                                            key = "chat_$convId",
                                            factory = ChatViewModel.Factory(
                                                repository = repository,
                                                conversationId = convId,
                                                initialDraftBody = if (convId == initialConversationId) initialDraftBody else null
                                            )
                                        )
                                        ConversationScreen(
                                            viewModel = chatVm,
                                            showBackButton = false,
                                            onBack = { selectedConversationId = null },
                                            modifier = Modifier.weight(0.56f)
                                        )
                                    } else {
                                        BeamHudBackground(modifier = Modifier.weight(0.56f)) {
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxSize()
                                                    .padding(32.dp),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                CyberSurfaceCard(
                                                    containerColor = cardColor,
                                                    borderColor = accentPrimary.copy(alpha = 0.45f),
                                                    shape = CutCornerShape(12.dp)
                                                ) {
                                                    Column(
                                                        modifier = Modifier.padding(24.dp),
                                                        horizontalAlignment = Alignment.CenterHorizontally
                                                    ) {
                                                        BeamSignalOrb(size = 18.dp, color = accentPrimary)
                                                        Text(
                                                            text = "Select a transmission node",
                                                            style = MaterialTheme.typography.titleLarge,
                                                            color = onSurf,
                                                            modifier = Modifier.padding(top = 12.dp)
                                                        )
                                                        Text(
                                                            text = "Open any SMS, MMS, RCS, Email, Discord, or Messenger thread from the left pane.",
                                                            style = MaterialTheme.typography.bodyMedium,
                                                            color = muted,
                                                            modifier = Modifier.padding(top = 6.dp)
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            } else {
                                val convId = selectedConversationId
                                if (convId != null) {
                                    val chatVm: ChatViewModel = viewModel(
                                        key = "chat_$convId",
                                        factory = ChatViewModel.Factory(
                                            repository = repository,
                                            conversationId = convId,
                                            initialDraftBody = if (convId == initialConversationId) initialDraftBody else null
                                        )
                                    )
                                    ConversationScreen(
                                        viewModel = chatVm,
                                        showBackButton = true,
                                        onBack = { selectedConversationId = null }
                                    )
                                } else {
                                    InboxScreen(
                                        viewModel = inboxViewModel,
                                        selectedConversationId = null,
                                        onOpenConversation = { selectedConversationId = it },
                                        onOpenNexus = {
                                            nexusInitialSection = "BRIDGES"
                                            activeTab = TopDestination.NEXUS.name
                                        },
                                        onOpenCustomizer = {
                                            nexusInitialSection = "CUSTOMIZER"
                                            activeTab = TopDestination.NEXUS.name
                                        }
                                    )
                                }
                            }
                        }

                        TopDestination.SCHEDULED -> ScheduledScreen(viewModel = scheduledViewModel)
                        TopDestination.NEXUS -> NexusScreen(
                            viewModel = nexusViewModel,
                            initialSection = nexusInitialSection
                        )
                    }
                }
            }
        } else {
            val convId = selectedConversationId
            if (currentDest == TopDestination.INBOX && convId != null) {
                val chatVm: ChatViewModel = viewModel(
                    key = "chat_$convId",
                    factory = ChatViewModel.Factory(
                        repository = repository,
                        conversationId = convId,
                        initialDraftBody = if (convId == initialConversationId) initialDraftBody else null
                    )
                )
                ConversationScreen(
                    viewModel = chatVm,
                    showBackButton = true,
                    onBack = { selectedConversationId = null }
                )
            } else {
                Scaffold(
                    contentWindowInsets = WindowInsets.safeDrawing,
                    containerColor = surfaceColor,
                    bottomBar = {
                        Column {
                            HorizontalDivider(color = outline)
                            NavigationBar(
                                containerColor = surfaceColor,
                                contentColor = onSurf
                            ) {
                                TopDestination.entries.forEach { dest ->
                                    val selected = currentDest == dest
                                    NavigationBarItem(
                                        selected = selected,
                                        onClick = {
                                            if (dest == TopDestination.NEXUS) {
                                                nexusInitialSection = "BRIDGES"
                                            }
                                            activeTab = dest.name
                                        },
                                        modifier = Modifier.testTag(dest.tag),
                                        icon = {
                                            Icon(
                                                dest.icon,
                                                contentDescription = stringResource(dest.labelRes)
                                            )
                                        },
                                        label = {
                                            Text(
                                                text = stringResource(dest.labelRes),
                                                style = MaterialTheme.typography.labelSmall
                                            )
                                        },
                                        colors = NavigationBarItemDefaults.colors(
                                            selectedIconColor = accentPrimary,
                                            selectedTextColor = accentPrimary,
                                            indicatorColor = accentContainer,
                                            unselectedIconColor = muted,
                                            unselectedTextColor = muted
                                        )
                                    )
                                }
                            }
                        }
                    }
                ) { innerPadding ->
                    Box(
                        modifier = Modifier
                            .fillMaxHeight()
                            .padding(innerPadding)
                    ) {
                        when (currentDest) {
                            TopDestination.INBOX -> InboxScreen(
                                viewModel = inboxViewModel,
                                selectedConversationId = null,
                                onOpenConversation = { selectedConversationId = it },
                                onOpenNexus = {
                                    nexusInitialSection = "BRIDGES"
                                    activeTab = TopDestination.NEXUS.name
                                },
                                onOpenCustomizer = {
                                    nexusInitialSection = "CUSTOMIZER"
                                    activeTab = TopDestination.NEXUS.name
                                }
                            )
                            TopDestination.SCHEDULED -> ScheduledScreen(viewModel = scheduledViewModel)
                            TopDestination.NEXUS -> NexusScreen(
                                viewModel = nexusViewModel,
                                initialSection = nexusInitialSection
                            )
                        }
                    }
                }
            }
        }
    }
}
