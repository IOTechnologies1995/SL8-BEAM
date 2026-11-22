package com.example.ui.components

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Wallpaper
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.model.BeamWallpaperPreset
import com.example.model.ChannelType
import com.example.model.ChannelWallpaperConfig
import com.example.ui.theme.LocalBeamCustomization
import com.example.ui.theme.cardShape
import com.example.ui.theme.chipShape
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun ChannelWallpaperBackground(
    channelType: ChannelType,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    val custom = LocalBeamCustomization.current
    val wallpaper = custom.wallpaperFor(channelType)

    if (wallpaper.preset == BeamWallpaperPreset.DEFAULT_HUD && wallpaper.customImageUri.isNullOrBlank()) {
        BeamHudBackground(modifier = modifier, content = content)
    } else {
        Box(modifier = modifier.fillMaxSize()) {
            WallpaperSurfaceLayer(
                wallpaper = wallpaper,
                accentColor = MaterialTheme.colorScheme.primary,
                secondaryColor = MaterialTheme.colorScheme.onPrimaryContainer,
                baseBackground = MaterialTheme.colorScheme.background,
                surfaceColor = MaterialTheme.colorScheme.surface,
                gridColor = MaterialTheme.colorScheme.outlineVariant,
                isLightTheme = custom.colorTheme.isLight,
                modifier = Modifier.fillMaxSize()
            )
            content()
        }
    }
}

