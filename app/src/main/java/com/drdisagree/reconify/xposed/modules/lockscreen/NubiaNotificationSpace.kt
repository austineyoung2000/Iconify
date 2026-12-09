package com.drdisagree.reconify.xposed.modules.lockscreen

import android.os.Handler
import android.os.Looper
import android.view.View
import de.robv.android.xposed.XC_MethodHook
import de.robv.android.xposed.XposedBridge
import de.robv.android.xposed.XposedHelpers
import java.lang.ref.WeakReference

/** Adjust the RedMagic keyguard's own notification calculations, not QS rows. */
internal object NubiaNotificationSpace {
    private var controller = WeakReference<Any>(null)
    private var clockBottom = 0
    private var fingerTop = 0
    private var gap = 0
    private var installed = false
    private var state = "not installed"
    private val main = Handler(Looper.getMainLooper())

    fun install(loader: ClassLoader) {
        if (installed) return
        val hooks = mutableListOf<XC_MethodHook.Unhook>()
        try {
            val base = XposedHelpers.findClass("com.android.systemui.shade.NotificationPanelViewController", loader)
            val vendor = XposedHelpers.findClass("com.zte.controlcenter.policy.MfvNotificationPanelViewController", loader)
            hooks += XposedBridge.hookAllConstructors(vendor, object : XC_MethodHook() {
                override fun afterHookedMethod(param: MethodHookParam) {
                    if (!param.hasThrowable()) controller = WeakReference(param.thisObject)
                }
            })
            hooks += XposedBridge.hookMethod(vendor.getDeclaredMethod("calculateNotificationsTopPadding"), object : XC_MethodHook() {
                override fun afterHookedMethod(param: MethodHookParam) {
                    if (param.hasThrowable() || !active(param.thisObject)) return
                    val stack = stack(param.thisObject) ?: return
                    val position = IntArray(2); stack.getLocationOnScreen(position)
                    val original = param.result as? Float ?: return
                    param.result = NubiaNotificationBounds.topPadding(original, position[1], clockBottom, gap)
                }
            })
            hooks += XposedBridge.hookMethod(base.getDeclaredMethod("getVerticalSpaceForLockscreenNotifications"), object : XC_MethodHook() {
                override fun afterHookedMethod(param: MethodHookParam) {
                    if (param.hasThrowable() || !active(param.thisObject)) return
                    val stack = stack(param.thisObject) ?: return
                    val position = IntArray(2); stack.getLocationOnScreen(position)
                    val original = param.result as? Float ?: return
                    val nativePadding = runCatching { XposedHelpers.callMethod(stack, "getTopPadding") as Int }.getOrDefault(0)
                    val top = NubiaNotificationBounds.topPadding(nativePadding.toFloat(), position[1], clockBottom, gap)
                    param.result = NubiaNotificationBounds.available(original, position[1], top, fingerTop, gap)
                }
            })
            installed = true
            state = "installed; waiting for clock"
        } catch (e: Throwable) {
            hooks.forEach { runCatching { it.unhook() } }
            state = "unavailable: ${e.javaClass.simpleName}"
        }
    }

    private fun active(panel: Any): Boolean = clockBottom > 0 && runCatching {
        XposedHelpers.callMethod(panel, "isOnKeyguard") as Boolean
    }.getOrDefault(false)

    private fun stack(panel: Any): View? = runCatching {
        val layout = XposedHelpers.callMethod(panel, "getNotificationStackScrollLayoutController")
        XposedHelpers.callMethod(layout, "getView") as? View
    }.getOrNull()

    fun update(bottom: Int, fingerprint: Int?, spacing: Int) {
        val newFinger = fingerprint ?: 0
        if (clockBottom == bottom && fingerTop == newFinger && gap == spacing) return
        clockBottom = bottom; fingerTop = newFinger; gap = spacing
        state = if (bottom > 0) "active; clockBottom=$bottom; fingerprintTop=$newFinger" else "waiting for clock"
        main.post {
            controller.get()?.let { panel ->
                runCatching { XposedHelpers.callMethod(panel, "positionClockAndNotificationsPublic") }
                runCatching { XposedHelpers.callMethod(panel, "updateMaxDisplayedNotifications", false) }
            }
        }
    }

    fun status(): String = "RedMagic notification bounds: $state."
}
