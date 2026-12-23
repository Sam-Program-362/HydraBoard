package com.hydraboard.ime.ui.editing

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Backspace
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.Redo
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ContentCut
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.FirstPage
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.LastPage
import androidx.compose.material.icons.rounded.SelectAll
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hydraboard.ime.model.KeyboardGeometryConfig
import com.hydraboard.ime.ui.theme.HydraKeyboardColors

enum class CursorDirection {
    LEFT,
    RIGHT,
    UP,
    DOWN,
    LINE_START,
    LINE_END,
}

data class TextEditingCallbacks(
    val onBackToKeyboard: () -> Unit,
    val onMoveCursor: (CursorDirection) -> Unit,
    val onToggleSelectionMode: () -> Unit,
    val onSelectAll: () -> Unit,
    val onCopy: () -> Unit,
    val onCut: () -> Unit,
    val onPaste: () -> Unit,
    val onDelete: () -> Unit = {},
    val onUndo: () -> Unit,
    val onRedo: () -> Unit,
)

/**
 * In-keyboard Text-Editing Panel rendered directly inside the keyboard surface
 * (no external popup/screen). Matches HydraBoard's calm Soft Dark/Light palette.
 */
@Composable
fun HydraTextEditingPanel(
    config: KeyboardGeometryConfig,
    colors: HydraKeyboardColors,
    isSelectionMode: Boolean,
    canUndo: Boolean,
    canRedo: Boolean,
    callbacks: TextEditingCallbacks,
    modifier: Modifier = Modifier,
) {
    val bodyHeight = (config.keyRowHeightDp * 4f + config.verticalKeyGapDp * 3f).dp

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(colors.canvas)
            .padding(
                start = 8.dp,
                end = 8.dp,
                top = 4.dp,
                bottom = config.bottomPaddingDp.dp,
            ),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        // Top header bar (same 42dp rhythm as HydraTopStrip)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(42.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(colors.modifierKeySurface)
                        .clickable(onClick = callbacks.onBackToKeyboard)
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
                        text = "Text editing",
                        color = colors.keyLabel,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                    if (isSelectionMode) {
                        Text(
                            text = "Selection on",
                            color = colors.accentPillSurface,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                        )
                    }
                }
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                HeaderActionPill(
                    icon = Icons.AutoMirrored.Rounded.Undo,
                    label = "Undo",
                    enabled = canUndo,
                    colors = colors,
                    onClick = callbacks.onUndo,
                )
                HeaderActionPill(
                    icon = Icons.AutoMirrored.Rounded.Redo,
                    label = "Redo",
                    enabled = canRedo,
                    colors = colors,
                    onClick = callbacks.onRedo,
                )
            }
        }

        // Main 2-column editing deck
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(bodyHeight),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            // Left: Symmetric 3x3 D-pad + Select toggle + Home/End + Delete escape hatch
            Column(
                modifier = Modifier
                    .weight(1.38f)
                    .fillMaxHeight(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                // Row 1: Home | Up | End
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    EditingIconButton(
                        icon = Icons.Rounded.FirstPage,
                        contentDesc = "Line start",
                        colors = colors,
                        isModifier = true,
                        onClick = { callbacks.onMoveCursor(CursorDirection.LINE_START) },
                        modifier = Modifier.weight(1f).fillMaxHeight(),
                    )
                    EditingIconButton(
                        icon = Icons.Rounded.KeyboardArrowUp,
                        contentDesc = "Cursor up",
                        colors = colors,
                        isModifier = false,
                        onClick = { callbacks.onMoveCursor(CursorDirection.UP) },
                        modifier = Modifier.weight(1.22f).fillMaxHeight(),
                    )
                    EditingIconButton(
                        icon = Icons.Rounded.LastPage,
                        contentDesc = "Line end",
                        colors = colors,
                        isModifier = true,
                        onClick = { callbacks.onMoveCursor(CursorDirection.LINE_END) },
                        modifier = Modifier.weight(1f).fillMaxHeight(),
                    )
                }

                // Row 2: Left | Select Toggle | Right
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    EditingIconButton(
                        icon = Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                        contentDesc = "Cursor left",
                        colors = colors,
                        isModifier = false,
                        onClick = { callbacks.onMoveCursor(CursorDirection.LEFT) },
                        modifier = Modifier.weight(1f).fillMaxHeight(),
                    )
                    Surface(
                        onClick = callbacks.onToggleSelectionMode,
                        modifier = Modifier.weight(1.22f).fillMaxHeight(),
                        shape = RoundedCornerShape(12.dp),
                        color = if (isSelectionMode) colors.accentPillSurface else colors.letterKeySurface,
                        border = if (isSelectionMode) null else BorderStroke(1.dp, colors.popupBorder),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 6.dp),
                            horizontalArrangement = Arrangement.spacedBy(3.dp, Alignment.CenterHorizontally),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            if (isSelectionMode) {
                                Icon(
                                    imageVector = Icons.Rounded.Check,
                                    contentDescription = null,
                                    tint = colors.accentPillContent,
                                    modifier = Modifier.size(14.dp),
                                )
                            }
                            Text(
                                text = "Select",
                                color = if (isSelectionMode) colors.accentPillContent else colors.keyLabel,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                            )
                        }
                    }
                    EditingIconButton(
                        icon = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                        contentDesc = "Cursor right",
                        colors = colors,
                        isModifier = false,
                        onClick = { callbacks.onMoveCursor(CursorDirection.RIGHT) },
                        modifier = Modifier.weight(1f).fillMaxHeight(),
                    )
                }

                // Row 3: Calm spacer | Down (1-column symmetric with Up) | Delete/Backspace
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Spacer(modifier = Modifier.weight(1f).fillMaxHeight())
                    EditingIconButton(
                        icon = Icons.Rounded.KeyboardArrowDown,
                        contentDesc = "Cursor down",
                        colors = colors,
                        isModifier = false,
                        onClick = { callbacks.onMoveCursor(CursorDirection.DOWN) },
                        modifier = Modifier.weight(1.22f).fillMaxHeight(),
                    )
                    EditingIconButton(
                        icon = Icons.AutoMirrored.Outlined.Backspace,
                        contentDesc = "Delete selection or character",
                        colors = colors,
                        isModifier = true,
                        onClick = callbacks.onDelete,
                        modifier = Modifier.weight(1f).fillMaxHeight(),
                    )
                }
            }

            // Right: Clipboard & Selection actions
            Column(
                modifier = Modifier
                    .weight(0.92f)
                    .fillMaxHeight(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                EditingActionRowButton(
                    icon = Icons.Rounded.SelectAll,
                    label = "Select all",
                    colors = colors,
                    onClick = callbacks.onSelectAll,
                    modifier = Modifier.fillMaxWidth().weight(1f),
                )
                EditingActionRowButton(
                    icon = Icons.Rounded.ContentCopy,
                    label = "Copy",
                    colors = colors,
                    onClick = callbacks.onCopy,
                    modifier = Modifier.fillMaxWidth().weight(1f),
                )
                EditingActionRowButton(
                    icon = Icons.Rounded.ContentCut,
                    label = "Cut",
                    colors = colors,
                    onClick = callbacks.onCut,
                    modifier = Modifier.fillMaxWidth().weight(1f),
                )
                EditingActionRowButton(
                    icon = Icons.Rounded.ContentPaste,
                    label = "Paste",
                    colors = colors,
                    onClick = callbacks.onPaste,
                    modifier = Modifier.fillMaxWidth().weight(1f),
                )
            }
        }
    }
}

