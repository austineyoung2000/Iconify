package com.drdisagree.reconify.xposed.modules.quicksettings

import android.annotation.SuppressLint
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Canvas
import android.os.Handler
import android.os.Looper
import android.text.format.DateFormat
import android.view.View
import android.view.ViewGroup
import android.view.ViewTreeObserver
import android.widget.TextView
import android.widget.TextClock
import com.drdisagree.reconify.BuildConfig
import com.drdisagree.reconify.xposed.modules.extras.utils.toolkit.log
import com.drdisagree.reconify.xposed.modules.lockscreen.NubiaLockscreenClock
import com.drdisagree.reconify.xposed.modules.lockscreen.NubiaLockscreenWidgets
import de.robv.android.xposed.XC_MethodHook
import de.robv.android.xposed.XposedBridge
import de.robv.android.xposed.XposedHelpers
import java.lang.ref.WeakReference
import java.util.ArrayDeque
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone
import java.util.WeakHashMap

/** Places the custom clock over the clock in RedMagic's own QS header. */
internal class NubiaHeaderClock(private val context: Context, private val enabled: () -> Boolean) {
    private val main = Handler(Looper.getMainLooper())
    private val ticker = object : Runnable {
        override fun run() {
            val view = custom ?: return
            if (!enabled() || view.visibility != View.VISIBLE || !view.isAttachedToWindow) return
            refreshTextClocks(view)
            root.get()?.invalidate()
            main.postDelayed(this, 1000)
        }
    }
    private var splitClock: NubiaHeaderClock? = null
    private val splitControllers = WeakHashMap<View, WeakReference<Any>>()
    private var container = WeakReference<View>(null)
    private var target = WeakReference<TextView>(null)
    private var root = WeakReference<ViewGroup>(null)
    private var headerHost = WeakReference<ViewGroup>(null)
    private var stateController = WeakReference<Any>(null)
    private var custom: View? = null
    private var listener: ViewTreeObserver.OnPreDrawListener? = null
    private val hooks = mutableListOf<XC_MethodHook.Unhook>()
    private var reportedMissing = false
    private var lastOpenSample = "No open-shade sample observed yet"
    private var lastCandidates = "Not scanned"
    private var lastError = "None"
    private var initializationStatus = "Not initialized"
    private var preDrawCount = 0L
    private var lastPreDraw = "No pre-draw callback observed"

    fun install(loader: ClassLoader): Boolean {
        try {
            val fragment = XposedHelpers.findClassIfExists("com.zte.mifavor.qs.MfvQSFragment", loader)
                ?: return false
            val vendorContainer = XposedHelpers.findClass("com.zte.mifavor.qs.MfvQSContainerImpl", loader)
            val qsField = fragment.getDeclaredField("qsContainer").apply { isAccessible = true }
            val stateField = fragment.getDeclaredField("statusBarStateController").apply { isAccessible = true }
            val headerField = XposedHelpers.findField(vendorContainer, "mHeader")
            val vendorHeader = XposedHelpers.findClass("com.zte.controlcenter.widget.CCHeaderView", loader)
            val nativeClockField = XposedHelpers.findField(vendorHeader, "mClockView")
            val expansion = fragment.getDeclaredMethod(
                "setQsExpansion", Float::class.javaPrimitiveType, Float::class.javaPrimitiveType,
                Float::class.javaPrimitiveType, Float::class.javaPrimitiveType
            )
            val state = fragment.getDeclaredMethod("onStateChanged", Int::class.javaPrimitiveType)
            val observe = object : XC_MethodHook() {
                override fun afterHookedMethod(param: MethodHookParam) {
                    if (param.hasThrowable()) return
                    try {
                        val qs = qsField.get(param.thisObject) as? View ?: return
                        if (!vendorContainer.isInstance(qs)) return
                        val header = headerField.get(qs) as? View ?: return
                        if (!vendorHeader.isInstance(header)) return
                        val nativeClock = nativeClockField.get(header) as? TextView
                        stateController = WeakReference(stateField.get(param.thisObject))
                        bind(qs, header, nativeClock)
                    } catch (error: Throwable) {
                        lastError = "Observation: ${error.javaClass.simpleName}"
                        log(this@NubiaHeaderClock, error)
                    }
                }
            }
            hooks += XposedBridge.hookMethod(expansion, observe)
            hooks += XposedBridge.hookMethod(state, observe)
            hooks += XposedBridge.hookMethod(
                TextView::class.java.getDeclaredMethod("onDraw", Canvas::class.java),
                object : XC_MethodHook() {
                    override fun beforeHookedMethod(param: MethodHookParam) {
                        if (enabled() && custom?.visibility == View.VISIBLE && param.thisObject === target.get()) {
                            param.result = null
                        }
                    }
                }
            )
            registerDiagnostics()
            return true
        } catch (error: Throwable) {
            hooks.forEach { runCatching { it.unhook() } }
            hooks.clear()
            log(this, error)
            return false
        }
    }

