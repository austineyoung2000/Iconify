package com.drdisagree.reconify.xposed.modules.lockscreen;

import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;
import android.widget.LinearLayout;
import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.Map;
import java.util.WeakHashMap;
import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;

/** Controls the native widget row in the live RedMagic lock screen only. */
public final class NubiaLockscreenWidgets {
    private static final Handler main = new Handler(Looper.getMainLooper());
    private static final Map<View,Integer> stock = new WeakHashMap<>();
    private static final Map<View,Integer> roles = new WeakHashMap<>();
    private static WeakReference<ViewGroup> host = new WeakReference<>(null);
    private static ViewTreeObserver tree;
    private static ViewTreeObserver.OnPreDrawListener listener;
    private static boolean ready, attempted, master, weather, alarm, battery, writing;
    private static String status = "not installed";
    private static String rowBounds = "not observed";
    private static WeakReference<View> nativeRow = new WeakReference<>(null);
    private static WeakReference<View> reconify = new WeakReference<>(null);
    private static WeakReference<View> reconifyWeather = new WeakReference<>(null);
    private static WeakReference<LinearLayout> extrasParent = new WeakReference<>(null);
    private static boolean reconifyEnabled, reconifyWeatherEnabled, changedOrientation;
    private static int originalOrientation;
    private static String reconifyStatus = "not configured";
    private static String weatherStatus = "not configured";
    private static String weatherError = "none";
    private NubiaLockscreenWidgets() {}

