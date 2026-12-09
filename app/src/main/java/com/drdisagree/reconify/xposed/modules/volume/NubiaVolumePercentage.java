package com.drdisagree.reconify.xposed.modules.volume;

import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.widget.SeekBar;
import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.Map;
import java.util.WeakHashMap;
import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;

/** Draw the percentage on RedMagic's own visible volume slider. */
public final class NubiaVolumePercentage {
    private static final Handler main = new Handler(Looper.getMainLooper());
    private static final Map<Object, Boolean> rows = new WeakHashMap<>();
    private static final Map<View, WeakReference<Object>> sliders = new WeakHashMap<>();
    private static final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private static boolean enabled, installed;
    private static int updates, draws;
    private static String status = "not installed";
    private NubiaVolumePercentage() { }
    public static int percent(int level, int max) { return NubiaVolumeMath.percent(level, max); }
    public static boolean install(ClassLoader loader) {
        if (installed) return true;
        ArrayList<XC_MethodHook.Unhook> hooks = new ArrayList<>();
        try {
            Class<?> dialog = XposedHelpers.findClass("com.zte.feature.volume.MfvVolumeDialogImpl", loader);
            Class<?> row = XposedHelpers.findClass("com.android.systemui.volume.VolumeDialogImpl$VolumeRow", loader);
            Class<?> sliderClass = XposedHelpers.findClass("com.zte.mifavor.widget.ColorSeekBarZTE", loader);
            XC_MethodHook bind = new XC_MethodHook() {
                @Override protected void afterHookedMethod(MethodHookParam p) {
                    if (p.hasThrowable() || Looper.myLooper() != Looper.getMainLooper()) return;
                    try { updateRow(p.args[0]); } catch (Throwable e) { status = "row: " + e.getClass().getSimpleName(); }
                }
            };
            hooks.add(XposedBridge.hookMethod(dialog.getDeclaredMethod("initRow", row, int.class, int.class, int.class, boolean.class, boolean.class), bind));
            hooks.add(XposedBridge.hookMethod(dialog.getDeclaredMethod("updateVolumeRowH", row), bind));
            hooks.add(XposedBridge.hookMethod(sliderClass.getDeclaredMethod("onDraw", Canvas.class), new XC_MethodHook() {
                @Override protected void afterHookedMethod(MethodHookParam p) {
                    if (!enabled || p.hasThrowable() || Looper.myLooper() != Looper.getMainLooper() || !(p.thisObject instanceof SeekBar slider)) return;
                    WeakReference<Object> ref = sliders.get(slider);
                    if (ref == null || ref.get() == null || !slider.isAttachedToWindow()) return;
                    try { drawPercent(slider, (Canvas)p.args[0]); }
                    catch (Throwable e) { status = "draw: " + e.getClass().getSimpleName(); }
                }
            }));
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
        Object view = XposedHelpers.getObjectField(row, "slider");
        if (!(view instanceof SeekBar slider)) { status = "waiting: unsupported slider"; return; }
        sliders.put(slider, new WeakReference<>(row));
        slider.invalidate();
        updates++; status = "active; rows=" + rows.size() + "; sliders=" + sliders.size() + "; updates=" + updates;
    }
    private static void drawPercent(SeekBar slider, Canvas canvas) {
        int max = slider.getMax();
        if (max <= 0 || slider.getWidth() <= 0 || slider.getHeight() <= 0) return;
        String text = percent(slider.getProgress(), max) + "%";
        float density = slider.getResources().getDisplayMetrics().density;
        float width = slider.getWidth(), height = slider.getHeight();
        float rotation = slider.getRotation();
        boolean sideways = Math.abs(Math.round(rotation / 90f)) % 2 == 1;
        float available = sideways ? height : width;
        paint.reset(); paint.setAntiAlias(true); paint.setTextAlign(Paint.Align.CENTER);
        paint.setTextSize(Math.min(12f * density, Math.max(1f, available * .37f)));
        float measured = paint.measureText(text);
        if (measured > available - 2f && measured > 0) paint.setTextSize(paint.getTextSize() * Math.max(1f, available - 2f) / measured);
        float cx = width / 2f, cy = height / 2f;
        int saved = canvas.save();
        try {
            if (sideways) canvas.rotate(-rotation, cx, cy);
            Paint.FontMetrics metrics = paint.getFontMetrics();
            float halfWidth = Math.min(available / 2f, paint.measureText(text) / 2f + density * 2f);
            float halfHeight = (metrics.descent - metrics.ascent) / 2f + density;
            paint.setColor(0xcc202124);
            canvas.drawRoundRect(cx - halfWidth, cy - halfHeight, cx + halfWidth, cy + halfHeight, density * 3f, density * 3f, paint);
            paint.setColor(Color.WHITE);
            canvas.drawText(text, cx, cy - (metrics.ascent + metrics.descent) / 2f, paint);
            draws++;
        } finally { canvas.restoreToCount(saved); }
    }
    public static String status() { return "RedMagic volume percentage: " + status + "; draws=" + draws + "; enabled=" + enabled + "."; }
}
