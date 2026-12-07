package com.drdisagree.iconify.xposed.modules.quicksettings;

import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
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
    private static final Handler main = new Handler(Looper.getMainLooper());
    private static final ArrayList<XC_MethodHook.Unhook> hooks = new ArrayList<>();
    private record Config(int style, int active, int inactive, int primary, int inactiveColor, int secondary, int intensity, int opacity) {
        boolean enabled() { return style != 0; }
    }
    private static volatile Config small = new Config(0,0,0,Color.BLUE,Color.GRAY,Color.MAGENTA,60,100), large = small;
    private static volatile boolean ready;
    private static String error="none";
    private static int draws, neonDraws, tracked, smallTracked, largeTracked, attempts, rejected;
    private static String lastSample = "none";
    private NubiaQsTileStyles() { }
    private static boolean main() { return Looper.myLooper()==Looper.getMainLooper(); }
    private static Config config(View v) { return v.getClass().getName().equals(WIDE) ? large : small; }
    private static boolean tile(View v) { String n=v.getClass().getName();return n.equals(WIDE)||n.equals(CIRCLE); }
    private static void track(View v) {
        if (!main() || !tile(v) || !NubiaQsTheme.inQs(v)) return;
        try {
            Object d=XposedHelpers.callMethod(v,"getColorBackgroundDrawable");
            if (!(d instanceof GradientDrawable g)) return;
            WeakReference<View> previous=owners.get(g);
            if (previous!=null && previous.get()!=null && previous.get()!=v) { error="shared drawable"; return; }
            if (previous==null || previous.get()!=v) { owners.put(g,new WeakReference<>(v)); tracked++; if(v.getClass().getName().equals(WIDE))largeTracked++;else smallTracked++; if(config(v).enabled())v.invalidate(); }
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
                        int glow=c.style()>=15 && (state==2?c.active():state==1?c.inactive():0)!=0 ? c.style()-14 : 0;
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
                            :c.style()>0 && c.style()<15 && NubiaQsTileEffects.draw(c.style(),canvas,d,density,allowed,stock);
                        if (rendered) { draws++; if (glow!=0) neonDraws++; p.setResult(null); }
                        else if (glow!=0 || c.style()<15) rejected++;
                    } catch(Throwable e) { error="draw: "+e.getClass().getSimpleName(); }
                }
            }));
            ready=true; error="none";
        } catch(Throwable e) {
            for (XC_MethodHook.Unhook h:hooks) try {h.unhook();}catch(Throwable ignored){}
            hooks.clear(); error="install: "+e.getClass().getSimpleName();
        }
    }
    private static int parseColor(String value,int fallback) { try{return Color.parseColor(value);}catch(Throwable e){return fallback;} }
    private static Config make(int[] v,String first,String inactive,String second) {
        return new Config(Math.max(0,Math.min(16,v[0])),Math.max(0,Math.min(1,v[1])),Math.max(0,Math.min(1,v[2])),
            parseColor(first,Color.BLUE),parseColor(inactive,Color.GRAY),parseColor(second,Color.MAGENTA),Math.max(0,Math.min(100,v[3])),Math.max(0,Math.min(100,v[4])));
    }
    public static void update(int[] smallValues,String smallFirst,String smallInactive,String smallSecond,int[] largeValues,String largeFirst,String largeInactive,String largeSecond) {
        Config s=make(smallValues,smallFirst,smallInactive,smallSecond),l=make(largeValues,largeFirst,largeInactive,largeSecond);
        main.post(()->{ if(s.equals(small)&&l.equals(large))return; small=s;large=l;NubiaQsNeonRenderer.clear();for(WeakReference<View> ref:new ArrayList<>(owners.values())){View v=ref.get();if(v!=null)v.invalidate();} });
    }
    public static String status() { return "RedMagic QS tile styles: ready="+ready+"; small="+small.style()+"; large="+large.style()+"; neon states small="+small.active()+"/"+small.inactive()+"; large="+large.active()+"/"+large.inactive()+"; draws="+draws+"; glow draws="+neonDraws+"; tracking="+tracked+" (small="+smallTracked+", large="+largeTracked+"); attempts="+attempts+"; rejected="+rejected+"; last="+lastSample+"; error="+error+"."; }
}
