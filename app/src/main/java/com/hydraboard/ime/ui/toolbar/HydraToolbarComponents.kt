package com.hydraboard.ime.ui.toolbar

import android.view.HapticFeedbackConstants
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.Redo
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.Dialpad
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Height
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Smartphone
import androidx.compose.material.icons.rounded.TextFields
import androidx.compose.material.icons.rounded.TouchApp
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hydraboard.ime.model.KeyboardGeometryConfig
import com.hydraboard.ime.toolbar.ToolbarActionId
import com.hydraboard.ime.toolbar.ToolbarActionRegistry
import com.hydraboard.ime.ui.theme.HydraKeyboardColors
import kotlin.math.roundToInt

fun ToolbarActionId.icon(): ImageVector = when (this) {
    ToolbarActionId.CLIPBOARD -> Icons.Rounded.ContentPaste
    ToolbarActionId.TEXT_EDITING -> Icons.Rounded.TextFields
    ToolbarActionId.UNDO -> Icons.AutoMirrored.Rounded.Undo
    ToolbarActionId.REDO -> Icons.AutoMirrored.Rounded.Redo
    ToolbarActionId.RESIZE -> Icons.Rounded.Height
    ToolbarActionId.THEME -> Icons.Rounded.Palette
    ToolbarActionId.NUMBER_ROW -> Icons.Rounded.Dialpad
    ToolbarActionId.KEY_POPUP -> Icons.Rounded.TouchApp
    ToolbarActionId.SETTINGS -> Icons.Rounded.Settings
    ToolbarActionId.VOICE -> Icons.Rounded.Mic
    ToolbarActionId.ONE_HANDED -> Icons.Rounded.Smartphone
}

private fun ToolbarActionId.isEnabled(canUndo: Boolean, canRedo: Boolean): Boolean = when (this) {
    ToolbarActionId.UNDO -> canUndo
    ToolbarActionId.REDO -> canRedo
    else -> true
}

private fun ToolbarActionId.isToggleActive(config: KeyboardGeometryConfig): Boolean = when (this) {
    ToolbarActionId.NUMBER_ROW -> config.showNumberRow
    ToolbarActionId.KEY_POPUP -> config.showKeyPopup
    ToolbarActionId.ONE_HANDED -> config.oneHandedMode != com.hydraboard.ime.model.OneHandedMode.OFF
    else -> false
}

private fun ToolbarActionId.subtitle(
    config: KeyboardGeometryConfig,
    recentClipCount: Int,
    pinnedClipCount: Int,
    canUndo: Boolean,
    canRedo: Boolean,
): String = when (this) {
    ToolbarActionId.CLIPBOARD -> "$recentClipCount recent · $pinnedClipCount pinned"
    ToolbarActionId.TEXT_EDITING -> "Cursor & select"
    ToolbarActionId.UNDO -> if (canUndo) "Revert edit" else "Nothing to undo"
    ToolbarActionId.REDO -> if (canRedo) "Reapply edit" else "Nothing to redo"
    ToolbarActionId.RESIZE -> "${config.keyRowHeightDp.roundToInt()} dp height"
    ToolbarActionId.THEME -> config.themeMode.label
    ToolbarActionId.NUMBER_ROW -> if (config.showNumberRow) "On" else "Off"
    ToolbarActionId.KEY_POPUP -> if (config.showKeyPopup) "On" else "Off"
    ToolbarActionId.SETTINGS -> "Preferences"
    ToolbarActionId.VOICE -> "Dictation"
    ToolbarActionId.ONE_HANDED -> config.oneHandedMode.label
}

/**
 * Horizontally swipeable top toolbar displaying 5 visible actions per page with subtle page dots.
 */