    /** Installs an independent binding for the separate control-center window. */
    fun installSplit(loader: ClassLoader): Boolean {
        try {
            val panelClass = XposedHelpers.findClass("com.zte.controlcenter.view.ControlCenterPanelView", loader)
            val headerClass = XposedHelpers.findClass("com.zte.controlcenter.widget.CCHeaderView", loader)
            val nativeClockField = XposedHelpers.findField(headerClass, "mClockView")
            hooks += XposedBridge.hookAllConstructors(panelClass, object : XC_MethodHook() {
                override fun afterHookedMethod(param: MethodHookParam) {
                    if (param.hasThrowable() || Looper.myLooper() != Looper.getMainLooper()) return
                    val panel = param.thisObject as? View ?: return
                    val controller = param.args.firstOrNull { arg ->
                        arg != null && runCatching {
                            arg.javaClass.interfaces.any { it.name == "com.android.systemui.plugins.statusbar.StatusBarStateController" } ||
                                Class.forName("com.android.systemui.plugins.statusbar.StatusBarStateController", false, loader).isInstance(arg)
                        }.getOrDefault(false)
                    } ?: return
                    splitControllers[panel] = WeakReference(controller)
                }
            })
            hooks += XposedBridge.hookMethod(headerClass.getDeclaredMethod("onAttachedToWindow"), object : XC_MethodHook() {
                override fun afterHookedMethod(param: MethodHookParam) {
                    if (param.hasThrowable() || Looper.myLooper() != Looper.getMainLooper()) return
                    try {
                        val header = param.thisObject as? View ?: return
                        var parent = header.parent
                        var panel: View? = null
                        while (parent is View) {
                            if (panelClass.isInstance(parent)) { panel = parent; break }
                            parent = parent.parent
                        }
                        val owner = panel ?: return
                        stateController = splitControllers[owner] ?: WeakReference(null)
                        bind(owner, header, nativeClockField.get(header) as? TextView)
                    } catch (error: Throwable) {
                        lastError = "Split observation: ${error.javaClass.simpleName}"
                        log(this@NubiaHeaderClock, error)
                    }
                }
            })
            hooks += XposedBridge.hookMethod(TextView::class.java.getDeclaredMethod("onDraw", Canvas::class.java),
                object : XC_MethodHook() {
                    override fun beforeHookedMethod(param: MethodHookParam) {
                        if (enabled() && custom?.visibility == View.VISIBLE && param.thisObject === target.get()) param.result = null
                    }
                })
            return true
        } catch (error: Throwable) {
            hooks.forEach { runCatching { it.unhook() } }
            hooks.clear()
            lastError = "Split install: ${error.javaClass.simpleName}"
            log(this, error)
            return false
        }
    }

    fun setSplitClock(clock: NubiaHeaderClock?) { splitClock = clock }

    private fun splitStatus(): String = "RedMagic split header clock: " +
        "initialization=$initializationStatus; pre-draw=$preDrawCount; $lastPreDraw; " +
        "open=$lastOpenSample; error=$lastError."

    fun setClock(view: View?) {
        main.removeCallbacks(ticker)
        custom?.let { headerHost.get()?.overlay?.remove(it) }
        custom = view
        if (view != null) {
            view.visibility = View.GONE
            headerHost.get()?.overlay?.add(view)
        }
        refresh()
    }

    fun setInitializationStatus(status: String) {
        initializationStatus = status
    }

    fun refresh() {
        root.get()?.invalidate()
        target.get()?.invalidate()
    }

    private fun bind(qs: View, header: View, nativeClock: TextView?) {
        if (!qs.isAttachedToWindow) return
        val shadeRoot = qs.rootView as? ViewGroup ?: return
        val newHeader = header as? ViewGroup ?: return
        if (headerHost.get() !== newHeader) {
            custom?.let { headerHost.get()?.overlay?.remove(it) }
            headerHost = WeakReference(newHeader)
            custom?.let { newHeader.overlay.add(it) }
        }
        if (root.get() !== shadeRoot) {
            val oldRoot = root.get()
            listener?.let { if (oldRoot?.viewTreeObserver?.isAlive == true) oldRoot.viewTreeObserver.removeOnPreDrawListener(it) }
            root = WeakReference(shadeRoot)
            val newListener = ViewTreeObserver.OnPreDrawListener {
                try {
                    positionClock()
                } catch (error: Throwable) {
                    custom?.visibility = View.GONE
                    target.get()?.invalidate()
                    lastError = "Position: ${error.javaClass.simpleName}"
                    log(this, error)
                }
                true
            }
            listener = newListener
            shadeRoot.viewTreeObserver.addOnPreDrawListener(newListener)
        }
        container = WeakReference(qs)
        val existing = target.get()
        if (existing == null || !existing.isAttachedToWindow || !isDescendant(existing, qs) ||
            (nativeClock != null && existing !== nativeClock)) {
            val found = nativeClock ?: findClock(header) ?: findClock(qs)
            lastCandidates = describeTextViews(qs)
            target = WeakReference(found)
            if (found != null) {
                reportedMissing = false
                log(this, "QS clock target: ${viewLabel(found)}")
            } else if (!reportedMissing && enabled()) {
                reportedMissing = true
                log(this, "No QS clock target; QS text views: ${describeTextViews(qs)}")
            }
        }
    }

