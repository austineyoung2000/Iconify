package com.drdisagree.iconify.xposed.modules.lockscreen

import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.content.res.Configuration
import android.view.View
import android.view.ViewGroup
import android.view.ViewTreeObserver
import android.widget.FrameLayout
import android.widget.LinearLayout
import de.robv.android.xposed.XC_MethodHook
import de.robv.android.xposed.XposedBridge
import de.robv.android.xposed.XposedHelpers
import java.lang.ref.WeakReference
import kotlin.math.max
import kotlin.math.min

/** A real, touchable child of RedMagic's bottom area; never moves the sensor. */
internal object NubiaWidgetDock {
    private val main = Handler(Looper.getMainLooper())
    private var bottom = WeakReference<FrameLayout>(null)
    private var clockHost = WeakReference<View>(null)
    private var native = WeakReference<View>(null)
    private var iconify = WeakReference<View>(null)
    private var originalParent = WeakReference<ViewGroup>(null)
    private var originalParams: ViewGroup.LayoutParams? = null
    private var originalIndex = -1
    private var shell: FrameLayout? = null
    private var content: LinearLayout? = null
    private var enabled = false
    private var pending = false
    private var lastObservation = 0L
    private var tree: ViewTreeObserver? = null
    private var listener: ViewTreeObserver.OnPreDrawListener? = null
    private var state = "waiting for bottom area"

