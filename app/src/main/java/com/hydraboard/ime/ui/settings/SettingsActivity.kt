package com.hydraboard.ime.ui.settings

import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.view.inputmethod.InputMethodManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material3.Button
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilterChip
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import com.hydraboard.ime.HydraBoardApplication
import com.hydraboard.ime.data.CustomDictionaryEntry
import com.hydraboard.ime.model.HydraThemeMode
import com.hydraboard.ime.backup.BackupResult
import com.hydraboard.ime.backup.HydraBackupCodec
import com.hydraboard.ime.backup.HydraBackupPayload
import com.hydraboard.ime.clipboard.ClipboardStorageResult
import com.hydraboard.ime.extensions.HbxExtensionRecord
import com.hydraboard.ime.extensions.HbxResult
import com.hydraboard.ime.model.KeyboardGeometryConfig
import com.hydraboard.ime.model.OneHandedMode
import com.hydraboard.ime.ui.theme.HydraBoardTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

class SettingsActivity : ComponentActivity() {
    private var isImeEnabledState = mutableStateOf(false)
    private var isImeSelectedState = mutableStateOf(false)
    private var backupStatusState = mutableStateOf<String?>(null)
    private var backupIsErrorState = mutableStateOf(false)
    private var extensionStatusState = mutableStateOf<String?>(null)
    private var extensionIsErrorState = mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        refreshImeStatus()
        val app = application as HydraBoardApplication

