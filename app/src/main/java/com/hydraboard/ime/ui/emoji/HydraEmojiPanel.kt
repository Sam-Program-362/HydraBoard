package com.hydraboard.ime.ui.emoji

import android.view.HapticFeedbackConstants
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Backspace
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.EmojiSymbols
import androidx.compose.material.icons.rounded.Fastfood
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.PanTool
import androidx.compose.material.icons.rounded.Pets
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SentimentSatisfied
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hydraboard.ime.emoji.EmojiCategory
import com.hydraboard.ime.emoji.EmojiEntry
import com.hydraboard.ime.emoji.EmojiKaomojiCatalog
import com.hydraboard.ime.emoji.KaomojiCategory
import com.hydraboard.ime.emoji.RichInputTab
import com.hydraboard.ime.model.KeyboardGeometryConfig
import com.hydraboard.ime.ui.theme.HydraKeyboardColors

private fun EmojiCategory.icon(): ImageVector = when (this) {
    EmojiCategory.RECENTS -> Icons.Rounded.History
    EmojiCategory.SMILEYS -> Icons.Rounded.SentimentSatisfied
    EmojiCategory.GESTURES -> Icons.Rounded.PanTool
    EmojiCategory.ANIMALS -> Icons.Rounded.Pets
    EmojiCategory.FOOD -> Icons.Rounded.Fastfood
    EmojiCategory.TRAVEL -> Icons.Rounded.DirectionsCar
    EmojiCategory.OBJECTS -> Icons.Rounded.Lightbulb
    EmojiCategory.SYMBOLS -> Icons.Rounded.EmojiSymbols
}