@Composable
fun WallpaperSurfaceLayer(
    wallpaper: ChannelWallpaperConfig,
    accentColor: Color,
    secondaryColor: Color,
    baseBackground: Color,
    surfaceColor: Color,
    gridColor: Color,
    isLightTheme: Boolean,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scrimColor = if (isLightTheme) surfaceColor else baseBackground

    Box(
        modifier = modifier.background(
            Brush.verticalGradient(listOf(baseBackground, surfaceColor, baseBackground))
        )
    ) {
        when (wallpaper.preset) {
            BeamWallpaperPreset.CUSTOM_PHOTO -> {
                if (!wallpaper.customImageUri.isNullOrBlank()) {
                    AsyncImage(
                        model = ImageRequest.Builder(context)
                            .data(wallpaper.customImageUri)
                            .crossfade(true)
                            .build(),
                        contentDescription = "Custom channel wallpaper",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(scrimColor.copy(alpha = wallpaper.dimAlpha.coerceIn(0.10f, 0.85f)))
                    )
                } else {
                    DrawProceduralWallpaper(
                        preset = BeamWallpaperPreset.CYBER_GRID,
                        accent = accentColor,
                        secondary = secondaryColor,
                        baseBackground = baseBackground,
                        gridColor = gridColor,
                        isLightTheme = isLightTheme,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }

            else -> {
                DrawProceduralWallpaper(
                    preset = wallpaper.preset,
                    accent = accentColor,
                    secondary = secondaryColor,
                    baseBackground = baseBackground,
                    gridColor = gridColor,
                    isLightTheme = isLightTheme,
                    modifier = Modifier.fillMaxSize()
                )
                if (wallpaper.preset != BeamWallpaperPreset.DEFAULT_HUD) {
                    val overlayAlpha = (wallpaper.dimAlpha * 0.45f).coerceIn(0.04f, 0.45f)
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(scrimColor.copy(alpha = overlayAlpha))
                    )
                }
            }
        }
    }
}

@Composable
private fun DrawProceduralWallpaper(
    preset: BeamWallpaperPreset,
    accent: Color,
    secondary: Color,
    baseBackground: Color,
    gridColor: Color,
    isLightTheme: Boolean,
    modifier: Modifier = Modifier
) {
    val lineIntensity = if (isLightTheme) 0.34f else 0.28f
    val glowIntensity = if (isLightTheme) 0.16f else 0.24f

    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        if (w <= 0f || h <= 0f) return@Canvas

        when (preset) {
            BeamWallpaperPreset.DEFAULT_HUD -> {
                val step = 44.dp.toPx()
                var x = 0f
                while (x < w) {
                    drawLine(gridColor.copy(alpha = 0.48f), Offset(x, 0f), Offset(x, h), 0.8f)
                    x += step
                }
                var y = 0f
                while (y < h) {
                    drawLine(gridColor.copy(alpha = 0.38f), Offset(0f, y), Offset(w, y), 0.8f)
                    y += step
                }
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(accent.copy(alpha = glowIntensity * 0.65f), Color.Transparent),
                        center = Offset(w * 0.88f, h * 0.08f),
                        radius = size.maxDimension * 0.45f
                    ),
                    radius = size.maxDimension * 0.45f,
                    center = Offset(w * 0.88f, h * 0.08f)
                )
            }

            BeamWallpaperPreset.CYBER_GRID -> {
                val horizonY = h * 0.38f
                drawRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            accent.copy(alpha = glowIntensity * 0.7f),
                            baseBackground.copy(alpha = 0.2f),
                            accent.copy(alpha = glowIntensity * 0.45f)
                        )
                    )
                )
                // Horizon laser line
                drawLine(
                    color = accent.copy(alpha = 0.62f),
                    start = Offset(0f, horizonY),
                    end = Offset(w, horizonY),
                    strokeWidth = 2.2f
                )
                // Perspective rays radiating from horizon center
                val vanish = Offset(w * 0.5f, horizonY)
                for (i in -6..6) {
                    val bottomX = w * 0.5f + i * (w * 0.22f)
                    drawLine(
                        color = accent.copy(alpha = lineIntensity),
                        start = vanish,
                        end = Offset(bottomX, h),
                        strokeWidth = 1.2f
                    )
                }
                // Perspective horizontal depth lines
                for (row in 1..10) {
                    val t = (row / 10f) * (row / 10f)
                    val y = horizonY + (h - horizonY) * t
                    drawLine(
                        color = accent.copy(alpha = lineIntensity * (0.4f + t * 0.6f)),
                        start = Offset(0f, y),
                        end = Offset(w, y),
                        strokeWidth = 1.1f
                    )
                }
                // Subtle upper telemetry bars
                val step = 34.dp.toPx()
                var topY = step
                while (topY < horizonY) {
                    drawLine(
                        color = gridColor.copy(alpha = 0.32f),
                        start = Offset(0f, topY),
                        end = Offset(w, topY),
                        strokeWidth = 0.8f
                    )
                    topY += step
                }
            }

            BeamWallpaperPreset.AURORA_WAVE -> {
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(accent.copy(alpha = glowIntensity * 1.15f), Color.Transparent),
                        center = Offset(w * 0.2f, h * 0.25f),
                        radius = size.maxDimension * 0.62f
                    ),
                    radius = size.maxDimension * 0.62f,
                    center = Offset(w * 0.2f, h * 0.25f)
                )
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(secondary.copy(alpha = glowIntensity), Color.Transparent),
                        center = Offset(w * 0.85f, h * 0.72f),
                        radius = size.maxDimension * 0.58f
                    ),
                    radius = size.maxDimension * 0.58f,
                    center = Offset(w * 0.85f, h * 0.72f)
                )
                for (wave in 0..4) {
                    val baseY = h * (0.22f + wave * 0.14f)
                    val path = Path().apply {
                        moveTo(0f, baseY)
                        cubicTo(
                            w * 0.32f,
                            baseY - h * (0.09f - wave * 0.01f),
                            w * 0.68f,
                            baseY + h * (0.10f - wave * 0.01f),
                            w,
                            baseY - h * 0.03f
                        )
                    }
                    drawPath(
                        path = path,
                        color = (if (wave % 2 == 0) accent else secondary).copy(alpha = 0.26f - wave * 0.03f),
                        style = Stroke(width = (3.5f - wave * 0.4f).dp.toPx())
                    )
                }
            }

            BeamWallpaperPreset.HEX_MATRIX -> {
                val radius = 26.dp.toPx()
                val hexWidth = radius * 1.732f
                val vertDist = radius * 1.5f
                var row = 0
                var y = -radius
                while (y < h + radius) {
                    val xOffset = if (row % 2 == 0) 0f else hexWidth / 2f
                    var col = 0
                    var x = -hexWidth + xOffset
                    while (x < w + hexWidth) {
                        val path = Path()
                        for (v in 0 until 6) {
                            val angle = (PI / 3.0 * v) - PI / 6.0
                            val px = x + radius * cos(angle).toFloat()
                            val py = y + radius * sin(angle).toFloat()
                            if (v == 0) path.moveTo(px, py) else path.lineTo(px, py)
                        }
                        path.close()
                        val highlight = ((row * 7 + col * 13) % 11 == 0)
                        if (highlight) {
                            drawPath(path = path, color = accent.copy(alpha = 0.10f))
                        }
                        drawPath(
                            path = path,
                            color = if (highlight) accent.copy(alpha = 0.42f) else gridColor.copy(alpha = 0.55f),
                            style = Stroke(width = 1.1f)
                        )
                        x += hexWidth
                        col++
                    }
                    y += vertDist
                    row++
                }
            }

            BeamWallpaperPreset.STARFIELD_VOID -> {
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(accent.copy(alpha = glowIntensity * 0.85f), Color.Transparent),
                        center = Offset(w * 0.72f, h * 0.22f),
                        radius = size.maxDimension * 0.5f
                    ),
                    radius = size.maxDimension * 0.5f,
                    center = Offset(w * 0.72f, h * 0.22f)
                )
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(secondary.copy(alpha = glowIntensity * 0.65f), Color.Transparent),
                        center = Offset(w * 0.22f, h * 0.78f),
                        radius = size.maxDimension * 0.48f
                    ),
                    radius = size.maxDimension * 0.48f,
                    center = Offset(w * 0.22f, h * 0.78f)
                )
                val starPoints = mutableListOf<Offset>()
                for (i in 1..68) {
                    val fx = ((i * 73 % 97) + 1.5f) / 100f
                    val fy = ((i * 41 % 93) + 3.0f) / 100f
                    val pos = Offset(w * fx, h * fy)
                    if (i % 7 == 0) starPoints.add(pos)
                    val r = if (i % 9 == 0) 2.6f else if (i % 3 == 0) 1.7f else 1.1f
                    val starColor = if (i % 5 == 0) accent else secondary
                    drawCircle(
                        color = starColor.copy(alpha = if (i % 9 == 0) 0.75f else 0.45f),
                        radius = r,
                        center = pos
                    )
                }
                for (i in 0 until starPoints.size - 1) {
                    drawLine(
                        color = accent.copy(alpha = 0.16f),
                        start = starPoints[i],
                        end = starPoints[i + 1],
                        strokeWidth = 1f
                    )
                }
            }

            BeamWallpaperPreset.CIRCUIT_PULSE -> {
                val cell = 48.dp.toPx()
                val cols = (w / cell).toInt().coerceAtLeast(3)
                val rows = (h / cell).toInt().coerceAtLeast(4)
                for (r in 0..rows) {
                    for (c in 0..cols) {
                        val seed = (r * 31 + c * 17) % 9
                        val sx = c * cell
                        val sy = r * cell
                        val traceColor = if (seed == 0 || seed == 4) {
                            accent.copy(alpha = 0.36f)
                        } else {
                            gridColor.copy(alpha = 0.52f)
                        }
                        when (seed % 3) {
                            0 -> {
                                drawLine(traceColor, Offset(sx, sy), Offset(sx + cell * 0.6f, sy), 1.4f)
                                drawLine(traceColor, Offset(sx + cell * 0.6f, sy), Offset(sx + cell, sy + cell * 0.4f), 1.4f)
                            }
                            1 -> {
                                drawLine(traceColor, Offset(sx, sy), Offset(sx, sy + cell * 0.65f), 1.4f)
                                drawLine(traceColor, Offset(sx, sy + cell * 0.65f), Offset(sx + cell * 0.35f, sy + cell), 1.4f)
                            }
                            else -> {
                                drawLine(traceColor, Offset(sx, sy + cell * 0.5f), Offset(sx + cell * 0.5f, sy), 1.2f)
                            }
                        }
                        if (seed == 0 || seed == 4) {
                            drawCircle(color = accent.copy(alpha = 0.52f), radius = 3.2f, center = Offset(sx, sy))
                            drawCircle(color = baseBackground, radius = 1.4f, center = Offset(sx, sy))
                        }
                    }
                }
            }

            BeamWallpaperPreset.SIGNAL_RINGS -> {
                val center = Offset(w * 0.5f, h * 0.46f)
                val maxR = size.maxDimension * 0.68f
                val ringCount = 8
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(accent.copy(alpha = glowIntensity * 0.9f), Color.Transparent),
                        center = center,
                        radius = maxR * 0.75f
                    ),
                    radius = maxR * 0.75f,
                    center = center
                )
                for (i in 1..ringCount) {
                    val r = maxR * (i / ringCount.toFloat())
                    drawCircle(
                        color = accent.copy(alpha = (0.42f - i * 0.038f).coerceAtLeast(0.08f)),
                        radius = r,
                        center = center,
                        style = Stroke(width = if (i % 2 == 0) 1.5f else 1f)
                    )
                }
                // Crosshair axes
                drawLine(accent.copy(alpha = 0.16f), Offset(0f, center.y), Offset(w, center.y), 1f)
                drawLine(accent.copy(alpha = 0.16f), Offset(center.x, 0f), Offset(center.x, h), 1f)
            }

            BeamWallpaperPreset.CUSTOM_PHOTO -> Unit
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ChannelWallpaperPickerDialog(
    channelType: ChannelType,
    currentConfig: ChannelWallpaperConfig,
    onSelectPreset: (BeamWallpaperPreset) -> Unit,
    onPickCustomPhoto: (Uri) -> Unit,
    onDimChanged: (Float) -> Unit,
    onReset: () -> Unit,
    onDismiss: () -> Unit
) {
    val custom = LocalBeamCustomization.current
    val accent = MaterialTheme.colorScheme.primary
    val onSurf = MaterialTheme.colorScheme.onSurface
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val cardColor = MaterialTheme.colorScheme.surfaceVariant
    val outline = MaterialTheme.colorScheme.outline
    val chipShape = custom.shapeStyle.chipShape(6.dp)

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            onPickCustomPhoto(uri)
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = cardColor,
        shape = custom.shapeStyle.cardShape(12.dp),
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Filled.Wallpaper, contentDescription = null, tint = accent)
                Column {
                    Text(
                        text = "${channelType.protocolTag} CHANNEL WALLPAPER",
                        style = MaterialTheme.typography.titleMedium,
                        color = onSurf,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Applies to all ${channelType.displayName} chats",
                        style = MaterialTheme.typography.labelSmall,
                        color = muted
                    )
                }
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Live Mini Preview
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(104.dp)
                        .clip(custom.shapeStyle.cardShape(8.dp))
                        .border(BorderStroke(1.dp, accent.copy(alpha = 0.55f)), custom.shapeStyle.cardShape(8.dp))
                ) {
                    WallpaperSurfaceLayer(
                        wallpaper = currentConfig,
                        accentColor = accent,
                        secondaryColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        baseBackground = MaterialTheme.colorScheme.background,
                        surfaceColor = MaterialTheme.colorScheme.surface,
                        gridColor = MaterialTheme.colorScheme.outlineVariant,
                        isLightTheme = custom.colorTheme.isLight,
                        modifier = Modifier.fillMaxSize()
                    )
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(10.dp),
                        verticalArrangement = Arrangement.SpaceBetween
                    ) {
                        Box(
                            modifier = Modifier
                                .clip(chipShape)
                                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.92f))
                                .border(BorderStroke(1.dp, outline), chipShape)
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text = "Incoming ${channelType.protocolTag} signal",
                                style = MaterialTheme.typography.labelSmall,
                                color = onSurf
                            )
                        }
                        Box(
                            modifier = Modifier
                                .align(Alignment.End)
                                .clip(chipShape)
                                .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.94f))
                                .border(BorderStroke(1.dp, accent.copy(alpha = 0.7f)), chipShape)
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text = currentConfig.preset.label,
                                style = MaterialTheme.typography.labelSmall,
                                color = onSurf,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }

                // Preset grid
                val selectablePresets = BeamWallpaperPreset.entries.filter { it != BeamWallpaperPreset.CUSTOM_PHOTO }
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    selectablePresets.forEach { preset ->
                        val selected = currentConfig.preset == preset
                        WallpaperPresetMiniChip(
                            preset = preset,
                            selected = selected,
                            onClick = { onSelectPreset(preset) },
                            modifier = Modifier.testTag("dialog_wallpaper_${preset.name.lowercase()}")
                        )
                    }
                }

                // Custom Device Photo Button (Zero-Permission Photo Picker)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = {
                            photoPicker.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("dialog_pick_wallpaper_photo_button"),
                        shape = chipShape,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = accent,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        )
                    ) {
                        Icon(Icons.Filled.Image, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("PICK PHOTO", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                    }
                    OutlinedButton(
                        onClick = onReset,
                        modifier = Modifier.testTag("dialog_reset_wallpaper_button"),
                        shape = chipShape,
                        border = BorderStroke(1.dp, outline)
                    ) {
                        Icon(Icons.Filled.RestartAlt, contentDescription = "Reset wallpaper", tint = onSurf, modifier = Modifier.size(16.dp))
                    }
                }

                if (currentConfig.preset != BeamWallpaperPreset.DEFAULT_HUD) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "READABILITY DIM OVERLAY",
                                style = MaterialTheme.typography.labelSmall,
                                color = muted
                            )
                            Text(
                                text = "${(currentConfig.dimAlpha * 100).toInt()}%",
                                style = MaterialTheme.typography.labelSmall,
                                color = accent,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Slider(
                            value = currentConfig.dimAlpha,
                            onValueChange = onDimChanged,
                            valueRange = 0.12f..0.82f,
                            colors = SliderDefaults.colors(
                                thumbColor = accent,
                                activeTrackColor = accent
                            )
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("DONE", color = accent, fontWeight = FontWeight.Bold)
            }
        }
    )
}

