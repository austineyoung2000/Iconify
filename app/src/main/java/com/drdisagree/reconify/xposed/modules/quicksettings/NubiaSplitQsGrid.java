package com.drdisagree.reconify.xposed.modules.quicksettings;

import android.os.Looper;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;

/** Grid controls for the scrolling, separate RedMagic control center. */
final class NubiaSplitQsGrid {
    private static final String TILE_LAYOUT = "com.zte.controlcenter.view.ControlCenterTileLayout";
    private static final String PANEL = "com.zte.controlcenter.view.ControlCenterPanelView";
    private static final Map<ViewGroup, Integer> nativeHeight = new WeakHashMap<>();
    private static final Map<ViewGroup, Boolean> pendingViewport = new WeakHashMap<>();
    private static final Set<ViewGroup> changed = Collections.newSetFromMap(new WeakHashMap<>());
    private static final ThreadLocal<ViewGroup> measuring = new ThreadLocal<>();
    private static int columns, rows, landscapeColumns, landscapeRows;
    private static boolean ready, active;
    private static String last = "waiting", error = "none";
    private NubiaSplitQsGrid() {}

    private static boolean main() { return Looper.myLooper() == Looper.getMainLooper(); }
    private static int number(Object value, String field) { return ((Number) XposedHelpers.getObjectField(value, field)).intValue(); }
    private static void set(Object value, String field, int number) { XposedHelpers.setIntField(value, field, number); }
    private static ViewGroup panel(View view) {
        for (View current = view; current != null; ) {
            if (current instanceof ViewGroup group && current.getClass().getName().equals(PANEL)) return group;
            ViewParent p = current.getParent(); current = p instanceof View ? (View) p : null;
        }
        return null;
    }
    private static View find(View view, String name) {
        int id = view.getResources().getIdentifier(name, "id", "com.android.systemui");
        return id == 0 ? null : view.findViewById(id);
    }
    private static boolean owned(View view) {
        if (!(view instanceof ViewGroup) || !view.isAttachedToWindow() || !view.getClass().getName().equals(TILE_LAYOUT)) return false;
        ViewGroup parent = panel(view);
        return parent != null && find(parent, "control_center_all_tiles") == view;
    }
    private static int selectedColumns(View view) { return view.getResources().getConfiguration().orientation == 2 ? landscapeColumns : columns; }
    private static int selectedRows(View view) { return view.getResources().getConfiguration().orientation == 2 ? landscapeRows : rows; }
    private static boolean applies(View view) {
        return main() && active && owned(view) && view.getResources().getConfiguration().fontScale <= 1.3f
            && (selectedColumns(view) != 0 || selectedRows(view) != 0);
    }
    static void install(ClassLoader loader) {
        ArrayList<XC_MethodHook.Unhook> hooks = new ArrayList<>();
        try {
            Class<?> layout = XposedHelpers.findClass(TILE_LAYOUT, loader);
            Class<?> base = XposedHelpers.findClass("com.zte.mifavor.qs.MfvTileLayout", loader);
            Class<?> adapt = XposedHelpers.findClass("com.zte.adapt.mifavor.qs.MfvTileLayoutAdapt", loader);
            if (layout.getSuperclass() != base) throw new IllegalStateException("unexpected control center layout");
            for (String field : new String[]{"mColumns", "mResourceColumns", "mMaxAllowedRows", "mCellHeight"})
                if (base.getDeclaredField(field).getType() != int.class) throw new IllegalStateException(field);
            hooks.add(XposedBridge.hookMethod(layout.getDeclaredMethod("updateResources"), new XC_MethodHook() {
                @Override protected void afterHookedMethod(MethodHookParam p) {
                    if (!main() || p.hasThrowable() || !(p.thisObject instanceof ViewGroup view) || !owned(view)) return;
                    try { nativeHeight.put(view, number(view, "mCellHeight")); }
                    catch (Throwable e) { error = "resources: " + e.getClass().getSimpleName(); }
                }
            }));
            hooks.add(XposedBridge.hookMethod(adapt.getDeclaredMethod("getCellWidth", int.class), new XC_MethodHook() {
                @Override protected void afterHookedMethod(MethodHookParam p) {
                    ViewGroup view = measuring.get();
                    if (p.hasThrowable() || !applies(view) || selectedColumns(view) < 5) return;
                    try {
                        if (XposedHelpers.getObjectField(p.thisObject, "mOwner") != view) return;
                        int allowed = (Integer) p.args[0], actual = ((Number) p.getResult()).intValue();
                        int minimum = (int) Math.ceil(48f * view.getResources().getDisplayMetrics().density);
                        if (allowed >= minimum && actual > allowed) p.setResult(allowed);
                    } catch (Throwable e) { error = "cell width: " + e.getClass().getSimpleName(); }
                }
            }));
            hooks.add(XposedBridge.hookMethod(layout.getDeclaredMethod("onMeasure", int.class, int.class), new XC_MethodHook() {
                @Override protected void beforeHookedMethod(MethodHookParam p) {
                    if (!main() || !(p.thisObject instanceof ViewGroup view) || !owned(view)) return;
                    try {
                        nativeHeight.putIfAbsent(view, number(view, "mCellHeight"));
                        if (!applies(view)) {
                            if (changed.remove(view)) XposedHelpers.callMethod(view, "updateResources");
                            return;
                        }
                        int requested = selectedColumns(view), current = number(view, "mColumns");
                        int width = View.MeasureSpec.getSize((Integer) p.args[0]);
                        int available = width - view.getPaddingStart() - view.getPaddingEnd();
                        float density = view.getResources().getDisplayMetrics().density;
                        int minimum = (int) Math.ceil(48f * density), gap = (int) Math.ceil(4f * density);
                        int nativeMargin = Math.max(0, number(view, "mCellMarginHorizontal"));
                        int count = requested >= 2 && available - requested * Math.max(gap, nativeMargin) >= requested * minimum ? requested : current;
                        if (count < 2 || count > 6) return;
                        set(view, "mColumns", count); set(view, "mResourceColumns", count);
                        Object records = XposedHelpers.getObjectField(view, "mRecords");
                        if (records instanceof java.util.List<?> list && list.size() <= 200)
                            set(view, "mMaxAllowedRows", Math.max(number(view, "mMaxAllowedRows"), (list.size() + count - 1) / count));
                        int height = nativeHeight.getOrDefault(view, number(view, "mCellHeight"));
                        ViewGroup host = panel(view);
                        View scroller = find(host, "content_scroller"), top = find(host, "top_panel");
                        int wanted = selectedRows(view);
                        int viewport = scroller != null && top != null ? scroller.getHeight() - top.getHeight() : 0;
                        if (wanted > 0 && viewport > 0) {
                            pendingViewport.remove(view);
                            int verticalGap = Math.max(0, number(view, "mCellMarginVertical"));
                            int fitted = (viewport - Math.max(0, number(view, "mCellMarginTop")) - (wanted - 1) * verticalGap) / wanted;
                            height = Math.max((int) Math.ceil(80f * density), Math.min((int) Math.ceil(250f * density), fitted));
                        }
                        else if (wanted > 0 && !pendingViewport.containsKey(view)) {
                            pendingViewport.put(view, true);
                            view.post(() -> { if (applies(view)) view.requestLayout(); });
                        }
                        if (height > 0) set(view, "mCellHeight", height);
                        changed.add(view);
                        last = "columns=" + count + ", requested visible rows=" + wanted + ", viewport=" + viewport + ", cell height=" + height;
                        p.setObjectExtra("reconify.split-grid.armed", true);
                        p.setObjectExtra("reconify.split-grid.previous", measuring.get()); measuring.set(view);
                    } catch (Throwable e) { error = "measure: " + e.getClass().getSimpleName(); }
                }
                @Override protected void afterHookedMethod(MethodHookParam p) {
                    if (Boolean.TRUE.equals(p.getObjectExtra("reconify.split-grid.armed"))) {
                        if (p.getObjectExtra("reconify.split-grid.previous") instanceof ViewGroup previous) measuring.set(previous);
                        else measuring.remove();
                    }
                    if (p.hasThrowable()) error = "native measure failed";
                }
            }));
            ready = true; error = "none";
        } catch (Throwable e) {
            for (XC_MethodHook.Unhook hook : hooks) try { hook.unhook(); } catch (Throwable ignored) {}
            error = "install: " + e.getClass().getSimpleName();
        }
    }
    static void configure(int col, int row, int landCol, int landRow) {
        if (!main() || !ready) return;
        active = false;
        pendingViewport.clear();
        for (ViewGroup view : new ArrayList<>(nativeHeight.keySet())) if (view != null) {
            try { XposedHelpers.callMethod(view, "updateResources"); changed.remove(view); view.requestLayout(); }
            catch (Throwable e) { error = "restore: " + e.getClass().getSimpleName(); }
        }
        columns = col; rows = row; landscapeColumns = landCol; landscapeRows = landRow;
        active = col != 0 || row != 0 || landCol != 0 || landRow != 0;
        for (ViewGroup view : new ArrayList<>(nativeHeight.keySet())) if (view != null && owned(view)) view.requestLayout();
        if (!active) last = "stock";
    }
    static String status() { return "RedMagic split QS grid: ready=" + ready + "; " + (active ? "enabled" : "stock") + "; hosts=" + nativeHeight.size() + "; " + last + "; error=" + error + "."; }
}