    private fun positionClock() {
        preDrawCount++
        val currentRoot = root.get()
        val currentContainer = container.get()
        val currentTarget = target.get()
        lastPreDraw = "enabled=${enabled()}; containerShown=${currentContainer?.isShown}; " +
            "rootAttached=${currentRoot?.isAttachedToWindow}; target=${currentTarget?.let { viewLabel(it) } ?: "none"}; " +
            "targetShown=${currentTarget?.isShown}; replacementPresent=${custom != null}"
        val view = custom ?: return
        val clock = target.get()
        val shadeRoot = root.get()
        val host = headerHost.get()
        val qs = container.get()
        val state = stateController.get()
        val unlocked = try {
            state != null && XposedHelpers.callMethod(state, "getState") == 0 &&
                XposedHelpers.callMethod(state, "isDozing") == false
        } catch (_: Throwable) { false }
        if (qs?.isShown == true) {
            lastOpenSample = "enabled=${enabled()}; unlocked=$unlocked; " +
                "target=${clock?.let { viewLabel(it) } ?: "none"}; " +
                "targetShown=${clock?.isShown}; targetSize=${clock?.width}x${clock?.height}; " +
                "replacement=${view.javaClass.simpleName}; replacementAttached=${view.isAttachedToWindow}; " +
                "replacementVisibility=${view.visibility}; rootAttached=${shadeRoot?.isAttachedToWindow}"
        }
        if (!enabled() || !unlocked || clock == null || shadeRoot == null || host == null || qs == null ||
            !host.isShown || !clock.isShown || !qs.isShown || clock.width <= 0 || clock.height <= 0
        ) {
            if (view.visibility != View.GONE) {
                view.visibility = View.GONE
                main.removeCallbacks(ticker)
            }
            return
        }
        if (view.visibility != View.VISIBLE) {
            view.visibility = View.VISIBLE
            main.removeCallbacks(ticker)
            main.post(ticker)
        }
        // Overlay children do not participate in the normal parent layout pass.
        // Populate TextClock before measuring so the complete text has room.
        refreshTextClocks(view)
        val at = IntArray(2)
        val hostAt = IntArray(2)
        clock.getLocationOnScreen(at)
        host.getLocationOnScreen(hostAt)
        val left = at[0] - hostAt[0]
        val top = at[1] - hostAt[1]
        val available = (host.width - left).coerceAtLeast(1)
        view.measure(
            View.MeasureSpec.makeMeasureSpec(available, View.MeasureSpec.AT_MOST),
            View.MeasureSpec.makeMeasureSpec(host.height.coerceAtLeast(1), View.MeasureSpec.AT_MOST)
        )
        view.layout(left, top, left + view.measuredWidth, top + view.measuredHeight)
        view.alpha = clock.alpha
        view.visibility = View.VISIBLE
    }

    private fun refreshTextClocks(rootView: View) {
        val queue = ArrayDeque<View>()
        queue.add(rootView)
        while (queue.isNotEmpty()) {
            val view = queue.removeFirst()
            if (view is TextClock) {
                val format = if (DateFormat.is24HourFormat(view.context)) {
                    view.format24Hour ?: view.format12Hour
                } else {
                    view.format12Hour ?: view.format24Hour
                }
                if (format != null) {
                    val zone = view.timeZone?.let(TimeZone::getTimeZone) ?: TimeZone.getDefault()
                    val text = DateFormat.format(format, Calendar.getInstance(zone))
                    if (!android.text.TextUtils.equals(view.text, text)) view.text = text
                }
            }
            if (view is ViewGroup) for (i in 0 until view.childCount) queue.add(view.getChildAt(i))
        }
    }