@Composable
fun HydraSwipeableToolbarRow(
    actionOrder: List<ToolbarActionId>,
    config: KeyboardGeometryConfig,
    colors: HydraKeyboardColors,
    canUndo: Boolean,
    canRedo: Boolean,
    onActionTap: (ToolbarActionId) -> Unit,
    modifier: Modifier = Modifier,
) {
    val view = LocalView.current
    val pages = remember(actionOrder) { ToolbarActionRegistry.pages(actionOrder) }
    val pagerState = rememberPagerState(initialPage = 0, pageCount = { pages.size })

    fun triggerTapHaptic() {
        if (config.hapticEnabled) {
            view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
        }
    }

    Column(
        modifier = modifier.height(42.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        HorizontalPager(
            state = pagerState,
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
        ) { pageIndex ->
            val pageActions = pages.getOrElse(pageIndex) { emptyList() }
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceEvenly,
            ) {
                for (action in pageActions) {
                    val enabled = action.isEnabled(canUndo = canUndo, canRedo = canRedo)
                    val active = action.isToggleActive(config)
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(31.dp)
                            .padding(horizontal = 2.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(
                                if (active) colors.accentPillSurface.copy(alpha = 0.22f)
                                else Color.Transparent
                            )
                            .alpha(if (enabled) 1f else 0.34f)
                            .clickable(enabled = enabled) {
                                triggerTapHaptic()
                                onActionTap(action)
                            }
                            .semantics {
                                contentDescription = action.title
                                role = Role.Button
                                if (action == ToolbarActionId.NUMBER_ROW || action == ToolbarActionId.KEY_POPUP) {
                                    stateDescription = if (active) "On" else "Off"
                                }
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = action.icon(),
                            contentDescription = null,
                            tint = if (active) colors.accentPillSurface else colors.keyLabel,
                            modifier = Modifier.size(19.dp),
                        )
                    }
                }
            }
        }

        if (pages.size > 1) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(bottom = 2.dp),
            ) {
                repeat(pages.size) { index ->
                    val selected = pagerState.currentPage == index
                    Box(
                        modifier = Modifier
                            .width(if (selected) 10.dp else 3.5.dp)
                            .height(2.5.dp)
                            .clip(CircleShape)
                            .background(
                                if (selected) colors.accentPillSurface
                                else colors.keyHint.copy(alpha = 0.45f)
                            ),
                    )
                }
            }
        }
    }
}

/**
 * In-keyboard 4-square 2-column pill grid menu with an in-keyboard Edit/Reorder pencil mode.
 */
