package com.drdisagree.iconify.xposed.modules.volume;

import android.content.res.ColorStateList;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.TextView;
import android.graphics.Color;
import android.graphics.Canvas;
import android.graphics.drawable.GradientDrawable;
import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.Map;
import java.util.WeakHashMap;
import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;

/** Percent labels attached only to verified RedMagic volume-dialog rows. */
public final class NubiaVolumePercentage {
    private static final Handler main = new Handler(Looper.getMainLooper());
    private static final Map<Object, WeakReference<TextView>> labels = new WeakHashMap<>();
    private static final Map<Object, Boolean> rows = new WeakHashMap<>();
    private static boolean enabled, installed;
    private static int updates, draws;
    private static String status = "not installed";
    private NubiaVolumePercentage() {}
    public static int percent(int level, int max) {
        return NubiaVolumeMath.percent(level, max);
    }
    public static boolean install(ClassLoader loader) {
        if (installed) return true;
        ArrayList<XC_MethodHook.Unhook> hooks = new ArrayList<>();
        try {
            Class<?> dialog = XposedHelpers.findClass("com.zte.feature.volume.MfvVolumeDialogImpl", loader);
            Class<?> row = XposedHelpers.findClass("com.android.systemui.volume.VolumeDialogImpl$VolumeRow", loader);
            XC_MethodHook bind = new XC_MethodHook() {
                @Override protected void afterHookedMethod(MethodHookParam p) {
                    if (p.hasThrowable() || Looper.myLooper() != Looper.getMainLooper()) return;
                    try { updateRow(p.args[0]); } catch (Throwable e) { status = "row: " + e.getClass().getSimpleName(); }
                }
            };
            hooks.add(XposedBridge.hookMethod(dialog.getDeclaredMethod("initRow", row, int.class, int.class, int.class, boolean.class, boolean.class), bind));
            hooks.add(XposedBridge.hookMethod(dialog.getDeclaredMethod("updateVolumeRowH", row), bind));
            installed = true; status = "installed; waiting for volume row"; return true;
        } catch (Throwable e) {
            for (XC_MethodHook.Unhook hook : hooks) try { hook.unhook(); } catch (Throwable ignored) { }
            status = "unavailable: " + e.getClass().getSimpleName(); return false;
        }
    }
    public static void update(boolean value) {
        enabled = value;
        main.post(() -> {
            for (Object row : new ArrayList<>(rows.keySet())) {
                try { updateRow(row); } catch (Throwable e) { status = "refresh: " + e.getClass().getSimpleName(); }
            }
        });
    }
    private static void updateRow(Object row) {
        if (row == null) return;
        rows.put(row, true);
        TextView label = labels.containsKey(row) ? labels.get(row).get() : null;
        if (!enabled) { if (label != null) label.setVisibility(View.GONE); return; }
        Object state = XposedHelpers.getObjectField(row, "ss");
        if (state == null) { if (label != null) label.setVisibility(View.GONE); return; }
        Object root = XposedHelpers.getObjectField(row, "view");
        if (!(root instanceof FrameLayout frame)) { status = "waiting: unsupported row"; return; }
        if (label == null) {
            label = new TextView(frame.getContext()) {
                @Override protected void onDraw(Canvas canvas) {
                    super.onDraw(canvas);
                    draws++;
                }
            };
            label.setTag("iconify_nubia_volume_percent");
            label.setGravity(Gravity.CENTER); label.setTextSize(12);
            label.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            // SystemUI's theme is not necessarily the volume dialog theme. Give
            // the label its own contrasting surface in light and dark panels.
            label.setTextColor(Color.WHITE);
            float density = frame.getResources().getDisplayMetrics().density;
            int horizontal = Math.round(4 * density), vertical = Math.round(1 * density);
            label.setPadding(horizontal, vertical, horizontal, vertical);
            GradientDrawable background = new GradientDrawable();
            background.setColor(0xcc202124);
            background.setCornerRadius(8 * density);
            label.setBackground(background);
            label.setElevation(8 * density);
            FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP | Gravity.CENTER_HORIZONTAL);
            frame.addView(label, lp); labels.put(row, new WeakReference<>(label));
        }
        int level = XposedHelpers.getIntField(state, "level"), max = XposedHelpers.getIntField(state, "levelMax");
        if (max <= 0) { label.setVisibility(View.GONE); status = "waiting for stream range"; return; }
        label.setText(percent(level, max) + "%"); label.setVisibility(View.VISIBLE);
        label.bringToFront();
        updates++; status = "active; rows=" + labels.size() + "; updates=" + updates;
    }
    public static String status() { return "RedMagic volume percentage: " + status + "; draws=" + draws + "; enabled=" + enabled + "."; }
}
