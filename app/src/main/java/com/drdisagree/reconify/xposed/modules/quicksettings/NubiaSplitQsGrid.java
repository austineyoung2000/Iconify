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
import java.lang.ref.WeakReference;
import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;

/** Grid controls for the scrolling, separate RedMagic control center. */
final class NubiaSplitQsGrid {
    private static final String TILE_LAYOUT = "com.zte.controlcenter.view.ControlCenterTileLayout";
    private static final String PANEL = "com.zte.controlcenter.view.ControlCenterPanelView";
    private static final Map<ViewGroup, Integer> nativeHeight = new WeakHashMap<>();
    private static final Map<View, Integer> nativeLargeHeight = new WeakHashMap<>();
    private static final Map<ViewGroup, Boolean> pendingViewport = new WeakHashMap<>();
    private static final Set<ViewGroup> changed = Collections.newSetFromMap(new WeakHashMap<>());
    private static final Set<ViewGroup> reconciledLarge = Collections.newSetFromMap(new WeakHashMap<>());
    private static final Set<View> observedTiles = Collections.newSetFromMap(new WeakHashMap<>());
    private static final Map<View, TileScale> tileScales = new WeakHashMap<>();
    private static final class TileScale {
        final WeakReference<View> tile;
        float originalX, originalY, appliedX, appliedY;
        TileScale(View tile, View frame) { this.tile = new WeakReference<>(tile); originalX = frame.getScaleX(); originalY = frame.getScaleY(); }
    }
    private static final ThreadLocal<ViewGroup> measuring = new ThreadLocal<>();
    private static final ThreadLocal<Integer> largeScope = new ThreadLocal<>();
    private static final ThreadLocal<View> largeMeasuring = new ThreadLocal<>();
    private static int columns, landscapeColumns, rowSpacing;
    private static int portraitScale = 100, landscapeScale = 100;
    private static int largeLayout, largeRebuilds, animationMaps;
    private static boolean customLarge;
    private static int customLargeColumns = 2, customLargeRows = 2, customLargeSize = 100;
    private static boolean ready, active;
    private static String last = "waiting", largeSample = "none", headerSample = "none", error = "none";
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
    private static int selectedRows(View view) { return 0; }
    private static boolean applies(View view) {
        return main() && active && owned(view) && view.getResources().getConfiguration().fontScale <= 1.3f
            && (selectedColumns(view) != 0 || rowSpacing != 0);
    }
    private static View topPanel(View view) {
        ViewGroup host = panel(view);
        return host == null ? null : find(host, "top_panel");
    }
    private static boolean customLargeGeometry() { return customLarge || largeLayout == 1 || largeLayout == 3; }
    private static int largeColumns() { return customLarge ? customLargeColumns : largeLayout == 3 ? 1 : 2; }
    private static int largeRows() { return customLarge ? customLargeRows : largeLayout == 1 ? 1 : largeLayout == 2 ? 3 : 4; }
    private static int largeScale() { return customLarge ? customLargeSize : 100; }
    private static int largeCount(View view) {
        if (!main() || view == null || view.getResources().getConfiguration().orientation != 1 || (!customLarge && largeLayout == 0)) return 0;
        View top = topPanel(view);
        if (top == null || !top.getClass().getName().equals("com.zte.controlcenter.view.ControlCenterTopPanel")) return 0;
        try {
            if (!Boolean.TRUE.equals(XposedHelpers.callMethod(top, "getHasPlayer"))) return 0;
            int cols = largeColumns(), width = top.getWidth() - top.getPaddingStart() - top.getPaddingEnd();
            int minimum = (int) Math.ceil(48f * top.getResources().getDisplayMetrics().density);
            if (width > 0 && width / cols < minimum) return 0;
            return NubiaSplitLargeGridPolicy.count(cols, largeRows());
        }
        catch (Throwable ignored) { return 0; }
    }
    private static boolean customGeometryReady(View top) {
        if (!customLargeGeometry()) return false;
        int count = largeCount(top); Object records = XposedHelpers.getObjectField(top, "mRecords");
        return count > 0 && records instanceof java.util.List<?> list && !list.isEmpty() && list.size() <= count;
    }
    private static void placeCustomLarge(View top) {
        if (!customGeometryReady(top)) return;
        java.util.List<?> list = (java.util.List<?>) XposedHelpers.getObjectField(top, "mRecords");
        int cols = largeColumns(), width = top.getWidth() - top.getPaddingStart() - top.getPaddingEnd();
        if (width <= 0) return;
        int slot = width / cols;
        int startY = number(top, "firstRowHeight") + number(top, "ccWideTileVertical") + number(top, "mCellMarginTop");
        int step = number(top, "mCellHeight") + number(top, "mCellMarginVertical");
        if (step <= 0) return;
        boolean rtl = top.getLayoutDirection() == View.LAYOUT_DIRECTION_RTL;
        StringBuilder sample = new StringBuilder();
        for (int i = 0; i < list.size(); i++) {
            Object child = XposedHelpers.getObjectField(list.get(i), "tileView");
            if (!(child instanceof View tile) || tile.getMeasuredWidth() <= 0 || tile.getMeasuredHeight() <= 0) continue;
            int x = NubiaSplitLargeGridPolicy.left(i, cols, top.getPaddingStart(), slot, tile.getMeasuredWidth(), rtl);
            int y = startY + (i / cols) * step;
            tile.layout(x, y, x + tile.getMeasuredWidth(), y + tile.getMeasuredHeight());
            if (sample.length() > 0) sample.append(',');
            sample.append(i).append(':').append(x).append('/').append(y).append('/').append(tile.getWidth()).append('x').append(tile.getHeight());
        }
        largeSample = sample.toString();
    }
    private static void placeExtraLarge(View top) {
        if (customLargeGeometry()) return;
        int count = largeCount(top); if (count == 0) return;
        Object records = XposedHelpers.getObjectField(top, "mRecords");
        if (!(records instanceof java.util.List<?> list) || list.size() != count) return;
        for (int i = 4; i < count; i++) {
            Object child = XposedHelpers.getObjectField(list.get(i), "tileView");
            if (!(child instanceof View tile) || tile.getMeasuredWidth() <= 0 || tile.getMeasuredHeight() <= 0) continue;
            int x = ((Number) XposedHelpers.callMethod(top, "getTileLeft", i)).intValue();
            int y = ((Number) XposedHelpers.callMethod(top, "getTileTop", i)).intValue();
            tile.layout(x, y, x + tile.getMeasuredWidth(), y + tile.getMeasuredHeight());
        }
        StringBuilder sample = new StringBuilder();
        for (int i = 0; i < count; i++) {
            Object child = XposedHelpers.getObjectField(list.get(i), "tileView");
            if (!(child instanceof View tile)) continue;
            if (sample.length() > 0) sample.append(',');
            sample.append(i).append(':').append(tile.getLeft()).append('/').append(tile.getTop())
                .append('/').append(tile.getWidth()).append('x').append(tile.getHeight())
                .append('/').append(Math.round(tile.getAlpha() * 100));
        }
        largeSample = sample.toString();
    }
    private static void rebuildLarge(ViewGroup host) {
        if (host == null || !host.isAttachedToWindow()) return;
        View top = find(host, "top_panel"), small = find(host, "control_center_all_tiles");
        if (top == null || small == null) return;
        try {
            XposedHelpers.callMethod(top, "updateResources");
            XposedHelpers.callMethod(top, "onTilesChanged");
            XposedHelpers.callMethod(small, "onTilesChanged");
            Object controller = XposedHelpers.callMethod(host, "getPanelViewController");
            Object animator = XposedHelpers.callMethod(controller, "getPanelAnimator");
            XposedHelpers.callMethod(animator, "updateViews");
            // Native tile callbacks reset animation alpha to zero while open. Restore
            // only the newly rebuilt large views if the panel is already expanded.
            if (Boolean.TRUE.equals(XposedHelpers.callMethod(host, "isExpanded"))) {
                Object records = XposedHelpers.getObjectField(top, "mRecords");
                if (records instanceof java.util.List<?> list) for (Object record : list) {
                    Object child = XposedHelpers.getObjectField(record, "tileView");
                    if (child instanceof View tile) { tile.setAlpha(1f); tile.setScaleX(1f); tile.setScaleY(1f); }
                }
            }
            top.requestLayout(); small.requestLayout(); host.requestLayout(); largeRebuilds++;
        } catch (Throwable e) { error = "large rebuild: " + e.getClass().getSimpleName(); }
    }
    private static ViewGroup tileOwner(View tile) {
        for (View v = tile; v != null; ) {
            if (v instanceof ViewGroup group && owned(group)) return group;
            ViewParent parent = v.getParent(); v = parent instanceof View ? (View) parent : null;
        }
        return null;
    }
    private static View iconFrame(View tile) {
        try {
            Object icon = XposedHelpers.callMethod(tile, "getIcon");
            if (!(icon instanceof View iconView) || !(iconView.getParent() instanceof View frame) || frame == tile) return null;
            for (View v = frame; v != null; ) {
                if (v == tile) return frame;
                ViewParent parent = v.getParent(); v = parent instanceof View ? (View) parent : null;
            }
        } catch (Throwable ignored) {}
        return null;
    }
    private static void restoreScale(View frame, TileScale state) {
        if (Math.abs(frame.getScaleX() - state.appliedX) < .001f) frame.setScaleX(state.originalX);
        if (Math.abs(frame.getScaleY() - state.appliedY) < .001f) frame.setScaleY(state.originalY);
        tileScales.remove(frame);
    }
    private static void updateScale(View tile) {
        View frame = iconFrame(tile); if (frame == null) return;
        ViewGroup owner = tileOwner(tile);
        boolean dense = applies(owner) && (selectedColumns(owner) > 4 || selectedRows(owner) > 4);
        TileScale state = tileScales.get(frame);
        if (!dense) { if (state != null) restoreScale(frame, state); return; }
        if (state == null) { state = new TileScale(tile, frame); tileScales.put(frame, state); }
        else {
            if (Math.abs(frame.getScaleX() - state.appliedX) >= .001f) state.originalX = frame.getScaleX();
            if (Math.abs(frame.getScaleY() - state.appliedY) >= .001f) state.originalY = frame.getScaleY();
        }
        float factor = (owner.getResources().getConfiguration().orientation == 2 ? landscapeScale : portraitScale) / 100f;
        int width = tile.getMeasuredWidth(), face = frame.getMeasuredWidth();
        int gap = (int) Math.ceil(4f * tile.getResources().getDisplayMetrics().density);
        if (width > gap && face > 0) factor = Math.min(factor, (width - gap) / (float) face);
        factor = Math.max(.1f, Math.min(1f, factor));
        state.appliedX = state.originalX * factor; state.appliedY = state.originalY * factor;
        if (Math.abs(frame.getScaleX() - state.appliedX) >= .001f) frame.setScaleX(state.appliedX);
        if (Math.abs(frame.getScaleY() - state.appliedY) >= .001f) frame.setScaleY(state.appliedY);
    }
    static void install(ClassLoader loader) {
        ArrayList<XC_MethodHook.Unhook> hooks = new ArrayList<>();
        try {
            Class<?> layout = XposedHelpers.findClass(TILE_LAYOUT, loader);
            Class<?> base = XposedHelpers.findClass("com.zte.mifavor.qs.MfvTileLayout", loader);
            Class<?> adapt = XposedHelpers.findClass("com.zte.adapt.mifavor.qs.MfvTileLayoutAdapt", loader);
            Class<?> circle = XposedHelpers.findClass("com.zte.qs.tileimpl.QSTileViewCircle", loader);
            Class<?> wide = XposedHelpers.findClass("com.zte.qs.tileimpl.QSTileViewWide", loader);
            Class<?> top = XposedHelpers.findClass("com.zte.controlcenter.view.ControlCenterTopPanel", loader);
            Class<?> dimensions = XposedHelpers.findClass("com.zte.utils.QsDimenUtils$Companion", loader);
            Class<?> dimensionFacade = XposedHelpers.findClass("com.zte.utils.QsDimenUtils", loader);
            if (layout.getSuperclass() != base) throw new IllegalStateException("unexpected control center layout");
            for (String field : new String[]{"mColumns", "mResourceColumns", "mMaxAllowedRows", "mCellHeight"})
                if (base.getDeclaredField(field).getType() != int.class) throw new IllegalStateException(field);
            hooks.add(XposedBridge.hookMethod(top.getDeclaredMethod("onMeasure", int.class, int.class), new XC_MethodHook() {
                @Override protected void beforeHookedMethod(MethodHookParam p) {
                    if (!main() || !(p.thisObject instanceof View view)) return;
                    try {
                        if (!customGeometryReady(view)) return;
                        int baseline = nativeLargeHeight.computeIfAbsent(view, v -> number(v, "mCellHeight"));
                        int minimum = (int) Math.ceil(48f * view.getResources().getDisplayMetrics().density);
                        int height = Math.max(minimum, NubiaSplitLargeGridPolicy.scaled(baseline, largeScale()));
                        set(view, "mColumns", largeColumns()); set(view, "mResourceColumns", largeColumns()); set(view, "mCellHeight", height);
                        p.setObjectExtra("reconify.large-measure.armed", true);
                        p.setObjectExtra("reconify.large-measure.previous", largeMeasuring.get()); largeMeasuring.set(view);
                    } catch (Throwable e) { error = "large measure: " + e.getClass().getSimpleName(); }
                }
                @Override protected void afterHookedMethod(MethodHookParam p) {
                    if (!Boolean.TRUE.equals(p.getObjectExtra("reconify.large-measure.armed"))) return;
                    Object previous = p.getObjectExtra("reconify.large-measure.previous");
                    if (previous instanceof View view) largeMeasuring.set(view); else largeMeasuring.remove();
                    if (p.hasThrowable()) error = "native large measure failed";
                }
            }));
            hooks.add(XposedBridge.hookMethod(wide.getDeclaredMethod("onMeasure", int.class, int.class), new XC_MethodHook() {
                @Override protected void beforeHookedMethod(MethodHookParam p) {
                    if (!main() || !(p.thisObject instanceof View tile)) return;
                    View owner = largeMeasuring.get();
                    if (owner == null || tile.getParent() != owner) return;
                    try {
                        int w = (Integer) p.args[0], h = (Integer) p.args[1];
                        if (View.MeasureSpec.getMode(w) != View.MeasureSpec.EXACTLY || View.MeasureSpec.getMode(h) != View.MeasureSpec.EXACTLY) return;
                        int slot = View.MeasureSpec.getSize(w), height = View.MeasureSpec.getSize(h);
                        int minimum = (int) Math.ceil(48f * tile.getResources().getDisplayMetrics().density);
                        if (slot < minimum || height < minimum) return;
                        int width = Math.min(slot, Math.max(minimum, NubiaSplitLargeGridPolicy.scaled(slot, largeScale())));
                        p.args[0] = View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY);
                        p.setObjectExtra("reconify.large-size.width", width); p.setObjectExtra("reconify.large-size.height", height);
                    } catch (Throwable e) { error = "large tile size: " + e.getClass().getSimpleName(); }
                }
                @Override protected void afterHookedMethod(MethodHookParam p) {
                    if (p.hasThrowable() || !(p.thisObject instanceof View tile)) return;
                    Object w = p.getObjectExtra("reconify.large-size.width"), h = p.getObjectExtra("reconify.large-size.height");
                    if (w instanceof Integer width && h instanceof Integer height) try { XposedHelpers.callMethod(tile, "setMeasuredDimension", width, height); }
                    catch (Throwable e) { error = "large tile measure: " + e.getClass().getSimpleName(); }
                }
            }));
            hooks.add(XposedBridge.hookMethod(top.getDeclaredMethod("onLayout", boolean.class, int.class, int.class, int.class, int.class), new XC_MethodHook() {
                @Override protected void beforeHookedMethod(MethodHookParam p) {
                    if (!main() || !(p.thisObject instanceof View view)) return;
                    try {
                        if (!customGeometryReady(view)) return;
                        int nativeWidth = ((Number) XposedHelpers.callStaticMethod(dimensionFacade, "getQSTileViewWideWidth")).intValue();
                        if (nativeWidth <= 0) return;
                        int[] original = {number(view, "mColumns"), number(view, "mCellWidth")};
                        p.setObjectExtra("reconify.large-header.original", original);
                        // The vendor positions the media and sliders through these
                        // shared grid fields. Let its header pass use stock geometry.
                        set(view, "mColumns", 2); set(view, "mCellWidth", nativeWidth);
                    } catch (Throwable e) { error = "header layout: " + e.getClass().getSimpleName(); }
                }
                @Override protected void afterHookedMethod(MethodHookParam p) {
                    if (!main() || !(p.thisObject instanceof View view)) return;
                    try {
                        Object saved = p.getObjectExtra("reconify.large-header.original");
                        if (saved instanceof int[] fields && fields.length == 2) {
                            set(view, "mColumns", fields[0]); set(view, "mCellWidth", fields[1]);
                            StringBuilder sample = new StringBuilder();
                            for (String name : new String[]{"player", "brightness", "volume"}) {
                                Object value = XposedHelpers.getObjectField(view, name);
                                if (!(value instanceof View child)) continue;
                                if (sample.length() > 0) sample.append(',');
                                sample.append(name).append(':').append(child.getLeft()).append('/').append(child.getTop())
                                    .append('/').append(child.getWidth()).append('x').append(child.getHeight());
                            }
                            headerSample = sample.toString();
                        }
                        if (!p.hasThrowable()) placeCustomLarge(view);
                    } catch (Throwable e) { error = "custom large layout: " + e.getClass().getSimpleName(); }
                }
            }));
            hooks.add(XposedBridge.hookMethod(top.getDeclaredMethod("onConfigurationChanged", android.content.res.Configuration.class), new XC_MethodHook() {
                @Override protected void afterHookedMethod(MethodHookParam p) {
                    if (!main() || p.hasThrowable() || !(p.thisObject instanceof View view)) return;
                    ViewGroup host = panel(view); if (host != null) view.post(() -> rebuildLarge(host));
                }
            }));
            hooks.add(XposedBridge.hookMethod(circle.getDeclaredMethod("onMeasure", int.class, int.class), new XC_MethodHook() {
                @Override protected void afterHookedMethod(MethodHookParam p) {
                    if (!main() || p.hasThrowable() || !(p.thisObject instanceof View tile)) return;
                    ViewGroup owner = tileOwner(tile); if (!applies(owner)) return;
                    try {
                        int w = (Integer) p.args[0], h = (Integer) p.args[1];
                        int width = View.MeasureSpec.getSize(w), height = View.MeasureSpec.getSize(h);
                        int minimum = (int) Math.ceil(48f * tile.getResources().getDisplayMetrics().density);
                        if (View.MeasureSpec.getMode(w) == View.MeasureSpec.EXACTLY && View.MeasureSpec.getMode(h) == View.MeasureSpec.EXACTLY && width >= minimum && height > 0)
                            XposedHelpers.callMethod(tile, "setMeasuredDimension", width, height);
                        observedTiles.add(tile); updateScale(tile);
                    } catch (Throwable e) { error = "tile size: " + e.getClass().getSimpleName(); }
                }
            }));
            hooks.add(XposedBridge.hookMethod(layout.getDeclaredMethod("setTiles", java.util.Collection.class), new XC_MethodHook() {
                @Override protected void beforeHookedMethod(MethodHookParam p) {
                    if (!(p.thisObject instanceof View view) || !(p.args[0] instanceof java.util.Collection<?> tiles)) return;
                    int count = largeCount(view); ViewGroup host = panel(view);
                    if (count == 0 || tiles.isEmpty() || (!customLarge && tiles.size() < count) || host == null || (view != find(host, "top_panel") && view != find(host, "control_center_all_tiles"))) return;
                    if (customLarge) count = Math.min(count, tiles.size());
                    p.setObjectExtra("reconify.split-large.armed", true);
                    p.setObjectExtra("reconify.split-large.previous", largeScope.get()); largeScope.set(count);
                }
                @Override protected void afterHookedMethod(MethodHookParam p) {
                    if (!Boolean.TRUE.equals(p.getObjectExtra("reconify.split-large.armed"))) return;
                    Object previous = p.getObjectExtra("reconify.split-large.previous");
                    if (previous instanceof Integer value) largeScope.set(value); else largeScope.remove();
                }
            }));
            hooks.add(XposedBridge.hookMethod(dimensions.getDeclaredMethod("getQuickTileNums"), new XC_MethodHook() {
                @Override protected void afterHookedMethod(MethodHookParam p) { Integer count = largeScope.get(); if (!p.hasThrowable() && count != null) p.setResult(count); }
            }));
            hooks.add(XposedBridge.hookMethod(top.getDeclaredMethod("getTileRowsHeight"), new XC_MethodHook() {
                @Override protected void afterHookedMethod(MethodHookParam p) {
                    if (p.hasThrowable() || !(p.thisObject instanceof View view)) return;
                    try {
                        int count = largeCount(view); Object records = XposedHelpers.getObjectField(view, "mRecords");
                        if (count <= 0 || !(records instanceof java.util.List<?> list)) return;
                        int step = number(view, "mCellHeight") + number(view, "mCellMarginVertical");
                        if (step <= 0) return;
                        if (customLargeGeometry() && !list.isEmpty() && list.size() <= count) {
                            int actualRows = (list.size() + largeColumns() - 1) / largeColumns();
                            p.setResult(actualRows * step);
                        } else if (count >= 6 && list.size() == count)
                            p.setResult(((Number) p.getResult()).intValue() + ((count / 2) - 2) * step);
                    } catch (Throwable e) { error = "large height: " + e.getClass().getSimpleName(); }
                }
            }));
            hooks.add(XposedBridge.hookMethod(top.getDeclaredMethod("getAnimViewsMap"), new XC_MethodHook() {
                @Override protected void afterHookedMethod(MethodHookParam p) {
                    if (!main() || p.hasThrowable() || !(p.thisObject instanceof View view) || !(p.getResult() instanceof java.util.Map<?, ?> original)) return;
                    try {
                        int count = largeCount(view); Object records = XposedHelpers.getObjectField(view, "mRecords");
                        if (count <= 0 || !(records instanceof java.util.List<?> list) || list.isEmpty() || list.size() > count ||
                            (!customLargeGeometry() && (count < 6 || list.size() != count)) || !(original.get(0) instanceof java.util.List<?> header)) return;
                        java.util.LinkedHashMap<Integer, java.util.List<View>> groups = new java.util.LinkedHashMap<>();
                        java.util.ArrayList<View> headerViews = new java.util.ArrayList<>();
                        for (Object item : header) { if (!(item instanceof View v)) return; headerViews.add(v); }
                        groups.put(0, headerViews);
                        int cols = customLargeGeometry() ? largeColumns() : 2;
                        for (int i = 0; i < list.size(); i += cols) {
                            java.util.ArrayList<View> row = new java.util.ArrayList<>();
                            for (int j = i; j < Math.min(i + cols, list.size()); j++) {
                                Object item = XposedHelpers.getObjectField(list.get(j), "tileView");
                                if (!(item instanceof View tile)) return;
                                row.add(tile);
                            }
                            groups.put(1 + i / cols, row);
                        }
                        p.setResult(groups); animationMaps++;
                    } catch (Throwable e) { error = "large animation: " + e.getClass().getSimpleName(); }
                }
            }));
            hooks.add(XposedBridge.hookMethod(top.getDeclaredMethod("layoutTileRecords"), new XC_MethodHook() {
                @Override protected void afterHookedMethod(MethodHookParam p) {
                    if (!main() || p.hasThrowable() || !(p.thisObject instanceof View view)) return;
                    try { placeExtraLarge(view); } catch (Throwable e) { error = "large layout: " + e.getClass().getSimpleName(); }
                }
            }));
            hooks.add(XposedBridge.hookMethod(layout.getDeclaredMethod("updateResources"), new XC_MethodHook() {
                @Override protected void afterHookedMethod(MethodHookParam p) {
                    if (!main() || p.hasThrowable() || !(p.thisObject instanceof ViewGroup view)) return;
                    try {
                        if (owned(view)) nativeHeight.put(view, number(view, "mCellHeight"));
                        else if (topPanel(view) == view) nativeLargeHeight.put(view, number(view, "mCellHeight"));
                    }
                    catch (Throwable e) { error = "resources: " + e.getClass().getSimpleName(); }
                }
            }));
            hooks.add(XposedBridge.hookMethod(adapt.getDeclaredMethod("getCellWidth", int.class), new XC_MethodHook() {
                @Override protected void afterHookedMethod(MethodHookParam p) {
                    View large = largeMeasuring.get();
                    if (!p.hasThrowable() && large != null) {
                        try {
                            if (XposedHelpers.getObjectField(p.thisObject, "mOwner") == large) {
                                int available = (Integer) p.args[0];
                                int minimum = (int) Math.ceil(48f * large.getResources().getDisplayMetrics().density);
                                if (available >= minimum) p.setResult(available);
                                return;
                            }
                        } catch (Throwable e) { error = "large cell width: " + e.getClass().getSimpleName(); }
                    }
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
            hooks.add(XposedBridge.hookMethod(adapt.getDeclaredMethod("updateCellMarginHorizontalQuick", int.class, int.class, int.class), new XC_MethodHook() {
                @Override protected void beforeHookedMethod(MethodHookParam p) {
                    View view = largeMeasuring.get();
                    if (!main() || view == null) return;
                    try {
                        if (XposedHelpers.getObjectField(p.thisObject, "mOwner") != view) return;
                        int nativeWidth = ((Number) XposedHelpers.callStaticMethod(dimensionFacade, "getQSTileViewWideWidth")).intValue();
                        if (nativeWidth > 0) { p.args[1] = nativeWidth; p.args[2] = 2; }
                    } catch (Throwable e) { error = "header spacing: " + e.getClass().getSimpleName(); }
                }
            }));
            hooks.add(XposedBridge.hookMethod(layout.getDeclaredMethod("onMeasure", int.class, int.class), new XC_MethodHook() {
                @Override protected void beforeHookedMethod(MethodHookParam p) {
                    if (!main() || !(p.thisObject instanceof ViewGroup view) || !owned(view)) return;
                    try {
                        nativeHeight.putIfAbsent(view, number(view, "mCellHeight"));
                        ViewGroup parentPanel = panel(view);
                        if ((customLarge || largeLayout != 0) && parentPanel != null && reconciledLarge.add(parentPanel))
                            view.post(() -> rebuildLarge(parentPanel));
                        if (!applies(view)) {
                            if (changed.remove(view)) XposedHelpers.callMethod(view, "updateResources");
                            return;
                        }
                        float spacingDensity = view.getResources().getDisplayMetrics().density;
                        if (rowSpacing > 0) set(view, "mCellMarginVertical", Math.round((rowSpacing - 1) * spacingDensity));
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
                        // This is a scrolling control center: the header scrolls away,
                        // so use the scroll viewport rather than subtracting its height.
                        int viewport = scroller != null ? scroller.getHeight() : 0;
                        if (viewport <= 0 && host != null) viewport = host.getHeight();
                        if (viewport <= 0) viewport = view.getResources().getDisplayMetrics().heightPixels;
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
    static void configure(int col, int landCol, int spacing) {
        if (!main() || !ready) return;
        active = false;
        for (Map.Entry<View, TileScale> entry : new ArrayList<>(tileScales.entrySet())) restoreScale(entry.getKey(), entry.getValue());
        pendingViewport.clear();
        for (ViewGroup view : new ArrayList<>(nativeHeight.keySet())) if (view != null) {
            try { XposedHelpers.callMethod(view, "updateResources"); changed.remove(view); view.requestLayout(); }
            catch (Throwable e) { error = "restore: " + e.getClass().getSimpleName(); }
        }
        columns = col; landscapeColumns = landCol; rowSpacing = Math.max(0, Math.min(41, spacing));
        active = col != 0 || landCol != 0 || rowSpacing != 0;
        for (ViewGroup view : new ArrayList<>(nativeHeight.keySet())) if (view != null && owned(view)) view.requestLayout();
        if (!active) last = "stock";
    }
    static void setTileScale(int portrait, int landscape) {
        if (!main()) return;
        portraitScale = Math.max(60, Math.min(100, portrait)); landscapeScale = Math.max(60, Math.min(100, landscape));
        for (View tile : new ArrayList<>(observedTiles)) if (tile != null) { updateScale(tile); tile.requestLayout(); }
    }
    static void setLargeLayout(int mode) {
        if (!main() || !ready || mode < 0 || mode > 4 || largeLayout == mode) return;
        largeLayout = mode;
        reconciledLarge.clear();
        for (ViewGroup view : new ArrayList<>(nativeHeight.keySet())) if (view != null) {
            ViewGroup host = panel(view);
            if (host != null && reconciledLarge.add(host)) rebuildLarge(host);
        }
    }
    static void setCustomLarge(boolean enabled, int cols, int rowCount, int size) {
        if (!main() || !ready || !NubiaSplitLargeGridPolicy.valid(cols, rowCount, size)) return;
        if (customLarge == enabled && customLargeColumns == cols && customLargeRows == rowCount && customLargeSize == size) return;
        customLarge = enabled; customLargeColumns = cols; customLargeRows = rowCount; customLargeSize = size;
        reconciledLarge.clear();
        for (ViewGroup view : new ArrayList<>(nativeHeight.keySet())) if (view != null) {
            ViewGroup host = panel(view);
            if (host != null && reconciledLarge.add(host)) rebuildLarge(host);
        }
    }
    static String status() { return "RedMagic split QS grid: ready=" + ready + "; " + (active ? "enabled" : "stock") + "; hosts=" + nativeHeight.size() + "; scaled faces=" + tileScales.size() + "; large layout=" + largeLayout + "; custom=" + customLarge + "; large grid=" + largeColumns() + "x" + largeRows() + " @ " + largeScale() + "%" + "; large rebuilds=" + largeRebuilds + "; animation maps=" + animationMaps + "; header=" + headerSample + "; large views=" + largeSample + "; row spacing=" + (rowSpacing == 0 ? "stock" : (rowSpacing - 1) + "dp") + "; " + last + "; error=" + error + "."; }
}
