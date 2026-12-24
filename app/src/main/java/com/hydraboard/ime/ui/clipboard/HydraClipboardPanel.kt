package com.hydraboard.ime.ui.clipboard

import android.view.HapticFeedbackConstants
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
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DriveFileRenameOutline
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hydraboard.ime.clipboard.ClipboardInputMode
import com.hydraboard.ime.clipboard.ClipboardPolicy
import com.hydraboard.ime.clipboard.ClipboardRepository
import com.hydraboard.ime.clipboard.ClipboardSnapshot
import com.hydraboard.ime.clipboard.ClipboardTab
import com.hydraboard.ime.clipboard.PinFolder
import com.hydraboard.ime.clipboard.PinnedClip
import com.hydraboard.ime.clipboard.RecentClip
import com.hydraboard.ime.model.KeyboardGeometryConfig
import com.hydraboard.ime.ui.theme.HydraKeyboardColors

private const val FOLDER_FILTER_ALL = "__ALL__"
private const val FOLDER_FILTER_UNFILED = "__UNFILED__"

data class ClipboardPanelCallbacks(
    val onBack: () -> Unit,
    val onSelectTab: (ClipboardTab) -> Unit,
    val onPasteRecent: (RecentClip) -> Unit,
    val onPinRecent: (RecentClip) -> Unit,
    val onDeleteRecent: (RecentClip) -> Unit,
    val onClearAllRecent: () -> Unit,
    val onPinCurrentSystemClipboard: () -> Unit,
    val onPastePinned: (PinnedClip) -> Unit,
    val onStartEditPinTitle: (PinnedClip) -> Unit,
    val onMovePinToFolder: (pinId: String, folderId: String?) -> Unit,
    val onDeletePin: (PinnedClip) -> Unit,
    val onStartSearchPins: () -> Unit,
    val onClearSearch: () -> Unit,
    val onStartCreateFolder: () -> Unit,
    val onStartRenameFolder: (PinFolder) -> Unit,
    val onDeleteFolder: (PinFolder) -> Unit,
    val onToggleCaptureEnabled: () -> Unit,
    val onDismissStorageError: () -> Unit,
)

/**
 * In-keyboard Split Recent vs. Pinned Clipboard panel.
 * Operates strictly inside the keyboard surface without launching external Activities.
 */