@Composable
private fun HeaderActionPill(
    icon: ImageVector,
    label: String,
    enabled: Boolean,
    colors: HydraKeyboardColors,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = CircleShape,
        color = colors.letterKeySurface,
        modifier = Modifier
            .height(34.dp)
            .alpha(if (enabled) 1f else 0.42f),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 11.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = colors.keyLabel,
                modifier = Modifier.size(16.dp),
            )
            Text(
                text = label,
                color = colors.keyLabel,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
            )
        }
    }
}

@Composable
private fun EditingIconButton(
    icon: ImageVector,
    contentDesc: String,
    colors: HydraKeyboardColors,
    isModifier: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        onClick = onClick,
        modifier = modifier,
        shape = RoundedCornerShape(10.dp),
        color = if (isModifier) colors.modifierKeySurface else colors.letterKeySurface,
    ) {
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = contentDesc,
                tint = colors.keyLabel,
                modifier = Modifier.size(22.dp),
            )
        }
    }
}

@Composable
private fun EditingActionRowButton(
    icon: ImageVector,
    label: String,
    colors: HydraKeyboardColors,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        onClick = onClick,
        modifier = modifier,
        shape = RoundedCornerShape(10.dp),
        color = colors.letterKeySurface,
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = colors.keyLabel,
                modifier = Modifier.size(18.dp),
            )
            Text(
                text = label,
                color = colors.keyLabel,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
            )
        }
    }
}
