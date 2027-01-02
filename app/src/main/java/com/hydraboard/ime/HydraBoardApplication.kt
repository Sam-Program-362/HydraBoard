package com.hydraboard.ime

import android.app.Application
import android.content.ClipboardManager
import android.content.Context
import com.hydraboard.ime.clipboard.ClipboardRepository
import com.hydraboard.ime.data.CustomDictionaryRepository
import com.hydraboard.ime.data.SettingsRepository
import com.hydraboard.ime.dictionary.DictionaryEngine
import com.hydraboard.ime.dictionary.SpatialAutocorrectEngine
import com.hydraboard.ime.dictionary.SuggestionStripController
import com.hydraboard.ime.extensions.HbxExtensionRepository
import com.hydraboard.ime.layout.LayoutRegistry
import com.hydraboard.ime.shift.ShiftModeRegistry
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

class HydraBoardApplication : Application() {
    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Volatile
    private var clipboardCaptureEnabled: Boolean = true

    lateinit var settingsRepository: SettingsRepository
        private set

    lateinit var customDictionaryRepository: CustomDictionaryRepository
        private set

    lateinit var clipboardRepository: ClipboardRepository
        private set

    lateinit var extensionRepository: HbxExtensionRepository
        private set

    lateinit var layoutRegistry: LayoutRegistry
        private set

    lateinit var shiftModeRegistry: ShiftModeRegistry
        private set

    lateinit var dictionaryEngine: DictionaryEngine
        private set

    lateinit var autocorrectEngine: SpatialAutocorrectEngine
        private set

    lateinit var suggestionController: SuggestionStripController
        private set

    private val clipboardListener = ClipboardManager.OnPrimaryClipChangedListener {
        if (!clipboardCaptureEnabled) return@OnPrimaryClipChangedListener
        captureSystemPrimaryClip()
    }

    override fun onCreate() {
        super.onCreate()
        settingsRepository = SettingsRepository(this)
        customDictionaryRepository = CustomDictionaryRepository(this)
        clipboardRepository = ClipboardRepository(this)
        extensionRepository = HbxExtensionRepository(this)
        layoutRegistry = LayoutRegistry.withBuiltInDefaults()
        shiftModeRegistry = ShiftModeRegistry.withBuiltInDefaults()
        dictionaryEngine = DictionaryEngine()
        autocorrectEngine = SpatialAutocorrectEngine(dictionaryEngine)
        suggestionController = SuggestionStripController(dictionaryEngine, autocorrectEngine)

        // Load bundled offline dictionary assets off the main thread
        appScope.launch {
            dictionaryEngine.loadDefaultAssets(this@HydraBoardApplication)
        }
        // Keep user custom dictionary words & shortcuts synced in-memory
        appScope.launch {
            customDictionaryRepository.entriesFlow.collectLatest { entries ->
                dictionaryEngine.updateCustomEntries(entries)
            }
        }
        // Track clipboard capture toggle and load initial clipboard snapshot
        appScope.launch {
            clipboardRepository.refresh()
        }
        appScope.launch {
            extensionRepository.refresh()
        }
        appScope.launch {
            settingsRepository.configFlow.collectLatest { cfg ->
                clipboardCaptureEnabled = cfg.clipboardCaptureEnabled
            }
        }

        val cm = getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        cm?.addPrimaryClipChangedListener(clipboardListener)
    }

    fun captureSystemPrimaryClip() {
        val cm = getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
        val desc = cm.primaryClipDescription
        if (ClipboardRepository.isSensitiveClip(desc)) return
        val text = try {
            val clip = cm.primaryClip ?: return
            if (clip.itemCount <= 0) return
            clip.getItemAt(0)?.coerceToText(this)?.toString().orEmpty()
        } catch (_: Throwable) {
            return
        }
        if (text.isBlank()) return
        appScope.launch {
            clipboardRepository.captureRecent(rawText = text, isSensitive = false)
        }
    }
}
