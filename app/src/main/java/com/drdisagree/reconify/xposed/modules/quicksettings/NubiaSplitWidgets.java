package com.drdisagree.reconify.xposed.modules.quicksettings;

import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.graphics.RectF;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.widget.ImageView;
import android.widget.SeekBar;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Set;
import java.util.WeakHashMap;
import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;

/** Appearance controls limited to the separate RedMagic control-center widgets. */
public final class NubiaSplitWidgets {
    private static final String MEDIA = "com.zte.controlcenter.view.ControlCenterMediaPlayerView";
    private static final String VOLUME = "com.zte.controlcenter.view.CCVolumeSliderView";
    private static final String TOP = "com.zte.controlcenter.view.ControlCenterTopPanel";
    private static final String PANEL = "com.zte.controlcenter.view.ControlCenterPanelView";
    private static final String SAVE = "reconify.split-widget.content";
    private static final Handler main = new Handler(Looper.getMainLooper());
    private static final Set<View> observed = Collections.newSetFromMap(new WeakHashMap<>());
    private record Config(int style, int base, int content, int first, int second, int intensity) {}
    private static Config media = new Config(0, Color.DKGRAY, Color.WHITE, Color.BLUE, Color.MAGENTA, 65);
    private static Config volume = new Config(0, Color.GRAY, Color.WHITE, Color.BLUE, Color.MAGENTA, 65);
    private static boolean ready;
    private static int mediaDraws, volumeDraws, contentDraws, halos;
    private static String error = "none";
    private NubiaSplitWidgets() {}
    private static boolean main() { return Looper.myLooper() == Looper.getMainLooper(); }
    private static View ancestor(View child, String name) {
        for (View v = child; v != null; ) {
            if (v.getClass().getName().equals(name)) return v;
            ViewParent p = v.getParent(); v = p instanceof View ? (View) p : null;
        }
        return null;
    }
    private static boolean scoped(View view) {
        return view.isAttachedToWindow() && ancestor(view, PANEL) != null &&
            (view.getClass().getName().equals(PANEL) || ancestor(view, TOP) != null);
    }
    private static void observe(View view) {
        if (observed.add(view)) {
            View panel = ancestor(view, PANEL); if (panel != null) panel.postInvalidateOnAnimation();
        }
    }
    private static void invalidateTree(View view, int depth) {
        if (view == null || depth > 20) return;
        view.invalidate();
        if (view instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) invalidateTree(group.getChildAt(i), depth + 1);
        }
    }
    private static String id(View v) {
        try { return v.getId() == View.NO_ID ? "" : v.getResources().getResourceEntryName(v.getId()); }
        catch (Throwable ignored) { return ""; }
    }
    private static int parse(String value, int fallback) { try { return Color.parseColor(value); } catch (Throwable e) { return fallback; } }
    private static Config config(int style, String base, String content, String first, String second, int intensity) {
        return new Config(Math.max(0, Math.min(4, style)), parse(base, Color.GRAY), parse(content, Color.WHITE),
            parse(first, Color.BLUE), parse(second, Color.MAGENTA), Math.max(0, Math.min(100, intensity)));
    }
    private static float cornerRadius(View view) {
        float max = Math.min(view.getWidth(), view.getHeight()) / 2f;
        if (view.getBackground() instanceof GradientDrawable background && background.getShape() == GradientDrawable.RECTANGLE) {
            float radius = background.getCornerRadius();
            if (radius > 0) return Math.min(radius, max);
        }
        return Math.min(22f * view.getResources().getDisplayMetrics().density, max);
    }
    private static void drawOutline(Canvas canvas, RectF bounds, float radius, Config config, float density) {
        if (config.style() < 2) return;
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG); paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(Math.max(1f, 2f * density)); paint.setColor(config.first());
        if (config.style() == 4) paint.setShader(new android.graphics.LinearGradient(bounds.left, bounds.top, bounds.right, bounds.top,
            config.first(), config.second(), android.graphics.Shader.TileMode.CLAMP));
        float inset = paint.getStrokeWidth() / 2f;
        RectF line = new RectF(bounds); line.inset(inset, inset);
        canvas.drawRoundRect(line, Math.max(0, radius - inset), Math.max(0, radius - inset), paint);
    }
    private static void mediaBackground(View view, Canvas canvas) {
        if (media.style() == 0 || view.getWidth() <= 0 || view.getHeight() <= 0) return;
        float density = view.getResources().getDisplayMetrics().density;
        float radius = cornerRadius(view);
        RectF bounds = new RectF(0, 0, view.getWidth(), view.getHeight());
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG); paint.setColor(media.base());
        canvas.drawRoundRect(bounds, radius, radius, paint); drawOutline(canvas, bounds, radius, media, density);
        mediaDraws++;
    }
    private static void volumeTrack(SeekBar slider, Canvas canvas) {
        if (volume.style() == 0 || slider.getWidth() <= 0 || slider.getHeight() <= 0) return;
        float density = slider.getResources().getDisplayMetrics().density;
        float radius = cornerRadius(slider);
        RectF bounds = new RectF(0, 0, slider.getWidth(), slider.getHeight());
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG); paint.setColor(volume.base()); canvas.drawRoundRect(bounds, radius, radius, paint);
        int range = slider.getMax() - slider.getMin();
        float progress = range > 0 ? Math.max(0f, Math.min(1f, (slider.getProgress() - slider.getMin()) / (float) range)) : 0f;
        int save = canvas.save();
        try {
            // The vendor rotates this SeekBar on some firmwares. Resolve its local
            // axes in screen coordinates so the fill always starts at the bottom.
            android.graphics.Matrix matrix = new android.graphics.Matrix();
            slider.transformMatrixToGlobal(matrix);
            float[] axes = {1f, 0f, 0f, 1f};
            matrix.mapVectors(axes);
            switch (NubiaSplitVolumeDirection.bottomEdge(axes[1], axes[3])) {
                case 0 -> canvas.clipRect(0f, 0f, bounds.right * progress, bounds.bottom);
                case 1 -> canvas.clipRect(bounds.right * (1f - progress), 0f, bounds.right, bounds.bottom);
                case 2 -> canvas.clipRect(0f, 0f, bounds.right, bounds.bottom * progress);
                default -> canvas.clipRect(0f, bounds.bottom * (1f - progress), bounds.right, bounds.bottom);
            }
            paint.setColor(volume.first()); canvas.drawRoundRect(bounds, radius, radius, paint);
        } finally { canvas.restoreToCount(save); }
        drawOutline(canvas, bounds, radius, volume, density); volumeDraws++;
    }
    private static void drawHalos(ViewGroup host, Canvas canvas) {
        for (View view : new ArrayList<>(observed)) {
            if (view == null || !view.isShown() || ancestor(view, PANEL) != host || !scoped(view)) continue;
            Config c = view.getClass().getName().equals(MEDIA) ? media : view.getClass().getName().equals(VOLUME) ? volume : null;
            if (c == null || c.style() < 3 || view.getWidth() <= 0 || view.getHeight() <= 0) continue;
            GradientDrawable shape = new GradientDrawable(); shape.setShape(GradientDrawable.RECTANGLE);
            shape.setCornerRadius(cornerRadius(view));
            shape.setBounds(0, 0, view.getWidth(), view.getHeight());
            android.graphics.Matrix matrix = new android.graphics.Matrix(); view.transformMatrixToGlobal(matrix); host.transformMatrixToLocal(matrix);
            int saved = canvas.save();
            try { canvas.concat(matrix); if (NubiaQsNeonRenderer.drawOuter(canvas, shape, view.getResources().getDisplayMetrics().density,
                c.first(), c.style() == 4 ? c.second() : c.first(), c.intensity(), view.getAlpha(), 5f)) halos++; }
            finally { canvas.restoreToCount(saved); }
        }
    }
    public static void install(ClassLoader loader) {
        if (ready) return;
        ArrayList<XC_MethodHook.Unhook> hooks = new ArrayList<>();
        try {
            Class.forName(MEDIA, false, loader); Class.forName(VOLUME, false, loader); Class.forName(TOP, false, loader);
            hooks.add(XposedBridge.hookMethod(ViewGroup.class.getDeclaredMethod("dispatchDraw", Canvas.class), new XC_MethodHook() {
                @Override protected void beforeHookedMethod(MethodHookParam p) {
                    if (!main() || !(p.thisObject instanceof ViewGroup view)) return;
                    try {
                        String name = view.getClass().getName();
                        if ((!name.equals(MEDIA) && !name.equals(PANEL)) || !scoped(view)) return;
                        Canvas canvas = (Canvas) p.args[0];
                        if (name.equals(MEDIA)) { observe(view); mediaBackground(view, canvas); }
                        else if (name.equals(PANEL) && (media.style() >= 3 || volume.style() >= 3)) drawHalos(view, canvas);
                    } catch (Throwable e) { error = "media: " + e.getClass().getSimpleName(); }
                }
            }));
            hooks.add(XposedBridge.hookMethod(View.class.getDeclaredMethod("draw", Canvas.class), new XC_MethodHook() {
                @Override protected void afterHookedMethod(MethodHookParam p) {
                    if (!main() || p.hasThrowable() || !(p.thisObject instanceof SeekBar slider) || !slider.getClass().getName().equals(VOLUME) || !scoped(slider)) return;
                    try { observe(slider); volumeTrack(slider, (Canvas) p.args[0]); }
                    catch (Throwable e) { error = "volume: " + e.getClass().getSimpleName(); }
                }
            }));
            XC_MethodHook tint = new XC_MethodHook() {
                @Override protected void beforeHookedMethod(MethodHookParam p) {
                    if (!main() || (media.style() == 0 && volume.style() == 0) || !(p.thisObject instanceof View view) || !scoped(view)) return;
                    try {
                        int color;
                        View mediaOwner = ancestor(view, MEDIA);
                        if (mediaOwner != null && media.style() != 0 && (view instanceof TextView || id(view).equals("prev_button") || id(view).equals("play_pause_button") || id(view).equals("next_button"))) color = media.content();
                        else if (volume.style() != 0 && id(view).equals("volume_icon")) color = volume.content();
                        else return;
                        Canvas canvas = (Canvas) p.args[0]; Paint paint = new Paint();
                        paint.setColorFilter(new PorterDuffColorFilter(color, PorterDuff.Mode.SRC_IN));
                        p.setObjectExtra(SAVE, canvas.saveLayer(0, 0, view.getWidth(), view.getHeight(), paint)); contentDraws++;
                    } catch (Throwable e) { error = "content: " + e.getClass().getSimpleName(); }
                }
                @Override protected void afterHookedMethod(MethodHookParam p) {
                    Object save = p.getObjectExtra(SAVE); if (save instanceof Integer count) ((Canvas) p.args[0]).restoreToCount(count);
                }
            };
            hooks.add(XposedBridge.hookMethod(TextView.class.getDeclaredMethod("onDraw", Canvas.class), tint));
            hooks.add(XposedBridge.hookMethod(ImageView.class.getDeclaredMethod("onDraw", Canvas.class), tint));
            ready = true;
        } catch (Throwable e) {
            for (XC_MethodHook.Unhook hook : hooks) try { hook.unhook(); } catch (Throwable ignored) {}
            error = "install: " + e.getClass().getSimpleName();
        }
    }
    public static void update(int mediaStyle, String mediaBackground, String mediaContent, String mediaFirst, String mediaSecond, int mediaIntensity,
            int volumeStyle, String track, String fill, String icon, String volumeSecond, int volumeIntensity) {
        Config nextMedia = config(mediaStyle, mediaBackground, mediaContent, mediaFirst, mediaSecond, mediaIntensity);
        Config nextVolume = config(volumeStyle, track, icon, fill, volumeSecond, volumeIntensity);
        main.post(() -> {
            if (media.equals(nextMedia) && volume.equals(nextVolume)) return;
            media = nextMedia; volume = nextVolume;
            for (View v : new ArrayList<>(observed)) if (v != null) {
                View panel = ancestor(v, PANEL); if (panel != null) invalidateTree(panel, 0); else v.invalidate();
            }
        });
    }
    public static String status() { return "Split QS widgets: ready=" + ready + "; media=" + media.style() + "/" + mediaDraws
        + "; volume=" + volume.style() + "/" + volumeDraws + "; content=" + contentDraws + "; halos=" + halos + "; error=" + error + "."; }
}
