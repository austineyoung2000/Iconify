package com.drdisagree.reconify.xposed.modules.quicksettings

import kotlin.math.roundToInt

internal object NubiaQsPolicy {
    fun shouldTint(qs: Boolean, notificationsOnly: Boolean, qsVisible: Boolean): Boolean =
        if (notificationsOnly) !qsVisible else qs

    fun shouldClearNativeBlur(
        qs: Boolean, notificationsOnly: Boolean, blurEnabled: Boolean, qsVisible: Boolean
    ): Boolean = qs && !notificationsOnly && !blurEnabled && qsVisible

    fun scaleAlpha(alpha: Int, opacity: Float): Int =
        (alpha.coerceIn(0, 255) * opacity.coerceIn(0f, 1f)).roundToInt().coerceIn(0, 255)

    fun qsBlur(nativeRadius: Int, percent: Float, panelFraction: Float): Int {
        val amount = percent.coerceIn(0f, 100f)
        if (amount == 0f) return 0
        // Some vendor themes request zero despite an open shade. Use the panel's
        // expansion as a fallback, so closing the shade also removes the blur.
        val fallback = (150f * panelFraction.coerceIn(0f, 1f)).roundToInt()
        val base = maxOf(nativeRadius.coerceAtLeast(0), fallback)
        return (base * amount / 100f).roundToInt()
    }
}