        setContent {
            val config by app.settingsRepository.configFlow.collectAsState(
                initial = KeyboardGeometryConfig()
            )
            val customEntries by app.customDictionaryRepository.entriesFlow.collectAsState(
                initial = emptyList()
            )
            val installedExtensions by app.extensionRepository.extensionsFlow.collectAsState(
                initial = emptyList()
            )
            val scope = rememberCoroutineScope()
            val exportLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.CreateDocument("application/zip")
            ) { uri ->
                if (uri == null) return@rememberLauncherForActivityResult
                scope.launch {
                    val result = withContext(Dispatchers.IO) {
                        val settings = app.settingsRepository.configFlow.first()
                        val dictionary = app.customDictionaryRepository.readAllEntries()
                        val (folders, pinned) = app.clipboardRepository.exportPinnedBackup()
                        val payload = HydraBackupPayload(
                            createdAtMs = System.currentTimeMillis(),
                            settings = settings,
                            dictionary = dictionary,
                            folders = folders,
                            pinnedClips = pinned,
                        )
                        contentResolver.openOutputStream(uri)?.use { out ->
                            HydraBackupCodec.exportZip(payload, out)
                        } ?: BackupResult.Error("Could not open destination file.")
                    }
                    when (result) {
                        is BackupResult.Success -> {
                            backupIsErrorState.value = false
                            backupStatusState.value = "Exported backup archive (${result.value} entries)."
                        }
                        is BackupResult.Error -> {
                            backupIsErrorState.value = true
                            backupStatusState.value = result.message
                        }
                    }
                }
            }
            val hbxInstallLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.OpenDocument()
            ) { uri ->
                if (uri == null) return@rememberLauncherForActivityResult
                scope.launch {
                    val result = withContext(Dispatchers.IO) {
                        contentResolver.openInputStream(uri)?.use { input ->
                            app.extensionRepository.installFromZip(input)
                        } ?: HbxResult.Error("Could not open selected .hbx file.")
                    }
                    when (result) {
                        is HbxResult.Success -> {
                            extensionIsErrorState.value = false
                            extensionStatusState.value = "Installed ${result.value.manifest.name} v${result.value.manifest.version}."
                        }
                        is HbxResult.Error -> {
                            extensionIsErrorState.value = true
                            extensionStatusState.value = result.message
                        }
                    }
                }
            }
            val importLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.OpenDocument()
            ) { uri ->
                if (uri == null) return@rememberLauncherForActivityResult
                scope.launch {
                    val result = withContext(Dispatchers.IO) {
                        val parsed = contentResolver.openInputStream(uri)?.use { input ->
                            HydraBackupCodec.importZip(input)
                        } ?: BackupResult.Error("Could not open selected backup file.")
                        if (parsed is BackupResult.Error) return@withContext parsed
                        val payload = (parsed as BackupResult.Success).value
                        app.settingsRepository.updateConfig { current ->
                            payload.settings.copy(
                                recentEmojis = current.recentEmojis,
                                recentKaomojis = current.recentKaomojis,
                            )
                        }
                        app.customDictionaryRepository.replaceAllEntries(payload.dictionary)
                        val clipRes = app.clipboardRepository.importPinnedBackup(
                            folders = payload.folders,
                            clips = payload.pinnedClips,
                        )
                        when (clipRes) {
                            is ClipboardStorageResult.Success -> BackupResult.Success(
                                "Restored settings, ${payload.dictionary.size} words, " +
                                    "${payload.folders.size} folders, and ${clipRes.value} pinned clips."
                            )
                            is ClipboardStorageResult.StorageFull -> BackupResult.Error(clipRes.message)
                            is ClipboardStorageResult.IoFailure -> BackupResult.Error(clipRes.message)
                            is ClipboardStorageResult.InvalidInput -> BackupResult.Error(clipRes.message)
                        }
                    }
                    when (result) {
                        is BackupResult.Success -> {
                            backupIsErrorState.value = false
                            backupStatusState.value = result.value
                        }
                        is BackupResult.Error -> {
                            backupIsErrorState.value = true
                            backupStatusState.value = result.message
                        }
                    }
                }
            }
            val systemDark = isSystemInDarkTheme()
            val useDark = when (config.themeMode) {
                HydraThemeMode.SOFT_DARK -> true
                HydraThemeMode.SOFT_LIGHT -> false
                HydraThemeMode.SYSTEM, HydraThemeMode.MATERIAL_YOU -> systemDark
            }
            SideEffect {
                val insetsController = WindowCompat.getInsetsController(window, window.decorView)
                insetsController.isAppearanceLightStatusBars = !useDark
                insetsController.isAppearanceLightNavigationBars = !useDark
            }

            HydraBoardTheme(themeMode = config.themeMode) {
                HydraSettingsScreen(
                    config = config,
                    customEntries = customEntries,
                    isImeEnabled = isImeEnabledState.value,
                    isImeSelected = isImeSelectedState.value,
                    onUpdateConfig = { transform ->
                        scope.launch { app.settingsRepository.updateConfig(transform) }
                    },
                    onAddCustomWord = { word, shortcut ->
                        scope.launch { app.customDictionaryRepository.addEntry(word, shortcut) }
                    },
                    onRemoveCustomWord = { id ->
                        scope.launch { app.customDictionaryRepository.removeEntry(id) }
                    },
                    onOpenImeSettings = {
                        runCatching { startActivity(Intent(Settings.ACTION_INPUT_METHOD_SETTINGS)) }
                    },
                    onShowImePicker = {
                        val imm = getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager
                        imm.showInputMethodPicker()
                    },
                    backupStatus = backupStatusState.value,
                    backupIsError = backupIsErrorState.value,
                    onExportBackup = { exportLauncher.launch("hydraboard-backup.zip") },
                    onImportBackup = { importLauncher.launch(arrayOf("application/zip", "application/octet-stream")) },
                    installedExtensions = installedExtensions,
                    extensionStatus = extensionStatusState.value,
                    extensionIsError = extensionIsErrorState.value,
                    onInstallExtension = { hbxInstallLauncher.launch(arrayOf("application/zip", "application/octet-stream", "*/*")) },
                    onToggleExtension = { id, enabled ->
                        scope.launch { app.extensionRepository.setEnabled(id, enabled) }
                    },
                    onUninstallExtension = { id ->
                        scope.launch {
                            if (app.extensionRepository.uninstall(id)) {
                                extensionIsErrorState.value = false
                                extensionStatusState.value = "Removed extension '$id'."
                            }
                        }
                    },
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        refreshImeStatus()
    }

    private fun refreshImeStatus() {
        val imm = getSystemService(INPUT_METHOD_SERVICE) as? InputMethodManager ?: return
        isImeEnabledState.value = imm.enabledInputMethodList.any { it.packageName == packageName }
        val defaultIme = Settings.Secure.getString(contentResolver, Settings.Secure.DEFAULT_INPUT_METHOD)
        isImeSelectedState.value = defaultIme?.startsWith("$packageName/") == true
    }
}