    private fun findClock(header: View): TextView? {
        val queue = ArrayDeque<View>()
        queue.add(header)
        var best: TextView? = null
        var count = 0
        while (queue.isNotEmpty() && count++ < 256) {
            val view = queue.removeFirst()
            val name = view.javaClass.simpleName.lowercase(Locale.ROOT)
            val id = try { view.resources.getResourceEntryName(view.id).lowercase(Locale.ROOT) } catch (_: Exception) { "" }
            val status = id in setOf("statusicons", "status_icons", "system_icons", "battery") ||
                name.contains("statusicon") || name.contains("battery") || name.contains("signalcluster")
            if (status) continue
            if (view is TextView && !id.contains("date") && !name.contains("date") &&
                (id.contains("clock") || id.contains("time") || name.contains("clock")) &&
                (best == null || view.textSize > best.textSize)
            ) best = view
            if (view is ViewGroup) for (i in 0 until view.childCount) queue.add(view.getChildAt(i))
        }
        return best
    }

    @SuppressLint("UnspecifiedRegisterReceiverFlag")
    private fun registerDiagnostics() {
        val request = "${BuildConfig.APPLICATION_ID}.action.QS_CLOCK_DIAGNOSTICS_REQUEST"
        val response = "${BuildConfig.APPLICATION_ID}.action.QS_CLOCK_DIAGNOSTICS_RESPONSE"
        context.registerReceiver(object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                val nonce = intent.getStringExtra("nonce") ?: return
                val report = "RedMagic clock hook: installed\n" +
                    "Clock initialization: $initializationStatus\n" +
                    "Pre-draw callbacks: $preDrawCount; last: $lastPreDraw\n" +
                    "Last open-shade sample: $lastOpenSample\n" +
                    "Last QS text view identifiers: $lastCandidates\n" +
                    "Last hook error: $lastError\n" +
                    (splitClock?.splitStatus() ?: "RedMagic split header clock: unavailable.") + "\n" +
                    NubiaQsGrid.status() + "\n" + NubiaSplitQsGrid.status() + "\n" + NubiaQsLayout.status() + "\n" + NubiaQsTheme.status() + "\n" + NubiaQsMargins.status() + "\n" +
                    NubiaQsElements.status() + "\n" + NubiaQsMedia.status() + "\n" + NubiaQsTransparency.status() + "\n" + NubiaLockscreenClock.status() + "\n" + NubiaLockscreenWidgets.status() + "\n" + com.drdisagree.reconify.xposed.modules.lockscreen.NubiaNotificationSpace.status() + "\n" +
                    com.drdisagree.reconify.xposed.modules.volume.NubiaVolumePercentage.status() + "\n" + com.drdisagree.reconify.xposed.modules.volume.NubiaVolumeStyle.status() + "\n" + com.drdisagree.reconify.xposed.modules.volume.NubiaVolumePanelStyle.status() + "\n" + com.drdisagree.reconify.xposed.modules.statusbar.NubiaCoolingIcons.status() + "\n" +
                    NubiaSystemIcons.status() + "\n" + NubiaConnectivityIcons.status() + "\n" + NubiaNotificationStyle.status() + "\n" + NubiaToastStyle.status() + "\n" + NubiaQsTileStyles.status() + "\n" + NubiaBrightness.status() + "\n" + NubiaSplitWidgets.status() + "\n" +
                    "Reconify lockscreen weather data: " + (com.drdisagree.reconify.xposed.modules.extras.views.CurrentWeatherView.getInstance(
                        com.drdisagree.reconify.xposed.modules.lockscreen.LockscreenWeather.LOCKSCREEN_WEATHER
                    )?.diagnosticStatus() ?: "not initialized") + "."
                context.sendBroadcast(Intent(response).setPackage(BuildConfig.APPLICATION_ID)
                    .putExtra("nonce", nonce).putExtra("report", report))
            }
        }, IntentFilter(request), Context.RECEIVER_EXPORTED)
    }

    // Report identifiers and classes only, never the content of text views.
    private fun viewLabel(view: View): String {
        val id = try { view.resources.getResourceEntryName(view.id) } catch (_: Exception) { "no-id" }
        return "${view.javaClass.name}/$id"
    }

    private fun describeTextViews(root: View): String {
        val queue = ArrayDeque<View>()
        val labels = mutableListOf<String>()
        queue.add(root)
        var count = 0
        while (queue.isNotEmpty() && count++ < 256 && labels.size < 40) {
            val view = queue.removeFirst()
            if (view is TextView) labels.add(viewLabel(view))
            if (view is ViewGroup) for (i in 0 until view.childCount) queue.add(view.getChildAt(i))
        }
        return labels.joinToString(", ")
    }

    private fun isDescendant(view: View, ancestor: View): Boolean {
        var current: View? = view
        repeat(24) {
            if (current === ancestor) return true
            current = current?.parent as? View
        }
        return false
    }
}
