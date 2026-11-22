package com.example.ui.components

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.foundation.Image
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Message
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.Hub
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Mail
import androidx.compose.material.icons.filled.Mms
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Sms
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextFieldColors
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.model.AttachmentItem
import com.example.model.ChannelType
import com.example.ui.theme.CoolGrey
import com.example.ui.theme.CyanLaser
import com.example.ui.theme.CyanPulse
import com.example.ui.theme.GridCarbon
import com.example.ui.theme.GunmetalCard
import com.example.ui.theme.LocalBeamCustomization
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.ProtocolDiscordColor
import com.example.ui.theme.ProtocolEmailColor
import com.example.ui.theme.ProtocolMessengerColor
import com.example.ui.theme.ProtocolMmsColor
import com.example.ui.theme.ProtocolRcsColor
import com.example.ui.theme.ProtocolSmsColor
import com.example.ui.theme.PureWhite
import com.example.ui.theme.SlateSurface
import com.example.ui.theme.SteelHairline
import com.example.ui.theme.TitaniumWhite
import com.example.ui.theme.VoidBlack
import com.example.ui.theme.cardShape
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

@Composable
fun BeamHudBackground(
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    val custom = LocalBeamCustomization.current
    val primaryGlow = MaterialTheme.colorScheme.primary
    val secondaryGlow = MaterialTheme.colorScheme.onPrimaryContainer
    val bg = MaterialTheme.colorScheme.background
    val surf = MaterialTheme.colorScheme.surface
    val gridLine = MaterialTheme.colorScheme.outlineVariant

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(bg, surf, bg)
                )
            )
    ) {
        if (custom.showHudGrid) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val step = 44.dp.toPx()
                var x = 0f
                while (x < size.width) {
                    drawLine(
                        color = gridLine.copy(alpha = 0.52f),
                        start = Offset(x, 0f),
                        end = Offset(x, size.height),
                        strokeWidth = 0.8f
                    )
                    x += step
                }
                var y = 0f
                while (y < size.height) {
                    drawLine(
                        color = gridLine.copy(alpha = 0.42f),
                        start = Offset(0f, y),
                        end = Offset(size.width, y),
                        strokeWidth = 0.8f
                    )
                    y += step
                }
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(primaryGlow.copy(alpha = 0.14f), Color.Transparent),
                        center = Offset(size.width * 0.9f, size.height * 0.06f),
                        radius = size.maxDimension * 0.45f
                    ),
                    radius = size.maxDimension * 0.45f,
                    center = Offset(size.width * 0.9f, size.height * 0.06f)
                )
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(secondaryGlow.copy(alpha = 0.07f), Color.Transparent),
                        center = Offset(size.width * 0.1f, size.height * 0.92f),
                        radius = size.maxDimension * 0.40f
                    ),
                    radius = size.maxDimension * 0.40f,
                    center = Offset(size.width * 0.1f, size.height * 0.92f)
                )
            }
        }
        content()
    }
}

