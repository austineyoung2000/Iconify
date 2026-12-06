package com.drdisagree.iconify.xposed.modules.lockscreen

import android.graphics.Canvas
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import android.view.ViewTreeObserver
import android.widget.ImageView
import android.widget.TextView
import de.robv.android.xposed.XC_MethodHook
import de.robv.android.xposed.XposedBridge
import de.robv.android.xposed.XposedHelpers
import java.lang.ref.WeakReference
import java.util.Collections
import java.util.IdentityHashMap

/** Replacement scoped to the inspected live NX809J clock, leaving vendor widgets intact. */
internal class NubiaLockscreenClock(
    private val replacement: ViewGroup,
    private val enabled: () -> Boolean,
    private val offsetDp: () -> Int
) {
    private var host = WeakReference<ViewGroup>(null)
    private var listener: ViewTreeObserver.OnPreDrawListener? = null
    private var observedTree: ViewTreeObserver? = null
    private val targets = Collections.newSetFromMap(IdentityHashMap<View, Boolean>())
    private var suppressNative = false
    private val hooks = mutableListOf<XC_MethodHook.Unhook>()

    fun install(loader: ClassLoader): Boolean {
        try {
            val live = XposedHelpers.findClass("com.zte.mifavor.keyguard.KeyguardStatusView", loader)
            val item = XposedHelpers.findClass("com.zte.mifavor.keyguard.settings.LockScreenClockStyleItem", loader)
            val clockField = live.getDeclaredField("mClockLayout").apply { isAccessible = true }
            val darkField = live.getDeclaredField("mDarkAmount").apply { isAccessible = true }
            val innerField = item.getDeclaredField("mClock").apply { isAccessible = true }
            val sceneField = item.getDeclaredField("mScene").apply { isAccessible = true }
            val observe = object : XC_MethodHook() {
                override fun afterHookedMethod(param: MethodHookParam) {
                    if (param.hasThrowable() || Looper.myLooper() != Looper.getMainLooper()) return
                    val view = param.thisObject as? ViewGroup ?: return
                    bind(view, clockField, darkField, innerField, sceneField)
                }
            }
            hooks += XposedBridge.hookMethod(live.getDeclaredMethod("onFinishInflate"), observe)
            hooks += XposedBridge.hookMethod(live.getDeclaredMethod("onAttachedToWindow"), observe)
            hooks += XposedBridge.hookMethod(live.getDeclaredMethod("updateClockView", Int::class.javaPrimitiveType), observe)
            val hide = object : XC_MethodHook() {
                override fun beforeHookedMethod(param: MethodHookParam) {
                    val view = param.thisObject as? View ?: return
                    if (suppressNative && enabled() && targets.contains(view)) param.result = null
                }
            }
            hooks += XposedBridge.hookMethod(TextView::class.java.getDeclaredMethod("onDraw", Canvas::class.java), hide)
            hooks += XposedBridge.hookMethod(ImageView::class.java.getDeclaredMethod("onDraw", Canvas::class.java), hide)
            statusText = "installed; waiting for live lockscreen"
            return true
        } catch (error: Throwable) {
            hooks.forEach { runCatching { it.unhook() } }
            hooks.clear()
            statusText = "unavailable: ${error.javaClass.simpleName}"
            return false
        }
    }

    private fun bind(view: ViewGroup, clockField: java.lang.reflect.Field, darkField: java.lang.reflect.Field,
                     innerField: java.lang.reflect.Field, sceneField: java.lang.reflect.Field) {
        if (!view.isAttachedToWindow) return
        if (host.get() === view && observedTree === view.viewTreeObserver && observedTree?.isAlive == true) return
        val old = host.get()
        listener?.let { if (observedTree?.isAlive == true) observedTree?.removeOnPreDrawListener(it) }
        old?.overlay?.remove(replacement)
        host = WeakReference(view)
        replacement.visibility = View.GONE
        view.overlay.add(replacement)
        val next = ViewTreeObserver.OnPreDrawListener {
            try { position(view, clockField, darkField, innerField, sceneField) }
            catch (error: Throwable) { clear(); statusText = "position error: ${error.javaClass.simpleName}" }
            true
        }
        listener = next
        observedTree = view.viewTreeObserver
        observedTree?.addOnPreDrawListener(next)
    }

    private fun position(view: ViewGroup, clockField: java.lang.reflect.Field, darkField: java.lang.reflect.Field,
                         innerField: java.lang.reflect.Field, sceneField: java.lang.reflect.Field) {
        val item = clockField.get(view) as? ViewGroup
        val native = item?.let { innerField.get(it) as? View }
        if (!enabled() || !view.isAttachedToWindow || !view.isShown || darkField.getFloat(view) != 0f ||
            item == null || native == null || sceneField.getInt(item) != 1 || replacement.childCount == 0 ||
            view.width <= 0 || view.height <= 0 || !native.isShown) {
            clear()
            return
        }
        val nativeParts = mutableListOf<View>()
        val names = arrayOf("mClockView", "mClockHourView", "mClockMinuteView", "mClockMinuteMaskView",
            "mImageView1", "mImageView2", "mImageView3", "mImageView4")
        for (name in names) fieldView(native, name)?.let { if (it.isShown && it.width > 0 && it.height > 0) nativeParts.add(it) }
        if (nativeParts.isEmpty()) { clear(); statusText = "waiting: unsupported native clock ${native.javaClass.simpleName}"; return }
        val all = nativeParts.toMutableList()
        fieldView(native, "mDateView")?.let { if (it.isShown && it.width > 0 && it.height > 0) all.add(it) }
        val origin = IntArray(2); view.getLocationOnScreen(origin)
        var top = view.height
        var nativeBottom = 0
        for (part in all) {
            val at = IntArray(2); part.getLocationOnScreen(at)
            val y = at[1] - origin[1]
            top = minOf(top, y); nativeBottom = maxOf(nativeBottom, y + part.height)
        }
        val widgetTop = firstWidgetTop(item, origin[1])
        // If the widget hierarchy is unknown, stay within the native clock region.
        val padding = (16 * view.resources.displayMetrics.density).toInt()
        val bottom = NubiaClockBounds.bottom(view.height, nativeBottom, widgetTop ?: -1, padding)
        if (top < 0 || top >= bottom) { clear(); statusText = "waiting: clock geometry"; return }
        val offset = (offsetDp() * view.resources.displayMetrics.density).toInt()
        val y = NubiaClockBounds.top(top, offset, bottom)
        val available = bottom - y
        replacement.measure(View.MeasureSpec.makeMeasureSpec(view.width, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED))
        if (replacement.measuredWidth <= 0 || replacement.measuredHeight <= 0) { clear(); return }
        val scale = NubiaClockBounds.scale(available, replacement.measuredHeight)
        replacement.pivotX = replacement.measuredWidth / 2f
        replacement.pivotY = 0f
        replacement.scaleX = scale
        replacement.scaleY = scale
        replacement.layout(0, y, replacement.measuredWidth, y + replacement.measuredHeight)
        replacement.visibility = View.VISIBLE
        targets.clear(); targets.addAll(all)
        suppressNative = true
        statusText = "active; native=${native.javaClass.simpleName}; clockParts=${nativeParts.size}; " +
            "widgetBoundary=${widgetTop ?: -1}; replacement=${replacement.measuredWidth}x${replacement.measuredHeight}; scale=$scale"
    }

    private fun fieldView(owner: Any, name: String): View? = try {
        XposedHelpers.findField(owner.javaClass, name).get(owner) as? View
    } catch (_: Throwable) { null }

    private fun firstWidgetTop(root: View, originY: Int): Int? {
        var result: Int? = null
        fun scan(view: View, depth: Int) {
            if (depth > 16 || !view.isShown) return
            if (view.javaClass.name.startsWith("com.zte.feature.keyguardwidget.")) {
                if (view.height > 0) { val at = IntArray(2); view.getLocationOnScreen(at); val y = at[1] - originY; if (y >= 0) result = minOf(result ?: y, y) }
                return
            }
            if (view is ViewGroup) for (i in 0 until view.childCount) scan(view.getChildAt(i), depth + 1)
        }
        scan(root, 0)
        return result
    }

    fun refresh() { host.get()?.invalidate() }
    private fun clear() {
        if (suppressNative) targets.forEach { it.invalidate() }
        suppressNative = false
        targets.clear()
        replacement.visibility = View.GONE
    }
    companion object {
        @Volatile private var statusText = "not installed"
        fun status() = "RedMagic lockscreen clock: $statusText."
    }
}
