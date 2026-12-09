package com.drdisagree.reconify.xposed.modules.quicksettings

import android.graphics.Canvas
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.LayerDrawable
import android.os.Handler
import android.os.Looper
import android.view.View
import com.drdisagree.reconify.xposed.modules.extras.utils.toolkit.log
import de.robv.android.xposed.XC_MethodHook
import de.robv.android.xposed.XposedBridge
import de.robv.android.xposed.XposedHelpers
import java.lang.ref.WeakReference
import java.lang.reflect.Method
import java.util.Collections
import java.util.WeakHashMap

/**
 * RedMagic uses a shade surface transaction and, in some themes, an additional
 * drawable mask. These hooks are deliberately restricted to the unlocked shade.
 */
internal class NubiaQsTransparency(
    private val prefs: () -> Settings
) {
    data class Settings(
        val qs: Boolean,
        val notificationsOnly: Boolean,
        val opacity: Float,
        val blurPercent: Float
    )

    private val main = Handler(Looper.getMainLooper())
    private val inShade = ThreadLocal<Boolean>()
    private val inSplit = ThreadLocal<Boolean>()
    private val clearNativeBlur = ThreadLocal<Boolean>()
    private val masks = Collections.newSetFromMap(WeakHashMap<View, Boolean>())
    private val hooks = mutableListOf<XC_MethodHook.Unhook>()
    private var stateController = WeakReference<Any>(null)
    private var qsContainer = WeakReference<View>(null)
    private var blurOwner = WeakReference<Any>(null)
    private var blurRoot = WeakReference<Any>(null)
    private var originalRadius = 0
    private var originalOpaque = false
    private var panelFraction = 0f
    private var splitController = WeakReference<Any>(null)
    private var splitState = WeakReference<Any>(null)
    private var splitPanelController = WeakReference<Any>(null)
    private var splitFraction = 0f
    private lateinit var applyBlur: Method

    fun install(loader: ClassLoader): Boolean {
        try {
            val fragment = XposedHelpers.findClassIfExists("com.zte.mifavor.qs.MfvQSFragment", loader)
                ?: return false
            val vendorContainer = XposedHelpers.findClass("com.zte.mifavor.qs.MfvQSContainerImpl", loader)
            val fragmentContainer = fragment.getDeclaredField("qsContainer").apply { isAccessible = true }
            val fragmentState = fragment.getDeclaredField("statusBarStateController").apply { isAccessible = true }
            val showQs = vendorContainer.getDeclaredMethod("getShowQsPanel").apply { isAccessible = true }
            val stateApi = XposedHelpers.findClass("com.android.systemui.plugins.statusbar.StatusBarStateController", loader)
            check(stateApi.getDeclaredMethod("getState").returnType == Int::class.javaPrimitiveType)
            check(stateApi.getDeclaredMethod("isDozing").returnType == Boolean::class.javaPrimitiveType)
            check(showQs.returnType == Boolean::class.javaPrimitiveType)
            val onState = fragment.getDeclaredMethod("onStateChanged", Int::class.javaPrimitiveType)
            val onExpansion = fragment.getDeclaredMethod(
                "setQsExpansion", Float::class.javaPrimitiveType, Float::class.javaPrimitiveType,
                Float::class.javaPrimitiveType, Float::class.javaPrimitiveType
            )
            val blurUtils = XposedHelpers.findClass("com.android.systemui.statusbar.BlurUtils", loader)
            val viewRoot = XposedHelpers.findClass("android.view.ViewRootImpl", loader)
            val transaction = XposedHelpers.findClass("android.view.SurfaceControl\$Transaction", loader)
            val surface = XposedHelpers.findClass("android.view.SurfaceControl", loader)
            applyBlur = blurUtils.getDeclaredMethod(
                "applyBlur", viewRoot, Int::class.javaPrimitiveType, Boolean::class.javaPrimitiveType
            ).apply { isAccessible = true }
            val tintMethod = blurUtils.getDeclaredMethod(
                "setBackgroundBlurRadiusAndAlphaColor",
                transaction, surface, Int::class.javaPrimitiveType, Int::class.javaPrimitiveType
            )
            val drawBackground = View::class.java.getDeclaredMethod("drawBackground", Canvas::class.java)

            val observeFragment = object : XC_MethodHook() {
                override fun afterHookedMethod(param: MethodHookParam) {
                    if (!onMain() || param.hasThrowable()) return
                    try {
                        val view = fragmentContainer.get(param.thisObject) as? View ?: return
                        if (!vendorContainer.isInstance(view)) return
                        val state = fragmentState.get(param.thisObject) ?: return
                        qsContainer = WeakReference(view)
                        stateController = WeakReference(state)
                        if (param.method == onExpansion) {
                            val fraction = param.args[1] as? Float ?: 0f
                            panelFraction = if (fraction.isFinite()) fraction.coerceIn(0f, 1f) else 0f
                        } else if (param.args.firstOrNull() != 0) {
                            panelFraction = 0f
                        }
                    } catch (_: Throwable) {
                        // An unrecognized vendor layout must keep stock behavior.
                    }
                }
            }
            hooks += XposedBridge.hookMethod(onState, observeFragment)
            hooks += XposedBridge.hookMethod(onExpansion, observeFragment)
            hooks += XposedBridge.hookMethod(applyBlur, object : XC_MethodHook() {
                override fun beforeHookedMethod(param: MethodHookParam) {
                    inShade.remove()
                    inSplit.remove()
                    clearNativeBlur.remove()
                    if (!onMain()) return
                    val split = isSplitRoot(param.args.getOrNull(0))
                    if (!split && !isShadeRoot(param.args.getOrNull(0))) return
                    val radius = param.args.getOrNull(1) as? Int ?: return
                    val opaque = param.args.getOrNull(2) as? Boolean ?: return
                    if (split) {
                        splitTransactions++
                        val settings = prefs()
                        if (!settings.qs || !unlockedSplit()) return
                        inSplit.set(true)
                        val adjusted = NubiaQsPolicy.qsBlur(radius, settings.blurPercent, splitFraction)
                        clearNativeBlur.set(adjusted == 0)
                        param.args[1] = adjusted
                        if (adjusted > 0) param.args[2] = false
                        splitAdjusted++
                        return
                    }
                    shadeTransactions++
                    blurOwner = WeakReference(param.thisObject)
                    blurRoot = WeakReference(param.args[0])
                    originalRadius = radius
                    originalOpaque = opaque
                    if (!unlockedShade()) return
                    val settings = prefs()
                    inShade.set(true)
                    val splitNotification = splitMode() && settings.notificationsOnly
                    if (splitNotification || shouldControlQsBlur(showQs, settings)) {
                        // The notification shade's native radius already follows its expansion.
                        // Do not force a fallback there: a zero radius also occurs while closing.
                        val fraction = if (splitNotification) 0f else panelFraction
                        val adjusted = NubiaQsPolicy.qsBlur(radius, settings.blurPercent, fraction)
                        clearNativeBlur.set(adjusted == 0)
                        param.args[1] = adjusted
                        if (adjusted > 0) param.args[2] = false
                        if (splitNotification) {
                            notificationBlurUpdates++
                            notificationNativeRadius = radius
                            notificationAdjustedRadius = adjusted
                        }
                    }
                }

                override fun afterHookedMethod(param: MethodHookParam) {
                    inShade.remove()
                    inSplit.remove()
                    clearNativeBlur.remove()
                }
            })
            hooks += XposedBridge.hookMethod(tintMethod, object : XC_MethodHook() {
                override fun beforeHookedMethod(param: MethodHookParam) {
                    val split = inSplit.get() == true
                    if (!split && (inShade.get() != true || !tintAllowed(showQs))) return
                    val color = param.args.getOrNull(3) as? Int ?: return
                    val opacity = prefs().opacity.coerceIn(0f, 1f)
                    val alpha = NubiaQsPolicy.scaleAlpha(color ushr 24, opacity)
                    param.args[3] = (color and 0x00ffffff) or (alpha shl 24)
                    if (split) splitTints++ else shadeTints++
                }
            })
            hooks += XposedBridge.hookMethod(drawBackground, object : XC_MethodHook() {
                override fun beforeHookedMethod(param: MethodHookParam) {
                    if (!onMain()) return
                    val view = param.thisObject as? View ?: return
                    if (!isClass(view, "com.android.systemui.shade.NotificationsQuickSettingsContainer") ||
                        !view.isAttachedToWindow || !isClass(view.rootView, SHADE_ROOT)
                    ) return
                    val background = view.background
                    if (background !is BitmapDrawable && background !is LayerDrawable) return
                    masks.add(view)
                    if (!unlockedShade() || !tintAllowed(showQs)) return
                    val canvas = param.args.getOrNull(0) as? Canvas ?: return
                    val clip = Rect()
                    if (!canvas.getClipBounds(clip) || clip.isEmpty) return
                    val alpha = NubiaQsPolicy.scaleAlpha(255, prefs().opacity)
                    if (alpha == 255) return
                    val save = canvas.saveLayerAlpha(RectF(clip), alpha)
                    param.setObjectExtra(CANVAS_SAVE, save)
                }

                override fun afterHookedMethod(param: MethodHookParam) {
                    val save = param.getObjectExtra(CANVAS_SAVE) as? Int ?: return
                    (param.args[0] as Canvas).restoreToCount(save)
                }
            })
            // Some RedMagic builds also send a gradient blur through this builder.
            // It is optional, and is changed only inside the matching shade transaction.
            try {
                val builder = XposedHelpers.findClassIfExists(
                    "android.view.SyncRtSurfaceTransactionApplier\$SurfaceParams\$Builder", loader
                )
                val gradient = builder?.getDeclaredMethod("withBackgroundBlur", Int::class.javaPrimitiveType)
                if (gradient != null) {
                    hooks += XposedBridge.hookMethod(gradient, object : XC_MethodHook() {
                        override fun beforeHookedMethod(param: MethodHookParam) {
                            if ((inShade.get() == true || inSplit.get() == true) && clearNativeBlur.get() == true &&
                                param.args.getOrNull(0) is Int
                            ) {
                                param.args[0] = 0
                            }
                        }
                    })
                }
            } catch (error: Throwable) {
                log(this, error)
            }
            installSplit(loader)
            return true
        } catch (error: Throwable) {
            hooks.forEach { runCatching { it.unhook() } }
            hooks.clear()
            log(this, error)
            return false
        }
    }

    fun refresh() {
        main.post {
            splitController.get()?.let { controller ->
                try { XposedHelpers.callMethod(controller, "updateShadeBlur") }
                catch (_: Throwable) { splitStatus = "refresh unavailable" }
            }
            val owner = blurOwner.get()
            val root = blurRoot.get()
            if (owner != null && root != null && isShadeRoot(root)) {
                try {
                    // Re-run the current vendor transaction without accumulating scaling.
                    applyBlur.invoke(owner, root, originalRadius, originalOpaque)
                } catch (error: Throwable) {
                    log(this, error)
                }
            }
            masks.toList().forEach { if (it.isAttachedToWindow) it.invalidate() }
        }
    }

    private fun installSplit(loader: ClassLoader) {
        val added = mutableListOf<XC_MethodHook.Unhook>()
        try {
            val manager = XposedHelpers.findClass("com.zte.controlcenter.ControlPanelWindowManager", loader)
            val depth = XposedHelpers.findClass("com.zte.controlcenter.CCDepthController", loader)
            val window = XposedHelpers.findClass("com.zte.controlcenter.ControlPanelWindowView", loader)
            val state = manager.getDeclaredField("mStatusBarStateController").apply { isAccessible = true }
            val depthField = manager.getDeclaredField("ccDepthController").apply { isAccessible = true }
            val panelField = manager.getDeclaredField("mControlPanelController").apply { isAccessible = true }
            val add = manager.getDeclaredMethod("addControlPanel", window)
            val expansion = depth.getDeclaredMethod("onPanelExpansionChange", Float::class.javaPrimitiveType, Boolean::class.javaPrimitiveType)
            added += XposedBridge.hookMethod(add, object : XC_MethodHook() {
                override fun afterHookedMethod(param: MethodHookParam) {
                    if (!onMain() || param.hasThrowable()) return
                    try {
                        val stateValue = state.get(param.thisObject) ?: return
                        val controller = depthField.get(param.thisObject) ?: return
                        splitState = WeakReference(stateValue)
                        splitController = WeakReference(controller)
                        splitPanelController = WeakReference(panelField.get(param.thisObject))
                        splitStatus = "window observed"
                    } catch (_: Throwable) { splitStatus = "window unavailable" }
                }
            })
            added += XposedBridge.hookMethod(expansion, object : XC_MethodHook() {
                override fun beforeHookedMethod(param: MethodHookParam) {
                    if (!onMain() || param.thisObject !== splitController.get()) return
                    val fraction = param.args.getOrNull(0) as? Float ?: return
                    splitFraction = if (fraction.isFinite()) fraction.coerceIn(0f, 1f) else 0f
                }
            })
            hooks.addAll(added)
            splitStatus = "installed"
        } catch (_: Throwable) {
            added.forEach { runCatching { it.unhook() } }
            splitStatus = "unavailable"
        }
    }

    private fun unlockedSplit(): Boolean {
        val state = splitState.get() ?: return false
        return try {
            XposedHelpers.callMethod(state, "getState") == 0 &&
                XposedHelpers.callMethod(state, "isDozing") == false
        } catch (_: Throwable) { false }
    }

    private fun splitMode(): Boolean {
        val controller = splitPanelController.get() ?: return false
        return try { XposedHelpers.callMethod(controller, "useControlPanel") == true }
        catch (_: Throwable) { false }
    }

    private fun isSplitRoot(root: Any?): Boolean = try {
        val view = root?.let { XposedHelpers.callMethod(it, "getView") } as? View
        view != null && view.isAttachedToWindow && isClass(view, "com.zte.controlcenter.ControlPanelWindowView")
    } catch (_: Throwable) { false }

    private fun unlockedShade(): Boolean {
        val container = qsContainer.get()
        if (container == null || !container.isAttachedToWindow) return splitMode() && unlockedSplit()
        val state = stateController.get() ?: return false
        return try {
            XposedHelpers.callMethod(state, "getState") == 0 &&
                XposedHelpers.callMethod(state, "isDozing") == false
        } catch (_: Throwable) {
            false
        }
    }

    private fun shouldControlQsBlur(showQs: Method, settings: Settings): Boolean {
        val container = qsContainer.get() ?: return false
        return try {
            settings.qs && !splitMode() && showQs.invoke(container) == true
        } catch (_: Throwable) {
            false
        }
    }

    private fun tintAllowed(showQs: Method): Boolean {
        val settings = prefs()
        if (splitMode()) return settings.notificationsOnly
        if (settings.qs) return true
        if (!settings.notificationsOnly) return false
        val container = qsContainer.get() ?: return false
        return try {
            val qsVisible = showQs.invoke(container) as? Boolean ?: return false
            NubiaQsPolicy.shouldTint(settings.qs, true, qsVisible)
        } catch (_: Throwable) { false }
    }

    private fun isShadeRoot(root: Any?): Boolean = try {
        val view = root?.let { XposedHelpers.callMethod(it, "getView") } as? View
        view != null && view.isAttachedToWindow && isClass(view, SHADE_ROOT)
    } catch (_: Throwable) {
        false
    }

    private fun isClass(view: View, name: String): Boolean {
        var type: Class<*>? = view.javaClass
        while (type != null) {
            if (type.name == name) return true
            type = type.superclass
        }
        return false
    }

    private fun onMain() = Looper.myLooper() == Looper.getMainLooper()

    companion object {
        const val SHADE_ROOT = "com.android.systemui.shade.NotificationShadeWindowView"
        const val CANVAS_SAVE = "reconify:redmagic-shade-mask"
        @Volatile private var splitStatus = "not installed"
        private var splitTransactions = 0
        private var splitAdjusted = 0
        private var splitTints = 0
        private var shadeTransactions = 0
        private var shadeTints = 0
        private var notificationBlurUpdates = 0
        private var notificationNativeRadius = 0
        private var notificationAdjustedRadius = 0
        fun status() = "RedMagic split transparency: $splitStatus; transactions=$splitTransactions; adjusted=$splitAdjusted; tint updates=$splitTints; notification shade transactions=$shadeTransactions; tint updates=$shadeTints; blur updates=$notificationBlurUpdates; native/adjusted radius=$notificationNativeRadius/$notificationAdjustedRadius."
    }
}
