package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.MessageEntity
import com.example.model.MessageDeliveryStatus
import com.example.ui.theme.ErrorCrimson
import com.example.ui.theme.LocalBeamCustomization
import com.example.ui.theme.cardShape
import com.example.ui.theme.chipShape

val QuickReactionEmojis = listOf("👍", "❤️", "😂", "😮", "😢", "🙏", "🔥")

private val ExtraReactionEmojis = listOf(
    "🎉", "👏", "💯", "👎", "😡", "🤯", "🤩",
    "🥳", "😎", "🤔", "👀", "⚡", "🚀", "✨",
    "💀", "🫡", "🤝", "🫶", "💔", "✅", "❌",
    "📌", "🎯", "💬", "📸", "🎵", "☕", "🌟"
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun MessageActionSheet(
    message: MessageEntity,
    onDismiss: () -> Unit,
    onReact: (String) -> Unit,
    onCopy: () -> Unit,
    onViewContactInfo: (() -> Unit)? = null,
    onRetry: (() -> Unit)? = null,
    onDelete: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val custom = LocalBeamCustomization.current
    val accentPrimary = MaterialTheme.colorScheme.primary
    val accentContainer = MaterialTheme.colorScheme.primaryContainer
    val surf = MaterialTheme.colorScheme.surface
    val cardSurf = MaterialTheme.colorScheme.surfaceVariant
    val elevated = MaterialTheme.colorScheme.surfaceContainerHigh
    val onSurf = MaterialTheme.colorScheme.onSurface
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val outline = MaterialTheme.colorScheme.outline
    val cardShape = custom.shapeStyle.cardShape(10.dp)

    var showMoreEmojis by remember { mutableStateOf(false) }
    val myActiveEmoji = remember(message.reactions) {
        message.reactions.firstOrNull { it.isFromMe }?.emoji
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
                .padding(horizontal = 18.dp)
                .padding(bottom = 26.dp)
                .testTag("message_action_sheet"),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Google Messages / iMessage-style quick reaction strip
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = custom.shapeStyle.chipShape(24.dp),
                color = surf,
                border = BorderStroke(1.dp, outline)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    QuickReactionEmojis.forEach { emoji ->
                        val selected = myActiveEmoji == emoji
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .background(if (selected) accentContainer else Color.Transparent)
                                .border(
                                    BorderStroke(
                                        if (selected) 1.5.dp else 0.dp,
                                        if (selected) accentPrimary else Color.Transparent
                                    ),
                                    CircleShape
                                )
                                .clickable {
                                    onReact(emoji)
                                    onDismiss()
                                }
                                .testTag("quick_react_$emoji"),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(text = emoji, fontSize = 24.sp)
                        }
                    }

                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(if (showMoreEmojis) accentContainer else elevated)
                            .border(BorderStroke(1.dp, if (showMoreEmojis) accentPrimary else outline), CircleShape)
                            .clickable { showMoreEmojis = !showMoreEmojis }
                            .testTag("more_reactions_button"),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Add,
                            contentDescription = "More reaction emojis",
                            tint = if (showMoreEmojis) accentPrimary else onSurf
                        )
                    }
                }
            }

            AnimatedVisibility(visible = showMoreEmojis) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = cardShape,
                    color = surf,
                    border = BorderStroke(1.dp, outline)
                ) {
                    FlowRow(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(10.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        ExtraReactionEmojis.forEach { emoji ->
                            val selected = myActiveEmoji == emoji
                            Box(
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(CircleShape)
                                    .background(if (selected) accentContainer else Color.Transparent)
                                    .clickable {
                                        onReact(emoji)
                                        onDismiss()
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Text(text = emoji, fontSize = 22.sp)
                            }
                        }
                    }
                }
            }

            // Message preview card
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = cardShape,
                color = surf.copy(alpha = 0.7f),
                border = BorderStroke(1.dp, outline.copy(alpha = 0.7f))
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = "${message.senderName} • ${formatMessageTime(message.timestamp)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = accentPrimary,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = message.body.ifBlank {
                            if (message.attachments.isNotEmpty()) {
                                "${message.attachments.size} media attachment(s)"
                            } else {
                                "(Empty message)"
                            }
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = muted,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            // Action rows
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (message.body.isNotBlank() || message.subject.isNotBlank()) {
                    MessageActionRow(
                        icon = Icons.Filled.ContentCopy,
                        label = "Copy message text",
                        tint = accentPrimary,
                        onClick = {
                            onCopy()
                            onDismiss()
                        },
                        modifier = Modifier.testTag("copy_message_button")
                    )
                }

                if (onViewContactInfo != null) {
                    MessageActionRow(
                        icon = Icons.Filled.Person,
                        label = "Contact info (${message.senderName})",
                        tint = onSurf,
                        onClick = {
                            onDismiss()
                            onViewContactInfo()
                        },
                        modifier = Modifier.testTag("message_contact_info_button")
                    )
                }

                if (message.status == MessageDeliveryStatus.FAILED && onRetry != null) {
                    MessageActionRow(
                        icon = Icons.Filled.Refresh,
                        label = "Retry transmission",
                        tint = accentPrimary,
                        onClick = {
                            onDismiss()
                            onRetry()
                        },
                        modifier = Modifier.testTag("action_retry_message_button")
                    )
                }

                MessageActionRow(
                    icon = Icons.Filled.DeleteOutline,
                    label = "Delete message",
                    tint = ErrorCrimson,
                    onClick = {
                        onDelete()
                        onDismiss()
                    },
                    modifier = Modifier.testTag("delete_message_button")
                )
            }
            Spacer(Modifier.height(2.dp))
        }
    }
}

@Composable
private fun MessageActionRow(
    icon: ImageVector,
    label: String,
    tint: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val custom = LocalBeamCustomization.current
    val surf = MaterialTheme.colorScheme.surface
    val outline = MaterialTheme.colorScheme.outline
    val shape = custom.shapeStyle.cardShape(8.dp)

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .height(50.dp)
            .clip(shape)
            .clickable(onClick = onClick),
        shape = shape,
        color = surf,
        border = BorderStroke(1.dp, outline)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size(20.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.titleSmall,
                color = tint,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}
