package com.drdisagree.reconify.xposed.modules.quicksettings;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Matrix;
import android.graphics.Rect;
import android.graphics.Outline;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;
import android.os.Looper;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.view.ViewTreeObserver;
import com.drdisagree.reconify.BuildConfig;
import java.util.ArrayList;
import java.util.Map;
import java.util.WeakHashMap;
import java.lang.ref.WeakReference;
import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;

/** Renders Reconify's card artwork in the verified native notification background pass. */
public final class NubiaNotificationStyle {
    private static final String BACKGROUND = "com.android.systemui.statusbar.notification.row.NotificationBackgroundView";
    private static final String ROW = "com.android.systemui.statusbar.notification.row.ExpandableNotificationRow";
    private static final Map<View, Boolean> observed = new WeakHashMap<>();
    private static final Map<View, Drawable> artwork = new WeakHashMap<>();
    private static final Map<ViewGroup, HaloWatch> haloWatches = new WeakHashMap<>();
    private static Context app;
    private static boolean ready;
    private static int style, draws, shadowOutlines, lastMode = -1, resourceId, haloDraws;
    private static boolean shadowReady, cornerReady;
    private static String neonConfig = "";
    private static String error = "none";
    private NubiaNotificationStyle() { }
    public static void install(Context context, ClassLoader loader) {
        try {
            app = context.createPackageContext(BuildConfig.APPLICATION_ID, Context.CONTEXT_IGNORE_SECURITY);
            Class<?> bg = XposedHelpers.findClass(BACKGROUND, loader);
            Class<?> base = XposedHelpers.findClass("com.android.systemui.statusbar.notification.row.ActivatableNotificationView", loader);
            Class<?> row = XposedHelpers.findClass(ROW, loader);
            if (!base.isAssignableFrom(row) || base.getDeclaredField("mBackgroundNormal").getType() != bg || bg.getDeclaredField("mBackground").getType() != Drawable.class) throw new IllegalStateException("unsupported notification hierarchy");
            XposedBridge.hookMethod(bg.getDeclaredMethod("draw", Canvas.class, Drawable.class), new XC_MethodHook() {
                @Override protected void beforeHookedMethod(MethodHookParam p) {
                    if (Looper.myLooper() != Looper.getMainLooper() || !(p.thisObject instanceof View view)) return;
                    try {
                        if (!eligible(view) || p.args[1] == null || XposedHelpers.getObjectField(view, "mBackground") != p.args[1]) return;
                        observed.put(view, true);
                        if (style >= 21) watchHalo(view);
                        if (style == 0) return;
                        Drawable nativeBg = (Drawable) p.args[1];
                        int mode = view.getResources().getConfiguration().uiMode;
                        if (lastMode != mode) { lastMode = mode; artwork.clear(); }
                        Drawable art = artwork.get(view);
                        if (art == null) {
                            if (style >= 21) art = new NubiaNotificationNeon(view.getResources(), style == 22, neonConfig);
                            else {
                                if (resourceId == 0) resourceId = app.getResources().getIdentifier("nubia_notification_" + style, "drawable", BuildConfig.APPLICATION_ID);
                                if (resourceId == 0) { error = "missing artwork"; return; }
                                art = app.getDrawable(resourceId).mutate();
                            }
                            artwork.put(view, art);
                        }
                        // Keep SystemUI's own bounds, expansion and clipping logic,
                        // but let it draw the selected background in place of the
                        // stock rectangular fill. Other drawables (including blur)
                        // continue through the native method unchanged.
                        art.setState(nativeBg.getState());
                        art.setLevel(nativeBg.getLevel());
                        art.setAlpha(nativeBg.getAlpha());
                        art.setLayoutDirection(nativeBg.getLayoutDirection());
                        p.args[1] = art;
                        draws++;
                    } catch (Throwable e) { error = e.getClass().getSimpleName(); }
                }
            });
            ready = true;
            installHalo();
            installShadow(loader);
            installCorners(loader);
        } catch (Throwable e) { error = e.getClass().getSimpleName(); }
    }
    private static boolean stack(View v) {
        for (Class<?> type = v.getClass(); type != null; type = type.getSuperclass())
            if (type.getName().equals("com.android.systemui.statusbar.notification.stack.NotificationStackScrollLayout")) return true;
        return false;
    }
    private static ViewGroup haloRoot(View v) {
        for (View current = v; current != null; ) {
            if (current instanceof ViewGroup group && stack(group)) return group;
            ViewParent parent = current.getParent();
            current = parent instanceof View ? (View) parent : null;
        }
        return null;
    }
    private static float alphaWithin(View view, ViewGroup root) {
        float alpha = 1f;
        for (View v = view; v != null; ) {
            if (v.getVisibility() != View.VISIBLE) return 0f;
            alpha *= v.getAlpha();
            if (v == root) return alpha;
            ViewParent parent = v.getParent();
            v = parent instanceof View ? (View) parent : null;
        }
        return 0f;
    }
    private static void watchHalo(View view) {
        ViewGroup root = haloRoot(view);
        if (root == null || !root.isAttachedToWindow()) return;
        ViewTreeObserver observer = root.getViewTreeObserver();
        if (!observer.isAlive()) return;
        HaloWatch old = haloWatches.get(root);
        if (old != null && old.observer.get() == observer) return;
        if (old != null) old.remove();
        HaloWatch watch = new HaloWatch(root, observer);
        haloWatches.put(root, watch);
        observer.addOnPreDrawListener(watch);
        root.invalidate();
    }
    private static final class HaloWatch implements ViewTreeObserver.OnPreDrawListener {
        final WeakReference<ViewGroup> root;
        final WeakReference<ViewTreeObserver> observer;
        long last; boolean initialized;
        HaloWatch(ViewGroup root, ViewTreeObserver observer) { this.root = new WeakReference<>(root); this.observer = new WeakReference<>(observer); }
        void remove() { ViewTreeObserver o = observer.get(); if (o != null && o.isAlive()) o.removeOnPreDrawListener(this); }
        @Override public boolean onPreDraw() {
            ViewGroup host = root.get();
            if (host == null || !host.isAttachedToWindow() || style < 21) {
                remove(); if (host != null) haloWatches.remove(host); return true;
            }
            try {
            long signature = 1;
            for (View view : new ArrayList<>(artwork.keySet())) {
                if (view == null || haloRoot(view) != host || !view.isShown()) continue;
                Matrix matrix = new Matrix(); view.transformMatrixToGlobal(matrix); host.transformMatrixToLocal(matrix);
                float[] values = new float[9]; matrix.getValues(values);
                signature = signature * 31 + System.identityHashCode(view);
                signature = signature * 31 + Float.floatToIntBits(alphaWithin(view, host));
                signature = signature * 31 + view.getWidth(); signature = signature * 31 + view.getHeight();
                Drawable art = artwork.get(view);
                if (art instanceof NubiaNotificationNeon neon) signature = signature * 31 + neon.haloBoundsSignature();
                for (float value : values) signature = signature * 31 + Float.floatToIntBits(value);
            }
            if (!initialized || signature != last) { initialized = true; last = signature; host.invalidate(); }
            } catch (Throwable e) { error = "halo tracking: " + e.getClass().getSimpleName(); }
            return true;
        }
    }
    private static void installHalo() {
        try {
            XposedBridge.hookMethod(ViewGroup.class.getDeclaredMethod("dispatchDraw", Canvas.class), new XC_MethodHook() {
                @Override protected void beforeHookedMethod(MethodHookParam p) {
                    if (style < 21 || Looper.myLooper() != Looper.getMainLooper() || !(p.thisObject instanceof ViewGroup host) || !stack(host)) return;
                    Canvas canvas = (Canvas) p.args[0];
                    for (Map.Entry<View, Drawable> entry : new ArrayList<>(artwork.entrySet())) {
                        View view = entry.getKey();
                        if (view == null || !(entry.getValue() instanceof NubiaNotificationNeon neon) || !view.isShown() || haloRoot(view) != host) continue;
                        try {
                            if (!eligible(view) || !view.getGlobalVisibleRect(new Rect())) continue;
                            float alpha = alphaWithin(view, host); if (alpha <= 0f) continue;
                            Matrix matrix = new Matrix(); view.transformMatrixToGlobal(matrix); host.transformMatrixToLocal(matrix);
                            int save = canvas.save();
                            try { canvas.concat(matrix); if (neon.drawOutside(canvas, alpha)) haloDraws++; }
                            finally { canvas.restoreToCount(save); }
                        } catch (Throwable e) { error = "halo: " + e.getClass().getSimpleName(); }
                    }
                }
            });
        } catch (Throwable e) { error = "halo install: " + e.getClass().getSimpleName(); }
    }
    private static void installShadow(ClassLoader loader) {
        try {
            Class<?> provider = XposedHelpers.findClass("com.android.systemui.statusbar.notification.FakeShadowView$1", loader);
            XposedBridge.hookMethod(provider.getDeclaredMethod("getOutline", View.class, Outline.class), new XC_MethodHook() {
                @Override protected void afterHookedMethod(MethodHookParam p) {
                    if (style == 0 || p.hasThrowable() || Looper.myLooper() != Looper.getMainLooper() || !(p.args[0] instanceof View shadow) || !(p.args[1] instanceof Outline outline)) return;
                    try {
                        Object container = XposedHelpers.getObjectField(p.thisObject, "this$0");
                        if (!(container instanceof View wrapper) || !(wrapper.getParent() instanceof View owner) || !owner.getClass().getName().equals(ROW)
                                || XposedHelpers.getObjectField(wrapper, "mFakeShadow") != shadow) return;
                        int width = wrapper.getWidth(), height = shadow.getHeight();
                        if (width <= 0 || height <= 0) return;
                        float density = wrapper.getResources().getDisplayMetrics().density;
                        float radius = Math.min(NubiaNotificationCorners.radiusDp(style) * density, Math.min(width, height) / 2f);
                        float alpha = outline.getAlpha();
                        if(style==9){
                            float small=Math.min(7f*density,Math.min(width,height)/2f);
                            float[] corners={radius,radius,small,small,radius,radius,small,small};
                            Path path=new Path();path.addRoundRect(new RectF(0,0,width,height),corners,Path.Direction.CW);outline.setPath(path);
                        } else outline.setRoundRect(0, 0, width, height, radius);
                        outline.setAlpha(alpha);
                        shadowOutlines++;
                    } catch (Throwable e) { error = "shadow: " + e.getClass().getSimpleName(); }
                }
            });
            shadowReady = true;
        } catch (Throwable ignored) { shadowReady = false; }
    }
    private static void installCorners(ClassLoader loader){
        ArrayList<XC_MethodHook.Unhook> hooks=new ArrayList<>();
        try{
            for(String name:new String[]{"ExpandableOutlineView","ActivatableNotificationView","ExpandableNotificationRow"}){
                Class<?> cls=XposedHelpers.findClass("com.android.systemui.statusbar.notification.row."+name,loader);
                for(String method:new String[]{"getTopCornerRadius","getBottomCornerRadius"})hooks.add(XposedBridge.hookMethod(cls.getDeclaredMethod(method),new XC_MethodHook(){
                    @Override protected void afterHookedMethod(MethodHookParam p){
                        if(style==0||style==20||p.hasThrowable()||Looper.myLooper()!=Looper.getMainLooper()||!(p.thisObject instanceof View v)||!v.getClass().getName().equals(ROW)||!(p.getResult() instanceof Number result))return;
                        float original=result.floatValue(),limit=NubiaNotificationCorners.clipRadiusDp(style)*v.getResources().getDisplayMetrics().density;
                        if(Float.isFinite(original)&&Float.isFinite(limit)&&original>limit)p.setResult(limit);
                    }
                }));
            }
            cornerReady=true;
        }catch(Throwable ignored){for(var hook:hooks)try{hook.unhook();}catch(Throwable ignored2){}cornerReady=false;}
    }
    private static View notificationRow(View view) {
        if (!view.isAttachedToWindow()) return null;
        ViewParent parent = view.getParent();
        for (int i = 0; i < 12 && parent instanceof View; i++, parent = parent.getParent()) {
            View owner = (View) parent;
            if (owner.getClass().getName().equals(ROW)) return XposedHelpers.getObjectField(owner, "mBackgroundNormal") == view ? owner : null;
        }
        return null;
    }
    private static boolean eligible(View view) { return notificationRow(view)!=null; }
    public static void update(int selected, String config) {
        if (Looper.myLooper() != Looper.getMainLooper()) return;
        style = Math.max(0, Math.min(22, selected)); neonConfig = config == null ? "" : config; draws = 0; haloDraws = 0; resourceId = 0; artwork.clear();
        for (View view : new ArrayList<>(observed.keySet())) {
            view.invalidate();
            ViewGroup host = haloRoot(view); if (host != null) host.invalidate();
            try {
                View owner = notificationRow(view);
                if (owner != null) {
                    // Recompute row clipping immediately when switching styles or restoring stock.
                    try { XposedHelpers.callMethod(owner,"applyRoundnessAndInvalidate"); } catch(Throwable ignored) { owner.invalidate();owner.invalidateOutline(); }
                    Object container = XposedHelpers.getObjectField(owner, "mFakeShadow");
                    Object shadow = XposedHelpers.getObjectField(container, "mFakeShadow");
                    if (shadow instanceof View v) v.invalidateOutline();
                }
            } catch (Throwable ignored) { }
        }
    }
    public static String status() { return "RedMagic notification style: ready=" + ready + "; style=" + style + "; draws=" + draws + "; outside halos=" + haloDraws + "; styled shadow=" + shadowReady + "/" + shadowOutlines + "; corner hook=" + cornerReady + "; error=" + error + "."; }
}
