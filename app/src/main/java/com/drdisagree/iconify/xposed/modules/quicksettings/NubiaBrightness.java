package com.drdisagree.iconify.xposed.modules.quicksettings;

import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Path;
import android.graphics.Matrix;
import android.graphics.RectF;
import android.graphics.drawable.*;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.widget.SeekBar;
import java.lang.ref.WeakReference;
import java.util.*;
import de.robv.android.xposed.*;

/** RedMagic brightness slider and mirror, preserving native touch and progress clipping. */
public final class NubiaBrightness {
    private static final String SLIDER="com.android.systemui.settings.brightness.ToggleSeekBar", CC_SLIDER="com.zte.controlcenter.view.CCToggleSeekBar", OWNER="com.zte.controlcenter.view.ToggleSliderView", CC_OWNER="com.zte.controlcenter.view.CCBrightnessToggleSliderView";
    private record Entry(WeakReference<SeekBar> slider, WeakReference<Drawable> root) {}
    private static final Map<SeekBar, Boolean> observed = new WeakHashMap<>();
    private static final Map<GradientDrawable, Entry> leaves = new WeakHashMap<>();
    private static final Handler main = new Handler(Looper.getMainLooper());
    private static boolean ready; private static int style, trackColor, fillColor, secondColor, draws, halos, intensity=65, transparency=20; private static boolean colors, twoTone; private static String error="none";
    private static boolean main() { return Looper.myLooper()==Looper.getMainLooper(); }
    private static boolean sliderName(String n) { return n.equals(SLIDER)||n.equals(CC_SLIDER); }
    private static boolean owned(SeekBar slider) {
        if(slider==null || !slider.isAttachedToWindow() || !sliderName(slider.getClass().getName())) return false;
        ViewParent p=slider.getParent();
        for(int i=0;i<8 && p instanceof View;i++,p=p.getParent()) {
            View v=(View)p; String name=v.getClass().getName();
            if(name.equals(OWNER)||(name.equals(CC_OWNER)&&slider.getClass().getName().equals(CC_SLIDER))) return XposedHelpers.callMethod(v,"getSlider")==slider;
        }
        return false;
    }
    private static GradientDrawable[] layers(Drawable root) {
        if(!(root instanceof LayerDrawable layer) || layer.getNumberOfLayers()!=2) return null;
        Drawable a=layer.findDrawableByLayerId(android.R.id.background), b=layer.findDrawableByLayerId(android.R.id.progress);
        if(!(a instanceof GradientDrawable track) || !(b instanceof ClipDrawable clip) || !(clip.getDrawable() instanceof GradientDrawable fill) || track==fill || track.getShape()!=GradientDrawable.RECTANGLE || fill.getShape()!=GradientDrawable.RECTANGLE) return null;
        return new GradientDrawable[]{track,fill};
    }
    private static void observe(View v) {
        if(!main() || !(v instanceof SeekBar slider) || !sliderName(v.getClass().getName())) return;
        try {
            boolean first=!observed.containsKey(slider); observed.put(slider,true);
            leaves.entrySet().removeIf(e->e.getValue().slider().get()==null||e.getValue().slider().get()==slider);
            if(!owned(slider))return;
            Drawable root=slider.getProgressDrawable(); GradientDrawable[] parts=layers(root); if(parts==null)return;
            Entry entry=new Entry(new WeakReference<>(slider),new WeakReference<>(root));
            for(GradientDrawable part:parts) { Entry old=leaves.get(part); if(old!=null && old.slider().get()!=slider) return; }
            for(GradientDrawable part:parts) leaves.put(part,entry);
            if(first && (style==4||style==5)) invalidateParent(slider);
        } catch(Throwable e){error="observe: "+e.getClass().getSimpleName();}
    }
    private static boolean eligible(Entry entry,GradientDrawable d) {
        try { SeekBar view=entry==null?null:entry.slider().get();Drawable root=entry==null?null:entry.root().get();
            if(!owned(view)||root==null||view.getProgressDrawable()!=root)return false;
            GradientDrawable[] parts=layers(root);return parts!=null&&(parts[0]==d||parts[1]==d);
        }catch(Throwable e){return false;}
    }
    private static void invalidateParent(SeekBar slider) {
        if(slider.getParent() instanceof View parent) parent.invalidate();
    }
    public static void install(ClassLoader loader) {
        if(ready)return;
        try {
            Class<?> slider=XposedHelpers.findClass(SLIDER,loader), cc=XposedHelpers.findClass(CC_SLIDER,loader);
            Set<java.lang.reflect.Method> methods=new HashSet<>();
            for(Class<?> cls:new Class<?>[]{slider,cc}) for(String name:new String[]{"onAttachedToWindow","onLayout"})
                for(Class<?> type=cls;type!=null;type=type.getSuperclass()) {
                    boolean found=false;
                    for(java.lang.reflect.Method method:type.getDeclaredMethods()) if(method.getName().equals(name)) { found=true;if(methods.add(method)) XposedBridge.hookMethod(method,new XC_MethodHook(){@Override protected void afterHookedMethod(MethodHookParam p){if(!p.hasThrowable()&&p.thisObject instanceof View v)observe(v);}}); }
                    if(found)break;
                }
            XposedBridge.hookMethod(View.class.getDeclaredMethod("draw",Canvas.class),new XC_MethodHook(){@Override protected void beforeHookedMethod(MethodHookParam p){if(p.thisObject instanceof View v)observe(v);}});
            // Draw behind the seekbar at its parent boundary: its native progress
            // ClipDrawable and the slider's own canvas cannot hold an outer halo.
            XposedBridge.hookMethod(ViewGroup.class.getDeclaredMethod("dispatchDraw",Canvas.class),new XC_MethodHook(){@Override protected void beforeHookedMethod(MethodHookParam p){
                if(!main() || (style!=4 && style!=5) || intensity<=0 || !(p.thisObject instanceof ViewGroup parent))return;
                for(SeekBar slider:new ArrayList<>(observed.keySet())) try {
                    if(slider==null || slider.getParent()!=parent || !owned(slider) || !slider.isShown() || slider.getAlpha()<=0)continue;
                    GradientDrawable[] parts=layers(slider.getProgressDrawable());if(parts==null)continue;
                    Matrix transform=new Matrix();slider.transformMatrixToGlobal(transform);parent.transformMatrixToLocal(transform);
                    Canvas canvas=(Canvas)p.args[0];int save=canvas.save();
                    try {canvas.concat(transform);canvas.translate(slider.getPaddingLeft(),slider.getPaddingTop());
                        if(NubiaQsNeonRenderer.drawOuter(canvas,parts[0],slider.getResources().getDisplayMetrics().density,fillColor,style==5?secondColor:fillColor,intensity,slider.getAlpha()))halos++;
                    } finally {canvas.restoreToCount(save);}
                }catch(Throwable e){error="halo: "+e.getClass().getSimpleName();}
            }});
            XposedBridge.hookMethod(GradientDrawable.class.getDeclaredMethod("draw",Canvas.class),new XC_MethodHook(){@Override protected void beforeHookedMethod(MethodHookParam p){
                if(!main() || (style==0&&!colors) || !(p.thisObject instanceof GradientDrawable d))return;
                Entry entry=leaves.get(d);if(!eligible(entry,d))return;
                try {
                    SeekBar view=entry.slider().get();GradientDrawable[] parts=layers(view.getProgressDrawable());boolean fill=parts[1]==d;
                    GradientDrawable art=d;
                    if(colors && d.getConstantState()!=null && d.getConstantState().newDrawable().mutate() instanceof GradientDrawable copy) {
                        copy.setBounds(d.getBounds());copy.setAlpha(d.getAlpha());copy.setState(d.getState());copy.setLevel(d.getLevel());copy.setLayoutDirection(d.getLayoutDirection());copy.setTintList(null);copy.setColorFilter(null);
                        if(fill&&twoTone){copy.setOrientation(GradientDrawable.Orientation.LEFT_RIGHT);copy.setGradientType(GradientDrawable.LINEAR_GRADIENT);copy.setColors(new int[]{fillColor,secondColor});}else copy.setColor(fill?fillColor:trackColor);
                        art=copy;
                    }
                    GradientDrawable drawable=art;Canvas canvas=(Canvas)p.args[0];
                    NubiaQsOutlineRenderer.NativeDraw nativeDraw=drawable==d?()->XposedBridge.invokeOriginalMethod(p.method,p.thisObject,p.args):()->drawable.draw(canvas);
                    boolean rendered=false;
                    if(style==1||style==2) rendered=NubiaQsTileEffects.draw(style==1?1:3,canvas,drawable,view.getResources().getDisplayMetrics().density,()->eligible(entry,d),nativeDraw);
                    else if(style==4||style==5) {
                        int saved=canvas.saveLayerAlpha(new RectF(drawable.getBounds()),Math.round((100-transparency)*255f/100f));
                        try {nativeDraw.draw();rendered=true;} finally {canvas.restoreToCount(saved);}
                    }
                    else if(style==6) rendered=NubiaQsGlassRenderer.draw(canvas,drawable,view.getResources().getDisplayMetrics().density,fill?65:24,25,55,35,25,()->eligible(entry,d));
                    else if(style==3) {
                        RectF b=new RectF(drawable.getBounds());float h=Math.min(b.height(),4*view.getResources().getDisplayMetrics().density);Path path=new Path();path.addRoundRect(new RectF(b.left,b.centerY()-h/2,b.right,b.centerY()+h/2),h/2,h/2,Path.Direction.CW);int saved=canvas.save();try{canvas.clipPath(path);nativeDraw.draw();rendered=true;}finally{canvas.restoreToCount(saved);}
                    }
                    if(!rendered&&drawable!=d){nativeDraw.draw();rendered=true;}
                    if(rendered){draws++;p.setResult(null);}
                }catch(Throwable e){error="draw: "+e.getClass().getSimpleName();}
            }});
            ready=true;
        }catch(Throwable e){error="install: "+e.getClass().getSimpleName();}
    }
    private static int color(String s,int fallback){try{return Color.parseColor(s);}catch(Throwable e){return fallback;}}
    public static void update(int selected,boolean enabled,boolean gradient,String track,String fill,String second,int glowIntensity,int sliderTransparency) {
        int a=color(track,0xff808080),b=color(fill,0xff2196f3),c=color(second,0xff9c27b0);
        main.post(()->{int next=Math.max(0,Math.min(6,selected)), glow=Math.max(0,Math.min(100,glowIntensity)), transparent=Math.max(0,Math.min(100,sliderTransparency));if(style==next&&colors==enabled&&twoTone==gradient&&trackColor==a&&fillColor==b&&secondColor==c&&intensity==glow&&transparency==transparent)return;
            style=next;colors=enabled;twoTone=gradient;trackColor=a;fillColor=b;secondColor=c;intensity=glow;transparency=transparent;
            for(SeekBar v:new ArrayList<>(observed.keySet()))if(v!=null){observe(v);v.invalidate();invalidateParent(v);}});
    }
    public static String status(){return "RedMagic brightness: ready="+ready+"; style="+style+"; colors="+colors+"; glow="+intensity+"; transparency="+transparency+"; sliders="+observed.size()+"; layers="+leaves.size()+"; draws="+draws+"; outside halos="+halos+"; error="+error+".";}
}
