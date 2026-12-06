"""Exercise real RedMagic volume hooks for live enable, updates, and disable."""
from pathlib import Path
import subprocess, tempfile
root=Path(__file__).resolve().parents[1]
base=root/'tests/test_nubia_qs_elements_media.py';ns={'__file__':str(base)}
exec(base.read_text().rsplit('with tempfile.TemporaryDirectory()',1)[0],ns)
s=ns['s']
for k in list(s):
 if k.startswith('com/'): del s[k]
s['de/robv/android/xposed/XposedHelpers.java']=s['de/robv/android/xposed/XposedHelpers.java'][:-1]+'''public static int getIntField(Object o,String n){return ((Number)getObjectField(o,n)).intValue();}}'''
s['android/graphics/Color.java']='package android.graphics;public class Color {public static final int WHITE=-1;}'
s['android/graphics/Canvas.java']='package android.graphics;public class Canvas {}'
s['android/graphics/drawable/GradientDrawable.java']='package android.graphics.drawable;public class GradientDrawable {public void setColor(int c){}public void setCornerRadius(float r){}}'
s['android/content/res/Resources.java']='package android.content.res;public class Resources {public android.util.DisplayMetrics getDisplayMetrics(){return new android.util.DisplayMetrics();}}'
s['android/util/DisplayMetrics.java']='package android.util;public class DisplayMetrics {public float density=1f;}'
s['android/R.java']='''package android;public final class R {public static class attr {public static int textColorPrimary=1;}}'''
s['android/util/TypedValue.java']='''package android.util;public class TypedValue {public int resourceId,data;}'''
s['android/content/res/ColorStateList.java']='''package android.content.res;public class ColorStateList {}'''
s['android/content/Context.java']='''package android.content;public class Context {public static class Theme {public boolean resolveAttribute(int a,android.util.TypedValue v,boolean b){return false;}}public Theme getTheme(){return new Theme();}public android.content.res.ColorStateList getColorStateList(int n){return new android.content.res.ColorStateList();}}'''
s['android/view/View.java']=s['android/view/View.java'].replace('VISIBLE=0,INVISIBLE=4;','VISIBLE=0,INVISIBLE=4,GONE=8,IMPORTANT_FOR_ACCESSIBILITY_NO=2;').replace('public boolean attached=true;','public void setTag(Object v){}public void setImportantForAccessibility(int v){}public boolean attached=true;')
s['android/view/Gravity.java']='''package android.view;public class Gravity {public static final int CENTER=17,TOP=48,CENTER_HORIZONTAL=1;}'''
s['android/view/ViewGroup.java']='''package android.view;public class ViewGroup extends View {public static class LayoutParams {public static final int WRAP_CONTENT=-2;}public java.util.ArrayList<View> children=new java.util.ArrayList<>();}'''
s['android/widget/FrameLayout.java']='''package android.widget;public class FrameLayout extends android.view.ViewGroup {public android.content.Context ctx=new android.content.Context();public android.content.Context getContext(){return ctx;}public android.content.res.Resources getResources(){return new android.content.res.Resources();}public void addView(android.view.View v,LayoutParams p){children.add(v);}public static class LayoutParams extends android.view.ViewGroup.LayoutParams {public LayoutParams(int w,int h,int g){}}}'''
s['android/widget/TextView.java']='''package android.widget;public class TextView extends android.view.View {public CharSequence text="";public TextView(android.content.Context c){}protected void onDraw(android.graphics.Canvas c){}public void setPadding(int a,int b,int c,int d){}public void setBackground(android.graphics.drawable.GradientDrawable d){}public void setElevation(float v){}public void bringToFront(){}public void setGravity(int v){}public void setTextSize(float v){}public void setTextColor(int v){}public void setTextColor(android.content.res.ColorStateList c){}public void setText(CharSequence v){text=v;}}'''
s['com/android/systemui/volume/VolumeDialogImpl.java']='''package com.android.systemui.volume;public class VolumeDialogImpl {public static class Stream {public int level,levelMax=15;}public static class VolumeRow {public Object view=new android.widget.FrameLayout();public Stream ss=new Stream();}}'''
s['com/zte/feature/volume/MfvVolumeDialogImpl.java']='''package com.zte.feature.volume;import com.android.systemui.volume.VolumeDialogImpl.VolumeRow;import de.robv.android.xposed.*;public class MfvVolumeDialogImpl {public void initRow(VolumeRow r,int a,int b,int c,boolean d,boolean e){XposedBridge.run(this,MfvVolumeDialogImpl.class,"initRow",new Class[]{VolumeRow.class,int.class,int.class,int.class,boolean.class,boolean.class},new Object[]{r,a,b,c,d,e},()->null);}public void updateVolumeRowH(VolumeRow r){XposedBridge.run(this,MfvVolumeDialogImpl.class,"updateVolumeRowH",new Class[]{VolumeRow.class},new Object[]{r},()->null);}}'''
s['com/drdisagree/iconify/xposed/modules/volume/VolumeHookTest.java']='''package com.drdisagree.iconify.xposed.modules.volume;import android.view.View;import android.widget.*;import com.android.systemui.volume.VolumeDialogImpl.VolumeRow;import com.zte.feature.volume.MfvVolumeDialogImpl;public class VolumeHookTest {static void ok(boolean v){if(!v)throw new AssertionError(NubiaVolumePercentage.status());}public static void main(String[] a){ok(NubiaVolumePercentage.install(VolumeHookTest.class.getClassLoader()));var dialog=new MfvVolumeDialogImpl();var row=new VolumeRow();var frame=(FrameLayout)row.view;row.ss.level=7;dialog.initRow(row,0,0,0,false,false);ok(frame.children.isEmpty());NubiaVolumePercentage.update(true);android.os.Handler.drain();ok(frame.children.size()==1);var label=(TextView)frame.children.get(0);ok(label.text.equals("47%")&&label.getVisibility()==View.VISIBLE);row.ss.level=15;dialog.updateVolumeRowH(row);ok(label.text.equals("100%")&&frame.children.size()==1);NubiaVolumePercentage.update(false);android.os.Handler.drain();ok(label.getVisibility()==View.GONE);row.ss.level=0;dialog.updateVolumeRowH(row);NubiaVolumePercentage.update(true);android.os.Handler.drain();ok(label.text.equals("0%")&&frame.children.size()==1);row.ss.levelMax=0;dialog.updateVolumeRowH(row);ok(label.getVisibility()==View.GONE);}}'''
with tempfile.TemporaryDirectory() as d:
 w=Path(d)
 for k,v in s.items():p=w/k;p.parent.mkdir(parents=True,exist_ok=True);p.write_text(v)
 prod=root/'app/src/main/java/com/drdisagree/iconify/xposed/modules/volume'
 subprocess.run(['java','com.sun.tools.javac.Main','-d',d,*map(str,w.rglob('*.java')),str(prod/'NubiaVolumePercentage.java'),str(prod/'NubiaVolumeMath.java')],check=True)
 subprocess.run(['java','-cp',d,'com.drdisagree.iconify.xposed.modules.volume.VolumeHookTest'],check=True)
print('RedMagic volume hooks passed: late enable, live updates, disable, and invalid ranges')