/**
 * Full in-keyboard Emoji & Categorized :-) Kaomoji Rich Input Panel.
 * Bottom bar matches ABC | ☺ | GIF | Sticker | :-) | ⌫ strictly inside the keyboard surface.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun HydraEmojiPanel(
    config: KeyboardGeometryConfig,
    colors: HydraKeyboardColors,
    activeTab: RichInputTab,
    recentEmojis: List<String>,
    onSelectTab: (RichInputTab) -> Unit,
    onInsertEmoji: (String) -> Unit,
    onInsertKaomoji: (String) -> Unit,
    onStartSearch: () -> Unit,
    onBackspace: () -> Unit,
    onBackToKeyboard: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val view = LocalView.current
    val bodyHeight = (config.keyRowHeightDp * 4f + config.verticalKeyGapDp * 3f).dp

    val defaultEmojiCat = remember(recentEmojis.isNotEmpty()) {
        if (recentEmojis.isNotEmpty()) EmojiCategory.RECENTS else EmojiCategory.SMILEYS
    }
    var selectedEmojiCategory by remember { mutableStateOf(defaultEmojiCat) }
    var selectedKaomojiCategory by remember { mutableStateOf(KaomojiCategory.HAPPY) }
    var skinTonePickerEntry by remember { mutableStateOf<EmojiEntry?>(null) }

    fun triggerTapHaptic() {
        if (config.hapticEnabled) {
            view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
        }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(colors.canvas)
            .padding(
                start = 6.dp,
                end = 6.dp,
                top = 4.dp,
                bottom = config.bottomPaddingDp.dp,
            ),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        // Top Search Pill (36dp)
        Surface(
            onClick = {
                triggerTapHaptic()
                skinTonePickerEntry = null
                onStartSearch()
            },
            shape = RoundedCornerShape(18.dp),
            color = colors.modifierKeySurface,
            modifier = Modifier
                .fillMaxWidth()
                .height(36.dp)
                .semantics {
                    contentDescription = if (activeTab == RichInputTab.KAOMOJI) "Search kaomoji" else "Search emojis"
                    role = Role.Button
                },
        ) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Search,
                    contentDescription = null,
                    tint = colors.keyHint,
                    modifier = Modifier.size(17.dp),
                )
                Text(
                    text = if (activeTab == RichInputTab.KAOMOJI) "Search kaomoji" else "Search emojis",
                    color = colors.keyHint,
                    fontSize = 13.sp,
                    maxLines = 1,
                )
            }
        }

        // Category Bar (30dp)
        when (activeTab) {
            RichInputTab.EMOJI -> {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(30.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    for (cat in EmojiCategory.entries) {
                        val selected = selectedEmojiCategory == cat
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(28.dp)
                                .padding(horizontal = 2.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(
                                    if (selected) colors.accentPillSurface.copy(alpha = 0.22f)
                                    else Color.Transparent
                                )
                                .clickable {
                                    triggerTapHaptic()
                                    skinTonePickerEntry = null
                                    selectedEmojiCategory = cat
                                }
                                .semantics {
                                    contentDescription = cat.label
                                    role = Role.Tab
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = cat.icon(),
                                contentDescription = null,
                                tint = if (selected) colors.accentPillSurface else colors.keyHint,
                                modifier = Modifier.size(17.dp),
                            )
                        }
                    }
                }
            }

            RichInputTab.KAOMOJI -> {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(30.dp)
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    for (cat in KaomojiCategory.entries) {
                        val selected = selectedKaomojiCategory == cat
                        Surface(
                            onClick = {
                                triggerTapHaptic()
                                selectedKaomojiCategory = cat
                            },
                            shape = CircleShape,
                            color = if (selected) colors.accentPillSurface else colors.modifierKeySurface,
                            modifier = Modifier.height(26.dp),
                        ) {
                            Box(
                                modifier = Modifier.padding(horizontal = 10.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = cat.label,
                                    color = if (selected) colors.accentPillContent else colors.keyLabel,
                                    fontSize = 11.5.sp,
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                }
            }

            else -> Unit
        }

        // Main Rich Input Grid Body (constant total height across all tabs)
        val hasCategoryBar = activeTab == RichInputTab.EMOJI || activeTab == RichInputTab.KAOMOJI
        val contentHeight = if (hasCategoryBar) {
            (bodyHeight - 72.dp).coerceAtLeast(136.dp)
        } else {
            (bodyHeight - 36.dp).coerceAtLeast(172.dp)
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(contentHeight),
        ) {
            when (activeTab) {
                RichInputTab.EMOJI -> {
                    val items = remember(selectedEmojiCategory, recentEmojis) {
                        EmojiKaomojiCatalog.emojisForCategory(selectedEmojiCategory, recentEmojis)
                    }
                    if (items.isEmpty()) {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = "Recently used emojis appear here",
                                color = colors.keyHint,
                                fontSize = 12.5.sp,
                            )
                        }
                    } else {
                        LazyVerticalGrid(
                            columns = GridCells.Fixed(8),
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(vertical = 2.dp),
                            horizontalArrangement = Arrangement.spacedBy(2.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            items(items, key = { "${selectedEmojiCategory.name}_${it.emoji}" }) { entry ->
                                Box(
                                    modifier = Modifier
                                        .height(38.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .combinedClickable(
                                            onClick = {
                                                triggerTapHaptic()
                                                skinTonePickerEntry = null
                                                onInsertEmoji(entry.emoji)
                                            },
                                            onLongClick = {
                                                if (entry.supportsSkinTone) {
                                                    triggerTapHaptic()
                                                    skinTonePickerEntry = entry
                                                }
                                            },
                                        )
                                        .semantics { contentDescription = entry.name },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        text = entry.emoji,
                                        fontSize = 22.sp,
                                        textAlign = TextAlign.Center,
                                    )
                                }
                            }
                        }
                    }

                    // Inline skin-tone selector strip
                    val picker = skinTonePickerEntry
                    if (picker != null) {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = colors.popupSurface,
                            shadowElevation = 4.dp,
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .padding(bottom = 6.dp),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                for (variant in EmojiKaomojiCatalog.skinToneVariants(picker)) {
                                    Box(
                                        modifier = Modifier
                                            .size(34.dp)
                                            .clip(CircleShape)
                                            .clickable {
                                                triggerTapHaptic()
                                                skinTonePickerEntry = null
                                                onInsertEmoji(variant)
                                            },
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Text(text = variant, fontSize = 21.sp)
                                    }
                                }
                            }
                        }
                    }
                }

                RichInputTab.KAOMOJI -> {
                    val items = remember(selectedKaomojiCategory) {
                        EmojiKaomojiCatalog.kaomojiForCategory(selectedKaomojiCategory)
                    }
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(2),
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(vertical = 2.dp),
                        horizontalArrangement = Arrangement.spacedBy(7.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        items(items, key = { it.text }) { entry ->
                            Surface(
                                onClick = {
                                    triggerTapHaptic()
                                    onInsertKaomoji(entry.text)
                                },
                                shape = RoundedCornerShape(14.dp),
                                color = colors.letterKeySurface,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(40.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(horizontal = 8.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        text = entry.text,
                                        color = colors.keyLabel,
                                        fontSize = 13.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        textAlign = TextAlign.Center,
                                    )
                                }
                            }
                        }
                    }
                }

                RichInputTab.GIF, RichInputTab.STICKER -> {
                    val kind = if (activeTab == RichInputTab.GIF) "GIFs" else "Stickers"
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 24.dp),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(
                            text = "$kind stay offline by default",
                            color = colors.keyLabel,
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            textAlign = TextAlign.Center,
                        )
                        Text(
                            text = "HydraBoard keeps typing 100% on-device. Custom local packs arrive with .hbx extensions.",
                            color = colors.keyHint,
                            fontSize = 11.5.sp,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(top = 4.dp),
                        )
                    }
                }
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(colors.stripDivider),
        )

        // Bottom Navigation Bar: ABC | ☺ | GIF | Sticker | :-) | ⌫
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(38.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Surface(
                onClick = {
                    triggerTapHaptic()
                    onBackToKeyboard()
                },
                shape = RoundedCornerShape(10.dp),
                color = colors.modifierKeySurface,
                modifier = Modifier
                    .height(34.dp)
                    .semantics { contentDescription = "Back to letters" },
            ) {
                Box(
                    modifier = Modifier.padding(horizontal = 11.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "ABC",
                        color = colors.keyLabel,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }

            Row(
                modifier = Modifier.weight(1f),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                for (tab in RichInputTab.entries) {
                    val selected = activeTab == tab
                    Surface(
                        onClick = {
                            triggerTapHaptic()
                            skinTonePickerEntry = null
                            onSelectTab(tab)
                        },
                        shape = CircleShape,
                        color = if (selected) colors.accentPillSurface else Color.Transparent,
                        modifier = Modifier
                            .height(32.dp)
                            .semantics {
                                contentDescription = tab.name.lowercase()
                                role = Role.Tab
                            },
                    ) {
                        Box(
                            modifier = Modifier.padding(horizontal = 10.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (tab == RichInputTab.EMOJI) {
                                Icon(
                                    imageVector = Icons.Rounded.SentimentSatisfied,
                                    contentDescription = null,
                                    tint = if (selected) colors.accentPillContent else colors.keyLabel,
                                    modifier = Modifier.size(19.dp),
                                )
                            } else {
                                Text(
                                    text = tab.label,
                                    color = if (selected) colors.accentPillContent else colors.keyLabel,
                                    fontSize = 12.sp,
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                }
            }

            Surface(
                onClick = {
                    triggerTapHaptic()
                    onBackspace()
                },
                shape = RoundedCornerShape(10.dp),
                color = colors.modifierKeySurface,
                modifier = Modifier
                    .size(width = 44.dp, height = 34.dp)
                    .semantics { contentDescription = "Backspace" },
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Outlined.Backspace,
                        contentDescription = null,
                        tint = colors.keyLabel,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }
    }
}

/**
 * 100% in-keyboard inline search bar shown above QWERTY when searching Emojis or Kaomoji.
 */