@Composable
fun HydraSettingsScreen(
    config: KeyboardGeometryConfig,
    onUpdateConfig: ((KeyboardGeometryConfig) -> KeyboardGeometryConfig) -> Unit,
    onOpenImeSettings: () -> Unit,
    onShowImePicker: () -> Unit,
    modifier: Modifier = Modifier,
    customEntries: List<CustomDictionaryEntry> = emptyList(),
    onAddCustomWord: (word: String, shortcut: String) -> Unit = { _, _ -> },
    onRemoveCustomWord: (id: String) -> Unit = {},
    isImeEnabled: Boolean = false,
    isImeSelected: Boolean = false,
    backupStatus: String? = null,
    backupIsError: Boolean = false,
    onExportBackup: () -> Unit = {},
    onImportBackup: () -> Unit = {},
    installedExtensions: List<HbxExtensionRecord> = emptyList(),
    extensionStatus: String? = null,
    extensionIsError: Boolean = false,
    onInstallExtension: () -> Unit = {},
    onToggleExtension: (String, Boolean) -> Unit = { _, _ -> },
    onUninstallExtension: (String) -> Unit = {},
) {
    var sandboxText by remember { mutableStateOf("") }
    var newWord by remember { mutableStateOf("") }
    var newShortcut by remember { mutableStateOf("") }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.surface,
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 18.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "HydraBoard",
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = "On-device power-user keyboard. Hold Shift for 1.0s to switch to Title Mode.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (!isImeEnabled) {
                    Button(
                        onClick = onOpenImeSettings,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp),
                    ) {
                        Text("1. Enable")
                    }
                } else {
                    OutlinedButton(
                        onClick = onOpenImeSettings,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp),
                    ) {
                        Text("1. Enabled ✓")
                    }
                }

                if (isImeEnabled && !isImeSelected) {
                    Button(
                        onClick = onShowImePicker,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp),
                    ) {
                        Text("2. Select")
                    }
                } else {
                    OutlinedButton(
                        onClick = onShowImePicker,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp),
                    ) {
                        Text(if (isImeSelected) "2. Active ✓" else "2. Select")
                    }
                }
            }

            OutlinedTextField(
                value = sandboxText,
                onValueChange = { sandboxText = it },
                label = { Text("Test typing here") },
                placeholder = { Text("Tap to test — hold Shift 1.0s for Title Mode") },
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
                val themeRows = HydraThemeMode.entries.chunked(2)
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    themeRows.forEach { rowModes ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            rowModes.forEach { mode ->
                                ThemeOptionTile(
                                    label = mode.label,
                                    selected = config.themeMode == mode,
                                    onClick = { onUpdateConfig { it.copy(themeMode = mode) } },
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                    }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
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
                    label = "Bottom lift (above navigation bar)",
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
                    text = "Typing & Suggestions",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                SettingsToggleRow(
                    title = "Autocorrect",
                    subtitle = "Fix typos on space; tap Backspace to undo",
                    checked = config.autocorrectEnabled,
                    onCheckedChange = { c -> onUpdateConfig { it.copy(autocorrectEnabled = c) } },
                )
                SettingsToggleRow(
                    title = "Auto-capitalization",
                    subtitle = "Capitalize first word of sentences",
                    checked = config.autoCapitalizeEnabled,
                    onCheckedChange = { c -> onUpdateConfig { it.copy(autoCapitalizeEnabled = c) } },
                )
                SettingsToggleRow(
                    title = "Double-space period",
                    subtitle = "Tap space twice quickly to insert a period",
                    checked = config.doubleSpacePeriodEnabled,
                    onCheckedChange = { c -> onUpdateConfig { it.copy(doubleSpacePeriodEnabled = c) } },
                )
                GeometrySlider(
                    label = "Suggestion slots",
                    valueLabel = "${config.suggestionSlotCount} slots",
                    value = config.suggestionSlotCount.toFloat(),
                    range = KeyboardGeometryConfig.MIN_SUGGESTION_SLOTS.toFloat()..KeyboardGeometryConfig.MAX_SUGGESTION_SLOTS.toFloat(),
                    onValueChange = { v -> onUpdateConfig { it.copy(suggestionSlotCount = v.roundToInt()) } },
                )
                SettingsToggleRow(
                    title = "Emoji suggestion slot",
                    subtitle = "Reserved in rightmost slot when slots > 3",
                    checked = config.emojiSuggestionEnabled,
                    onCheckedChange = { c -> onUpdateConfig { it.copy(emojiSuggestionEnabled = c) } },
                )
                SettingsToggleRow(
                    title = "Learn typed words",
                    subtitle = "On-device only; paused in password fields",
                    checked = config.learnTypedWordsEnabled,
                    onCheckedChange = { c -> onUpdateConfig { it.copy(learnTypedWordsEnabled = c) } },
                )
                SettingsToggleRow(
                    title = "Save recent clipboard copies",
                    subtitle = "Recent: max 6 items, 24h auto-clear · Pinned: unlimited (>256 KB file-backed)",
                    checked = config.clipboardCaptureEnabled,
                    onCheckedChange = { c -> onUpdateConfig { it.copy(clipboardCaptureEnabled = c) } },
                )
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Custom Dictionary",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedTextField(
                        value = newWord,
                        onValueChange = { newWord = it },
                        label = { Text("Word or phrase") },
                        singleLine = true,
                        modifier = Modifier.weight(1.4f),
                        shape = RoundedCornerShape(10.dp),
                    )
                    OutlinedTextField(
                        value = newShortcut,
                        onValueChange = { newShortcut = it },
                        label = { Text("Shortcut") },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(10.dp),
                    )
                }
                OutlinedButton(
                    onClick = {
                        if (newWord.isNotBlank()) {
                            onAddCustomWord(newWord, newShortcut)
                            newWord = ""
                            newShortcut = ""
                        }
                    },
                    enabled = newWord.isNotBlank(),
                    shape = RoundedCornerShape(10.dp),
                ) {
                    Text("Add to dictionary")
                }

                if (customEntries.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        customEntries.take(20).forEach { entry ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 2.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = entry.word,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                    if (entry.shortcut.isNotBlank()) {
                                        Text(
                                            text = "Shortcut: ${entry.shortcut}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                                IconButton(onClick = { onRemoveCustomWord(entry.id) }) {
                                    Icon(
                                        imageVector = Icons.Rounded.DeleteOutline,
                                        contentDescription = "Remove ${entry.word}",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }
                }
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
                    title = "Key-press popup",
                    subtitle = "Pop up magnified key preview when typing",
                    checked = config.showKeyPopup,
                    onCheckedChange = { c -> onUpdateConfig { it.copy(showKeyPopup = c) } },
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

            // One-Handed Mode selector
            OneHandedModeCard(
                activeMode = config.oneHandedMode,
                onSelectMode = { mode -> onUpdateConfig { it.copy(oneHandedMode = mode) } },
            )

            // Declarative .hbx Extensions Manager
            ExtensionsManagerCard(
                extensions = installedExtensions,
                statusMessage = extensionStatus,
                isError = extensionIsError,
                onInstallExtension = onInstallExtension,
                onToggleExtension = onToggleExtension,
                onUninstallExtension = onUninstallExtension,
            )

            // Local SAF Backup & Restore
            BackupRestoreCard(
                statusMessage = backupStatus,
                isError = backupIsError,
                onExportBackup = onExportBackup,
                onImportBackup = onImportBackup,
            )

            Spacer(modifier = Modifier.height(12.dp))
        }
    }
}

@Composable
fun OneHandedModeCard(
    activeMode: OneHandedMode,
    onSelectMode: (OneHandedMode) -> Unit,
    modifier: Modifier = Modifier,
) {
    ElevatedCard(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = "One-Handed Mode",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                text = "Dock the keyboard to the left or right edge with a quick swap & expand rail.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                for (mode in OneHandedMode.entries) {
                    val selected = activeMode == mode
                    FilterChip(
                        selected = selected,
                        onClick = { onSelectMode(mode) },
                        label = {
                            Text(
                                text = mode.label,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

@Composable
fun ExtensionsManagerCard(
    extensions: List<HbxExtensionRecord>,
    statusMessage: String?,
    isError: Boolean,
    onInstallExtension: () -> Unit,
    onToggleExtension: (String, Boolean) -> Unit,
    onUninstallExtension: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    ElevatedCard(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = "Extensions (.hbx)",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                Button(
                    onClick = onInstallExtension,
                    shape = RoundedCornerShape(12.dp),
                ) {
                    Text("Install .hbx")
                }
            }
            Text(
                text = "Sandboxed declarative packs only (layouts, dictionaries, kaomoji, themes, prompts, shift modes). Executable code is strictly blocked.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (extensions.isEmpty()) {
                Text(
                    text = "No extensions installed yet.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                extensions.forEach { record ->
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "${record.manifest.name} · v${record.manifest.version}",
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                    Text(
                                        text = "by ${record.manifest.author} · ${record.assetCount} assets",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                Switch(
                                    checked = record.enabled,
                                    onCheckedChange = { onToggleExtension(record.manifest.id, it) },
                                )
                                IconButton(onClick = { onUninstallExtension(record.manifest.id) }) {
                                    Icon(
                                        imageVector = Icons.Rounded.DeleteOutline,
                                        contentDescription = "Uninstall ${record.manifest.name}",
                                        tint = MaterialTheme.colorScheme.error,
                                    )
                                }
                            }
                            if (record.manifest.capabilities.isNotEmpty()) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    record.manifest.capabilities.forEach { cap ->
                                        Surface(
                                            shape = RoundedCornerShape(8.dp),
                                            color = MaterialTheme.colorScheme.primaryContainer,
                                        ) {
                                            Text(
                                                text = cap.label,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
            if (!statusMessage.isNullOrBlank()) {
                Text(
                    text = statusMessage,
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.Medium,
                    color = if (isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                )
            }
        }
    }
}

@Composable
fun BackupRestoreCard(
    statusMessage: String?,
    isError: Boolean,
    onExportBackup: () -> Unit,
    onImportBackup: () -> Unit,
    modifier: Modifier = Modifier,
) {
    ElevatedCard(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = "Local Backup & Restore",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                text = "Exports settings, toolbar layout, custom dictionary, folders, and pinned clipboard items to a local .zip file. Transient 24h recent clips, recent emojis, and secrets are never included.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Button(
                    onClick = onExportBackup,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(12.dp),
                ) {
                    Text("Export .zip")
                }
                OutlinedButton(
                    onClick = onImportBackup,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(12.dp),
                ) {
                    Text("Restore .zip")
                }
            }
            if (!statusMessage.isNullOrBlank()) {
                Text(
                    text = statusMessage,
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.Medium,
                    color = if (isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                )
            }
        }
    }
}

@Composable
private fun ThemeOptionTile(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val container = if (selected) {
        MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
    } else {
        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
    }
    val border = if (selected) {
        BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary)
    } else {
        BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    }
    val contentColor = if (selected) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.onSurface
    }

    Surface(
        onClick = onClick,
        modifier = modifier.height(42.dp),
        shape = RoundedCornerShape(11.dp),
        color = container,
        border = border,
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (selected) {
                Icon(
                    imageVector = Icons.Rounded.Check,
                    contentDescription = null,
                    tint = contentColor,
                    modifier = Modifier.size(16.dp),
                )
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                color = contentColor,
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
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
                style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Slider(
            value = value,
            onValueChange = onValueChange,
            valueRange = range,
            modifier = Modifier.height(32.dp),
            thumb = {
                Box(
                    modifier = Modifier
                        .size(16.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary)
                )
            },
            track = { sliderState ->
                SliderDefaults.Track(
                    sliderState = sliderState,
                    modifier = Modifier.height(4.dp),
                    drawStopIndicator = null,
                    thumbTrackGapSize = 0.dp,
                )
            },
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
