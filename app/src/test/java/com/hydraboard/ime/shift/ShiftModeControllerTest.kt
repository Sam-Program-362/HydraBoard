package com.hydraboard.ime.shift

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ShiftModeControllerTest {

    @Test
    fun singleTapTogglesSingleCapAndConsumesAfterLetter() {
        val controller = ShiftModeController()

        val afterTap = controller.onShiftTap(nowMs = 1000L)
        assertTrue(afterTap.isSingleCap)

        val first = controller.transformInput("h", precedingText = "")
        assertEquals("H", first)
        assertEquals(ShiftModeRegistry.MODE_NORMAL, controller.currentState().activeModeId)

        val second = controller.transformInput("i", precedingText = "H")
        assertEquals("i", second)
    }

    @Test
    fun doubleTapEntersCapsLockAndNeverTitleMode() {
        val controller = ShiftModeController()

        controller.onShiftTap(nowMs = 1000L)
        val afterSecondTap = controller.onShiftTap(nowMs = 1200L)

        assertTrue(afterSecondTap.isCapsLock)
        assertFalse(afterSecondTap.isTitleMode)
        assertEquals("H", controller.transformInput("h", precedingText = ""))
        assertEquals("I", controller.transformInput("i", precedingText = "H"))

        // Single tap exits CAPS LOCK back to Normal
        val exited = controller.onShiftTap(nowMs = 2000L)
        assertEquals(ShiftModeRegistry.MODE_NORMAL, exited.activeModeId)
    }

    @Test
    fun longHoldOpensDynamicMenuAndTitleModeCapitalizesEveryWordStart() {
        val registry = ShiftModeRegistry.withBuiltInDefaults()
        val controller = ShiftModeController(registry)

        assertEquals(1000L, ShiftModeController.HOLD_MENU_DURATION_MS)
        val menuOpen = controller.onShiftHoldTriggered()
        assertTrue(menuOpen.isModeMenuOpen)
        assertEquals(3, controller.availableMenuModes().size)

        val titleState = controller.selectModeFromMenu(ShiftModeRegistry.MODE_TITLE)
        assertTrue(titleState.isTitleMode)
        assertFalse(titleState.isModeMenuOpen)

        val buffer = StringBuilder()
        val sample = "for writing like titles"
        for (ch in sample) {
            val out = controller.transformInput(ch.toString(), precedingText = buffer.toString())
            buffer.append(out)
        }
        assertEquals("For Writing Like Titles", buffer.toString())

        // Single tap cleanly exits Title Mode
        val exited = controller.onShiftTap(nowMs = 5000L)
        assertEquals(ShiftModeRegistry.MODE_NORMAL, exited.activeModeId)
    }

    @Test
    fun shiftMenuDynamicallyScalesWhenExtensionRegistersNewMode() {
        val registry = ShiftModeRegistry.withBuiltInDefaults()
        assertEquals(3, registry.allModes().size)

        registry.registerMode(
            ShiftModeOption(
                id = "ext.coder.camel_case",
                shortLabel = "camelCase",
                badgeLabel = "cC",
                isBuiltIn = false,
            )
        )

        val controller = ShiftModeController(registry)
        assertEquals(4, controller.availableMenuModes().size)
        assertTrue(registry.unregisterMode("ext.coder.camel_case"))
        assertEquals(3, controller.availableMenuModes().size)
    }
}