@Composable
fun BeamSignalOrb(
    modifier: Modifier = Modifier,
    size: Dp = 10.dp,
    color: Color = MaterialTheme.colorScheme.primary,
    animate: Boolean = true
) {
    val alpha = if (animate) {
        val transition = rememberInfiniteTransition(label = "beam_orb")
        val pulse by transition.animateFloat(
            initialValue = 0.35f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(1100, easing = LinearEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "orb_alpha"
        )
        pulse
    } else {
        1f
    }

    Canvas(modifier = modifier.size(size)) {
        drawCircle(color = color.copy(alpha = alpha * 0.32f), radius = this.size.minDimension / 2f)
        drawCircle(color = color.copy(alpha = alpha), radius = this.size.minDimension / 3.4f)
    }
}

@Composable
fun CyberSurfaceCard(
    modifier: Modifier = Modifier,
    shape: Shape? = null,
    containerColor: Color = MaterialTheme.colorScheme.surfaceVariant,
    borderColor: Color = MaterialTheme.colorScheme.outline,
    bracketColor: Color = MaterialTheme.colorScheme.primary,
    showBrackets: Boolean = true,
    onClick: (() -> Unit)? = null,
    content: @Composable BoxScope.() -> Unit
) {
    val custom = LocalBeamCustomization.current
    val resolvedShape = shape ?: custom.shapeStyle.cardShape(10.dp)
    val cardModifier = modifier
        .clip(resolvedShape)
        .background(containerColor)
        .border(BorderStroke(1.dp, borderColor), resolvedShape)
        .then(
            if (showBrackets) {
                Modifier.drawBehind {
                    val len = 10.dp.toPx()
                    val stroke = 1.6.dp.toPx()
                    val c = bracketColor.copy(alpha = 0.85f)
                    // Top-right corner bracket
                    drawLine(c, Offset(size.width - len, 1.dp.toPx()), Offset(size.width - 1.dp.toPx(), 1.dp.toPx()), stroke)
                    drawLine(c, Offset(size.width - 1.dp.toPx(), 1.dp.toPx()), Offset(size.width - 1.dp.toPx(), len), stroke)
                    // Bottom-left corner bracket
                    drawLine(c, Offset(1.dp.toPx(), size.height - len), Offset(1.dp.toPx(), size.height - 1.dp.toPx()), stroke)
                    drawLine(c, Offset(1.dp.toPx(), size.height - 1.dp.toPx()), Offset(len, size.height - 1.dp.toPx()), stroke)
                }
            } else {
                Modifier
            }
        )
        .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)

    Box(modifier = cardModifier, content = content)
}

fun ChannelType.accentColor(): Color = when (this) {
    ChannelType.SMS -> ProtocolSmsColor
    ChannelType.MMS -> ProtocolMmsColor
    ChannelType.RCS -> ProtocolRcsColor
    ChannelType.EMAIL -> ProtocolEmailColor
    ChannelType.DISCORD -> ProtocolDiscordColor
    ChannelType.MESSENGER -> ProtocolMessengerColor
}

fun ChannelType.iconVector(): ImageVector = when (this) {
    ChannelType.SMS -> Icons.Filled.Sms
    ChannelType.MMS -> Icons.Filled.Mms
    ChannelType.RCS -> Icons.Filled.Bolt
    ChannelType.EMAIL -> Icons.Filled.Mail
    ChannelType.DISCORD -> Icons.Filled.Hub
    ChannelType.MESSENGER -> Icons.AutoMirrored.Filled.Message
}