    fun install(loader: ClassLoader) {
        try {
            val klass = XposedHelpers.findClass("com.zte.mifavor.keyguard.KeyguardBottomButtonView", loader)
            XposedBridge.hookMethod(klass.getDeclaredMethod("onFinishInflate"), object : XC_MethodHook() {
                override fun afterHookedMethod(param: MethodHookParam) {
                    if (param.hasThrowable()) return
                    (param.thisObject as? FrameLayout)?.let { bind(it) }
                }
            })
            state = "installed; waiting for bottom area"
        } catch (e: Throwable) { state = "unavailable: ${e.javaClass.simpleName}" }
    }
    fun setHost(view: View) { clockHost = WeakReference(view); request() }
    fun setEnabled(value: Boolean) { enabled = value; request() }
    fun setIconify(view: View) { iconify = WeakReference(view); request() }
    fun setNative(view: View) {
        if (native.get() !== view) {
            restoreNative()
            native = WeakReference(view)
        }
        request()
    }
    private fun bind(view: FrameLayout) {
        if (bottom.get() === view && tree?.isAlive == true) return
        listener?.let { if (tree?.isAlive == true) tree?.removeOnPreDrawListener(it) }
        restoreNative(); (shell?.parent as? ViewGroup)?.removeView(shell)
        shell = null; content = null; bottom = WeakReference(view)
        val observer = view.viewTreeObserver
        val next = ViewTreeObserver.OnPreDrawListener {
            val now = SystemClock.uptimeMillis()
            if (now - lastObservation >= 250) { lastObservation = now; request() }
            true
        }
        tree = observer; listener = next; observer.addOnPreDrawListener(next)
        request()
    }
    private fun request() {
        if (pending) return
        pending = true
        main.post {
            pending = false
            try { update() } catch (e: Throwable) {
                restoreNative(); shell?.visibility = View.GONE
                state = "placement error: ${e.javaClass.simpleName}"
            }
        }
    }
    private fun update() {
        val area = bottom.get() ?: return
        val host = clockHost.get()
        if (!enabled || !area.isAttachedToWindow || !area.isShown || host == null || !host.isShown) {
            shell?.visibility = View.GONE
            if (!enabled) restoreNative()
            return
        }
        if (area.resources.configuration.orientation != Configuration.ORIENTATION_PORTRAIT) {
            restoreNative(); shell?.visibility = View.GONE; state = "waiting for portrait"; return
        }
        val config = XposedHelpers.findClass("com.zte.feature.fingerprintlcd.Config", area.javaClass.classLoader)
        val center = (XposedHelpers.callStaticMethod(config, "getFingerCenterY") as Number).toInt()
        val radius = (XposedHelpers.callStaticMethod(config, "getFingerR") as Number).toInt()
        val iconRadius = (XposedHelpers.callStaticMethod(config, "getFingerIconSizeR") as Number).toInt()
        val sensorBottom = center + max(radius, iconRadius)
        val screenHeight = area.resources.displayMetrics.heightPixels
        if (center <= 0 || radius <= 0 || sensorBottom >= screenHeight) {
            restoreNative(); shell?.visibility = View.GONE; state = "waiting for sensor bounds"; return
        }
        val buttons = listOf("getLeftView", "getRightView").mapNotNull { method ->
            runCatching { XposedHelpers.callMethod(area, method) as? View }.getOrNull()
        }.filter { it.isShown && it.height > 0 }
        val shortcutTop = buttons.map { v -> IntArray(2).also(v::getLocationOnScreen)[1] }.minOrNull()
        if (shortcutTop == null || shortcutTop <= sensorBottom) {
            restoreNative(); shell?.visibility = View.GONE; state = "waiting for shortcut bounds"; return
        }
        val width = area.width
        if (width <= 0) return
        val row = native.get()?.takeIf { it.visibility == View.VISIBLE }
        val own = iconify.get()?.takeIf { it.visibility == View.VISIBLE }
        if (row == null && own == null) { shell?.visibility = View.GONE; state = "no enabled widgets"; return }
        val views = listOfNotNull(row, own)
        val widthSpec = View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.AT_MOST)
        val heightSpec = View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)
        views.forEach { it.measure(widthSpec, heightSpec) }
        val wantedWidth = views.maxOf { it.measuredWidth }.coerceAtLeast(1)
        val wantedHeight = views.sumOf { it.measuredHeight }
        val gap = (8 * area.resources.displayMetrics.density).toInt()
        val minTouch = 48 * area.resources.displayMetrics.density
        fun requiredScale(view: View): Float {
            if (view.visibility != View.VISIBLE) return 0f
            var result = if (view.isClickable && view.measuredWidth > 0 && view.measuredHeight > 0) {
                min(1f, minTouch / min(view.measuredWidth, view.measuredHeight))
            } else 0f
            if (view is ViewGroup) for (i in 0 until view.childCount) result = max(result, requiredScale(view.getChildAt(i)))
            return result
        }
        val minimumScale = max(.75f, views.maxOf { requiredScale(it) })
        val placement = NubiaWidgetPlacement.fit(width, sensorBottom, shortcutTop, gap, wantedWidth, wantedHeight, minimumScale)
        if (placement == null) {
            restoreNative(); shell?.visibility = View.GONE
            state = "not enough space; sensorBottom=$sensorBottom; shortcutTop=$shortcutTop; widgets=$wantedWidth x $wantedHeight"
            return
        }
        val areaPos = IntArray(2); area.getLocationOnScreen(areaPos)
        val localTop = placement.top - areaPos[1]
        // Touch events cannot reach children outside their parent's hit bounds.
        if (localTop < 0 || localTop + placement.height > area.height) {
            restoreNative(); shell?.visibility = View.GONE
            state = "widget slot outside bottom-area touch bounds; areaY=${areaPos[1]}; areaHeight=${area.height}; slotY=${placement.top}"
            return
        }
        val outer = shell ?: FrameLayout(area.context).also { shell = it; area.addView(it) }
        val column = content ?: LinearLayout(area.context).apply { orientation = LinearLayout.VERTICAL }.also {
            content = it; outer.addView(it, FrameLayout.LayoutParams(wantedWidth, ViewGroup.LayoutParams.WRAP_CONTENT))
        }
        for (child in views) {
            if (child.parent === column) continue
            val parent = child.parent as? ViewGroup
            if (child === row && parent != null) {
                originalParent = WeakReference(parent); originalIndex = parent.indexOfChild(child); originalParams = child.layoutParams
            }
            parent?.removeView(child)
            column.addView(child, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        }
        val params = (outer.layoutParams as? FrameLayout.LayoutParams) ?: FrameLayout.LayoutParams(placement.width, placement.height)
        val left = placement.left; val top = localTop
        if (params.width != placement.width || params.height != placement.height || params.leftMargin != left || params.topMargin != top) {
            params.width = placement.width; params.height = placement.height; params.leftMargin = left; params.topMargin = top
            outer.layoutParams = params
        }
        val cp = column.layoutParams
        if (cp.width != wantedWidth) { cp.width = wantedWidth; column.layoutParams = cp }
        column.pivotX = 0f; column.pivotY = 0f; column.scaleX = placement.scale; column.scaleY = placement.scale
        outer.visibility = View.VISIBLE
        state = "active; sensorBottom=$sensorBottom; shortcutTop=$shortcutTop; dockTop=${placement.top}; scale=${placement.scale}; native=${row != null}; iconify=${own != null}"
    }
    private fun restoreNative() {
        val view = native.get() ?: return
        val column = content ?: return
        if (view.parent !== column) return
        val parent = originalParent.get() ?: return
        column.removeView(view)
        parent.addView(view, originalIndex.coerceIn(0, parent.childCount), originalParams)
        originalParent = WeakReference(null); originalParams = null; originalIndex = -1
    }
    fun status() = "RedMagic widget dock: $state."
}