@Composable
fun EmojiInlineSearchBar(
    activeTab: RichInputTab,
    query: String,
    colors: HydraKeyboardColors,
    hapticEnabled: Boolean,
    onInsertMatch: (String) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val view = LocalView.current
    fun triggerTapHaptic() {
        if (hapticEnabled) {
            view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
        }
    }

    val isKaomoji = activeTab == RichInputTab.KAOMOJI
    val results = remember(isKaomoji, query) {
        if (isKaomoji) {
            EmojiKaomojiCatalog.searchKaomoji(query, limit = 20).map { it.text }
        } else {
            EmojiKaomojiCatalog.searchEmojis(query, limit = 24).map { it.emoji }
        }
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(34.dp)
                .clip(RoundedCornerShape(17.dp))
                .background(colors.modifierKeySurface)
                .padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(
                imageVector = Icons.Rounded.Search,
                contentDescription = null,
                tint = colors.accentPillSurface,
                modifier = Modifier.size(16.dp),
            )
            Text(
                text = if (query.isEmpty()) {
                    if (isKaomoji) "Type to search kaomoji..." else "Type to search emojis..."
                } else {
                    query
                },
                color = if (query.isEmpty()) colors.keyHint else colors.keyLabel,
                fontSize = 13.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Box(
                modifier = Modifier
                    .size(24.dp)
                    .clip(CircleShape)
                    .clickable {
                        triggerTapHaptic()
                        onClose()
                    }
                    .semantics { contentDescription = "Close search" },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = null,
                    tint = colors.keyHint,
                    modifier = Modifier.size(15.dp),
                )
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(36.dp)
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (results.isEmpty()) {
                Text(
                    text = "No matches for \"$query\"",
                    color = colors.keyHint,
                    fontSize = 12.sp,
                    modifier = Modifier.padding(horizontal = 8.dp),
                )
            } else {
                for (match in results) {
                    Surface(
                        onClick = {
                            triggerTapHaptic()
                            onInsertMatch(match)
                        },
                        shape = RoundedCornerShape(10.dp),
                        color = colors.letterKeySurface,
                        modifier = Modifier.height(32.dp),
                    ) {
                        Box(
                            modifier = Modifier.padding(horizontal = if (isKaomoji) 10.dp else 8.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = match,
                                color = colors.keyLabel,
                                fontSize = if (isKaomoji) 12.5.sp else 20.sp,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }
        }
    }
}
