package com.hydraboard.ime.ui.keyboard

import android.view.HapticFeedbackConstants
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Backspace
import androidx.compose.material.icons.automirrored.rounded.KeyboardReturn
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.SentimentSatisfied
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hydraboard.ime.layout.LayoutRegistry
import com.hydraboard.ime.model.KeySpec
import com.hydraboard.ime.model.KeyType
import com.hydraboard.ime.model.KeyboardGeometryConfig
import com.hydraboard.ime.model.KeyboardPageId
import com.hydraboard.ime.model.KeyboardRow
import com.hydraboard.ime.model.KeyboardSurfaceMode
import com.hydraboard.ime.model.SuggestionItem
import com.hydraboard.ime.shift.ShiftModeController
import com.hydraboard.ime.shift.ShiftModeOption
import com.hydraboard.ime.shift.ShiftModeRegistry
import com.hydraboard.ime.shift.ShiftState
import com.hydraboard.ime.ui.editing.HydraTextEditingPanel
import com.hydraboard.ime.ui.editing.TextEditingCallbacks
import com.hydraboard.ime.ui.theme.HydraKeyboardColors
import com.hydraboard.ime.ui.theme.LocalHydraKeyboardColors
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs

data class HydraKeyboardCallbacks(
    val onCommitText: (String) -> Unit,
    val onBackspace: () -> Unit,
    val onEnter: () -> Unit,
    val onShiftTap: () -> Unit,
    val onShiftHoldMenu: () -> Unit,
    val onSelectShiftMode: (String) -> Unit,
    val onDismissShiftMenu: () -> Unit,
    val onSwitchPage: (KeyboardPageId) -> Unit,
    val onSuggestionTap: (SuggestionItem) -> Unit = { item ->
        onCommitText(if (item.isEmoji) item.text else "${item.text} ")
    },
    val onSpacebarCursorMove: (Int) -> Unit = {},
    val onBackspaceSwipeDeleteWords: (Int) -> Unit = {},
    val onOpenTextEditing: () -> Unit = {},
    val onToolbarMenuTap: () -> Unit = {},
    val onVoiceTap: () -> Unit = {},
)

@Composable
fun HydraKeyboardSurface(
    layoutRegistry: LayoutRegistry,
    activePage: KeyboardPageId,
    shiftState: ShiftState,
    availableShiftModes: List<ShiftModeOption>,
    config: KeyboardGeometryConfig,
    callbacks: HydraKeyboardCallbacks,
    activePackId: String = LayoutRegistry.DEFAULT_ENGLISH_PACK_ID,
    shiftModeRegistry: ShiftModeRegistry? = null,
    precedingText: CharSequence = "",
    suggestions: List<SuggestionItem> = listOf(
        SuggestionItem("to"),
        SuggestionItem("the"),
        SuggestionItem("and"),
    ),
    surfaceMode: KeyboardSurfaceMode = KeyboardSurfaceMode.KEYBOARD,
    isSelectionMode: Boolean = false,
    canUndo: Boolean = false,
    canRedo: Boolean = false,
    textEditingCallbacks: TextEditingCallbacks? = null,
    modifier: Modifier = Modifier,
) {
    val colors = LocalHydraKeyboardColors.current

    if (surfaceMode == KeyboardSurfaceMode.TEXT_EDITING && textEditingCallbacks != null) {
        HydraTextEditingPanel(
            config = config,
            colors = colors,
            isSelectionMode = isSelectionMode,
            canUndo = canUndo,
            canRedo = canRedo,
            callbacks = textEditingCallbacks,
            modifier = modifier,
        )
        return
    }

    val page = remember(layoutRegistry, activePackId, activePage) { layoutRegistry.getPage(activePage) }
    val showUppercase = shiftState.shouldDisplayUppercaseKeys(precedingText, shiftModeRegistry)
    val rowsToRender = remember(page, config.showNumberRow, activePage) {
        if (config.showNumberRow && activePage == KeyboardPageId.QWERTY) {
            listOf(layoutRegistry.numberRow()) + page.rows
        } else {
            page.rows
        }
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .background(colors.canvas)
            .padding(
                start = 6.dp,
                end = 6.dp,
                top = 4.dp,
                bottom = config.bottomPaddingDp.dp,
            )
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(config.verticalKeyGapDp.dp),
        ) {
            HydraTopStrip(
                suggestions = suggestions,
                colors = colors,
                onMenuTap = callbacks.onToolbarMenuTap,
                onTextEditTap = callbacks.onOpenTextEditing,
                onVoiceTap = callbacks.onVoiceTap,
                onSuggestionTap = callbacks.onSuggestionTap,
            )

            rowsToRender.forEach { row ->
                HydraKeyRow(
                    row = row,
                    config = config,
                    colors = colors,
                    shiftState = shiftState,
                    showUppercase = showUppercase,
                    callbacks = callbacks,
                )
            }
        }

        if (shiftState.isModeMenuOpen) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(colors.popupScrim)
                    .clickable(onClick = callbacks.onDismissShiftMenu)
            )
            ShiftModePopupBar(
                modes = availableShiftModes,
                activeModeId = shiftState.activeModeId,
                rowHeightDp = config.keyRowHeightDp,
                colors = colors,
                onSelectMode = callbacks.onSelectShiftMode,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(
                        start = 2.dp,
                        bottom = (config.keyRowHeightDp * 2f + config.verticalKeyGapDp * 2f + 2f).dp,
                    ),
            )
        }
    }
}