@Composable
fun HydraToolsGridPanel(
    config: KeyboardGeometryConfig,
    colors: HydraKeyboardColors,
    canUndo: Boolean = false,
    canRedo: Boolean = false,
    recentClipCount: Int = 0,
    pinnedClipCount: Int = 0,
    initialEditMode: Boolean = false,
    onBack: () -> Unit,
    onActionTap: (ToolbarActionId) -> Unit,
    onReorderActions: (List<ToolbarActionId>) -> Unit,
    modifier: Modifier = Modifier,
) {
    val view = LocalView.current
    val bodyHeight = (config.keyRowHeightDp * 4f + config.verticalKeyGapDp * 3f).dp
    var isEditMode by remember(initialEditMode) { mutableStateOf(initialEditMode) }
    val orderedActions = remember(config.toolbarActionOrder) {
        ToolbarActionRegistry.sanitizeOrder(config.toolbarActionOrder)
    }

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
        verticalArrangement = Arrangement.spacedBy(config.verticalKeyGapDp.dp),
    ) {
        // Header bar (42dp)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(42.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(colors.modifierKeySurface)
                        .clickable {
                            triggerTapHaptic()
                            if (isEditMode) isEditMode = false else onBack()
                        }
                        .semantics { contentDescription = "Back to keyboard" },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = null,
                        tint = colors.keyLabel,
                        modifier = Modifier.size(20.dp),
                    )
                }
                Column {
                    Text(
                        text = if (isEditMode) "Edit toolbar" else "Tools",
                        color = colors.keyLabel,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                    )
                    if (isEditMode) {
                        Text(
                            text = "Top 5 appear on page 1",
                            color = colors.keyHint,
                            fontSize = 11.sp,
                            maxLines = 1,
                        )
                    }
                }
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (isEditMode) {
                    Surface(
                        onClick = {
                            triggerTapHaptic()
                            onReorderActions(ToolbarActionRegistry.DEFAULT_ORDER)
                        },
                        shape = CircleShape,
                        color = colors.modifierKeySurface,
                        modifier = Modifier.height(34.dp),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp),
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.RestartAlt,
                                contentDescription = null,
                                tint = colors.keyLabel,
                                modifier = Modifier.size(16.dp),
                            )
                            Text(
                                text = "Reset",
                                color = colors.keyLabel,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                            )
                        }
                    }

                    Surface(
                        onClick = {
                            triggerTapHaptic()
                            isEditMode = false
                        },
                        shape = CircleShape,
                        color = colors.accentPillSurface,
                        modifier = Modifier.height(34.dp),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp),
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Check,
                                contentDescription = null,
                                tint = colors.accentPillContent,
                                modifier = Modifier.size(16.dp),
                            )
                            Text(
                                text = "Done",
                                color = colors.accentPillContent,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }
                } else {
                    Surface(
                        onClick = {
                            triggerTapHaptic()
                            isEditMode = true
                        },
                        shape = CircleShape,
                        color = colors.modifierKeySurface,
                        modifier = Modifier
                            .height(34.dp)
                            .semantics { contentDescription = "Edit toolbar order" },
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 11.dp),
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Edit,
                                contentDescription = null,
                                tint = colors.keyLabel,
                                modifier = Modifier.size(15.dp),
                            )
                            Text(
                                text = "Edit",
                                color = colors.keyLabel,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                            )
                        }
                    }
                }
            }
        }

        // 2-Column Pill Grid Body
        LazyVerticalGrid(
            columns = GridCells.Fixed(2),
            modifier = Modifier
                .fillMaxWidth()
                .height(bodyHeight),
            contentPadding = PaddingValues(bottom = 2.dp),
            horizontalArrangement = Arrangement.spacedBy(7.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            item(span = { GridItemSpan(2) }) {
                GridSectionLabel(
                    text = if (isEditMode) "PINNED ON BAR (SLOTS 1–5)" else "TOOLBAR · PAGE 1",
                    colors = colors,
                )
            }

            val pinnedCount = ToolbarActionRegistry.VISIBLE_ACTIONS_PER_PAGE.coerceAtMost(orderedActions.size)
            items(pinnedCount, key = { orderedActions[it].name }) { index ->
                val action = orderedActions[index]
                ToolGridPill(
                    action = action,
                    index = index,
                    totalCount = orderedActions.size,
                    isPinnedSlot = true,
                    isEditMode = isEditMode,
                    config = config,
                    colors = colors,
                    canUndo = canUndo,
                    canRedo = canRedo,
                    recentClipCount = recentClipCount,
                    pinnedClipCount = pinnedClipCount,
                    onTap = {
                        triggerTapHaptic()
                        onActionTap(action)
                    },
                    onMoveEarlier = {
                        triggerTapHaptic()
                        onReorderActions(ToolbarActionRegistry.swapAdjacent(orderedActions, index, -1))
                    },
                    onMoveLater = {
                        triggerTapHaptic()
                        onReorderActions(ToolbarActionRegistry.swapAdjacent(orderedActions, index, +1))
                    },
                )
            }

            if (orderedActions.size > pinnedCount) {
                item(span = { GridItemSpan(2) }) {
                    GridSectionLabel(
                        text = if (isEditMode) "MORE TOOLS (SLOTS 6–${orderedActions.size})" else "MORE TOOLS · SWIPE BAR",
                        colors = colors,
                        modifier = Modifier.padding(top = 2.dp),
                    )
                }

                val overflowCount = orderedActions.size - pinnedCount
                items(overflowCount, key = { orderedActions[pinnedCount + it].name }) { offset ->
                    val index = pinnedCount + offset
                    val action = orderedActions[index]
                    ToolGridPill(
                        action = action,
                        index = index,
                        totalCount = orderedActions.size,
                        isPinnedSlot = false,
                        isEditMode = isEditMode,
                        config = config,
                        colors = colors,
                        canUndo = canUndo,
                        canRedo = canRedo,
                        recentClipCount = recentClipCount,
                        pinnedClipCount = pinnedClipCount,
                        onTap = {
                            triggerTapHaptic()
                            onActionTap(action)
                        },
                        onMoveEarlier = {
                            triggerTapHaptic()
                            onReorderActions(ToolbarActionRegistry.swapAdjacent(orderedActions, index, -1))
                        },
                        onMoveLater = {
                            triggerTapHaptic()
                            onReorderActions(ToolbarActionRegistry.swapAdjacent(orderedActions, index, +1))
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun GridSectionLabel(
    text: String,
    colors: HydraKeyboardColors,
    modifier: Modifier = Modifier,
) {
    Text(
        text = text,
        color = colors.keyHint,
        fontSize = 10.5.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = 0.6.sp,
        maxLines = 1,
        modifier = modifier.padding(horizontal = 4.dp, vertical = 1.dp),
    )
}

@Composable
private fun ToolGridPill(
    action: ToolbarActionId,
    index: Int,
    totalCount: Int,
    isPinnedSlot: Boolean,
    isEditMode: Boolean,
    config: KeyboardGeometryConfig,
    colors: HydraKeyboardColors,
    canUndo: Boolean,
    canRedo: Boolean,
    recentClipCount: Int,
    pinnedClipCount: Int,
    onTap: () -> Unit,
    onMoveEarlier: () -> Unit,
    onMoveLater: () -> Unit,
) {
    val enabled = isEditMode || action.isEnabled(canUndo = canUndo, canRedo = canRedo)
    val active = !isEditMode && action.isToggleActive(config)
    val surfaceColor = if (active) colors.accentPillSurface else colors.letterKeySurface
    val fgColor = if (active) colors.accentPillContent else colors.keyLabel
    val subColor = if (active) colors.accentPillContent.copy(alpha = 0.82f) else colors.keyHint

    Surface(
        onClick = { if (!isEditMode && enabled) onTap() },
        enabled = !isEditMode && enabled,
        shape = RoundedCornerShape(16.dp),
        color = surfaceColor,
        modifier = Modifier
            .fillMaxWidth()
            .height(44.dp)
            .alpha(if (enabled) 1f else 0.42f),
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = if (isEditMode) 7.dp else 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(if (isEditMode) 6.dp else 8.dp),
        ) {
            if (isEditMode) {
                Box(
                    modifier = Modifier
                        .size(20.dp)
                        .clip(CircleShape)
                        .background(
                            if (isPinnedSlot) colors.accentPillSurface
                            else colors.modifierKeySurface
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "${index + 1}",
                        color = if (isPinnedSlot) colors.accentPillContent else colors.keyHint,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        style = TextStyle(fontFeatureSettings = "tnum"),
                    )
                }
            } else {
                Icon(
                    imageVector = action.icon(),
                    contentDescription = null,
                    tint = fgColor,
                    modifier = Modifier.size(19.dp),
                )
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.Center,
            ) {
                Text(
                    text = if (isEditMode) action.shortLabel else action.title,
                    color = fgColor,
                    fontSize = if (isEditMode) 12.sp else 12.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (!isEditMode) {
                    Text(
                        text = action.subtitle(
                            config = config,
                            recentClipCount = recentClipCount,
                            pinnedClipCount = pinnedClipCount,
                            canUndo = canUndo,
                            canRedo = canRedo,
                        ),
                        color = subColor,
                        fontSize = 10.5.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            if (isEditMode) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    ReorderArrowButton(
                        icon = Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                        description = "Move ${action.title} earlier",
                        enabled = index > 0,
                        colors = colors,
                        onClick = onMoveEarlier,
                    )
                    ReorderArrowButton(
                        icon = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                        description = "Move ${action.title} later",
                        enabled = index < totalCount - 1,
                        colors = colors,
                        onClick = onMoveLater,
                    )
                }
            }
        }
    }
}

@Composable
private fun ReorderArrowButton(
    icon: ImageVector,
    description: String,
    enabled: Boolean,
    colors: HydraKeyboardColors,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .size(24.dp)
            .clip(CircleShape)
            .background(colors.modifierKeySurface)
            .alpha(if (enabled) 1f else 0.30f)
            .clickable(enabled = enabled, onClick = onClick)
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = colors.keyLabel,
            modifier = Modifier.size(16.dp),
        )
    }
}
