package com.drdisagree.reconify.xposed.modules.lockscreen

import android.graphics.Canvas
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import android.view.ViewTreeObserver
import android.widget.ImageView
import android.widget.LinearLayout
import android.os.SystemClock
import android.widget.TextView
import com.drdisagree.reconify.data.common.Preferences.RECONIFY_LOCKSCREEN_WIDGET_TAG
import com.drdisagree.reconify.data.common.Preferences.RECONIFY_LOCKSCREEN_WEATHER_TAG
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
    // Keep the last successfully displayed clock suppressed until its host is
    // actually detached, even if SystemUI changes visibility during unlock.
    private val hiddenDates = IdentityHashMap<View, Int>()
    private var changingDateVisibility = false
    private var dateCandidates = "none"
    private var lastDateScan = 0L
    private var dateClock = WeakReference<View>(null)
    private var marginOwner = WeakReference<View>(null)
    private var baseMargin = 0
    private var extraMargin = 0
    private var marginOnTop = false
    private var feature = WeakReference<Any>(null)
    private var lastFeatureSearch = 0L
    private var fingerBounds = "not observed"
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
            hooks += XposedBridge.hookMethod(View::class.java.getDeclaredMethod("setVisibility", Int::class.javaPrimitiveType),
                object : XC_MethodHook() {
                    override fun beforeHookedMethod(param: MethodHookParam) {
                        val date = param.thisObject as? View ?: return
                        if (!changingDateVisibility && hiddenDates.containsKey(date)) {
                            hiddenDates[date] = param.args[0] as Int
                            param.args[0] = View.GONE
                        }
                    }
                })
            NubiaNotificationSpace.install(loader)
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
        clearVisual()
        restoreDates()
        restoreMargin()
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
        if (!enabled() || !view.isAttachedToWindow ||
            item == null || native == null || sceneField.getInt(item) != 1 || replacement.childCount == 0) {
            clear()
            return
        }
        if (darkField.getFloat(view) != 0f) {
            // Keep the already-computed layout margin through doze. Restoring it
            // here forced several measure/layout cycles on every wake.
            clearVisual(); restoreDates(); NubiaNotificationSpace.update(0, null, 0)
            return
        }
        // During dismissal the vendor temporarily hides or resizes the host and
        // then draws it again. Retain the previous suppression for that frame;
        // the overlay follows the host's own visibility and animation.
        if (!view.isShown || view.width <= 0 || view.height <= 0 || !native.isShown) {
            if (!suppressNative) clear()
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
        val widget = firstWidget(item)
        val widgetPosition = widget?.let { val at = IntArray(2); it.getLocationOnScreen(at); at[1] - origin[1] }
        if (top < 0 || top >= view.height) { clear(); statusText = "waiting: clock geometry"; return }
        val offset = (offsetDp() * view.resources.displayMetrics.density).toInt()
        val y = maxOf(0, top + offset)
        replacement.measure(View.MeasureSpec.makeMeasureSpec(view.width, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED))
        if (replacement.measuredWidth <= 0 || replacement.measuredHeight <= 0) { clear(); return }
        val clockBottom = y + replacement.measuredHeight
        val gap = (8 * view.resources.displayMetrics.density).toInt()
        val fingerTop = fingerprintTop(view, origin[1])
        if (fingerTop != null && clockBottom + gap > fingerTop) {
            clear(); statusText = "waiting: clock exceeds fingerprint boundary"; return
        }
        // A widget may be nested inside the vendor clock, or be a sibling.
        // Shift the first verified vertical branch that follows all clock parts.
        val verticalBranch = widget?.let { NubiaClockReflow.widgetBranch(it, all, item) }
        // Some firmware versions put the widget in a separate horizontal row,
        // already below all native clock parts. Moving that widget's own top
        // margin keeps the vendor hierarchy and its touch handling intact.
        val positionedBranch = if (verticalBranch == null && widget != null && widgetPosition != null) {
            NubiaClockReflow.positionedWidgetBranch(widget, all, widgetPosition, nativeBottom)
        } else null
        val branch = verticalBranch ?: positionedBranch
        val useTop = branch != null
        val owner = branch ?: if (widget == null && NubiaClockReflow.canExpandNative(item, native)) native else null
        if (marginOwner.get() !== owner || marginOnTop != useTop) {
            restoreMargin()
            if (owner != null) {
                val initial = owner.layoutParams as? ViewGroup.MarginLayoutParams
                if (initial != null) {
                    marginOwner = WeakReference(owner)
                    marginOnTop = useTop
                    baseMargin = if (useTop) initial.topMargin else initial.bottomMargin
                }
            }
        }
        val lp = owner?.layoutParams as? ViewGroup.MarginLayoutParams
        if (owner != null && lp != null) {
            val actual = if (useTop) lp.topMargin else lp.bottomMargin
            if (actual != baseMargin + extraMargin) { baseMargin = actual; extraMargin = 0 }
        }
        val naturalBoundary = if (widgetPosition != null) widgetPosition - extraMargin else nativeBottom
        val desiredExtra = if (positionedBranch != null && widgetPosition != null) {
            NubiaClockReflow.adjustedWidgetMargin(extraMargin, widgetPosition, clockBottom, gap)
        } else NubiaClockBounds.extra(clockBottom, naturalBoundary, gap)
        if (desiredExtra > 0 && (owner == null || lp == null)) {
            clear(); statusText = "waiting: no vertical reflow branch; native=${native.javaClass.simpleName}; " +
                "widget=${widget?.javaClass?.simpleName ?: "none"}; parent=${widget?.parent?.javaClass?.simpleName ?: "none"}; " +
                "orientation=${(widget?.parent as? LinearLayout)?.orientation ?: -1}; widgetTop=${widgetPosition ?: -1}; nativeBottom=$nativeBottom"
            return
        }
        if (owner != null && lp != null && desiredExtra != extraMargin) {
            extraMargin = desiredExtra
            if (useTop) lp.topMargin = baseMargin + desiredExtra else lp.bottomMargin = baseMargin + desiredExtra
            owner.layoutParams = lp
            owner.requestLayout(); item.requestLayout(); view.requestLayout()
            // Keep a previously successful replacement visible while the
            // vendor applies its new layout, avoiding a native-clock flash.
            statusText = "reflow requested; branch=${owner.javaClass.simpleName}; extra=$desiredExtra"
            return
        }
        if (clockBottom > view.height || (widgetPosition != null && clockBottom + gap > widgetPosition)) {
            if (!suppressNative) clearVisual()
            statusText = "waiting: native layout to fit clock"; return
        }
        replacement.pivotX = 0f; replacement.pivotY = 0f
        replacement.scaleX = 1f; replacement.scaleY = 1f
        replacement.layout(0, y, replacement.measuredWidth, clockBottom)
        replacement.visibility = View.VISIBLE
        targets.clear(); targets.addAll(all)
        suppressNative = true
        hideStockDates(view, native)
        val nativeWidgetBottom = NubiaNotificationBounds.contentBottom(
            origin[1] + clockBottom, widgetPosition?.plus(origin[1]) ?: -1, widget?.height ?: 0)
        val reconifyWidgets = view.rootView.findViewWithTag<View>(RECONIFY_LOCKSCREEN_WIDGET_TAG)
            ?.takeIf { it.isShown && it.height > 0 }
        val reconifyTop = reconifyWidgets?.let { val at = IntArray(2); it.getLocationOnScreen(at); at[1] } ?: -1
        val widgetBottom = NubiaNotificationBounds.contentBottom(nativeWidgetBottom, reconifyTop, reconifyWidgets?.height ?: 0)
        val reconifyWeather = view.rootView.findViewWithTag<View>(RECONIFY_LOCKSCREEN_WEATHER_TAG)
            ?.takeIf { it.isShown && it.height > 0 }
        val weatherTop = reconifyWeather?.let { val at = IntArray(2); it.getLocationOnScreen(at); at[1] } ?: -1
        val notificationStart = NubiaNotificationBounds.contentBottom(widgetBottom, weatherTop, reconifyWeather?.height ?: 0)
        NubiaNotificationSpace.update(notificationStart, fingerTop?.plus(origin[1]), gap)
        statusText = "active; native=${native.javaClass.simpleName}; clockParts=${nativeParts.size}; " +
            "widgetTop=${widgetPosition ?: -1}; widgetHeight=${widget?.height ?: 0}; " +
            "widgetReflow=${if (verticalBranch != null) "vertical" else if (positionedBranch != null) "positioned" else "none"}; " +
            "reconifyWidgetTop=$reconifyTop; reconifyWidgetHeight=${reconifyWidgets?.height ?: 0}; " +
            "weatherTop=$weatherTop; weatherHeight=${reconifyWeather?.height ?: 0}; notificationStart=$notificationStart; " +
            "fingerTop=${fingerTop ?: -1}; finger=$fingerBounds; extra=$extraMargin; " +
            "replacement=${replacement.measuredWidth}x${replacement.measuredHeight}; dates=$dateCandidates"
    }

    /** Only date views belonging to known keyguard clock containers are touched. */
    private fun hideStockDates(host: ViewGroup, native: View) {
        val now = SystemClock.uptimeMillis()
        if (dateClock.get() === native && now - lastDateScan < 1000) return
        dateClock = WeakReference(native)
        lastDateScan = now
        val found = Collections.newSetFromMap(IdentityHashMap<View, Boolean>())
        fieldView(native, "mDateView")?.let { if (it is TextView) found.add(it) }
        var visited = 0
        fun scan(view: View, inClock: Boolean, depth: Int) {
            if (depth > 40 || ++visited > 5000) return
            val name = view.javaClass.name
            val clock = inClock || name == "com.android.keyguard.KeyguardClockSwitch" ||
                name == "cn.nubia.lockscreen.NubiaKeyguardStatusView"
            if (name == "cn.nubia.lockscreen.NubiaKeyguardStatusView") {
                fieldView(view, "mDateView")?.let { if (it is TextView) found.add(it) }
            }
            val id = runCatching { view.resources.getResourceEntryName(view.id) }.getOrNull()
            if (clock && view is TextView && id == "date_view") found.add(view)
            if (view is ViewGroup) for (i in 0 until view.childCount) scan(view.getChildAt(i), clock, depth + 1)
        }
        scan(host.rootView, false, 0)
        dateCandidates = found.joinToString(",") { view ->
            val id = runCatching { view.resources.getResourceEntryName(view.id) }.getOrDefault("unknown")
            "${view.javaClass.simpleName}/$id"
        }.ifEmpty { "none" }
        // Restore obsolete views if the vendor changes clock styles while active.
        hiddenDates.keys.toList().filter { !found.contains(it) }.forEach { restoreDate(it) }
        for (date in found) {
            if (!hiddenDates.containsKey(date)) hiddenDates[date] = date.visibility
            if (date.visibility != View.GONE) {
                changingDateVisibility = true
                try { date.visibility = View.GONE } finally { changingDateVisibility = false }
            }
        }
    }

    private fun restoreDate(date: View) {
        val visibility = hiddenDates.remove(date) ?: return
        changingDateVisibility = true
        try { date.visibility = visibility } finally { changingDateVisibility = false }
    }

    private fun restoreDates() {
        hiddenDates.keys.toList().forEach { restoreDate(it) }
        dateClock = WeakReference(null)
        lastDateScan = 0L
    }

    private fun fieldView(owner: Any, name: String): View? = try {
        XposedHelpers.findField(owner.javaClass, name).get(owner) as? View
    } catch (_: Throwable) { null }

    private fun firstWidget(root: View): View? {
        var first: View? = null
        var firstY = Int.MAX_VALUE
        fun scan(view: View, depth: Int) {
            if (depth > 16 || !view.isShown) return
            if ((view.javaClass.name == "com.zte.feature.keyguardwidget.KeyguardWidgetContainer" ||
                    view.tag == RECONIFY_LOCKSCREEN_WIDGET_TAG || view.tag == RECONIFY_LOCKSCREEN_WEATHER_TAG) && view.height > 0) {
                val at = IntArray(2); view.getLocationOnScreen(at)
                if (at[1] < firstY) { first = view; firstY = at[1] }
                return
            }
            if (view is ViewGroup) for (i in 0 until view.childCount) scan(view.getChildAt(i), depth + 1)
        }
        scan(root, 0)
        return first
    }

    private fun fingerprintTop(host: View, originY: Int): Int? {
        var screenTop: Int? = null
        fingerBounds = "not observed"
        try {
            // RedMagic's hardware sensing radius may exceed its visible icon.
            val config = XposedHelpers.findClass("com.zte.feature.fingerprintlcd.Config", host.javaClass.classLoader)
            val center = (XposedHelpers.callStaticMethod(config, "getFingerCenterY") as Number).toInt()
            val radius = (XposedHelpers.callStaticMethod(config, "getFingerR") as Number).toInt()
            val candidate = center - radius
            if (radius > 0 && candidate > 0 && center + radius <= host.resources.displayMetrics.heightPixels) {
                screenTop = candidate
                fingerBounds = "sensorTop=$candidate, radius=$radius"
            }
        } catch (_: Throwable) { /* No trusted sensor bounds; reserve no notification space. */ }
        try {
            var current = feature.get()
            val now = SystemClock.uptimeMillis()
            if (current == null && now - lastFeatureSearch > 1000) {
                lastFeatureSearch = now
                val base = XposedHelpers.findClass("com.zte.base.Feature", host.javaClass.classLoader)
                val registry = XposedHelpers.getStaticObjectField(base, "sFeatures") as? Map<*, *>
                current = registry?.values?.firstOrNull { it?.javaClass?.name == "com.zte.feature.fingerprintlcd.FingerprintUnderLcdFeature" }
                feature = WeakReference(current)
            }
            val icon = current?.let { fieldView(it, "mFingerprintIcon") }
            if (icon != null && icon.isAttachedToWindow && icon.height > 0) {
                val at = IntArray(2); icon.getLocationOnScreen(at)
                if (at[1] > 0) {
                    screenTop = screenTop?.let { minOf(it, at[1]) }
                    fingerBounds += ", iconTop=${at[1]}, iconHeight=${icon.height}"
                }
            }
        } catch (_: Throwable) { /* Some builds draw the fingerprint in another process. */ }
        return screenTop?.minus(originY)
    }

    private fun restoreMargin() {
        val old = marginOwner.get()
        val lp = old?.layoutParams as? ViewGroup.MarginLayoutParams
        val actual = if (lp == null) 0 else if (marginOnTop) lp.topMargin else lp.bottomMargin
        if (old != null && lp != null && extraMargin != 0 && actual == baseMargin + extraMargin) {
            if (marginOnTop) lp.topMargin = baseMargin else lp.bottomMargin = baseMargin
            old.layoutParams = lp
            old.requestLayout()
        }
        marginOwner = WeakReference(null)
        extraMargin = 0
        marginOnTop = false
    }
    fun refresh() { host.get()?.invalidate() }
    private fun clearVisual() {
        if (suppressNative) targets.forEach { it.invalidate() }
        suppressNative = false
        targets.clear()
        replacement.visibility = View.GONE
    }
    private fun clear() { clearVisual(); restoreDates(); restoreMargin(); NubiaNotificationSpace.update(0, null, 0) }
    companion object {
        @Volatile private var statusText = "not installed"
        fun status() = "RedMagic lockscreen clock: $statusText."
    }
}