@Composable
fun HydraClipboardPanel(
    config: KeyboardGeometryConfig,
    colors: HydraKeyboardColors,
    snapshot: ClipboardSnapshot,
    activeTab: ClipboardTab,
    searchQuery: String,
    storageErrorMessage: String?,
    callbacks: ClipboardPanelCallbacks,
    modifier: Modifier = Modifier,
) {
    val view = LocalView.current
    fun tapHaptic() {
        if (config.hapticEnabled) {
            view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
        }
    }

    var selectedFolderFilter by remember { mutableStateOf(FOLDER_FILTER_ALL) }
    var folderPickerPinId by remember { mutableStateOf<String?>(null) }

    // If the selected folder was deleted, fall back cleanly to All
    val effectiveFolderFilter = remember(selectedFolderFilter, snapshot.folders) {
        if (selectedFolderFilter == FOLDER_FILTER_ALL ||
            selectedFolderFilter == FOLDER_FILTER_UNFILED ||
            snapshot.folders.any { it.id == selectedFolderFilter }
        ) {
            selectedFolderFilter
        } else {
            FOLDER_FILTER_ALL
        }
    }

    val panelHeight = (config.keyRowHeightDp * 4 + config.verticalKeyGapDp * 3 + 46f + config.bottomPaddingDp).dp
    val folderNameById = remember(snapshot.folders) {
        snapshot.folders.associate { it.id to it.name }
    }
    val searchedPins = remember(snapshot.pinned, snapshot.folders, searchQuery) {
        ClipboardRepository.searchPinned(snapshot.pinned, snapshot.folders, searchQuery)
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(panelHeight)
            .background(colors.canvas)
            .padding(start = 8.dp, end = 8.dp, top = 6.dp, bottom = config.bottomPaddingDp.dp),
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Top bar: Back | Recent / Pinned / Organised segmented tabs | Search or Clear
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(38.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(colors.modifierKeySurface)
                        .clickable {
                            tapHaptic()
                            callbacks.onBack()
                        }
                        .semantics { contentDescription = "Back to keyboard" },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = null,
                        tint = colors.keyLabel,
                        modifier = Modifier.size(18.dp),
                    )
                }

                // Segmented tab pill bar
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .height(34.dp)
                        .clip(RoundedCornerShape(17.dp))
                        .background(colors.modifierKeySurface)
                        .padding(3.dp),
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    ClipboardTabPill(
                        label = "Recent (${snapshot.recent.size})",
                        selected = activeTab == ClipboardTab.RECENT,
                        colors = colors,
                        onClick = {
                            tapHaptic()
                            callbacks.onSelectTab(ClipboardTab.RECENT)
                        },
                        modifier = Modifier.weight(1f),
                    )
                    ClipboardTabPill(
                        label = "Pinned (${snapshot.pinned.size})",
                        selected = activeTab == ClipboardTab.PINNED,
                        colors = colors,
                        onClick = {
                            tapHaptic()
                            callbacks.onSelectTab(ClipboardTab.PINNED)
                        },
                        modifier = Modifier.weight(1f),
                    )
                    ClipboardTabPill(
                        label = "Organised",
                        selected = activeTab == ClipboardTab.ORGANISED,
                        colors = colors,
                        onClick = {
                            tapHaptic()
                            callbacks.onSelectTab(ClipboardTab.ORGANISED)
                        },
                        modifier = Modifier.weight(1f),
                    )
                }

                // Trailing contextual button
                if (activeTab == ClipboardTab.RECENT) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(colors.modifierKeySurface)
                            .clickable(enabled = snapshot.recent.isNotEmpty()) {
                                tapHaptic()
                                callbacks.onClearAllRecent()
                            }
                            .semantics { contentDescription = "Clear all recent clips" },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = null,
                            tint = colors.keyLabel,
                            modifier = Modifier
                                .size(18.dp)
                                .alpha(if (snapshot.recent.isNotEmpty()) 1f else 0.38f),
                        )
                    }
                } else {
                    val hasSearch = searchQuery.isNotBlank()
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(if (hasSearch) colors.accentPillSurface else colors.modifierKeySurface)
                            .clickable {
                                tapHaptic()
                                callbacks.onStartSearchPins()
                            }
                            .semantics { contentDescription = "Search pinned clips" },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Search,
                            contentDescription = null,
                            tint = if (hasSearch) colors.accentPillContent else colors.keyLabel,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }

            // Explicit storage-failure banner (never silent!)
            if (!storageErrorMessage.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(6.dp))
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = colors.accentPillSurface.copy(alpha = 0.22f),
                    border = BorderStroke(1.dp, colors.accentPillSurface),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.WarningAmber,
                            contentDescription = null,
                            tint = colors.keyLabel,
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            text = storageErrorMessage,
                            color = colors.keyLabel,
                            fontSize = 11.5.sp,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        Box(
                            modifier = Modifier
                                .size(32.dp)
                                .clip(CircleShape)
                                .clickable {
                                    tapHaptic()
                                    callbacks.onDismissStorageError()
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Dismiss error",
                                tint = colors.keyLabel,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }
            }

            // Active search filter pill on Pinned / Organised tabs
            if (activeTab != ClipboardTab.RECENT && searchQuery.isNotBlank()) {
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(colors.letterKeySurface)
                        .clickable {
                            tapHaptic()
                            callbacks.onStartSearchPins()
                        }
                        .padding(horizontal = 10.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Search,
                        contentDescription = null,
                        tint = colors.keyHint,
                        modifier = Modifier.size(15.dp),
                    )
                    Text(
                        text = "\"$searchQuery\" · ${searchedPins.size} match${if (searchedPins.size == 1) "" else "es"}",
                        color = colors.keyLabel,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Box(
                        modifier = Modifier
                            .sizeIn(minWidth = 40.dp, minHeight = 28.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .clickable {
                                tapHaptic()
                                callbacks.onClearSearch()
                            }
                            .padding(horizontal = 6.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = "Clear",
                            color = colors.accentPillSurface,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            // Main body per tab
            when (activeTab) {
                ClipboardTab.RECENT -> RecentTabContent(
                    recent = snapshot.recent,
                    captureEnabled = config.clipboardCaptureEnabled,
                    colors = colors,
                    onTapHaptic = ::tapHaptic,
                    callbacks = callbacks,
                    modifier = Modifier.weight(1f),
                )

                ClipboardTab.PINNED -> PinnedTabContent(
                    pins = searchedPins,
                    totalPinnedCount = snapshot.pinned.size,
                    folderNameById = folderNameById,
                    searchActive = searchQuery.isNotBlank(),
                    colors = colors,
                    onTapHaptic = ::tapHaptic,
                    onOpenFolderPicker = { pin -> folderPickerPinId = pin.id },
                    callbacks = callbacks,
                    modifier = Modifier.weight(1f),
                )

                ClipboardTab.ORGANISED -> OrganisedTabContent(
                    allPins = searchedPins,
                    folders = snapshot.folders,
                    folderNameById = folderNameById,
                    selectedFilter = effectiveFolderFilter,
                    onSelectFilter = { selectedFolderFilter = it },
                    colors = colors,
                    onTapHaptic = ::tapHaptic,
                    onOpenFolderPicker = { pin -> folderPickerPinId = pin.id },
                    callbacks = callbacks,
                    modifier = Modifier.weight(1f),
                )
            }
        }

        // Inline folder picker overlay (stays strictly inside keyboard surface)
        val pickingPin = folderPickerPinId?.let { id -> snapshot.pinned.firstOrNull { it.id == id } }
        if (pickingPin != null) {
            FolderPickerOverlay(
                pin = pickingPin,
                folders = snapshot.folders,
                colors = colors,
                onSelectFolder = { folderId ->
                    tapHaptic()
                    callbacks.onMovePinToFolder(pickingPin.id, folderId)
                    folderPickerPinId = null
                },
                onCreateNewFolder = {
                    tapHaptic()
                    folderPickerPinId = null
                    callbacks.onStartCreateFolder()
                },
                onDismiss = {
                    tapHaptic()
                    folderPickerPinId = null
                },
            )
        }
    }
}

@Composable
private fun ClipboardTabPill(
    label: String,
    selected: Boolean,
    colors: HydraKeyboardColors,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .clip(RoundedCornerShape(14.dp))
            .background(if (selected) colors.accentPillSurface else colors.modifierKeySurface)
            .clickable(onClick = onClick)
            .padding(horizontal = 4.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            color = if (selected) colors.accentPillContent else colors.keyLabel,
            fontSize = 11.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun RecentTabContent(
    recent: List<RecentClip>,
    captureEnabled: Boolean,
    colors: HydraKeyboardColors,
    onTapHaptic: () -> Unit,
    callbacks: ClipboardPanelCallbacks,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 2.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = "Max ${ClipboardPolicy.MAX_RECENT_ITEMS} · 24h auto-clear",
                color = colors.keyHint,
                fontSize = 11.sp,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                MiniActionPill(
                    label = if (captureEnabled) "Auto-save: On" else "Auto-save: Off",
                    highlighted = captureEnabled,
                    colors = colors,
                    onClick = {
                        onTapHaptic()
                        callbacks.onToggleCaptureEnabled()
                    },
                )
                MiniActionPill(
                    label = "+ Pin clip",
                    highlighted = false,
                    colors = colors,
                    onClick = {
                        onTapHaptic()
                        callbacks.onPinCurrentSystemClipboard()
                    },
                )
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        if (recent.isEmpty()) {
            EmptyClipboardState(
                title = if (captureEnabled) "No recent clips" else "Recent capture paused",
                subtitle = "Copied text appears here (up to 6 items, expires after 24h). Passwords are never saved.",
                colors = colors,
                modifier = Modifier.weight(1f),
            )
        } else {
            LazyVerticalGrid(
                columns = GridCells.Fixed(2),
                modifier = Modifier.weight(1f),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
                contentPadding = PaddingValues(bottom = 2.dp),
            ) {
                items(recent, key = { it.id }) { clip ->
                    RecentClipCard(
                        clip = clip,
                        colors = colors,
                        onPaste = {
                            onTapHaptic()
                            callbacks.onPasteRecent(clip)
                        },
                        onPin = {
                            onTapHaptic()
                            callbacks.onPinRecent(clip)
                        },
                        onDelete = {
                            onTapHaptic()
                            callbacks.onDeleteRecent(clip)
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun RecentClipCard(
    clip: RecentClip,
    colors: HydraKeyboardColors,
    onPaste: () -> Unit,
    onPin: () -> Unit,
    onDelete: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = colors.letterKeySurface,
        border = BorderStroke(0.75.dp, colors.stripDivider),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onPaste),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = clip.text.trim(),
                color = colors.keyLabel,
                fontSize = 12.5.sp,
                lineHeight = 16.sp,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(modifier = Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = if (clip.byteSize >= 1024) ClipboardRepository.formatBytes(clip.byteSize) else "Recent",
                    color = colors.keyHint,
                    fontSize = 10.sp,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Box(
                        modifier = Modifier
                            .size(30.dp)
                            .clip(CircleShape)
                            .clickable(onClick = onPin),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PushPin,
                            contentDescription = "Pin clip",
                            tint = colors.accentPillSurface,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                    Box(
                        modifier = Modifier
                            .size(30.dp)
                            .clip(CircleShape)
                            .clickable(onClick = onDelete),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = "Delete recent clip",
                            tint = colors.keyHint,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PinnedTabContent(
    pins: List<PinnedClip>,
    totalPinnedCount: Int,
    folderNameById: Map<String, String>,
    searchActive: Boolean,
    colors: HydraKeyboardColors,
    onTapHaptic: () -> Unit,
    onOpenFolderPicker: (PinnedClip) -> Unit,
    callbacks: ClipboardPanelCallbacks,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 2.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = "$totalPinnedCount saved · Immutable · Unlimited",
                color = colors.keyHint,
                fontSize = 11.sp,
            )
            MiniActionPill(
                label = "+ Pin clipboard",
                highlighted = true,
                colors = colors,
                onClick = {
                    onTapHaptic()
                    callbacks.onPinCurrentSystemClipboard()
                },
            )
        }

        Spacer(modifier = Modifier.height(6.dp))

        if (pins.isEmpty()) {
            EmptyClipboardState(
                title = if (searchActive) "No matching pins" else "No pinned clips yet",
                subtitle = if (searchActive) {
                    "Try a different keyword or clear search."
                } else {
                    "Pin from Recent or tap \"+ Pin clipboard\" to save snippets forever (>256 KB file-backed)."
                },
                colors = colors,
                modifier = Modifier.weight(1f),
            )
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(6.dp),
                contentPadding = PaddingValues(bottom = 2.dp),
            ) {
                items(pins, key = { it.id }) { pin ->
                    PinnedClipCard(
                        pin = pin,
                        folderName = pin.folderId?.let { folderNameById[it] },
                        colors = colors,
                        onPaste = {
                            onTapHaptic()
                            callbacks.onPastePinned(pin)
                        },
                        onEditTitle = {
                            onTapHaptic()
                            callbacks.onStartEditPinTitle(pin)
                        },
                        onMoveFolder = {
                            onTapHaptic()
                            onOpenFolderPicker(pin)
                        },
                        onDelete = {
                            onTapHaptic()
                            callbacks.onDeletePin(pin)
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun OrganisedTabContent(
    allPins: List<PinnedClip>,
    folders: List<PinFolder>,
    folderNameById: Map<String, String>,
    selectedFilter: String,
    onSelectFilter: (String) -> Unit,
    colors: HydraKeyboardColors,
    onTapHaptic: () -> Unit,
    onOpenFolderPicker: (PinnedClip) -> Unit,
    callbacks: ClipboardPanelCallbacks,
    modifier: Modifier = Modifier,
) {
    val unfiledCount = remember(allPins) { allPins.count { it.folderId == null } }
    val filteredPins = remember(allPins, selectedFilter) {
        when (selectedFilter) {
            FOLDER_FILTER_ALL -> allPins
            FOLDER_FILTER_UNFILED -> allPins.filter { it.folderId == null }
            else -> allPins.filter { it.folderId == selectedFilter }
        }
    }
    val selectedFolder = remember(folders, selectedFilter) {
        folders.firstOrNull { it.id == selectedFilter }
    }

    Column(modifier = modifier.fillMaxWidth()) {
        // Folder chips bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            FolderChip(
                label = "All (${allPins.size})",
                selected = selectedFilter == FOLDER_FILTER_ALL,
                colors = colors,
                onClick = {
                    onTapHaptic()
                    onSelectFilter(FOLDER_FILTER_ALL)
                },
            )
            FolderChip(
                label = "Unfiled ($unfiledCount)",
                selected = selectedFilter == FOLDER_FILTER_UNFILED,
                colors = colors,
                onClick = {
                    onTapHaptic()
                    onSelectFilter(FOLDER_FILTER_UNFILED)
                },
            )
            folders.forEach { folder ->
                val count = allPins.count { it.folderId == folder.id }
                FolderChip(
                    label = "${folder.name} ($count)",
                    selected = selectedFilter == folder.id,
                    colors = colors,
                    onClick = {
                        onTapHaptic()
                        onSelectFilter(folder.id)
                    },
                )
            }
            // + New folder chip
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(14.dp))
                    .background(colors.letterKeySurface)
                    .border(0.75.dp, colors.accentPillSurface, RoundedCornerShape(14.dp))
                    .clickable {
                        onTapHaptic()
                        callbacks.onStartCreateFolder()
                    }
                    .padding(horizontal = 9.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.CreateNewFolder,
                    contentDescription = null,
                    tint = colors.accentPillSurface,
                    modifier = Modifier.size(14.dp),
                )
                Text(
                    text = "New",
                    color = colors.keyLabel,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Medium,
                )
            }
        }

        // Folder management bar when a user folder is selected
        if (selectedFolder != null) {
            Spacer(modifier = Modifier.height(6.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    modifier = Modifier.weight(1f).padding(end = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.FolderOpen,
                        contentDescription = null,
                        tint = colors.accentPillSurface,
                        modifier = Modifier.size(15.dp),
                    )
                    Text(
                        text = selectedFolder.name,
                        color = colors.keyLabel,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    MiniActionPill(
                        label = "Rename",
                        highlighted = false,
                        colors = colors,
                        onClick = {
                            onTapHaptic()
                            callbacks.onStartRenameFolder(selectedFolder)
                        },
                    )
                    MiniActionPill(
                        label = "Delete folder",
                        highlighted = false,
                        colors = colors,
                        onClick = {
                            onTapHaptic()
                            callbacks.onDeleteFolder(selectedFolder)
                            onSelectFilter(FOLDER_FILTER_ALL)
                        },
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        if (filteredPins.isEmpty()) {
            EmptyClipboardState(
                title = if (selectedFolder != null) "Folder is empty" else "No pins here",
                subtitle = if (selectedFolder != null) {
                    "Tap the folder icon on any pinned clip to file it into \"${selectedFolder.name}\"."
                } else {
                    "Create folders to group addresses, templates, links, or code snippets."
                },
                colors = colors,
                modifier = Modifier.weight(1f),
            )
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(6.dp),
                contentPadding = PaddingValues(bottom = 2.dp),
            ) {
                items(filteredPins, key = { it.id }) { pin ->
                    PinnedClipCard(
                        pin = pin,
                        folderName = pin.folderId?.let { folderNameById[it] },
                        colors = colors,
                        onPaste = {
                            onTapHaptic()
                            callbacks.onPastePinned(pin)
                        },
                        onEditTitle = {
                            onTapHaptic()
                            callbacks.onStartEditPinTitle(pin)
                        },
                        onMoveFolder = {
                            onTapHaptic()
                            onOpenFolderPicker(pin)
                        },
                        onDelete = {
                            onTapHaptic()
                            callbacks.onDeletePin(pin)
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun PinnedClipCard(
    pin: PinnedClip,
    folderName: String?,
    colors: HydraKeyboardColors,
    onPaste: () -> Unit,
    onEditTitle: () -> Unit,
    onMoveFolder: () -> Unit,
    onDelete: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = colors.letterKeySurface,
        border = BorderStroke(0.75.dp, colors.stripDivider),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onPaste),
    ) {
        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
            if (pin.title.isNotBlank() || folderName != null || pin.isFileBacked) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    if (pin.title.isNotBlank()) {
                        Text(
                            text = pin.title,
                            color = colors.keyLabel,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                    }
                    if (folderName != null) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(colors.modifierKeySurface)
                                .padding(horizontal = 6.dp, vertical = 2.dp),
                        ) {
                            Text(
                                text = folderName,
                                color = colors.keyLabel,
                                fontSize = 10.sp,
                                maxLines = 1,
                            )
                        }
                    }
                    if (pin.isFileBacked) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(colors.accentPillSurface.copy(alpha = 0.2f))
                                .padding(horizontal = 6.dp, vertical = 2.dp),
                        ) {
                            Text(
                                text = "File · ${ClipboardRepository.formatBytes(pin.byteSize)}",
                                color = colors.keyLabel,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Medium,
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(3.dp))
            }

            Text(
                text = pin.preview,
                color = if (pin.title.isNotBlank()) colors.keyHint else colors.keyLabel,
                fontSize = 12.sp,
                lineHeight = 16.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth(),
            )

            Spacer(modifier = Modifier.height(6.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.End,
            ) {
                SmallIconTextButton(
                    icon = Icons.Rounded.DriveFileRenameOutline,
                    label = if (pin.title.isBlank()) "Add title" else "Title",
                    colors = colors,
                    onClick = onEditTitle,
                )
                Spacer(modifier = Modifier.width(10.dp))
                SmallIconTextButton(
                    icon = Icons.Rounded.Folder,
                    label = "Folder",
                    colors = colors,
                    onClick = onMoveFolder,
                )
                Spacer(modifier = Modifier.width(6.dp))
                Box(
                    modifier = Modifier
                        .size(30.dp)
                        .clip(CircleShape)
                        .clickable(onClick = onDelete),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteOutline,
                        contentDescription = "Delete pinned clip",
                        tint = colors.keyHint,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun FolderPickerOverlay(
    pin: PinnedClip,
    folders: List<PinFolder>,
    colors: HydraKeyboardColors,
    onSelectFolder: (String?) -> Unit,
    onCreateNewFolder: () -> Unit,
    onDismiss: () -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.canvas.copy(alpha = 0.96f))
            .padding(6.dp),
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = "Move pin to folder",
                    color = colors.keyLabel,
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                MiniActionPill(
                    label = "Cancel",
                    highlighted = false,
                    colors = colors,
                    onClick = onDismiss,
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                item(key = "unfiled") {
                    FolderPickerRow(
                        label = "Unfiled",
                        selected = pin.folderId == null,
                        colors = colors,
                        onClick = { onSelectFolder(null) },
                    )
                }
                items(folders, key = { it.id }) { folder ->
                    FolderPickerRow(
                        label = folder.name,
                        selected = pin.folderId == folder.id,
                        colors = colors,
                        onClick = { onSelectFolder(folder.id) },
                    )
                }
                item(key = "create_new") {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = colors.letterKeySurface,
                        border = BorderStroke(0.75.dp, colors.accentPillSurface),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(onClick = onCreateNewFolder),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Add,
                                contentDescription = null,
                                tint = colors.accentPillSurface,
                                modifier = Modifier.size(16.dp),
                            )
                            Text(
                                text = "Create new folder",
                                color = colors.keyLabel,
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Medium,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FolderPickerRow(
    label: String,
    selected: Boolean,
    colors: HydraKeyboardColors,
    onClick: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = if (selected) colors.accentPillSurface else colors.letterKeySurface,
        border = BorderStroke(0.75.dp, if (selected) colors.accentPillSurface else colors.stripDivider),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = label,
                color = if (selected) colors.accentPillContent else colors.keyLabel,
                fontSize = 12.5.sp,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            )
            if (selected) {
                Icon(
                    imageVector = Icons.Rounded.Check,
                    contentDescription = null,
                    tint = colors.accentPillContent,
                    modifier = Modifier.size(16.dp),
                )
            }
        }
    }
}

@Composable
private fun FolderChip(
    label: String,
    selected: Boolean,
    colors: HydraKeyboardColors,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(14.dp))
            .background(if (selected) colors.accentPillSurface else colors.modifierKeySurface)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 5.dp),
    ) {
        Text(
            text = label,
            color = if (selected) colors.accentPillContent else colors.keyLabel,
            fontSize = 11.5.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            maxLines = 1,
        )
    }
}

@Composable
private fun MiniActionPill(
    label: String,
    highlighted: Boolean,
    colors: HydraKeyboardColors,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(12.dp))
            .background(if (highlighted) colors.accentPillSurface else colors.modifierKeySurface)
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 4.dp),
    ) {
        Text(
            text = label,
            color = if (highlighted) colors.accentPillContent else colors.keyLabel,
            fontSize = 10.5.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
        )
    }
}

@Composable
private fun SmallIconTextButton(
    icon: ImageVector,
    label: String,
    colors: HydraKeyboardColors,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .sizeIn(minHeight = 30.dp)
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = colors.keyHint,
            modifier = Modifier.size(14.dp),
        )
        Text(
            text = label,
            color = colors.keyHint,
            fontSize = 10.5.sp,
        )
    }
}

@Composable
private fun EmptyClipboardState(
    title: String,
    subtitle: String,
    colors: HydraKeyboardColors,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(
            imageVector = Icons.Rounded.ContentPaste,
            contentDescription = null,
            tint = colors.keyHint,
            modifier = Modifier.size(26.dp),
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = title,
            color = colors.keyLabel,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
        )
        Spacer(modifier = Modifier.height(3.dp))
        Text(
            text = subtitle,
            color = colors.keyHint,
            fontSize = 11.5.sp,
            lineHeight = 15.sp,
            maxLines = 3,
        )
    }
}

/**
 * Compact bar rendered above QWERTY while the user types a pin search query,
 * optional pin title, or Organised folder name strictly inside the keyboard surface.
 */
@Composable
fun ClipboardInlineInputBar(
    mode: ClipboardInputMode,
    inputBuffer: String,
    searchResults: List<PinnedClip>,
    colors: HydraKeyboardColors,
    hapticEnabled: Boolean,
    onPastePinnedFromSearch: (PinnedClip) -> Unit,
    onConfirm: () -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (mode == ClipboardInputMode.None) return
    val view = LocalView.current
    fun tapHaptic() {
        if (hapticEnabled) view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
    }

    val promptLabel = when (mode) {
        ClipboardInputMode.SearchPins -> "Search pins"
        is ClipboardInputMode.EditPinTitle -> "Pin title"
        ClipboardInputMode.CreateFolder -> "New folder"
        is ClipboardInputMode.RenameFolder -> "Rename folder"
        ClipboardInputMode.None -> ""
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(colors.canvas)
            .padding(horizontal = 8.dp, vertical = 4.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(36.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(colors.letterKeySurface)
                .border(1.dp, colors.accentPillSurface, RoundedCornerShape(10.dp))
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(
                imageVector = if (mode == ClipboardInputMode.SearchPins) Icons.Rounded.Search else Icons.Rounded.DriveFileRenameOutline,
                contentDescription = null,
                tint = colors.accentPillSurface,
                modifier = Modifier.size(16.dp),
            )
            val textScrollState = rememberScrollState()
            LaunchedEffect(inputBuffer) {
                textScrollState.scrollTo(textScrollState.maxValue)
            }
            Row(
                modifier = Modifier
                    .weight(1f)
                    .horizontalScroll(textScrollState),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = if (inputBuffer.isEmpty()) "$promptLabel…" else "$inputBuffer|",
                    color = if (inputBuffer.isEmpty()) colors.keyHint else colors.keyLabel,
                    fontSize = 13.sp,
                    maxLines = 1,
                )
            }
            Box(
                modifier = Modifier
                    .sizeIn(minWidth = 44.dp, minHeight = 28.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(colors.accentPillSurface)
                    .clickable {
                        tapHaptic()
                        onConfirm()
                    }
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = if (mode == ClipboardInputMode.SearchPins) "View" else "Save",
                    color = colors.accentPillContent,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }
            Box(
                modifier = Modifier
                    .size(30.dp)
                    .clip(CircleShape)
                    .clickable {
                        tapHaptic()
                        onCancel()
                    },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "Cancel input",
                    tint = colors.keyHint,
                    modifier = Modifier.size(18.dp),
                )
            }
        }

        // Fixed-height live match strip in SearchPins mode so the key grid never shifts mid-typing
        if (mode == ClipboardInputMode.SearchPins) {
            Spacer(modifier = Modifier.height(4.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(28.dp)
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (inputBuffer.isBlank()) {
                    Text(
                        text = "Type to filter pinned clips…",
                        color = colors.keyHint,
                        fontSize = 11.5.sp,
                        modifier = Modifier.padding(horizontal = 4.dp),
                    )
                } else if (searchResults.isEmpty()) {
                    Text(
                        text = "No matching pins",
                        color = colors.keyHint,
                        fontSize = 11.5.sp,
                        modifier = Modifier.padding(horizontal = 4.dp),
                    )
                } else {
                    searchResults.take(8).forEach { pin ->
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(colors.modifierKeySurface)
                                .clickable {
                                    tapHaptic()
                                    onPastePinnedFromSearch(pin)
                                }
                                .padding(horizontal = 9.dp, vertical = 4.dp),
                        ) {
                            Text(
                                text = pin.title.ifBlank { pin.preview },
                                color = colors.keyLabel,
                                fontSize = 11.5.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }
    }
}
