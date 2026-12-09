package com.drdisagree.reconify.xposed.modules.quicksettings;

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
import android.view.ViewTreeObserver;
import android.widget.CompoundButton;
import android.widget.SeekBar;
import java.lang.ref.WeakReference;
import java.util.*;
import de.robv.android.xposed.*;

/** RedMagic brightness slider and mirror, preserving native touch and progress clipping. */
public final class NubiaBrightness {
    private static final String SLIDER="com.android.systemui.settings.brightness.ToggleSeekBar", CC_SLIDER="com.zte.controlcenter.view.CCToggleSeekBar", OWNER="com.zte.controlcenter.view.ToggleSliderView", CC_OWNER="com.zte.controlcenter.view.CCBrightnessToggleSliderView";
    private record Entry(WeakReference<SeekBar> slider, WeakReference<Drawable> root) {}
    private record AutoEntry(WeakReference<CompoundButton> button, WeakReference<Drawable> root, WeakReference<SeekBar> slider) {}
    private static final Map<SeekBar, Boolean> observed = new WeakHashMap<>();
    private static final Map<GradientDrawable, Entry> leaves = new WeakHashMap<>();
    private static final Map<GradientDrawable, AutoEntry> autoLeaves = new WeakHashMap<>();
    private static final Map<SeekBar, WeakReference<CompoundButton>> autoButtons = new WeakHashMap<>();
    private static final Map<ViewGroup, HaloWatch> watchers = new WeakHashMap<>();
    private static final Handler main = new Handler(Looper.getMainLooper());
    private static boolean ready; private static int style, trackColor, fillColor, secondColor, draws, halos, autoDraws, autoHalos, intensity=65, transparency=20; private static boolean colors, twoTone; private static String error="none",haloRootName="none";
    private static boolean main() { return Looper.myLooper()==Looper.getMainLooper(); }
    private static boolean sliderName(String n) { return n.equals(SLIDER)||n.equals(CC_SLIDER); }
    private static View sliderOwner(SeekBar slider) {
        ViewParent p=slider.getParent();
        for(int i=0;i<8 && p instanceof View;i++,p=p.getParent()) {
            View v=(View)p;String n=v.getClass().getName();
            if((n.equals(OWNER)||(slider.getClass().getName().equals(CC_SLIDER)&&n.equals(CC_OWNER))) && XposedHelpers.callMethod(v,"getSlider")==slider)return v;
        }return null;
    }
    private static boolean owned(SeekBar slider) {
        if(slider==null || !slider.isAttachedToWindow() || !sliderName(slider.getClass().getName())) return false;
        return sliderOwner(slider)!=null;
    }
    private static GradientDrawable[] layers(Drawable root) {
        if(!(root instanceof LayerDrawable layer) || layer.getNumberOfLayers()!=2) return null;
        Drawable a=layer.findDrawableByLayerId(android.R.id.background), b=layer.findDrawableByLayerId(android.R.id.progress);
        if(!(a instanceof GradientDrawable track) || !(b instanceof ClipDrawable clip) || !(clip.getDrawable() instanceof GradientDrawable fill) || track==fill || track.getShape()!=GradientDrawable.RECTANGLE || fill.getShape()!=GradientDrawable.RECTANGLE) return null;
        return new GradientDrawable[]{track,fill};
    }
    private static GradientDrawable autoBackground(Drawable root) {
        if(root==null)return null;
        Drawable current=root.getCurrent();
        if(!(current instanceof LayerDrawable layer)||layer.getNumberOfLayers()!=2)return null;
        Drawable first=layer.getDrawable(0);
        return first instanceof GradientDrawable?(GradientDrawable)first:null;
    }
    private static void observeAuto(SeekBar slider) {
        try {
            View owner=sliderOwner(slider);if(owner==null)return;
            Object value=XposedHelpers.getObjectField(owner,"mToggle");
            if(!(value instanceof CompoundButton button)||!button.getClass().getName().equals("com.zte.mifavor.widget.CheckBoxZTE"))return;
            View current=button;boolean belongs=false;
            for(int i=0;i<8&&current!=null;i++){if(current==owner){belongs=true;break;}ViewParent p=current.getParent();current=p instanceof View?(View)p:null;}
            if(!belongs)return;
            autoButtons.put(slider,new WeakReference<>(button));
            autoLeaves.entrySet().removeIf(e->e.getValue().button().get()==null||e.getValue().button().get()==button);
            Drawable root=button.getButtonDrawable();GradientDrawable background=autoBackground(root);
            if(background!=null)autoLeaves.put(background,new AutoEntry(new WeakReference<>(button),new WeakReference<>(root),new WeakReference<>(slider)));
        }catch(Throwable ignored){/* Unsupported checkbox hierarchy retains the native appearance. */}
    }
    private static boolean eligibleAuto(AutoEntry entry,GradientDrawable d){
        try{CompoundButton button=entry==null?null:entry.button().get();SeekBar slider=entry==null?null:entry.slider().get();Drawable root=entry==null?null:entry.root().get();
            return button!=null&&button.isAttachedToWindow()&&owned(slider)&&root!=null&&button.getButtonDrawable()==root&&autoBackground(root)==d;
        }catch(Throwable ignored){return false;}
    }
    private static ViewGroup haloRoot(SeekBar slider){
        View owner;try{owner=sliderOwner(slider);}catch(Throwable e){return null;}if(owner==null)return null;
        View current=owner;ViewGroup fallback=owner.getParent() instanceof ViewGroup?(ViewGroup)owner.getParent():null;
        for(int i=0;i<40&&current!=null;i++){
            if(current instanceof ViewGroup group&&(current.getClass().getName().equals("com.zte.mifavor.qs.MfvQSContainerImpl") ||
                current.getClass().getName().equals("com.zte.controlcenter.view.ControlCenterPanelView")))return group;
            ViewParent p=current.getParent();current=p instanceof View?(View)p:null;
        }return fallback;
    }
    private static float alphaWithin(View view,ViewGroup root){
        float alpha=1;View v=view;
        for(int i=0;i<40&&v!=null&&v!=root;i++){
            if(v.getVisibility()!=View.VISIBLE)return 0;alpha*=v.getAlpha();
            ViewParent p=v.getParent();v=p instanceof View?(View)p:null;
        }return v==root?alpha:0;
    }
    private static void watch(SeekBar slider){
        ViewGroup root=haloRoot(slider);if(root==null||!root.isAttachedToWindow())return;
        ViewTreeObserver observer=root.getViewTreeObserver();if(!observer.isAlive())return;
        HaloWatch old=watchers.get(root);if(old!=null&&old.observer.get()==observer)return;
        if(old!=null)old.remove();HaloWatch next=new HaloWatch(root,observer);watchers.put(root,next);observer.addOnPreDrawListener(next);
    }
    private static final class HaloWatch implements ViewTreeObserver.OnPreDrawListener {
        final WeakReference<ViewGroup> root;final WeakReference<ViewTreeObserver> observer;long last;boolean initialized;
        HaloWatch(ViewGroup r,ViewTreeObserver o){root=new WeakReference<>(r);observer=new WeakReference<>(o);}
        void remove(){ViewTreeObserver o=observer.get();if(o!=null&&o.isAlive())o.removeOnPreDrawListener(this);}
        @Override public boolean onPreDraw(){ViewGroup r=root.get();if(r==null||!r.isAttachedToWindow()||(style!=4&&style!=5)){remove();if(r!=null)watchers.remove(r);return true;}
            try{long value=signature(r);if(!initialized||last!=value){last=value;initialized=true;r.invalidate();}}catch(Throwable e){error="halo tracking: "+e.getClass().getSimpleName();}return true;}
    }
    private static long signature(ViewGroup root){
        long value=1;
        for(SeekBar slider:new ArrayList<>(observed.keySet()))try{
            if(slider==null||!owned(slider)||haloRoot(slider)!=root)continue;
            View[] views={slider,autoButtons.get(slider)==null?null:autoButtons.get(slider).get()};
            for(View v:views){if(v==null||!v.isShown())continue;android.graphics.Rect visible=new android.graphics.Rect();if(!v.getGlobalVisibleRect(visible))continue;float alpha=alphaWithin(v,root);if(alpha<=0)continue;
                Matrix matrix=new Matrix();v.transformMatrixToGlobal(matrix);root.transformMatrixToLocal(matrix);float[] values=new float[9];matrix.getValues(values);
                value=value*31+System.identityHashCode(v);value=value*31+Float.floatToIntBits(alpha);for(float f:values)value=value*31+Float.floatToIntBits(f);
                value=value*31+v.getWidth();value=value*31+v.getHeight();
                value=value*31+visible.left;value=value*31+visible.top;value=value*31+visible.right;value=value*31+visible.bottom;
                GradientDrawable background=v==slider?layers(slider.getProgressDrawable())[0]:autoBackground(((CompoundButton)v).getButtonDrawable());
                if(background!=null){android.graphics.Rect b=background.getBounds();value=value*31+System.identityHashCode(background);value=value*31+b.left;value=value*31+b.top;value=value*31+b.right;value=value*31+b.bottom;}
            }
        }catch(Throwable ignored){}
        return value;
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
            observeAuto(slider);
            if(style==4||style==5)watch(slider);
            if(first && (style==4||style==5)) invalidateParent(slider);
        } catch(Throwable e){error="observe: "+e.getClass().getSimpleName();}
    }
    private static boolean eligible(Entry entry,GradientDrawable d) {
        try { SeekBar view=entry==null?null:entry.slider().get();Drawable root=entry==null?null:entry.root().get();
            if(!owned(view)||root==null||view.getProgressDrawable()!=root)return false;
            GradientDrawable[] parts=layers(root);return parts!=null&&(parts[0]==d||parts[1]==d);
        }catch(Throwable e){return false;}
    }
    private static void drawAuto(XC_MethodHook.MethodHookParam p,GradientDrawable d,AutoEntry entry){
        try{
            CompoundButton button=entry.button().get();GradientDrawable art=d;
            if(colors && d.getConstantState()!=null && d.getConstantState().newDrawable().mutate() instanceof GradientDrawable copy){
                copy.setBounds(d.getBounds());copy.setAlpha(d.getAlpha());copy.setState(d.getState());copy.setLevel(d.getLevel());copy.setLayoutDirection(d.getLayoutDirection());copy.setTintList(null);copy.setColorFilter(null);
                if(button.isChecked()&&twoTone){copy.setOrientation(GradientDrawable.Orientation.LEFT_RIGHT);copy.setGradientType(GradientDrawable.LINEAR_GRADIENT);copy.setColors(new int[]{fillColor,secondColor});}
                else copy.setColor(button.isChecked()?fillColor:trackColor);art=copy;
            }
            GradientDrawable drawable=art;Canvas canvas=(Canvas)p.args[0];
            NubiaQsOutlineRenderer.NativeDraw nativeDraw=drawable==d?()->XposedBridge.invokeOriginalMethod(p.method,p.thisObject,p.args):()->drawable.draw(canvas);
            boolean rendered=false;float density=button.getResources().getDisplayMetrics().density;
            if(style==1||style==2||style==3)rendered=NubiaQsTileEffects.draw(style==1?1:style==2?3:7,canvas,drawable,density,()->eligibleAuto(entry,d),nativeDraw);
            else if(style==4||style==5){int saved=canvas.saveLayerAlpha(new RectF(drawable.getBounds()),Math.round((100-transparency)*255f/100f));try{nativeDraw.draw();rendered=true;}finally{canvas.restoreToCount(saved);}}
            else if(style==6)rendered=NubiaQsGlassRenderer.draw(canvas,drawable,density,65,25,55,35,25,()->eligibleAuto(entry,d));
            if(!rendered&&drawable!=d){nativeDraw.draw();rendered=true;}
            if(rendered){autoDraws++;p.setResult(null);}
        }catch(Throwable e){error="auto draw: "+e.getClass().getSimpleName();}
    }
    private static void invalidateParent(SeekBar slider) {
        ViewGroup root=haloRoot(slider);if(root!=null)root.invalidate();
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
            XposedBridge.hookMethod(View.class.getDeclaredMethod("draw",Canvas.class),new XC_MethodHook(){@Override protected void beforeHookedMethod(MethodHookParam p){
                if(!(p.thisObject instanceof View v))return;observe(v);
                if(main()&&v instanceof CompoundButton)for(var item:new ArrayList<>(autoButtons.entrySet()))if(item.getValue().get()==v&&item.getKey()!=null)observeAuto(item.getKey());
            }});
            // The slider's immediate parent is only 40dp tall and clips its halo.
            // Draw in the QS container (or the next larger mirror parent).
            XposedBridge.hookMethod(ViewGroup.class.getDeclaredMethod("dispatchDraw",Canvas.class),new XC_MethodHook(){@Override protected void beforeHookedMethod(MethodHookParam p){
                if(!main() || (style!=4 && style!=5) || intensity<=0 || !(p.thisObject instanceof ViewGroup parent))return;
                for(SeekBar slider:new ArrayList<>(observed.keySet())) try {
                    if(slider==null || !owned(slider) || haloRoot(slider)!=parent || !slider.isShown() || !slider.getGlobalVisibleRect(new android.graphics.Rect()))continue;
                    float alpha=alphaWithin(slider,parent);if(alpha<=0)continue;
                    GradientDrawable[] parts=layers(slider.getProgressDrawable());if(parts==null)continue;
                    haloRootName=parent.getClass().getSimpleName();
                    Matrix transform=new Matrix();slider.transformMatrixToGlobal(transform);parent.transformMatrixToLocal(transform);
                    Canvas canvas=(Canvas)p.args[0];int save=canvas.save();
                    try {canvas.concat(transform);canvas.translate(slider.getPaddingLeft(),slider.getPaddingTop());
                        if(NubiaQsNeonRenderer.drawOuter(canvas,parts[0],slider.getResources().getDisplayMetrics().density,fillColor,style==5?secondColor:fillColor,intensity,alpha,
                            slider.getClass().getName().equals(CC_SLIDER)?5f:12f))halos++;
                    } finally {canvas.restoreToCount(save);}
                    WeakReference<CompoundButton> ref=autoButtons.get(slider);CompoundButton button=ref==null?null:ref.get();
                    if(button!=null&&button.isShown()&&button.getGlobalVisibleRect(new android.graphics.Rect())&&alphaWithin(button,parent)>0){
                        observeAuto(slider);GradientDrawable bg=autoBackground(button.getButtonDrawable());
                        if(bg!=null){Matrix m=new Matrix();button.transformMatrixToGlobal(m);parent.transformMatrixToLocal(m);int n=canvas.save();
                            try{canvas.concat(m);if(NubiaQsNeonRenderer.drawOuter(canvas,bg,button.getResources().getDisplayMetrics().density,fillColor,style==5?secondColor:fillColor,intensity,alphaWithin(button,parent)))autoHalos++;}
                            finally{canvas.restoreToCount(n);}}
                    }
                }catch(Throwable e){error="halo: "+e.getClass().getSimpleName();}
            }});
            XposedBridge.hookMethod(GradientDrawable.class.getDeclaredMethod("draw",Canvas.class),new XC_MethodHook(){@Override protected void beforeHookedMethod(MethodHookParam p){
                if(!main() || (style==0&&!colors) || !(p.thisObject instanceof GradientDrawable d))return;
                AutoEntry auto=autoLeaves.get(d);if(eligibleAuto(auto,d)){drawAuto(p,d,auto);return;}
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
            for(SeekBar v:new ArrayList<>(observed.keySet()))if(v!=null){observe(v);v.invalidate();WeakReference<CompoundButton> ref=autoButtons.get(v);CompoundButton button=ref==null?null:ref.get();if(button!=null)button.invalidate();invalidateParent(v);}});
    }
    public static String status(){return "RedMagic brightness: ready="+ready+"; style="+style+"; colors="+colors+"; glow="+intensity+"; transparency="+transparency+"; sliders="+observed.size()+"; layers="+leaves.size()+"; auto buttons="+autoButtons.size()+"; auto layers="+autoLeaves.size()+"; draws="+draws+"; auto draws="+autoDraws+"; outside halos="+halos+"; auto halos="+autoHalos+"; halo root="+haloRootName+"; error="+error+".";}
}
