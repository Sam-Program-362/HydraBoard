package com.hydraboard.ime

import android.app.Application
import com.hydraboard.ime.data.SettingsRepository
import com.hydraboard.ime.layout.LayoutRegistry
import com.hydraboard.ime.shift.ShiftModeRegistry

class HydraBoardApplication : Application() {
    lateinit var settingsRepository: SettingsRepository
        private set

    lateinit var layoutRegistry: LayoutRegistry
        private set

    lateinit var shiftModeRegistry: ShiftModeRegistry
        private set

    override fun onCreate() {
        super.onCreate()
        settingsRepository = SettingsRepository(this)
        layoutRegistry = LayoutRegistry.withBuiltInDefaults()
        shiftModeRegistry = ShiftModeRegistry.withBuiltInDefaults()
    }
}
