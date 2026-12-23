package com.hydraboard.ime

import android.app.Application
import com.hydraboard.ime.data.CustomDictionaryRepository
import com.hydraboard.ime.data.SettingsRepository
import com.hydraboard.ime.dictionary.DictionaryEngine
import com.hydraboard.ime.dictionary.SpatialAutocorrectEngine
import com.hydraboard.ime.dictionary.SuggestionStripController
import com.hydraboard.ime.layout.LayoutRegistry
import com.hydraboard.ime.shift.ShiftModeRegistry
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

class HydraBoardApplication : Application() {
    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    lateinit var settingsRepository: SettingsRepository
        private set

    lateinit var customDictionaryRepository: CustomDictionaryRepository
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

    override fun onCreate() {
        super.onCreate()
        settingsRepository = SettingsRepository(this)
        customDictionaryRepository = CustomDictionaryRepository(this)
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
    }
}
