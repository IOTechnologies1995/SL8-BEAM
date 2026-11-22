package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Backspace
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.LocalBeamCustomization
import com.example.ui.theme.chipShape

enum class EmojiEmoticonCategory(val label: String, val isWideText: Boolean = false) {
    RECENT("RECENT"),
    FACES("FACES"),
    REACTIONS("REACTIONS"),
    SCIFI("TECH & HUD"),
    OBJECTS("LIFE"),
    EMOTICONS("EMOTICONS", isWideText = true)
}

object EmojiEmoticonCatalog {
    val defaultRecents: List<String> = listOf(
        "😀", "😂", "🔥", "👍", "❤️", "🚀", "😎", "✨",
        "🙌", "💯", "🤖", "⚡", ":-)", "¯\\_(ツ)_/¯", "<3", "(⌐■_■)"
    )

    val faces: List<String> = listOf(
        "😀", "😃", "😄", "😁", "😆", "😅", "🤣", "😂",
        "🙂", "🙃", "😉", "😊", "😇", "🥰", "😍", "🤩",
        "😘", "😋", "😛", "😜", "🤪", "😎", "🤓", "🧐",
        "🤔", "🤨", "😐", "😑", "😶", "😏", "😒", "🙄",
        "😬", "😮", "😲", "🤯", "😳", "🥺", "😢", "😭",
        "😤", "😠", "😡", "🤬", "🥳", "😴", "🫡", "🫠"
    )

    val reactions: List<String> = listOf(
        "👍", "👎", "👌", "✌️", "🤞", "🤟", "🤘", "🤙",
        "👏", "🙌", "🤝", "🙏", "💪", "👀", "🧠", "🫀",
        "❤️", "🩵", "💙", "💜", "🖤", "🤍", "💔", "💖",
        "🔥", "✨", "⚡", "💥", "💫", "💯", "🎉", "🎊",
        "🏆", "🎯", "🚀", "✅", "❌", "⚠️", "❓", "❗"
    )

    val scifi: List<String> = listOf(
        "🤖", "👽", "👾", "🛸", "🛰️", "📡", "🌌", "🪐",
        "☄️", "🌙", "⭐", "🌟", "💻", "🖥️", "📱", "⌨️",
        "🔋", "🔌", "💾", "🧬", "🔬", "🔭", "🧭", "🕹️",
        "🎮", "🎧", "📷", "🎥", "🔐", "🔓", "🛡️", "⚔️",
        "📶", "💡", "🔦", "⚙️", "🔧", "🧲", "🔮", "💎"
    )

    val objects: List<String> = listOf(
        "☕", "🍵", "🧋", "🍕", "🍔", "🌮", "🍣", "🍩",
        "🎂", "🍿", "🎵", "🎶", "🎸", "🎬", "📍", "🗺️",
        "🏠", "🚗", "✈️", "🚆", "🌍", "🌈", "🌊", "⛰️",
        "🌸", "🌲", "☀️", "🌧️", "❄️", "🐾", "🐱", "🐶",
        "🦊", "🦉", "🐉", "🦋", "📅", "⏰", "📌", "📎"
    )

    val emoticons: List<String> = listOf(
        ":-)", ":-D", ";-)", ":-P", ":-O", ":-(", ":'(", ":-/",
        "<3", "</3", "^_^", "T_T", "o_O", ">:D", "\\o/", "xD",
        "¯\\_(ツ)_/¯", "(⌐■_■)", "(•_•)", "(づ｡◕‿‿◕｡)づ",
        "(╯°□°)╯︵ ┻━┻", "┬─┬ノ( º _ ºノ)", "ʕ•ᴥ•ʔ", "(ง'̀-'́)ง",
        "(*^▽^*)", "(ಥ﹏ಥ)", "(¬_¬)", "(☞ﾟヮﾟ)☞", "☜(ﾟヮﾟ☜)", "(｡•̀ᴗ-)✧"
    )

    fun itemsFor(category: EmojiEmoticonCategory, recents: List<String>): List<String> = when (category) {
        EmojiEmoticonCategory.RECENT -> recents
        EmojiEmoticonCategory.FACES -> faces
        EmojiEmoticonCategory.REACTIONS -> reactions
        EmojiEmoticonCategory.SCIFI -> scifi
        EmojiEmoticonCategory.OBJECTS -> objects
        EmojiEmoticonCategory.EMOTICONS -> emoticons
    }