    static void install(ClassLoader loader) {
        if (attempted) return;
        attempted = true;
        ArrayList<XC_MethodHook.Unhook> hooks = new ArrayList<>();
        try {
            Class<?> live = XposedHelpers.findClass("com.zte.mifavor.keyguard.KeyguardStatusView", loader);
            Class<?> item = XposedHelpers.findClass("com.zte.mifavor.keyguard.settings.LockScreenClockStyleItem", loader);
            live.getDeclaredField("mClockLayout"); item.getDeclaredField("mScene");
            XC_MethodHook observe = new XC_MethodHook() {
                @Override protected void afterHookedMethod(MethodHookParam p) {
                    if (p.hasThrowable() || !onMain() || !(p.thisObject instanceof ViewGroup)) return;
                    bind((ViewGroup) p.thisObject);
                }
            };
            hooks.add(XposedBridge.hookMethod(live.getDeclaredMethod("onAttachedToWindow"), observe));
            hooks.add(XposedBridge.hookMethod(live.getDeclaredMethod("updateClockView", int.class), observe));
            hooks.add(XposedHelpers.findAndHookMethod(View.class, "setVisibility", int.class, new XC_MethodHook() {
                @Override protected void beforeHookedMethod(MethodHookParam p) {
                    if (!onMain() || writing || !(p.thisObject instanceof View)) return;
                    View v = (View) p.thisObject;
                    if (!stock.containsKey(v)) return;
                    stock.put(v, (Integer) p.args[0]);
                    Integer role = roles.get(v);
                    if (role != null && hidden(role)) p.args[0] = View.GONE;
                }
            }));
            ready = true;
            status = "installed";
        } catch (Throwable e) {
            for (XC_MethodHook.Unhook hook : hooks) try { hook.unhook(); } catch (Throwable ignored) { }
            status = "install:" + e.getClass().getSimpleName();
        }
    }
    static void update(boolean enabled, boolean showWeather, boolean showAlarm, boolean showBattery) {
        main.post(() -> {
            if (master == enabled && weather == showWeather && alarm == showAlarm && battery == showBattery) return;
            master = enabled; weather = showWeather; alarm = showAlarm; battery = showBattery;
            for (View v : new ArrayList<>(stock.keySet())) apply(v);
            syncReconifySafely();
            View h = host.get(); if (h != null) { h.requestLayout(); h.invalidate(); }
        });
    }
    private static boolean onMain() { return Looper.myLooper() == Looper.getMainLooper(); }
    private static void bind(ViewGroup view) {
        if (!view.isAttachedToWindow()) return;
        if (host.get() == view && tree == view.getViewTreeObserver() && tree.isAlive()) return;
        if (tree != null && tree.isAlive() && listener != null) tree.removeOnPreDrawListener(listener);
        detachExtras();
        nativeRow = new WeakReference<>(null);
        for (View v : new ArrayList<>(stock.keySet())) restore(v);
        stock.clear(); roles.clear(); host = new WeakReference<>(view);
        tree = view.getViewTreeObserver();
        listener = () -> { observe(view); return true; };
        tree.addOnPreDrawListener(listener);
    }
    private static void observe(ViewGroup view) {
        if (!ready || !onMain()) return;
        try {
            Object item = XposedHelpers.getObjectField(view, "mClockLayout");
            if (!(item instanceof ViewGroup) || XposedHelpers.getIntField(item, "mScene") != 1) return;
            nativeRow = new WeakReference<>(null);
            scan((View) item, 0);
            syncReconifySafely();
            status = "installed; tracked views=" + stock.size();
        } catch (Throwable e) { status = "observe:" + e.getClass().getSimpleName(); }
    }
    private static int role(View view) {
        String name = view.getClass().getName();
        if (name.equals("com.zte.feature.keyguardwidget.KeyguardWidgetContainer")) return 0;
        if (name.equals("com.zte.feature.keyguardwidget.WeatherWidgetViewTypeOne") ||
                name.equals("com.zte.feature.keyguardwidget.WeatherWidgetViewTypeTwo") ||
                name.equals("com.zte.feature.keyguardwidget.WeatherWidgetViewTypeThree")) return 1;
        if (name.equals("com.zte.feature.keyguardwidget.AlarmWidgetViewTypeOne") ||
                name.equals("com.zte.feature.keyguardwidget.AlarmWidgetViewTypeTwo")) return 2;
        if (name.equals("com.zte.feature.keyguardwidget.BatteryWidgetView") ||
                name.equals("com.zte.feature.keyguardwidget.BatteryWidgetViewTypeTwo")) return 3;
        return -1;
    }
    private static boolean hidden(int role) {
        if (!master) return true;
        return switch (role) {
            case 0 -> !weather && !alarm && !battery;
            case 1 -> !weather;
            case 2 -> !alarm;
            case 3 -> !battery;
            default -> false;
        };
    }
    private static void scan(View view, int depth) {
        if (depth > 20) return;
        int role = role(view);
        if (role == 0) nativeRow = new WeakReference<>(view);
        if (role == 0 && view.isAttachedToWindow() && view.getWidth() > 0 && view.getHeight() > 0) {
            int[] at = new int[2]; view.getLocationOnScreen(at);
            rowBounds = "y=" + at[1] + ", height=" + view.getHeight() + ", parent=" +
                    (view.getParent() == null ? "none" : view.getParent().getClass().getSimpleName()) +
                    ", root=" + view.getRootView().getClass().getSimpleName();
        }
        if (role >= 0) {
            if (!stock.containsKey(view)) stock.put(view, view.getVisibility());
            roles.put(view, role);
            apply(view);
        }
        if (view instanceof ViewGroup group) for (int i=0; i<group.getChildCount(); i++) scan(group.getChildAt(i), depth+1);
    }
    /** Native row, Reconify weather, then Reconify widgets share a touchable parent. */
    static void setReconify(View view, boolean enabled) {
        main.post(() -> {
            View previous = reconify.get();
            if (previous == view && reconifyEnabled == enabled) return;
            if (previous != null && previous != view) detachExtras();
            reconify = new WeakReference<>(view); reconifyEnabled = enabled;
            syncReconifySafely(); requestHostLayout();
        });
    }
    static void setReconifyWeather(View view, boolean enabled) {
        main.post(() -> {
            View previous = reconifyWeather.get();
            if (previous == view && reconifyWeatherEnabled == enabled) return;
            if (previous != null && previous != view) detachExtras();
            reconifyWeather = new WeakReference<>(view); reconifyWeatherEnabled = enabled;
            if (enabled) weatherError = "none";
            syncReconifySafely(); requestHostLayout();
        });
    }
    static void reportReconifyError(String error) { reconifyStatus = error; }
    static void reportWeatherError(String error) { weatherError = error; }
    private static void requestHostLayout() {
        View h = host.get(); if (h != null) { h.requestLayout(); h.invalidate(); }
    }
    private static void detachExtras() {
        LinearLayout parent = extrasParent.get();
        View own = reconify.get(), weatherView = reconifyWeather.get();
        if (parent != null && own != null && own.getParent() == parent) parent.removeView(own);
        if (parent != null && weatherView != null && weatherView.getParent() == parent) parent.removeView(weatherView);
        if (parent != null && changedOrientation && parent.getOrientation() == LinearLayout.VERTICAL)
            parent.setOrientation(originalOrientation);
        extrasParent = new WeakReference<>(null); changedOrientation = false;
    }
    private static void syncReconifySafely() {
        try { syncExtras(); }
        catch (Throwable e) {
            try { detachExtras(); } catch (Throwable ignored) { }
            reconifyStatus = "error: " + e.getClass().getSimpleName();
            weatherStatus = "error: " + e.getClass().getSimpleName();
        }
    }
    private static void syncExtras() {
        View own = reconify.get(), weatherView = reconifyWeather.get(), row = nativeRow.get();
        boolean wantOwn = master && reconifyEnabled && own != null;
        boolean wantWeather = reconifyWeatherEnabled && weatherView != null;
        if (!wantOwn && !wantWeather) {
            detachExtras(); reconifyStatus = "disabled"; weatherStatus = "disabled"; return;
        }
        if (row == null || !(row.getParent() instanceof LinearLayout parent)) {
            detachExtras(); reconifyStatus = wantOwn ? "waiting for native widget parent" : "disabled";
            weatherStatus = wantWeather ? "waiting for native widget parent" : "disabled"; return;
        }
        if (extrasParent.get() != null && extrasParent.get() != parent) detachExtras();
        if (parent.getOrientation() != LinearLayout.VERTICAL) {
            if (parent.getChildCount() != 1 || parent.getChildAt(0) != row) {
                reconifyStatus = wantOwn ? "waiting: shared horizontal widget parent" : "disabled";
                weatherStatus = wantWeather ? "waiting: shared horizontal widget parent" : "disabled"; return;
            }
            originalOrientation = parent.getOrientation(); changedOrientation = true;
            extrasParent = new WeakReference<>(parent);
            parent.setOrientation(LinearLayout.VERTICAL);
        } else if (extrasParent.get() == null) extrasParent = new WeakReference<>(parent);
        if (!wantWeather && weatherView != null && weatherView.getParent() == parent) parent.removeView(weatherView);
        if (!wantOwn && own != null && own.getParent() == parent) parent.removeView(own);
        if (wantWeather && weatherView.getParent() != parent) {
            if (weatherView.getParent() instanceof ViewGroup old) old.removeView(weatherView);
            parent.addView(weatherView, parent.indexOfChild(row),
                    new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        }
        if (wantOwn && own.getParent() != parent) {
            if (own.getParent() instanceof ViewGroup old) old.removeView(own);
            parent.addView(own, parent.indexOfChild(row) + 1,
                    new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        }
        reconifyStatus = wantOwn ? "attached" : "disabled";
        weatherStatus = wantWeather ? "attached" : "disabled";
    }
    private static void apply(View v) {
        Integer original = stock.get(v); if (original == null) return;
        Integer role = roles.get(v); if (role == null) return;
        int desired = hidden(role) ? View.GONE : original;
        if (v.getVisibility() == desired) return;
        writing = true; try { v.setVisibility(desired); } finally { writing = false; }
    }
    private static void restore(View v) {
        Integer original = stock.get(v); if (original == null) return;
        writing = true; try { v.setVisibility(original); } finally { writing = false; }
    }
    public static String status() { return "RedMagic lockscreen widgets: " + status + "; master=" + master + "; weather/alarm/battery=" + weather + "/" + alarm + "/" + battery + "; row=" + rowBounds + "; Reconify widgets=" + reconifyStatus + "; Reconify weather=" + weatherStatus + "; weather error=" + weatherError + "."; }
}