@Composable
fun WallpaperPresetMiniChip(
    preset: BeamWallpaperPreset,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val custom = LocalBeamCustomization.current
    val accent = MaterialTheme.colorScheme.primary
    val shape = custom.shapeStyle.chipShape(6.dp)

    Box(
        modifier = modifier
            .width(92.dp)
            .height(62.dp)
            .clip(shape)
            .border(
                BorderStroke(if (selected) 1.8.dp else 1.dp, if (selected) accent else MaterialTheme.colorScheme.outline),
                shape
            )
            .clickable(onClick = onClick)
    ) {
        WallpaperSurfaceLayer(
            wallpaper = ChannelWallpaperConfig(preset = preset, dimAlpha = 0.25f),
            accentColor = accent,
            secondaryColor = MaterialTheme.colorScheme.onPrimaryContainer,
            baseBackground = MaterialTheme.colorScheme.background,
            surfaceColor = MaterialTheme.colorScheme.surface,
            gridColor = MaterialTheme.colorScheme.outlineVariant,
            isLightTheme = custom.colorTheme.isLight,
            modifier = Modifier.fillMaxSize()
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.BottomCenter)
                .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.84f))
                .padding(horizontal = 5.dp, vertical = 3.dp)
        ) {
            Text(
                text = preset.label,
                style = MaterialTheme.typography.labelSmall,
                color = if (selected) accent else MaterialTheme.colorScheme.onSurface,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        if (selected) {
            Icon(
                imageVector = Icons.Filled.CheckCircle,
                contentDescription = "Selected wallpaper",
                tint = accent,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(4.dp)
                    .size(14.dp)
            )
        }
    }
}