    /**
     * Deletes the last character or full multi-codepoint emoji cluster (surrogate pair,
     * variation selector, or ZWJ sequence) cleanly without leaving broken UTF-16 halves.
     */
    fun backspaceLastToken(input: String): String {
        if (input.isEmpty()) return ""
        var end = input.length
        while (end > 0) {
            val cp = Character.codePointBefore(input, end)
            end -= Character.charCount(cp)
            // Keep eating variation selectors (FE0F) / skin tone modifiers / ZWJ sequences
            val isJoinerOrSelector = cp == 0xFE0F || cp == 0xFE0E || cp == 0x200D ||
                (cp in 0x1F3FB..0x1F3FF)
            if (!isJoinerOrSelector) {
                // If preceded by ZWJ (0x200D), keep removing the joined base character too
                if (end > 0 && input[end - 1].code == 0x200D) {
                    end -= 1
                    continue
                }
                break
            }
        }
        return input.substring(0, end)
    }
}

@Composable
fun EmojiEmoticonTray(
    onInsert: (String) -> Unit,
    onBackspace: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    val custom = LocalBeamCustomization.current
    val accent = MaterialTheme.colorScheme.primary
    val accentContainer = MaterialTheme.colorScheme.primaryContainer
    val surface = MaterialTheme.colorScheme.surface
    val cardColor = MaterialTheme.colorScheme.surfaceVariant
    val elevated = MaterialTheme.colorScheme.surfaceContainerHigh
    val outline = MaterialTheme.colorScheme.outline
    val onSurf = MaterialTheme.colorScheme.onSurface
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val chipShape = custom.shapeStyle.chipShape(5.dp)

    var selectedCategory by remember { mutableStateOf(EmojiEmoticonCategory.FACES) }
    val recentItems = remember {
        mutableStateListOf<String>().apply { addAll(EmojiEmoticonCatalog.defaultRecents) }
    }

    val displayedItems = EmojiEmoticonCatalog.itemsFor(selectedCategory, recentItems)

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("emoji_emoticon_tray"),
        color = surface,
        border = BorderStroke(1.dp, outline)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .height(256.dp)
        ) {
            // Category Bar + Backspace & Close Controls
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(cardColor)
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    EmojiEmoticonCategory.entries.forEach { cat ->
                        val selected = selectedCategory == cat
                        FilterChip(
                            selected = selected,
                            onClick = { selectedCategory = cat },
                            modifier = Modifier.testTag("emoji_tab_${cat.name.lowercase()}"),
                            shape = chipShape,
                            label = {
                                Text(
                                    text = cat.label,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                containerColor = elevated,
                                labelColor = muted,
                                selectedContainerColor = accentContainer,
                                selectedLabelColor = accent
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
                IconButton(
                    onClick = onBackspace,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("emoji_backspace_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Backspace,
                        contentDescription = "Delete last character or emoji",
                        tint = accent,
                        modifier = Modifier.size(18.dp)
                    )
                }
                IconButton(
                    onClick = onClose,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("emoji_close_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = "Close emoji picker",
                        tint = muted,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            // Emoji or Emoticon Grid
            val columns = if (selectedCategory.isWideText) GridCells.Fixed(3) else GridCells.Fixed(7)
            LazyVerticalGrid(
                columns = columns,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentPadding = PaddingValues(8.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                items(displayedItems, key = { "${selectedCategory.name}_$it" }) { token ->
                    val isWide = selectedCategory.isWideText || token.length > 3 && token.all { it.code < 0x1F000 }
                    Box(
                        modifier = Modifier
                            .height(48.dp)
                            .clip(chipShape)
                            .background(if (isWide) cardColor else elevated.copy(alpha = 0.55f))
                            .border(
                                BorderStroke(1.dp, if (isWide) outline else outline.copy(alpha = 0.45f)),
                                chipShape
                            )
                            .clickable {
                                recentItems.remove(token)
                                recentItems.add(0, token)
                                if (recentItems.size > 24) {
                                    recentItems.removeAt(recentItems.lastIndex)
                                }
                                onInsert(token)
                            }
                            .padding(horizontal = 4.dp)
                            .testTag("emoji_item_$token"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = token,
                            fontSize = if (isWide) 13.sp else 22.sp,
                            color = onSurf,
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}