@Composable
private fun HydraTopStrip(
    suggestions: List<SuggestionItem>,
    colors: HydraKeyboardColors,
    onMenuTap: () -> Unit,
    onTextEditTap: () -> Unit,
    onVoiceTap: () -> Unit,
    onSuggestionTap: (SuggestionItem) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(42.dp)
            .padding(horizontal = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(32.dp)
                .clip(CircleShape)
                .clickable(onClick = onMenuTap)
                .semantics { contentDescription = "Toolbar menu" },
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Rounded.Apps,
                contentDescription = null,
                tint = colors.keyLabel,
                modifier = Modifier.size(19.dp),
            )
        }

        Box(
            modifier = Modifier
                .size(32.dp)
                .clip(CircleShape)
                .clickable(onClick = onTextEditTap)
                .semantics { contentDescription = "Text editing" },
            contentAlignment = Alignment.Center,
        ) {
            TextEditingCursorGlyph(
                color = colors.keyHint,
                modifier = Modifier.size(19.dp),
            )
        }

        Box(
            modifier = Modifier
                .padding(horizontal = 2.dp)
                .width(1.dp)
                .height(16.dp)
                .background(colors.stripDivider)
        )

        Row(
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            suggestions.forEachIndexed { index, item ->
                if (index > 0) {
                    Box(
                        modifier = Modifier
                            .width(1.dp)
                            .height(16.dp)
                            .background(colors.stripDivider)
                    )
                }
                val slotModifier = if (item.isEmoji) {
                    Modifier.width(40.dp)
                } else {
                    Modifier.weight(1f)
                }
                Box(
                    modifier = slotModifier
                        .height(36.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { onSuggestionTap(item) }
                        .padding(horizontal = if (item.isEmoji) 2.dp else 4.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = item.text,
                        color = if (item.isPrimary) colors.accentPillSurface else colors.keyLabel,
                        fontSize = if (item.isEmoji) 18.sp else if (suggestions.size >= 4) 13.sp else 15.sp,
                        fontWeight = if (item.isPrimary) FontWeight.SemiBold else FontWeight.Normal,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }

        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(CircleShape)
                .background(colors.letterKeySurface)
                .clickable(onClick = onVoiceTap)
                .semantics { contentDescription = "Voice input" },
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Rounded.Mic,
                contentDescription = null,
                tint = colors.keyLabel,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

/**
 * Single-row, single-button-height floating Shift Mode Menu triggered by holding Shift for 1.3s.
 * Width scales dynamically to the exact number of registered modes.
 */
@Composable
fun ShiftModePopupBar(
    modes: List<ShiftModeOption>,
    activeModeId: String,
    rowHeightDp: Float,
    colors: HydraKeyboardColors,
    onSelectMode: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val outerRadius = 16.dp
    val innerPadding = 5.dp
    val innerRadius = 11.dp

    Surface(
        modifier = modifier
            .wrapContentWidth()
            .height(rowHeightDp.dp),
        shape = RoundedCornerShape(outerRadius),
        color = colors.popupSurface,
        border = BorderStroke(1.dp, colors.popupBorder),
        shadowElevation = 10.dp,
    ) {
        Row(
            modifier = Modifier
                .horizontalScroll(rememberScrollState())
                .padding(innerPadding),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            modes.forEach { mode ->
                val selected = mode.id == activeModeId
                val bg = if (selected) colors.accentPillSurface else Color.Transparent
                val fg = if (selected) colors.accentPillContent else colors.keyLabel
                val badgeColor = if (selected) colors.accentPillContent else colors.keyHint
                Box(
                    modifier = Modifier
                        .height((rowHeightDp - 10f).dp)
                        .clip(RoundedCornerShape(innerRadius))
                        .background(bg)
                        .clickable { onSelectMode(mode.id) }
                        .padding(horizontal = 12.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = mode.badgeLabel,
                            color = badgeColor,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            text = mode.shortLabel,
                            color = fg,
                            fontSize = 13.sp,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HydraKeyRow(
    row: KeyboardRow,
    config: KeyboardGeometryConfig,
    colors: HydraKeyboardColors,
    shiftState: ShiftState,
    showUppercase: Boolean,
    callbacks: HydraKeyboardCallbacks,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(config.keyRowHeightDp.dp),
        horizontalArrangement = Arrangement.spacedBy(config.horizontalKeyGapDp.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (row.horizontalInsetWeight > 0f) {
            Spacer(modifier = Modifier.weight(row.horizontalInsetWeight))
        }

        row.keys.forEach { key ->
            HydraKeyButton(
                key = key,
                config = config,
                colors = colors,
                shiftState = shiftState,
                showUppercase = showUppercase,
                callbacks = callbacks,
                modifier = Modifier
                    .weight(key.weight)
                    .fillMaxSize(),
            )
        }

        if (row.horizontalInsetWeight > 0f) {
            Spacer(modifier = Modifier.weight(row.horizontalInsetWeight))
        }
    }
}

@Composable
private fun HydraKeyButton(
    key: KeySpec,
    config: KeyboardGeometryConfig,
    colors: HydraKeyboardColors,
    shiftState: ShiftState,
    showUppercase: Boolean,
    callbacks: HydraKeyboardCallbacks,
    modifier: Modifier = Modifier,
) {
    val view = LocalView.current
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val currentCallbacks by rememberUpdatedState(callbacks)
    var isPressed by remember { mutableStateOf(false) }

    val spaceGlideStepPx = with(density) { 14.dp.toPx() }
    val backspaceSwipeStepPx = with(density) { 28.dp.toPx() }

    val isModifierStyle = key.keyType != KeyType.LETTER &&
        key.keyType != KeyType.SYMBOL &&
        key.keyType != KeyType.SPACE

    val isTitleShiftActive = key.keyType == KeyType.SHIFT && shiftState.isTitleMode
    val isCapsOrSingleShift = key.keyType == KeyType.SHIFT && (shiftState.isCapsLock || shiftState.isSingleCap)

    val containerColor = when {
        isTitleShiftActive -> colors.accentPillSurface
        isPressed && isModifierStyle -> colors.modifierKeyPressed
        isPressed -> colors.letterKeyPressed
        !config.showKeyBorders && key.keyType == KeyType.LETTER -> Color.Transparent
        isModifierStyle -> colors.modifierKeySurface
        else -> colors.letterKeySurface
    }

    val contentColor = if (isTitleShiftActive) colors.accentPillContent else colors.keyLabel
    val shape = if (key.isPill) {
        CircleShape
    } else {
        RoundedCornerShape(config.keyCornerRadiusDp.dp)
    }

    val displayLabel = when {
        key.keyType == KeyType.LETTER && showUppercase -> key.primaryLabel.uppercase()
        else -> key.primaryLabel
    }

    Box(
        modifier = modifier
            .clip(shape)
            .background(containerColor)
            .then(
                if (config.showKeyBorders && isCapsOrSingleShift && !isTitleShiftActive) {
                    Modifier.border(1.5.dp, colors.accentPillSurface, shape)
                } else {
                    Modifier
                }
            )
            .pointerInput(key.id, config.longPressDelayMs, config.hapticEnabled) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    isPressed = true
                    var holdJob: Job? = null
                    try {
                        if (config.hapticEnabled) {
                            view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                        }

                        if (key.keyType == KeyType.SPACE) {
                            var lastX = down.position.x
                            var accumDx = 0f
                            var glided = false
                            var pointerUpClean = false
                            while (true) {
                                val event = awaitPointerEvent(PointerEventPass.Main)
                                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                if (!change.pressed) {
                                    pointerUpClean = !change.isConsumed
                                    break
                                }
                                val dx = change.position.x - lastX
                                lastX = change.position.x
                                accumDx += dx
                                while (abs(accumDx) >= spaceGlideStepPx) {
                                    val step = if (accumDx > 0f) 1 else -1
                                    accumDx -= step * spaceGlideStepPx
                                    glided = true
                                    if (config.hapticEnabled) {
                                        view.performHapticFeedback(HapticFeedbackConstants.TEXT_HANDLE_MOVE)
                                    }
                                    currentCallbacks.onSpacebarCursorMove(step)
                                }
                                if (glided) change.consume()
                            }
                            if (!glided && pointerUpClean) {
                                dispatchKeyTap(key, currentCallbacks)
                            }
                            return@awaitEachGesture
                        }

                        var holdConsumed = false
                        var swipeWordsCount = 0
                        holdJob = when {
                            key.keyType == KeyType.SHIFT -> scope.launch {
                                delay(ShiftModeController.HOLD_MENU_DURATION_MS)
                                holdConsumed = true
                                currentCallbacks.onShiftHoldMenu()
                            }
                            key.keyType == KeyType.BACKSPACE -> scope.launch {
                                delay(config.longPressDelayMs)
                                if (swipeWordsCount == 0) {
                                    holdConsumed = true
                                    while (true) {
                                        currentCallbacks.onBackspace()
                                        delay(55L)
                                    }
                                }
                            }
                            key.secondaryOutput != null -> scope.launch {
                                delay(config.longPressDelayMs)
                                holdConsumed = true
                                currentCallbacks.onCommitText(key.secondaryOutput)
                            }
                            else -> null
                        }

                        if (key.keyType == KeyType.BACKSPACE) {
                            val startX = down.position.x
                            var pointerUpClean = false
                            var startedSwipe = false
                            while (true) {
                                val event = awaitPointerEvent(PointerEventPass.Main)
                                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                if (!change.pressed) {
                                    pointerUpClean = !change.isConsumed
                                    break
                                }
                                val dragLeft = startX - change.position.x
                                if (dragLeft >= backspaceSwipeStepPx) {
                                    holdJob?.cancel()
                                    startedSwipe = true
                                    val words = (dragLeft / backspaceSwipeStepPx).toInt().coerceAtLeast(1)
                                    if (words != swipeWordsCount) {
                                        swipeWordsCount = words
                                        if (config.hapticEnabled) {
                                            view.performHapticFeedback(HapticFeedbackConstants.TEXT_HANDLE_MOVE)
                                        }
                                    }
                                    change.consume()
                                } else if (startedSwipe) {
                                    swipeWordsCount = 0
                                    change.consume()
                                }
                            }
                            if (swipeWordsCount > 0 && pointerUpClean) {
                                currentCallbacks.onBackspaceSwipeDeleteWords(swipeWordsCount)
                            } else if (!startedSwipe && pointerUpClean && !holdConsumed) {
                                dispatchKeyTap(key, currentCallbacks)
                            }
                            return@awaitEachGesture
                        }

                        val up = waitForUpOrCancellation()
                        if (up != null && !holdConsumed) {
                            dispatchKeyTap(key, currentCallbacks)
                        }
                    } finally {
                        holdJob?.cancel()
                        isPressed = false
                    }
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        if (config.showKeyBorders && !isModifierStyle && colors.letterKeyBevel != Color.Transparent) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(colors.letterKeyBevel)
            )
        }

        if (config.showLongPressHints && !key.secondaryHint.isNullOrEmpty()) {
            Text(
                text = key.secondaryHint,
                color = colors.keyHint,
                fontSize = 9.5.sp,
                lineHeight = 10.sp,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 4.dp, end = 5.5.dp),
            )
        }

        if (key.keyType == KeyType.SHIFT) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 6.dp, end = 6.dp)
                    .size(3.5.dp)
                    .clip(CircleShape)
                    .background(
                        if (isTitleShiftActive) {
                            colors.accentPillContent.copy(alpha = 0.55f)
                        } else {
                            colors.keyHint.copy(alpha = 0.7f)
                        }
                    )
            )
        }

        when (key.keyType) {
            KeyType.SHIFT -> {
                val shiftDesc = when {
                    shiftState.isTitleMode -> "Title Mode"
                    shiftState.isCapsLock -> "Caps lock"
                    shiftState.isSingleCap -> "Shift active"
                    else -> "Shift"
                }
                if (shiftState.isTitleMode) {
                    Text(
                        text = "Aa",
                        color = contentColor,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.semantics { contentDescription = shiftDesc },
                    )
                } else {
                    ShiftArrowGlyph(
                        color = contentColor,
                        filled = shiftState.isSingleCap || shiftState.isCapsLock,
                        capsLockBar = shiftState.isCapsLock,
                        modifier = Modifier
                            .size(21.dp)
                            .semantics { contentDescription = shiftDesc },
                    )
                }
            }
            KeyType.BACKSPACE -> {
                Icon(
                    imageVector = Icons.AutoMirrored.Outlined.Backspace,
                    contentDescription = "Backspace",
                    tint = contentColor,
                    modifier = Modifier.size(21.dp),
                )
            }
            KeyType.ENTER -> {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.KeyboardReturn,
                    contentDescription = "Enter",
                    tint = contentColor,
                    modifier = Modifier.size(21.dp),
                )
            }
            KeyType.EMOJI -> {
                Icon(
                    imageVector = Icons.Rounded.SentimentSatisfied,
                    contentDescription = "Emoji",
                    tint = contentColor,
                    modifier = Modifier.size(21.dp),
                )
            }
            KeyType.SPACE -> {
                Text(
                    text = displayLabel,
                    color = colors.keyHint,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                )
            }
            else -> {
                Text(
                    text = displayLabel,
                    color = contentColor,
                    fontSize = if (key.keyType == KeyType.SYMBOLS_TOGGLE || key.keyType == KeyType.NUMPAD_TOGGLE) {
                        14.sp
                    } else {
                        21.sp
                    },
                    fontWeight = FontWeight.Normal,
                )
            }
        }
    }
}

/**
 * Gboard-style thick-outlined hollow Shift arrow matching the stroke weight of Outlined Backspace.
 */
@Composable
private fun ShiftArrowGlyph(
    color: Color,
    filled: Boolean,
    capsLockBar: Boolean,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val bottomY = if (capsLockBar) h * 0.72f else h * 0.84f
        val headY = h * 0.46f
        val topY = h * 0.14f

        val arrowPath = Path().apply {
            moveTo(w * 0.50f, topY)
            lineTo(w * 0.86f, headY)
            lineTo(w * 0.66f, headY)
            lineTo(w * 0.66f, bottomY)
            lineTo(w * 0.34f, bottomY)
            lineTo(w * 0.34f, headY)
            lineTo(w * 0.14f, headY)
            close()
        }

        if (filled) {
            drawPath(path = arrowPath, color = color, style = Fill)
        } else {
            drawPath(
                path = arrowPath,
                color = color,
                style = Stroke(
                    width = 1.85.dp.toPx(),
                    cap = StrokeCap.Round,
                    join = StrokeJoin.Round,
                ),
            )
        }

        if (capsLockBar) {
            val barY = h * 0.88f
            drawLine(
                color = color,
                start = Offset(w * 0.30f, barY),
                end = Offset(w * 0.70f, barY),
                strokeWidth = 2.dp.toPx(),
                cap = StrokeCap.Round,
            )
        }
    }
}

private fun dispatchKeyTap(
    key: KeySpec,
    callbacks: HydraKeyboardCallbacks,
) {
    when (key.keyType) {
        KeyType.SHIFT -> callbacks.onShiftTap()
        KeyType.BACKSPACE -> callbacks.onBackspace()
        KeyType.ENTER -> callbacks.onEnter()
        KeyType.SYMBOLS_TOGGLE -> {
            val target = when (key.id) {
                "to_symbols_1" -> KeyboardPageId.SYMBOLS_1
                "to_symbols_2" -> KeyboardPageId.SYMBOLS_2
                else -> KeyboardPageId.QWERTY
            }
            callbacks.onSwitchPage(target)
        }
        KeyType.NUMPAD_TOGGLE -> callbacks.onSwitchPage(KeyboardPageId.NUMBER_PAD)
        KeyType.EMOJI -> {
            // Emoji + Kaomoji keypage lands in Phase 4
        }
        else -> callbacks.onCommitText(key.outputText)
    }
}

/**
 * Unmistakable Gboard-style ◄I► cursor-edit glyph for the Text Editing toolbar trigger.
 */
@Composable
private fun TextEditingCursorGlyph(
    color: Color,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val stroke = 1.7.dp.toPx()
        // Center I-beam
        drawLine(color, Offset(w * 0.50f, h * 0.18f), Offset(w * 0.50f, h * 0.82f), strokeWidth = stroke, cap = StrokeCap.Round)
        drawLine(color, Offset(w * 0.36f, h * 0.18f), Offset(w * 0.64f, h * 0.18f), strokeWidth = stroke, cap = StrokeCap.Round)
        drawLine(color, Offset(w * 0.36f, h * 0.82f), Offset(w * 0.64f, h * 0.82f), strokeWidth = stroke, cap = StrokeCap.Round)
        // Left arrow ◄
        val leftArrow = Path().apply {
            moveTo(w * 0.08f, h * 0.50f)
            lineTo(w * 0.28f, h * 0.34f)
            lineTo(w * 0.28f, h * 0.66f)
            close()
        }
        drawPath(leftArrow, color = color, style = Fill)
        // Right arrow ►
        val rightArrow = Path().apply {
            moveTo(w * 0.92f, h * 0.50f)
            lineTo(w * 0.72f, h * 0.34f)
            lineTo(w * 0.72f, h * 0.66f)
            close()
        }
        drawPath(rightArrow, color = color, style = Fill)
    }
}
