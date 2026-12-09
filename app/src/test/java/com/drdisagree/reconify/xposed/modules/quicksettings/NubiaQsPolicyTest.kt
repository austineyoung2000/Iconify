package com.drdisagree.reconify.xposed.modules.quicksettings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NubiaQsPolicyTest {
    @Test
    fun transparencyTargetsSelectedShade() {
        assertFalse(NubiaQsPolicy.shouldTint(false, false, false))
        assertTrue(NubiaQsPolicy.shouldTint(true, false, true))
        assertTrue(NubiaQsPolicy.shouldTint(false, true, false))
        assertTrue(NubiaQsPolicy.shouldTint(true, true, true))
        assertTrue(NubiaQsPolicy.shouldTint(true, true, false))
        assertFalse(NubiaQsPolicy.shouldTint(false, true, true))
    }

    @Test
    fun clearBlurOnlyForVisibleTransparentQsWithBlurDisabled() {
        assertTrue(NubiaQsPolicy.shouldClearNativeBlur(true, false, false, true))
        assertFalse(NubiaQsPolicy.shouldClearNativeBlur(false, false, false, true))
        assertFalse(NubiaQsPolicy.shouldClearNativeBlur(true, true, false, true))
        assertFalse(NubiaQsPolicy.shouldClearNativeBlur(true, false, true, true))
        assertFalse(NubiaQsPolicy.shouldClearNativeBlur(true, false, false, false))
    }

    @Test
    fun opacityScalesVendorAlphaWithoutReplacingIt() {
        assertEquals(0, NubiaQsPolicy.scaleAlpha(200, 0f))
        assertEquals(100, NubiaQsPolicy.scaleAlpha(200, 0.5f))
        assertEquals(200, NubiaQsPolicy.scaleAlpha(200, 1f))
        assertEquals(200, NubiaQsPolicy.scaleAlpha(200, 2f))
    }

    @Test
    fun blurUsesPercentAndPanelExpansionWhenVendorRequestsZero() {
        assertEquals(0, NubiaQsPolicy.qsBlur(150, 0f, 1f))
        assertEquals(8, NubiaQsPolicy.qsBlur(150, 5f, 1f))
        assertEquals(75, NubiaQsPolicy.qsBlur(150, 50f, 1f))
        assertEquals(150, NubiaQsPolicy.qsBlur(150, 100f, 1f))
        assertEquals(8, NubiaQsPolicy.qsBlur(0, 5f, 1f))
        assertEquals(0, NubiaQsPolicy.qsBlur(0, 100f, 0f))
        assertEquals(75, NubiaQsPolicy.qsBlur(0, 100f, 0.5f))
        assertEquals(150, NubiaQsPolicy.qsBlur(150, 200f, 1f))
        // The split notification shade uses the vendor's closing radius as-is.
        assertEquals(0, NubiaQsPolicy.qsBlur(0, 100f, 0f))
        assertEquals(9, NubiaQsPolicy.qsBlur(150, 6f, 0f))
    }
}
