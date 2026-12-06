package com.drdisagree.iconify.xposed.modules.quicksettings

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
        assertFalse(NubiaQsPolicy.shouldTint(true, true, true))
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
    fun blurScalesNativeAnimationAndClampsIntensity() {
        assertEquals(0, NubiaQsPolicy.scaleBlur(150, 0))
        assertEquals(80, NubiaQsPolicy.scaleBlur(150, 8))
        assertEquals(150, NubiaQsPolicy.scaleBlur(150, 15))
        assertEquals(150, NubiaQsPolicy.scaleBlur(150, 30))
        assertEquals(0, NubiaQsPolicy.scaleBlur(0, 15))
    }
}