@Composable
fun ProtocolBadge(
    channelType: ChannelType,
    modifier: Modifier = Modifier,
    compact: Boolean = false
) {
    val isLight = LocalBeamCustomization.current.colorTheme.isLight
    val accent = if (isLight && channelType == ChannelType.EMAIL) {
        MaterialTheme.colorScheme.onSurface
    } else if (isLight) {
        MaterialTheme.colorScheme.primary
    } else {
        channelType.accentColor()
    }
    val shape = CutCornerShape(topStart = 5.dp, bottomEnd = 5.dp)
    Surface(
        modifier = modifier,
        shape = shape,
        color = accent.copy(alpha = 0.13f),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.65f))
    ) {
        Row(
            modifier = Modifier.padding(
                horizontal = if (compact) 6.dp else 8.dp,
                vertical = if (compact) 2.dp else 4.dp
            ),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = channelType.iconVector(),
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(if (compact) 11.dp else 13.dp)
            )
            Text(
                text = channelType.protocolTag,
                style = MaterialTheme.typography.labelSmall,
                color = accent,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
fun AttachmentChip(
    attachment: AttachmentItem,
    onClick: (() -> Unit)? = null,
    onRemove: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val accent = MaterialTheme.colorScheme.primary
    val surf = MaterialTheme.colorScheme.surface
    val elevated = MaterialTheme.colorScheme.surfaceContainerHigh
    val onSurf = MaterialTheme.colorScheme.onSurface
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val shape = CutCornerShape(topStart = 6.dp, bottomEnd = 6.dp)
    Surface(
        modifier = modifier
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
        shape = shape,
        color = elevated,
        border = BorderStroke(1.dp, accent.copy(alpha = 0.45f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (attachment.isImage) {
                val context = LocalContext.current
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CutCornerShape(4.dp))
                        .background(surf)
                        .border(BorderStroke(1.dp, accent.copy(alpha = 0.4f)), CutCornerShape(4.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Filled.Image,
                        contentDescription = null,
                        tint = accent.copy(alpha = 0.65f),
                        modifier = Modifier.size(18.dp)
                    )
                    AsyncImage(
                        model = ImageRequest.Builder(context)
                            .data(attachment.uriString)
                            .crossfade(true)
                            .build(),
                        contentDescription = attachment.displayName,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            } else if (attachment.isVideo) {
                val videoFrame = rememberVideoThumbnail(attachment.uriString)
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CutCornerShape(4.dp))
                        .background(surf)
                        .border(BorderStroke(1.dp, accent.copy(alpha = 0.45f)), CutCornerShape(4.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    if (videoFrame != null) {
                        Image(
                            bitmap = videoFrame.asImageBitmap(),
                            contentDescription = attachment.displayName,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Filled.Videocam,
                            contentDescription = null,
                            tint = accent.copy(alpha = 0.55f),
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Box(
                        modifier = Modifier
                            .size(18.dp)
                            .background(VoidBlack.copy(alpha = 0.72f), CutCornerShape(3.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Filled.PlayArrow,
                            contentDescription = null,
                            tint = accent,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }
            } else {
                Icon(
                    imageVector = Icons.Filled.AttachFile,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(16.dp)
                )
            }
            Column(modifier = Modifier.width(120.dp)) {
                Text(
                    text = attachment.displayName,
                    style = MaterialTheme.typography.labelSmall,
                    color = onSurf,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = formatFileSize(attachment.sizeBytes),
                    style = MaterialTheme.typography.labelSmall,
                    color = muted
                )
            }
            if (onRemove != null) {
                IconButton(
                    onClick = onRemove,
                    modifier = Modifier.size(28.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = "Remove attachment",
                        tint = onSurf,
                        modifier = Modifier.size(14.dp)
                    )
                }
            }
        }
    }
}

@Composable
fun ScheduleBeamDialog(
    initialMillis: Long = System.currentTimeMillis() + 15 * 60_000L,
    onDismiss: () -> Unit,
    onConfirm: (Long) -> Unit
) {
    val context = LocalContext.current
    var selectedMillis by remember { mutableLongStateOf(initialMillis) }

    val formattedTime = remember(selectedMillis) {
        SimpleDateFormat("EEE, MMM d • HH:mm", Locale.getDefault()).format(Date(selectedMillis))
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = GunmetalCard,
        shape = CutCornerShape(topStart = 12.dp, bottomEnd = 12.dp),
        titleContentColor = PureWhite,
        textContentColor = TitaniumWhite,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Filled.Schedule, contentDescription = null, tint = CyanPulse)
                Text(
                    text = "ARM SCHEDULED BEAM",
                    style = MaterialTheme.typography.titleMedium,
                    color = PureWhite
                )
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                CyberSurfaceCard(
                    modifier = Modifier.fillMaxWidth(),
                    containerColor = ObsidianSurface,
                    borderColor = CyanPulse.copy(alpha = 0.55f)
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text(
                            text = "TARGET DISPATCH WINDOW",
                            style = MaterialTheme.typography.labelSmall,
                            color = CyanPulse
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = formattedTime,
                            style = MaterialTheme.typography.titleMedium,
                            color = PureWhite
                        )
                    }
                }

                Text(
                    text = "Quick offsets:",
                    style = MaterialTheme.typography.labelMedium,
                    color = CoolGrey
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(
                        "+1m" to 60_000L,
                        "+15m" to 15 * 60_000L,
                        "+1h" to 60 * 60_000L,
                        "+3h" to 3 * 60 * 60_000L
                    ).forEach { (label, offset) ->
                        FilterChip(
                            selected = false,
                            onClick = { selectedMillis = System.currentTimeMillis() + offset },
                            label = { Text(label, style = MaterialTheme.typography.labelMedium) },
                            shape = CutCornerShape(4.dp),
                            colors = FilterChipDefaults.filterChipColors(
                                containerColor = SlateSurface,
                                labelColor = CyanLaser
                            )
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            val cal = Calendar.getInstance().apply { timeInMillis = selectedMillis }
                            DatePickerDialog(
                                context,
                                { _, y, m, d ->
                                    cal.set(Calendar.YEAR, y)
                                    cal.set(Calendar.MONTH, m)
                                    cal.set(Calendar.DAY_OF_MONTH, d)
                                    selectedMillis = cal.timeInMillis
                                },
                                cal.get(Calendar.YEAR),
                                cal.get(Calendar.MONTH),
                                cal.get(Calendar.DAY_OF_MONTH)
                            ).show()
                        },
                        modifier = Modifier.weight(1f),
                        shape = CutCornerShape(6.dp),
                        border = BorderStroke(1.dp, SteelHairline)
                    ) {
                        Text("PICK DATE", color = PureWhite, style = MaterialTheme.typography.labelMedium)
                    }
                    OutlinedButton(
                        onClick = {
                            val cal = Calendar.getInstance().apply { timeInMillis = selectedMillis }
                            TimePickerDialog(
                                context,
                                { _, hour, minute ->
                                    cal.set(Calendar.HOUR_OF_DAY, hour)
                                    cal.set(Calendar.MINUTE, minute)
                                    cal.set(Calendar.SECOND, 0)
                                    selectedMillis = cal.timeInMillis
                                },
                                cal.get(Calendar.HOUR_OF_DAY),
                                cal.get(Calendar.MINUTE),
                                true
                            ).show()
                        },
                        modifier = Modifier.weight(1f),
                        shape = CutCornerShape(6.dp),
                        border = BorderStroke(1.dp, SteelHairline)
                    ) {
                        Text("PICK TIME", color = PureWhite, style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(selectedMillis) },
                modifier = Modifier.testTag("confirm_schedule_button"),
                shape = CutCornerShape(6.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = CyanPulse,
                    contentColor = VoidBlack
                )
            ) {
                Text("ARM BEAM")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("CANCEL", color = CoolGrey)
            }
        }
    )
}

@Composable
fun beamFieldColors(): TextFieldColors = OutlinedTextFieldDefaults.colors(
    focusedTextColor = MaterialTheme.colorScheme.onSurface,
    unfocusedTextColor = MaterialTheme.colorScheme.onSurface,
    focusedContainerColor = MaterialTheme.colorScheme.surface,
    unfocusedContainerColor = MaterialTheme.colorScheme.surface,
    focusedBorderColor = MaterialTheme.colorScheme.primary,
    unfocusedBorderColor = MaterialTheme.colorScheme.outline,
    cursorColor = MaterialTheme.colorScheme.primary,
    focusedLabelColor = MaterialTheme.colorScheme.primary,
    unfocusedLabelColor = MaterialTheme.colorScheme.onSurfaceVariant,
    focusedPlaceholderColor = MaterialTheme.colorScheme.onSurfaceVariant,
    unfocusedPlaceholderColor = MaterialTheme.colorScheme.onSurfaceVariant
)

fun formatRelativeTimestamp(timestamp: Long): String {
    val diff = System.currentTimeMillis() - timestamp
    return when {
        diff < 60_000L -> "NOW"
        diff < 3_600_000L -> "${diff / 60_000L}m"
        diff < 86_400_000L -> SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(timestamp))
        else -> SimpleDateFormat("MMM d", Locale.getDefault()).format(Date(timestamp))
    }
}

fun formatMessageTime(timestamp: Long): String =
    SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(timestamp))

fun formatCountdown(targetMillis: Long, nowMillis: Long = System.currentTimeMillis()): String {
    val diff = (targetMillis - nowMillis).coerceAtLeast(0L)
    if (diff == 0L) return "T-00:00:00"
    val totalSecs = diff / 1000L
    val hours = totalSecs / 3600L
    val mins = (totalSecs % 3600L) / 60L
    val secs = totalSecs % 60L
    return String.format(Locale.US, "T-%02d:%02d:%02d", hours, mins, secs)
}

fun formatFileSize(bytes: Long): String = when {
    bytes <= 0L -> "File"
    bytes < 1024L -> "$bytes B"
    bytes < 1024L * 1024L -> "${bytes / 1024L} KB"
    else -> String.format(Locale.US, "%.1f MB", bytes / (1024f * 1024f))
}
