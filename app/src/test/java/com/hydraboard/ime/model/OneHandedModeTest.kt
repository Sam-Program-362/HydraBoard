package com.hydraboard.ime.model

import org.junit.Assert.assertEquals
import org.junit.Test

class OneHandedModeTest {

    @Test
    fun toggleCyclesOffRightLeftOff() {
        assertEquals(OneHandedMode.RIGHT, OneHandedMode.OFF.toggle())
        assertEquals(OneHandedMode.LEFT, OneHandedMode.RIGHT.toggle())
        assertEquals(OneHandedMode.OFF, OneHandedMode.LEFT.toggle())
    }

    @Test
    fun swapFlipsLeftAndRight() {
        assertEquals(OneHandedMode.RIGHT, OneHandedMode.LEFT.swap())
        assertEquals(OneHandedMode.LEFT, OneHandedMode.RIGHT.swap())
        assertEquals(OneHandedMode.RIGHT, OneHandedMode.OFF.swap())
    }

    @Test
    fun widthFractionClampsSafely() {
        val tooSmall = KeyboardGeometryConfig(oneHandedWidthFraction = 0.25f).sanitized()
        val tooLarge = KeyboardGeometryConfig(oneHandedWidthFraction = 1.50f).sanitized()
        val nanVal = KeyboardGeometryConfig(oneHandedWidthFraction = Float.NaN).sanitized()

        assertEquals(KeyboardGeometryConfig.MIN_ONE_HANDED_WIDTH_FRACTION, tooSmall.oneHandedWidthFraction, 0.001f)
        assertEquals(KeyboardGeometryConfig.MAX_ONE_HANDED_WIDTH_FRACTION, tooLarge.oneHandedWidthFraction, 0.001f)
        assertEquals(KeyboardGeometryConfig.DEFAULT_ONE_HANDED_WIDTH_FRACTION, nanVal.oneHandedWidthFraction, 0.001f)
    }
}
