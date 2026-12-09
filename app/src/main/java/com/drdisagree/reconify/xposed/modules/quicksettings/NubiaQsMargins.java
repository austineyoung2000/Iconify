package com.drdisagree.reconify.xposed.modules.quicksettings;

import android.content.res.Configuration;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.view.ViewGroup;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Set;
import java.util.WeakHashMap;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;

/** Additional spacing for the normal RedMagic shade, composed with native layout updates. */
final class NubiaQsMargins {
    private static final String CONTAINER = "com.zte.mifavor.qs.MfvQSContainerImpl";
    private static final ThreadLocal<Object> scope = new ThreadLocal<>();
    private static final Set<View> containers = Collections.newSetFromMap(new WeakHashMap<>());
    private static final Handler main = new Handler(Looper.getMainLooper());
    private static boolean attempted, ready, enabled, refreshing;
    private static int compactPortrait, expandedPortrait, compactLandscape, expandedLandscape;
    private static int updates, overrides;
    private static String failure = "none";
    private static final Runnable refreshTask = NubiaQsMargins::refresh;

    private NubiaQsMargins() {}

    static void install(ClassLoader loader) {
        if (attempted) return;
        attempted = true;
        ArrayList<XC_MethodHook.Unhook> hooks = new ArrayList<>();
        try {
            Class<?> container = XposedHelpers.findClass(CONTAINER, loader);
            Class<?> margins = XposedHelpers.findClass("com.zte.utils.MarginUtils", loader);
            for (String name : new String[]{"showQsPanel", "quickQSPanel", "brightnessView",
                    "qsPanelScrollView", "dragHandle", "dragHandleTopMargin"})
                container.getDeclaredField(name);
            hooks.add(XposedBridge.hookMethod(container.getDeclaredMethod("updateResources"), new XC_MethodHook() {
                @Override protected void beforeHookedMethod(MethodHookParam p) {
                    if (!onMain() || !(p.thisObject instanceof View)) return;
                    containers.add((View) p.thisObject);
                    p.setObjectExtra("reconify.qs.margin.scope", true);
                    p.setObjectExtra("reconify.qs.margin.previous", scope.get());
                    scope.set(p.thisObject);
                }
                @Override protected void afterHookedMethod(MethodHookParam p) {
                    if (!Boolean.TRUE.equals(p.getObjectExtra("reconify.qs.margin.scope"))) return;
                    scope.set(p.getObjectExtra("reconify.qs.margin.previous"));
                    if (p.hasThrowable() || !applies(p.thisObject)) return;
                    try {
                        View containerView = (View) p.thisObject;
                        int compact = compactPx(containerView);
                        // Keep the handle aligned with the compact shade's lower boundary.
                        int top = XposedHelpers.getIntField(p.thisObject, "dragHandleTopMargin") + compact;
                        XposedHelpers.setIntField(p.thisObject, "dragHandleTopMargin", top);
                        Object handle = XposedHelpers.getObjectField(p.thisObject, "dragHandle");
                        if (handle instanceof View view && view.getLayoutParams() instanceof ViewGroup.MarginLayoutParams lp) {
                            lp.topMargin = top;
                            view.setLayoutParams(lp);
                        }
                        updates++;
                    } catch (Throwable error) { fail(error); }
                }
            }));
            hooks.add(XposedBridge.hookMethod(margins.getDeclaredMethod("setMarginTop", View.class, int.class), new XC_MethodHook() {
                @Override protected void beforeHookedMethod(MethodHookParam p) {
                    Object owner = scope.get();
                    if (!applies(owner) || !(p.args[0] instanceof View)) return;
                    try {
                        Object view = p.args[0];
                        int extra = compactPx((View) owner);
                        if (view == XposedHelpers.getObjectField(owner, "qsPanelScrollView"))
                            extra += expandedPx((View) owner);
                        else if (view != XposedHelpers.getObjectField(owner, "quickQSPanel")
                                && view != XposedHelpers.getObjectField(owner, "brightnessView")) return;
                        p.args[1] = Math.max(0, (Integer) p.args[1] + extra);
                        overrides++;
                    } catch (Throwable error) { fail(error); }
                }
            }));
            hooks.add(XposedBridge.hookMethod(container.getDeclaredMethod("getMinHeight"), new XC_MethodHook() {
                @Override protected void afterHookedMethod(MethodHookParam p) {
                    if (!p.hasThrowable() && applies(p.thisObject)) {
                        try {
                            int nativeHeight = ((Number) p.getResult()).intValue();
                            if (nativeHeight > 0) p.setResult(nativeHeight + compactPx((View) p.thisObject));
                        }
                        catch (Throwable error) { fail(error); }
                    }
                }
            }));
            ready = true;
        } catch (Throwable error) {
            for (XC_MethodHook.Unhook hook : hooks) try { hook.unhook(); } catch (Throwable ignored) { }
            failure = "install:" + error.getClass().getSimpleName();
        }
    }

    static void update(boolean value, int compactP, int expandedP, int compactL, int expandedL) {
        main.post(() -> {
            compactPortrait = bound(compactP); expandedPortrait = bound(expandedP);
            compactLandscape = bound(compactL); expandedLandscape = bound(expandedL);
            enabled = value && ready;
            main.removeCallbacks(refreshTask);
            main.post(refreshTask);
        });
    }

    private static int bound(int value) { return Math.max(0, Math.min(300, value)); }
    private static boolean onMain() { return Looper.myLooper() == Looper.getMainLooper(); }
    private static boolean applies(Object owner) {
        if (!onMain() || !ready || !enabled || !(owner instanceof View)
                || !owner.getClass().getName().equals(CONTAINER)) return false;
        try { return Boolean.TRUE.equals(XposedHelpers.getObjectField(owner, "showQsPanel")); }
        catch (Throwable error) { fail(error); return false; }
    }
    private static int pixels(View owner, int portrait, int landscape) {
        boolean land = owner.getResources().getConfiguration().orientation == Configuration.ORIENTATION_LANDSCAPE;
        return Math.round((land ? landscape : portrait) * owner.getResources().getDisplayMetrics().density);
    }
    private static int compactPx(View v) { return pixels(v, compactPortrait, compactLandscape); }
    private static int expandedPx(View v) { return pixels(v, expandedPortrait, expandedLandscape); }
    private static void fail(Throwable error) {
        if (!enabled) return;
        enabled = false;
        Throwable cause = error;
        for (int i = 0; i < 4 && cause.getCause() != null; i++) cause = cause.getCause();
        failure = "callback:" + cause.getClass().getSimpleName();
        main.removeCallbacks(refreshTask);
        main.post(refreshTask);
    }
    private static void refresh() {
        if (!onMain() || refreshing) return;
        refreshing = true;
        try {
            for (View view : new ArrayList<>(containers)) {
                if (view == null || !view.isAttachedToWindow()) continue;
                try {
                    XposedHelpers.callMethod(view, "updateResources");
                    view.requestLayout();
                    XposedHelpers.callMethod(view, "updateExpansion");
                } catch (Throwable error) { fail(error); }
            }
        } finally { refreshing = false; }
    }
    static String status() {
        return "RedMagic QS margins: " + (ready ? (enabled ? "enabled" : "stock") : "unavailable")
                + "; portrait compact/expanded=" + compactPortrait + "/" + expandedPortrait
                + "dp; landscape=" + compactLandscape + "/" + expandedLandscape
                + "dp; shade hosts=" + containers.size() + "; updates=" + updates
                + "; placements=" + overrides + "; last failure=" + failure + ".";
    }
}
