package com.drdisagree.reconify.xposed.modules.quicksettings;

import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.widget.ImageView;
import android.widget.TextView;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Set;
import java.util.WeakHashMap;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;

/** RedMagic's view-based QS renderer. Values are indexed by native tile state. */
public final class NubiaQsTheme {
    private static final String WIDE = "com.zte.qs.tileimpl.QSTileViewWide";
    private static final String CIRCLE = "com.zte.qs.tileimpl.QSTileViewCircle";
    private static final String CONTROL_PANEL = "com.zte.controlcenter.view.ControlCenterPanelView";
    private static final String CONTROL_TILES = "com.zte.controlcenter.view.ControlCenterTileLayout";
    private static final String CONTROL_TOP = "com.zte.controlcenter.view.ControlCenterTopPanel";
    private static final String EXTRA = "reconify.nubia.qs.theme.layer";
    private static final Set<View> tiles = Collections.newSetFromMap(new WeakHashMap<>());
    private static final java.util.Map<View, Integer> observed = new WeakHashMap<>();
    private static final java.util.Map<View, String> observedPanels = new WeakHashMap<>();
    private static int generation;
    private static final Handler main = new Handler(Looper.getMainLooper());
    private static volatile boolean ready;
    private static volatile boolean enabled;
    private static volatile int[][] colors = new int[3][5];
    private static volatile String message = "not installed";
    private static int backgrounds, contents, refreshes;
    private static final ArrayList<XC_MethodHook.Unhook> hooks = new ArrayList<>();

    private NubiaQsTheme() {}

    public static boolean available(ClassLoader loader) {
        return XposedHelpers.findClassIfExists("com.zte.qs.tileimpl.QSTileViewBase", loader) != null;
    }

    public static void install(ClassLoader loader) {
        if (ready || !hooks.isEmpty()) return;
        try {
            Class<?> base = XposedHelpers.findClass("com.zte.qs.tileimpl.QSTileViewBase", loader);
            Class<?> wide = XposedHelpers.findClass(WIDE, loader);
            XposedHelpers.findClass(CIRCLE, loader);
            int methods = 0;
            for (Class<?> type : new Class<?>[]{base, wide}) {
                for (Method method : type.getDeclaredMethods()) {
                    String name = method.getName();
                    int part = switch (name) {
                        case "getBackgroundColorForState" -> 2;
                        case "getBackgroundStartColorForState", "getBackgroundEndColorForState" -> 0;
                        case "getLabelColorForState" -> 3;
                        case "getSecondaryLabelColorForState" -> 4;
                        default -> -1;
                    };
                    if (part < 0 || method.getReturnType() != int.class || method.getParameterCount() == 0
                            || method.getParameterTypes()[0] != int.class) continue;
                    hooks.add(XposedBridge.hookMethod(method, new XC_MethodHook() {
                        @Override protected void afterHookedMethod(MethodHookParam p) {
                            if (Looper.myLooper() != Looper.getMainLooper() || p.hasThrowable()
                                    || !(p.thisObject instanceof View tile) || !inQs(tile)) return;
                            tiles.add(tile);
                            int state = (Integer) p.args[0];
                            if (p.args.length > 1 && Boolean.TRUE.equals(p.args[1])) state = 0;
                            NubiaQsTileStyles.onTileState(tile, state);
                            if (enabled && ready && state >= 0 && state <= 2) {
                                p.setResult(colors[state][part]);
                                backgrounds++;
                            }
                        }
                    }));
                    methods++;
                }
            }
            if (methods < 3) throw new IllegalStateException("missing tile color methods");
            XC_MethodHook drawing = new XC_MethodHook(1000) {
                @Override protected void beforeHookedMethod(MethodHookParam p) {
                    if (!enabled || !ready || Looper.myLooper() != Looper.getMainLooper()
                            || !(p.thisObject instanceof View child) || !child.isAttachedToWindow()) return;
                    try {
                        View tile = owner(child);
                        if (tile == null || !inQs(tile)) return;
                        tiles.add(tile);
                        if (!Integer.valueOf(generation).equals(observed.put(tile, generation))) {
                            // Native colors may have been calculated before attachment.
                            main.post(NubiaQsTheme::refresh);
                        }
                        int part = -1;
                        if (child instanceof TextView) {
                            if (XposedHelpers.callMethod(tile, "getLabel") == child) part = 3;
                            else if (XposedHelpers.callMethod(tile, "getSecondaryLabel") == child) part = 4;
                        } else if (child instanceof ImageView) {
                            Object icon = XposedHelpers.callMethod(tile, "getIcon");
                            if (icon != null && XposedHelpers.callMethod(icon, "getIconView") == child) part = 1;
                        }
                        if (part < 0) return;
                        int state = ((Number) XposedHelpers.callMethod(tile, "getLastState")).intValue();
                        if (state < 0 || state > 2) return;
                        int color = colors[state][part];
                        Paint paint = new Paint();
                        if (child instanceof ImageView image && image.getImageTintList() != null) {
                            int nativeColor = image.getImageTintList().getColorForState(image.getDrawableState(), image.getImageTintList().getDefaultColor());
                            int alpha = Color.alpha(nativeColor);
                            if (alpha > 0 && alpha < 255) {
                                paint.setColorFilter(new ColorMatrixColorFilter(new float[]{
                                        0, 0, 0, 0, Color.red(color), 0, 0, 0, 0, Color.green(color),
                                        0, 0, 0, 0, Color.blue(color), 0, 0, 0, Color.alpha(color) / (float) alpha, 0}));
                            } else paint.setColorFilter(new PorterDuffColorFilter(color, PorterDuff.Mode.SRC_IN));
                        } else paint.setColorFilter(new PorterDuffColorFilter(color, PorterDuff.Mode.SRC_IN));
                        Canvas canvas = (Canvas) p.args[0];
                        p.setObjectExtra(EXTRA, canvas.saveLayer(0, 0, child.getWidth(), child.getHeight(), paint));
                        contents++;
                    } catch (Throwable error) { message = "content error: " + error.getClass().getSimpleName(); }
                }
                @Override protected void afterHookedMethod(MethodHookParam p) {
                    Object count = p.getObjectExtra(EXTRA);
                    if (count instanceof Integer) ((Canvas) p.args[0]).restoreToCount((Integer) count);
                }
            };
            hooks.add(XposedHelpers.findAndHookMethod(ImageView.class, "onDraw", Canvas.class, drawing));
            hooks.add(XposedHelpers.findAndHookMethod(TextView.class, "onDraw", Canvas.class, drawing));
            ready = true;
            message = "installed";
        } catch (Throwable error) {
            for (XC_MethodHook.Unhook hook : hooks) try { hook.unhook(); } catch (Throwable ignored) { }
            hooks.clear();
            ready = false;
            message = "unavailable: " + error.getClass().getSimpleName();
        }
    }

