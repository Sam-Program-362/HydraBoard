package com.hydraboard.ime.ui.settings

import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.view.inputmethod.InputMethodManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.hydraboard.ime.HydraBoardApplication
import com.hydraboard.ime.model.HydraThemeMode
import com.hydraboard.ime.model.KeyboardGeometryConfig
import com.hydraboard.ime.ui.theme.HydraBoardTheme
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

class SettingsActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val app = application as HydraBoardApplication

        setContent {
            val config by app.settingsRepository.configFlow.collectAsState(
                initial = KeyboardGeometryConfig()
            )
            val scope = rememberCoroutineScope()

            HydraBoardTheme(themeMode = config.themeMode) {
                HydraSettingsScreen(
                    config = config,
                    onUpdateConfig = { transform ->
                        scope.launch { app.settingsRepository.updateConfig(transform) }
                    },
                    onOpenImeSettings = {
                        runCatching { startActivity(Intent(Settings.ACTION_INPUT_METHOD_SETTINGS)) }
                    },
                    onShowImePicker = {
                        val imm = getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager
                        imm.showInputMethodPicker()
                    },
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HydraSettingsScreen(
    config: KeyboardGeometryConfig,
    onUpdateConfig: ((KeyboardGeometryConfig) -> KeyboardGeometryConfig) -> Unit,
    onOpenImeSettings: () -> Unit,
    onShowImePicker: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var sandboxText by remember { mutableStateOf("") }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.surface,
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 20.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "HydraBoard",
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = "On-device power-user keyboard. Hold Shift for 1.3s to switch to Title Mode.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Button(
                    onClick = onOpenImeSettings,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(12.dp),
                ) {
                    Text("1. Enable")
                }
                OutlinedButton(
                    onClick = onShowImePicker,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(12.dp),
                ) {
                    Text("2. Select")
                }
            }

            OutlinedTextField(
                value = sandboxText,
                onValueChange = { sandboxText = it },
                label = { Text("Test typing here") },
                placeholder = { Text("Try holding Shift for 1.3s for Title Mode") },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                minLines = 2,
            )

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Theme",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    HydraThemeMode.entries.forEach { mode ->
                        FilterChip(
                            selected = config.themeMode == mode,
                            onClick = { onUpdateConfig { it.copy(themeMode = mode) } },
                            label = { Text(mode.label) },
                        )
                    }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = "Geometry & Spacing",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                )

                GeometrySlider(
                    label = "Key row height",
                    valueLabel = "${config.keyRowHeightDp.roundToInt()} dp",
                    value = config.keyRowHeightDp,
                    range = KeyboardGeometryConfig.MIN_ROW_HEIGHT_DP..KeyboardGeometryConfig.MAX_ROW_HEIGHT_DP,
                    onValueChange = { v -> onUpdateConfig { it.copy(keyRowHeightDp = v) } },
                )
                GeometrySlider(
                    label = "Horizontal key gap",
                    valueLabel = "${"%.1f".format(config.horizontalKeyGapDp)} dp",
                    value = config.horizontalKeyGapDp,
                    range = KeyboardGeometryConfig.MIN_H_GAP_DP..KeyboardGeometryConfig.MAX_H_GAP_DP,
                    onValueChange = { v -> onUpdateConfig { it.copy(horizontalKeyGapDp = v) } },
                )
                GeometrySlider(
                    label = "Vertical key gap",
                    valueLabel = "${"%.1f".format(config.verticalKeyGapDp)} dp",
                    value = config.verticalKeyGapDp,
                    range = KeyboardGeometryConfig.MIN_V_GAP_DP..KeyboardGeometryConfig.MAX_V_GAP_DP,
                    onValueChange = { v -> onUpdateConfig { it.copy(verticalKeyGapDp = v) } },
                )
                GeometrySlider(
                    label = "Bottom gesture padding",
                    valueLabel = "${config.bottomPaddingDp.roundToInt()} dp",
                    value = config.bottomPaddingDp,
                    range = KeyboardGeometryConfig.MIN_BOTTOM_PADDING_DP..KeyboardGeometryConfig.MAX_BOTTOM_PADDING_DP,
                    onValueChange = { v -> onUpdateConfig { it.copy(bottomPaddingDp = v) } },
                )
                GeometrySlider(
                    label = "Key corner radius",
                    valueLabel = "${config.keyCornerRadiusDp.roundToInt()} dp",
                    value = config.keyCornerRadiusDp,
                    range = KeyboardGeometryConfig.MIN_CORNER_RADIUS_DP..KeyboardGeometryConfig.MAX_CORNER_RADIUS_DP,
                    onValueChange = { v -> onUpdateConfig { it.copy(keyCornerRadiusDp = v) } },
                )
                GeometrySlider(
                    label = "Long-press delay",
                    valueLabel = "${config.longPressDelayMs} ms",
                    value = config.longPressDelayMs.toFloat(),
                    range = KeyboardGeometryConfig.MIN_LONG_PRESS_MS.toFloat()..KeyboardGeometryConfig.MAX_LONG_PRESS_MS.toFloat(),
                    onValueChange = { v -> onUpdateConfig { it.copy(longPressDelayMs = v.roundToInt().toLong()) } },
                )
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Keys & Feedback",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                SettingsToggleRow(
                    title = "Number row",
                    subtitle = "Show 1–0 row above QWERTY",
                    checked = config.showNumberRow,
                    onCheckedChange = { c -> onUpdateConfig { it.copy(showNumberRow = c) } },
                )
                SettingsToggleRow(
                    title = "Key borders",
                    subtitle = "Elevated soft keycaps",
                    checked = config.showKeyBorders,
                    onCheckedChange = { c -> onUpdateConfig { it.copy(showKeyBorders = c) } },
                )
                SettingsToggleRow(
                    title = "Long-press symbol hints",
                    subtitle = "Show secondary hints on keys",
                    checked = config.showLongPressHints,
                    onCheckedChange = { c -> onUpdateConfig { it.copy(showLongPressHints = c) } },
                )
                SettingsToggleRow(
                    title = "Haptic feedback",
                    subtitle = "Tactile click on key press",
                    checked = config.hapticEnabled,
                    onCheckedChange = { c -> onUpdateConfig { it.copy(hapticEnabled = c) } },
                )
            }

            Spacer(modifier = Modifier.height(12.dp))
        }
    }
}

@Composable
private fun GeometrySlider(
    label: String,
    valueLabel: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = valueLabel,
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Slider(
            value = value,
            onValueChange = onValueChange,
            valueRange = range,
        )
    }
}

@Composable
private fun SettingsToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
