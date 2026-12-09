package com.drdisagree.reconify.xposed.modules.quicksettings;

import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Matrix;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.view.ViewTreeObserver;
import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.Map;
import java.util.WeakHashMap;
import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;

/** Draw-only styles for verified RedMagic QS tile backgrounds. */
public final class NubiaQsTileStyles {
    private static final String WIDE="com.zte.qs.tileimpl.QSTileViewWide", CIRCLE="com.zte.qs.tileimpl.QSTileViewCircle";
    private static final Map<GradientDrawable, WeakReference<View>> owners = new WeakHashMap<>();
    private static final Map<View, Integer> tileStates = new WeakHashMap<>();
    private static final Map<ViewGroup, HaloObserver> observers = new WeakHashMap<>();
    private static final Handler main = new Handler(Looper.getMainLooper());
    private static final ArrayList<XC_MethodHook.Unhook> hooks = new ArrayList<>();
    private record Config(int style, int active, int inactive, int primary, int inactiveColor, int secondary, int intensity, int opacity) {
        boolean enabled() { return style != 0; }
    }
    private static volatile Config small = new Config(0,0,0,Color.BLUE,Color.GRAY,Color.MAGENTA,60,100), large = small;
    private static volatile boolean ready;
    private static boolean haloReady;
    private static String error="none";
    private static int draws, neonDraws, haloDraws, haloHostsMissing, tracked, smallTracked, largeTracked, attempts, rejected;
    private static String lastSample = "none";
    private NubiaQsTileStyles() { }
    private static boolean main() { return Looper.myLooper()==Looper.getMainLooper(); }
    private static Config config(View v) { return v.getClass().getName().equals(WIDE) ? large : small; }
    private static boolean neon(Config c) { return c.style()==15 || c.style()==16; }
    private static boolean tile(View v) { String n=v.getClass().getName();return n.equals(WIDE)||n.equals(CIRCLE); }
    private static void track(View v) {
        if (!main() || !tile(v) || !NubiaQsTheme.inQs(v)) return;
        try {
            Object d=XposedHelpers.callMethod(v,"getColorBackgroundDrawable");
            if (!(d instanceof GradientDrawable g)) return;
            WeakReference<View> previous=owners.get(g);
            if (previous!=null && previous.get()!=null && previous.get()!=v) { error="shared drawable"; return; }
            if (previous==null || previous.get()!=v) { owners.put(g,new WeakReference<>(v)); tracked++; if(v.getClass().getName().equals(WIDE))largeTracked++;else smallTracked++; if(config(v).enabled()){v.invalidate();invalidatePanel(v);} }
            if(neon(config(v))) watchPanel(v);
        } catch(Throwable e) { error="track: "+e.getClass().getSimpleName(); }
    }
    public static void install(ClassLoader loader) {
        if (ready || !hooks.isEmpty()) return;
        try {
            Class<?> wide=XposedHelpers.findClass(WIDE,loader), circle=XposedHelpers.findClass(CIRCLE,loader);
            hooks.add(XposedBridge.hookMethod(View.class.getDeclaredMethod("draw", Canvas.class),new XC_MethodHook(){
                @Override protected void beforeHookedMethod(MethodHookParam p) {
                    if (p.thisObject instanceof View v) track(v);
                }
            }));
            java.util.Set<java.lang.reflect.Method> lifecycle = new java.util.HashSet<>();
            for (Class<?> owner : new Class<?>[]{wide,circle}) for (String name : new String[]{"onAttachedToWindow","onLayout"}) {
                for (Class<?> type=owner;type!=null;type=type.getSuperclass()) {
                    boolean found=false;
                    for (java.lang.reflect.Method method:type.getDeclaredMethods()) if (method.getName().equals(name)) {
                        found=true;
                        if (lifecycle.add(method)) hooks.add(XposedBridge.hookMethod(method,new XC_MethodHook(){
                            @Override protected void afterHookedMethod(MethodHookParam p) { if (!p.hasThrowable() && p.thisObject instanceof View v) track(v); }
                        }));
                    }
                    if (found) break;
                }
            }
            hooks.add(XposedBridge.hookMethod(GradientDrawable.class.getDeclaredMethod("draw", Canvas.class),new XC_MethodHook(){
                @Override protected void beforeHookedMethod(MethodHookParam p) {
                    if ((!small.enabled() && !large.enabled()) || !main() || !(p.thisObject instanceof GradientDrawable d)) return;
                    WeakReference<View> ref=owners.get(d); View owner=ref==null?null:ref.get();
                    if (owner==null || !NubiaQsTheme.inQs(owner)) return;
                    Config c=config(owner); if (!c.enabled()) return;
                    try {
                        if (XposedHelpers.callMethod(owner,"getColorBackgroundDrawable")!=d) { owners.remove(d); return; }
                        int state=((Number)XposedHelpers.callMethod(owner,"getLastState")).intValue();
                        int glow=neon(c) && (state==2?c.active():state==1?c.inactive():0)!=0 ? c.style()-14 : 0;
                        int primary=state==1?c.inactiveColor():c.primary();
                        attempts++;
                        android.graphics.Rect bounds=d.getBounds();
                        lastSample=(owner.getClass().getName().equals(WIDE)?"large":"small")+":state="+state+":shape="+d.getShape()+":size="+bounds.width()+"x"+bounds.height()+":glow="+glow;
                        Canvas canvas=(Canvas)p.args[0]; float density=owner.getResources().getDisplayMetrics().density;
                        java.util.function.BooleanSupplier allowed=()->ready && NubiaQsTheme.inQs(owner) && config(owner)==c;
                        NubiaQsOutlineRenderer.NativeDraw stock=()->XposedBridge.invokeOriginalMethod(p.method,p.thisObject,p.args);
                        NubiaQsOutlineRenderer.NativeDraw fill=()->NubiaQsNeonRenderer.drawFill(canvas,d,primary,glow==2?c.secondary():primary);
                        NubiaQsOutlineRenderer.NativeDraw styled=fill;
                        boolean rendered=glow!=0
                            ?NubiaQsNeonRenderer.draw(canvas,d,density,primary,glow==2?c.secondary():primary,c.intensity(),c.opacity(),allowed,styled)
                            :c.style()==17 ? NubiaQsGlassRenderer.draw(canvas,d,density,c.opacity(),20,55,35,25,allowed)
                            :c.style()>0 && c.style()<15 && NubiaQsTileEffects.draw(c.style(),canvas,d,density,allowed,stock);
                        if (rendered) { draws++; if (glow!=0) neonDraws++; p.setResult(null); }
                        else if (glow!=0 || c.style()<15) rejected++;
                    } catch(Throwable e) { error="draw: "+e.getClass().getSimpleName(); }
                }
            }));
            hooks.add(XposedBridge.hookMethod(ViewGroup.class.getDeclaredMethod("dispatchDraw", Canvas.class),new XC_MethodHook(){
                @Override protected void beforeHookedMethod(MethodHookParam p) {
                    if ((!small.enabled() && !large.enabled()) || !main() || !(p.thisObject instanceof ViewGroup panel)) return;
                    if (!isContainer(panel) && (!isPanel(panel) || hasContainer(panel))) return;
                    try { watchRoot(panel); drawHalos(panel,(Canvas)p.args[0]); }
                    catch(Throwable e) { error="halo: "+e.getClass().getSimpleName(); }
                }
            }));
            haloReady=true;
            ready=true; error="none";
        } catch(Throwable e) {
            for (XC_MethodHook.Unhook h:hooks) try {h.unhook();}catch(Throwable ignored){}
            hooks.clear(); error="install: "+e.getClass().getSimpleName();
        }
    }
    private static View drawableHost(GradientDrawable drawable) {
        Drawable.Callback callback=drawable.getCallback();
        for(int i=0;i<8 && callback!=null;i++) {
            if(callback instanceof View view) return view;
            if(callback instanceof Drawable parent) callback=parent.getCallback(); else break;
        }
        return null;
    }
    private static float alphaWithin(View host,View owner,ViewGroup panel) {
        float alpha=1f; boolean ownerSeen=false;
        View current=host;
        for(int i=0;i<40 && current!=null && current!=panel;i++) {
            if(current!=host && current!=owner && !isContainer(panel) && isPanel(current)) return 0f;
            if(current==owner) ownerSeen=true;
            if(current.getVisibility()!=View.VISIBLE) return 0f;
            alpha*=current.getAlpha();
            ViewParent parent=current.getParent(); current=parent instanceof View ? (View)parent : null;
        }
        return current==panel && ownerSeen ? alpha : 0f;
    }
    private static boolean isPanel(View v) {
        String name=v.getClass().getName();
        return name.equals("com.zte.mifavor.qs.MfvQSPanel") || name.equals("com.zte.mifavor.qs.MfvQuickQSPanel")
            || name.equals("com.zte.controlcenter.view.ControlCenterPanelView");
    }
    private static boolean isContainer(View v) { return v.getClass().getName().equals("com.zte.mifavor.qs.MfvQSContainerImpl"); }
    private static boolean hasContainer(View v) {
        View current=v;
        for(int i=0;i<40 && current!=null;i++) {
            if(isContainer(current)) return true;
            ViewParent parent=current.getParent(); current=parent instanceof View ? (View)parent : null;
        }
        return false;
    }
    private static ViewGroup haloRoot(View owner) {
        View current=owner; ViewGroup fallback=null;
        for(int i=0;i<40 && current!=null;i++) {
            if(current instanceof ViewGroup group) {
                if(fallback==null && isPanel(current)) fallback=group;
                if(isContainer(current)) return group;
            }
            ViewParent parent=current.getParent(); current=parent instanceof View ? (View)parent : null;
        }
        return fallback;
    }
    private static void invalidatePanel(View owner) { ViewGroup root=haloRoot(owner); if(root!=null) root.invalidate(); }
    private static void watchPanel(View owner) { ViewGroup root=haloRoot(owner); if(root!=null) watchRoot(root); }
    private static void watchRoot(ViewGroup root) {
        if((!neon(small) && !neon(large)) || !root.isAttachedToWindow()) return;
        ViewTreeObserver observer=root.getViewTreeObserver();
        if(!observer.isAlive()) return;
        HaloObserver old=observers.get(root);
        if(old!=null && old.observer.get()==observer) return;
        if(old!=null) old.remove();
        HaloObserver watch=new HaloObserver(root,observer);
        observers.put(root,watch); observer.addOnPreDrawListener(watch);
    }
    private static final class HaloObserver implements ViewTreeObserver.OnPreDrawListener {
        final WeakReference<ViewGroup> root;
        final WeakReference<ViewTreeObserver> observer;
        long previous; boolean initialized;
        HaloObserver(ViewGroup root,ViewTreeObserver observer) { this.root=new WeakReference<>(root);this.observer=new WeakReference<>(observer); }
        void remove() { ViewTreeObserver o=observer.get(); if(o!=null && o.isAlive()) o.removeOnPreDrawListener(this); }
        @Override public boolean onPreDraw() {
            ViewGroup panel=root.get();
            if(panel==null || !panel.isAttachedToWindow() || (isPanel(panel) && hasContainer(panel)) || (!neon(small) && !neon(large))) {
                remove(); if(panel!=null) observers.remove(panel); return true;
            }
            try {
                long signature=haloSignature(panel);
                if(!initialized || signature!=previous) { previous=signature;initialized=true;panel.invalidate(); }
            } catch(Throwable e) { error="halo tracking: "+e.getClass().getSimpleName(); }
            return true;
        }
    }
    private static long mix(long hash,int value) { return hash*31+value; }
    // The container's hardware display list is cached independently of moving descendants.
    // Re-record it only when a visible halo's position, clipping, alpha, or state changes.
    private static long haloSignature(ViewGroup panel) {
        long hash=1;
        for(Map.Entry<GradientDrawable,WeakReference<View>> entry:new ArrayList<>(owners.entrySet())) {
            GradientDrawable d=entry.getKey(); View owner=entry.getValue().get();
            if(d==null || owner==null || !owner.isShown() || !NubiaQsTheme.inQs(owner)) continue;
            Config c=config(owner); if(!neon(c)) continue;
            try {
                if(XposedHelpers.callMethod(owner,"getColorBackgroundDrawable")!=d) continue;
                int state=((Number)XposedHelpers.callMethod(owner,"getLastState")).intValue();
                if((state==2?c.active():state==1?c.inactive():0)==0) continue;
                View host=drawableHost(d); if(host==null || !host.isShown()) continue;
                float alpha=alphaWithin(host,owner,panel); Rect visible=new Rect();
                if(alpha<=0 || !host.getGlobalVisibleRect(visible)) continue;
                Matrix matrix=new Matrix(); host.transformMatrixToGlobal(matrix);panel.transformMatrixToLocal(matrix);
                float[] values=new float[9];matrix.getValues(values);
                hash=mix(hash,System.identityHashCode(d));hash=mix(hash,state);hash=mix(hash,Float.floatToIntBits(alpha));
                for(float value:values) hash=mix(hash,Float.floatToIntBits(value));
                Rect b=d.getBounds();
                for(int value:new int[]{b.left,b.top,b.right,b.bottom,visible.left,visible.top,visible.right,visible.bottom}) hash=mix(hash,value);
            } catch(Throwable e) { error="halo tracking tile: "+e.getClass().getSimpleName(); }
        }
        return hash;
    }
    static void onTileState(View tile,int state) {
        if(!main() || !tile(tile) || !NubiaQsTheme.inQs(tile)) return;
        Integer previous=tileStates.put(tile,state);
        if((previous==null || previous!=state) && neon(config(tile))) invalidatePanel(tile);
    }
    private static void drawHalos(ViewGroup panel,Canvas canvas) {
        if(!panel.isAttachedToWindow() || !panel.isShown()) return;
        for(Map.Entry<GradientDrawable,WeakReference<View>> entry:new ArrayList<>(owners.entrySet())) {
            GradientDrawable drawable=entry.getKey(); View owner=entry.getValue().get();
            if(drawable==null || owner==null || !owner.isShown() || !NubiaQsTheme.inQs(owner)) continue;
            Config c=config(owner); if(!neon(c)) continue;
            try {
                if(XposedHelpers.callMethod(owner,"getColorBackgroundDrawable")!=drawable) continue;
                int state=((Number)XposedHelpers.callMethod(owner,"getLastState")).intValue();
                if((state==2?c.active():state==1?c.inactive():0)==0) continue;
                View host=drawableHost(drawable);
                if(host==null) { haloHostsMissing++; continue; }
                float alpha=alphaWithin(host,owner,panel);
                if(alpha<=0 || !host.isShown() || !host.getGlobalVisibleRect(new Rect())) continue;
                int first=state==1?c.inactiveColor():c.primary();
                int second=c.style()==16?c.secondary():first;
                Matrix matrix=new Matrix(); host.transformMatrixToGlobal(matrix); panel.transformMatrixToLocal(matrix);
                int save=canvas.save();
                try {
                    canvas.concat(matrix);
                    if(NubiaQsNeonRenderer.drawOuter(canvas,drawable,owner.getResources().getDisplayMetrics().density,first,second,c.intensity(),alpha)) haloDraws++;
                } finally { canvas.restoreToCount(save); }
            } catch(Throwable e) { error="halo tile: "+e.getClass().getSimpleName(); }
        }
    }
    private static int parseColor(String value,int fallback) { try{return Color.parseColor(value);}catch(Throwable e){return fallback;} }
    private static Config make(int[] v,String first,String inactive,String second) {
        return new Config(Math.max(0,Math.min(17,v[0])),Math.max(0,Math.min(1,v[1])),Math.max(0,Math.min(1,v[2])),
            parseColor(first,Color.BLUE),parseColor(inactive,Color.GRAY),parseColor(second,Color.MAGENTA),Math.max(0,Math.min(100,v[3])),Math.max(0,Math.min(100,v[4])));
    }
    public static void update(int[] smallValues,String smallFirst,String smallInactive,String smallSecond,int[] largeValues,String largeFirst,String largeInactive,String largeSecond) {
        Config s=make(smallValues,smallFirst,smallInactive,smallSecond),l=make(largeValues,largeFirst,largeInactive,largeSecond);
        main.post(()->{ if(s.equals(small)&&l.equals(large))return; small=s;large=l;NubiaQsNeonRenderer.clear();for(WeakReference<View> ref:new ArrayList<>(owners.values())){View v=ref.get();if(v!=null){v.invalidate();invalidatePanel(v);if(neon(config(v)))watchPanel(v);}} });
    }
    public static String status() { return "RedMagic QS tile styles: ready="+ready+"; small="+small.style()+"; large="+large.style()+"; neon states small="+small.active()+"/"+small.inactive()+"; large="+large.active()+"/"+large.inactive()+"; draws="+draws+"; glow fills="+neonDraws+"; outside halos="+haloDraws+"; halo hook="+haloReady+"; missing halo hosts="+haloHostsMissing+"; tracking="+tracked+" (small="+smallTracked+", large="+largeTracked+"); attempts="+attempts+"; rejected="+rejected+"; last="+lastSample+"; error="+error+"."; }
}
