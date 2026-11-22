package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.local.ScheduledMessageEntity
import com.example.model.ChannelType
import com.example.model.ScheduledBeamStatus
import com.example.ui.components.BeamHudBackground
import com.example.ui.components.CyberSurfaceCard
import com.example.ui.components.ProtocolBadge
import com.example.ui.components.formatCountdown
import com.example.ui.theme.CoolGrey
import com.example.ui.theme.CyanDeepContainer
import com.example.ui.theme.CyanLaser
import com.example.ui.theme.CyanPulse
import com.example.ui.theme.ErrorCrimson
import com.example.ui.theme.GunmetalCard
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.PureWhite
import com.example.ui.theme.SteelHairline
import com.example.ui.theme.TealSignal
import com.example.ui.theme.TitaniumWhite
import com.example.ui.theme.VoidBlack
import com.example.ui.theme.WarningAmber
import com.example.ui.viewmodel.ScheduledViewModel
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun ScheduledScreen(
    viewModel: ScheduledViewModel,
    modifier: Modifier = Modifier
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    var nowMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }
    val accentPrimary = MaterialTheme.colorScheme.primary
    val accentSoft = MaterialTheme.colorScheme.onPrimaryContainer
    val surf = MaterialTheme.colorScheme.surface
    val card = MaterialTheme.colorScheme.surfaceVariant
    val onSurf = MaterialTheme.colorScheme.onSurface
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val outline = MaterialTheme.colorScheme.outline

    LaunchedEffect(Unit) {
        while (true) {
            nowMillis = System.currentTimeMillis()
            delay(1000L)
        }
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
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                CyberSurfaceCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    containerColor = surf,
                    borderColor = accentPrimary.copy(alpha = 0.45f)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            Icons.Filled.Schedule,
                            contentDescription = null,
                            tint = accentPrimary,
                            modifier = Modifier.size(26.dp)
                        )
                        Column {
                            Text(
                                text = "SCHEDULED TELEMETRY",
                                style = MaterialTheme.typography.titleLarge,
                                color = onSurf
                            )
                            Text(
                                text = "${uiState.scheduledBeams.count { it.status == ScheduledBeamStatus.PENDING }} ARMED TRANSFERS IN QUEUE",
                                style = MaterialTheme.typography.labelSmall,
                                color = accentSoft
                            )
                        }
                    }
                }

                if (uiState.scheduledBeams.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        CyberSurfaceCard(
                            modifier = Modifier.fillMaxWidth(),
                            containerColor = card,
                            borderColor = outline
                        ) {
                            Column(
                                modifier = Modifier.padding(24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    Icons.Filled.Schedule,
                                    contentDescription = null,
                                    tint = accentPrimary,
                                    modifier = Modifier.size(34.dp)
                                )
                                Text(
                                    text = stringResource(R.string.empty_scheduled_title),
                                    style = MaterialTheme.typography.titleLarge,
                                    color = onSurf
                                )
                                Text(
                                    text = stringResource(R.string.empty_scheduled_body),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = muted
                                )
                            }
                        }
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxSize()
                            .testTag("scheduled_list"),
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(uiState.scheduledBeams, key = { it.id }) { item ->
                            ScheduledBeamCard(
                                item = item,
                                nowMillis = nowMillis,
                                onBeamNow = { viewModel.dispatchNow(item) },
                                onAbort = { viewModel.cancelBeam(item) },
                                onDelete = { viewModel.deleteBeam(item.id) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ScheduledBeamCard(
    item: ScheduledMessageEntity,
    nowMillis: Long,
    onBeamNow: () -> Unit,
    onAbort: () -> Unit,
    onDelete: () -> Unit
) {
    val accentPrimary = MaterialTheme.colorScheme.primary
    val accentSoft = MaterialTheme.colorScheme.onPrimaryContainer
    val card = MaterialTheme.colorScheme.surfaceVariant
    val onSurf = MaterialTheme.colorScheme.onSurface
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val isPending = item.status == ScheduledBeamStatus.PENDING ||
        item.status == ScheduledBeamStatus.AWAITING_HANDOFF
    val statusColor = when (item.status) {
        ScheduledBeamStatus.PENDING -> accentPrimary
        ScheduledBeamStatus.AWAITING_HANDOFF -> WarningAmber
        ScheduledBeamStatus.SENT -> TealSignal
        ScheduledBeamStatus.CANCELLED -> muted
        ScheduledBeamStatus.FAILED -> ErrorCrimson
    }
    val dateText = remember(item.scheduledAtMillis) {
        SimpleDateFormat("MMM d • HH:mm", Locale.getDefault()).format(Date(item.scheduledAtMillis))
    }

    CyberSurfaceCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("scheduled_card_${item.id}"),
        containerColor = card,
        borderColor = statusColor.copy(alpha = 0.6f),
        bracketColor = statusColor
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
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
                    ProtocolBadge(channelType = item.channelType, compact = true)
                    Text(
                        text = item.conversationTitle,
                        style = MaterialTheme.typography.titleMedium,
                        color = onSurf,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Surface(
                    shape = CutCornerShape(4.dp),
                    color = statusColor.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, statusColor.copy(alpha = 0.6f))
                ) {
                    Text(
                        text = item.status.label,
                        style = MaterialTheme.typography.labelSmall,
                        color = statusColor,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                    )
                }
            }

            if (item.channelType == ChannelType.EMAIL && item.subject.isNotBlank()) {
                Text(
                    text = "SUBJ: ${item.subject}",
                    style = MaterialTheme.typography.labelSmall,
                    color = accentSoft
                )
            }

            Text(
                text = item.body.ifBlank { "${item.attachments.size} attachment(s)" },
                style = MaterialTheme.typography.bodyMedium,
                color = onSurf,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = dateText,
                    style = MaterialTheme.typography.labelSmall,
                    color = muted
                )
                if (isPending) {
                    Text(
                        text = formatCountdown(item.scheduledAtMillis, nowMillis),
                        style = MaterialTheme.typography.labelMedium,
                        color = accentPrimary,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            if (!item.errorMessage.isNullOrBlank()) {
                Text(
                    text = item.errorMessage,
                    style = MaterialTheme.typography.bodySmall,
                    color = ErrorCrimson
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (isPending) {
                    Button(
                        onClick = onBeamNow,
                        modifier = Modifier.weight(1f),
                        shape = CutCornerShape(6.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = accentPrimary,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        )
                    ) {
                        Icon(Icons.AutoMirrored.Filled.Send, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.size(6.dp))
                        Text("BEAM NOW")
                    }
                    OutlinedButton(
                        onClick = onAbort,
                        modifier = Modifier.weight(1f),
                        shape = CutCornerShape(6.dp),
                        border = BorderStroke(1.dp, WarningAmber.copy(alpha = 0.6f))
                    ) {
                        Icon(Icons.Filled.Cancel, contentDescription = null, tint = WarningAmber, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.size(6.dp))
                        Text("ABORT", color = WarningAmber)
                    }
                } else {
                    Spacer(Modifier.weight(1f))
                }
                IconButton(onClick = onDelete) {
                    Icon(
                        Icons.Filled.DeleteOutline,
                        contentDescription = "Delete scheduled beam",
                        tint = muted
                    )
                }
            }
        }
    }
}
