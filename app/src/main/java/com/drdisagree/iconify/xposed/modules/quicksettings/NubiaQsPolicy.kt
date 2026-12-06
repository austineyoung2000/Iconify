package com.drdisagree.iconify.xposed.modules.quicksettings

import kotlin.math.roundToInt

internal object NubiaQsPolicy {
    fun shouldTint(qs: Boolean, notificationsOnly: Boolean, qsVisible: Boolean): Boolean =
        if (notificationsOnly) !qsVisible else qs

    fun shouldClearNativeBlur(
        qs: Boolean, notificationsOnly: Boolean, blurEnabled: Boolean, qsVisible: Boolean
    ): Boolean = qs && !notificationsOnly && !blurEnabled && qsVisible

    fun scaleAlpha(alpha: Int, opacity: Float): Int =
        (alpha.coerceIn(0, 255) * opacity.coerceIn(0f, 1f)).roundToInt().coerceIn(0, 255)

    fun scaleBlur(nativeRadius: Int, intensity: Int): Int =
        (nativeRadius.coerceAtLeast(0) * intensity.coerceIn(0, 15) / 15f).roundToInt()
}