    public static void update(boolean on, String[] values) {
        int[][] next = new int[3][5];
        for (int state = 0; state < 3; state++) for (int part = 0; part < 5; part++) {
            try { next[state][part] = Color.parseColor(values[state * 5 + part]); }
            catch (Throwable ignored) { next[state][part] = Color.WHITE; }
        }
        colors = next;
        enabled = on;
        main.post(() -> { generation++; refresh(); });
    }

    private static void refresh() {
        for (View tile : new ArrayList<>(tiles)) {
            if (tile == null || !tile.isAttachedToWindow() || !inQs(tile)) continue;
            try {
                XposedHelpers.callMethod(tile, "updateColors");
                for (String name : new String[]{"getLabel", "getSecondaryLabel"}) {
                    Object child = XposedHelpers.callMethod(tile, name);
                    if (child instanceof View) ((View) child).invalidate();
                }
                Object icon = XposedHelpers.callMethod(tile, "getIcon");
                if (icon != null) {
                    Object child = XposedHelpers.callMethod(icon, "getIconView");
                    if (child instanceof View) ((View) child).invalidate();
                }
                tile.invalidate();
                refreshes++;
            } catch (Throwable error) { message = "refresh error: " + error.getClass().getSimpleName(); }
        }
    }

    private static View owner(View child) {
        View view = child;
        for (int i = 0; i < 20 && view.getParent() instanceof View; i++) {
            view = (View) view.getParent();
            String name = view.getClass().getName();
            if (name.equals(WIDE) || name.equals(CIRCLE)) return view;
        }
        return null;
    }

    static boolean inQs(View tile) {
        String name = tile.getClass().getName();
        if (!name.equals(WIDE) && !name.equals(CIRCLE)) return false;
        if (!tile.isAttachedToWindow()) return false;
        View view = tile;
        boolean controlTiles = false;
        for (int i = 0; i < 30 && view.getParent() instanceof View; i++) {
            view = (View) view.getParent();
            name = view.getClass().getName();
            if (name.equals("com.zte.mifavor.qs.MfvQSPanel") || name.equals("com.zte.mifavor.qs.MfvQuickQSPanel")) {
                observedPanels.put(tile, "combined");
                return true;
            }
            if (name.equals(CONTROL_TILES) || name.equals(CONTROL_TOP)) controlTiles = true;
            if (name.equals(CONTROL_PANEL) && controlTiles) {
                observedPanels.put(tile, "split");
                return true;
            }
        }
        observedPanels.remove(tile);
        return false;
    }

    public static String status() {
        return "RedMagic QS themes: " + message + "; " + (enabled ? "enabled" : "stock")
                + "; background callbacks=" + backgrounds + "; content draws=" + contents
                + "; refreshed tiles=" + refreshes
                + "; attached tiles combined=" + observedPanels.entrySet().stream().filter(e -> e.getKey().isAttachedToWindow() && e.getValue().equals("combined")).count()
                + ", split=" + observedPanels.entrySet().stream().filter(e -> e.getKey().isAttachedToWindow() && e.getValue().equals("split")).count() + ".";
    }
}
