"""Exercise native RedMagic widget master and individual toggles against vendor-shaped views."""
from pathlib import Path
import subprocess,tempfile
root=Path(__file__).resolve().parents[1]
base=root/'tests/test_nubia_qs_elements_media.py';ns={'__file__':str(base)}
exec(base.read_text().rsplit('with tempfile.TemporaryDirectory()',1)[0],ns)
s=ns['s']
s['de/robv/android/xposed/XposedHelpers.java']=s['de/robv/android/xposed/XposedHelpers.java'][:-1]+'''public static int getIntField(Object o,String n){return ((Number)getObjectField(o,n)).intValue();}}'''
for k in list(s):
 if k.startswith('com/'):del s[k]
s['android/view/ViewTreeObserver.java']='''package android.view;public class ViewTreeObserver {public interface OnPreDrawListener{boolean onPreDraw();}public java.util.ArrayList<OnPreDrawListener> listeners=new java.util.ArrayList<>();public boolean isAlive(){return true;}public void addOnPreDrawListener(OnPreDrawListener l){listeners.add(l);}public void removeOnPreDrawListener(OnPreDrawListener l){listeners.remove(l);}public void draw(){for(var l:new java.util.ArrayList<>(listeners))l.onPreDraw();}}'''
s['android/view/View.java']=s['android/view/View.java'].replace('public static final int VISIBLE=0,INVISIBLE=4;','public static final int VISIBLE=0,INVISIBLE=4,GONE=8;').replace('public boolean attached=true;','public android.view.ViewTreeObserver tree=new android.view.ViewTreeObserver();public android.view.ViewTreeObserver getViewTreeObserver(){return tree;}public boolean attached=true;')
s['android/view/View.java']=s['android/view/View.java'].replace('public boolean attached=true;', 'public void getLocationOnScreen(int[] a){a[0]=0;a[1]=0;}public View getRootView(){return this;}public boolean attached=true;')
s['android/view/ViewGroup.java']='''package android.view;public class ViewGroup extends View {public java.util.ArrayList<View> children=new java.util.ArrayList<>();public void add(View v){children.add(v);}public int getChildCount(){return children.size();}public View getChildAt(int i){return children.get(i);}}'''
s['com/zte/mifavor/keyguard/settings/LockScreenClockStyleItem.java']='''package com.zte.mifavor.keyguard.settings;public class LockScreenClockStyleItem extends android.view.ViewGroup {public int mScene=1;}'''
s['com/zte/mifavor/keyguard/KeyguardStatusView.java']='''package com.zte.mifavor.keyguard;import de.robv.android.xposed.*;public class KeyguardStatusView extends android.view.ViewGroup {public com.zte.mifavor.keyguard.settings.LockScreenClockStyleItem mClockLayout=new com.zte.mifavor.keyguard.settings.LockScreenClockStyleItem();public void onAttachedToWindow(){XposedBridge.run(this,KeyguardStatusView.class,"onAttachedToWindow",new Class[]{},new Object[]{},()->null);}public void updateClockView(int n){XposedBridge.run(this,KeyguardStatusView.class,"updateClockView",new Class[]{int.class},new Object[]{n},()->null);}}'''
s['com/zte/feature/keyguardwidget/KeyguardWidgetContainer.java']='''package com.zte.feature.keyguardwidget;public class KeyguardWidgetContainer extends android.view.ViewGroup {}'''
for name in ('WeatherWidgetViewTypeOne','AlarmWidgetViewTypeTwo','BatteryWidgetView'):
 s['com/zte/feature/keyguardwidget/'+name+'.java']='package com.zte.feature.keyguardwidget;public class '+name+' extends android.view.ViewGroup {}'
s['com/drdisagree/iconify/xposed/modules/lockscreen/NubiaWidgetDock.java']='''package com.drdisagree.iconify.xposed.modules.lockscreen;public class NubiaWidgetDock {public static final NubiaWidgetDock INSTANCE=new NubiaWidgetDock();public void install(ClassLoader l){}public void setEnabled(boolean v){}public void setHost(android.view.View v){}public void setNative(android.view.View v){}}'''
s['com/drdisagree/iconify/xposed/modules/lockscreen/WidgetTest.java']='''package com.drdisagree.iconify.xposed.modules.lockscreen;import com.zte.mifavor.keyguard.*;import com.zte.feature.keyguardwidget.*;import android.view.View;public class WidgetTest {static void ok(boolean v){if(!v)throw new AssertionError(NubiaLockscreenWidgets.status());}public static void main(String[] a){NubiaLockscreenWidgets.install(WidgetTest.class.getClassLoader());ok(!NubiaLockscreenWidgets.status().contains("install:"));var host=new KeyguardStatusView();var row=new KeyguardWidgetContainer();var w=new WeatherWidgetViewTypeOne();var al=new AlarmWidgetViewTypeTwo();var b=new BatteryWidgetView();row.add(w);row.add(al);row.add(b);host.mClockLayout.add(row);host.onAttachedToWindow();host.tree.draw();ok(row.getVisibility()==View.GONE&&w.getVisibility()==View.GONE&&al.getVisibility()==View.GONE&&b.getVisibility()==View.GONE);row.setVisibility(View.VISIBLE);ok(row.getVisibility()==View.GONE);
 NubiaLockscreenWidgets.update(true,true,false,false);android.os.Handler.drain();ok(row.getVisibility()==View.VISIBLE&&w.getVisibility()==View.VISIBLE&&al.getVisibility()==View.GONE&&b.getVisibility()==View.GONE);
 NubiaLockscreenWidgets.update(true,false,true,true);android.os.Handler.drain();ok(row.getVisibility()==View.VISIBLE&&w.getVisibility()==View.GONE&&al.getVisibility()==View.VISIBLE&&b.getVisibility()==View.VISIBLE);
 NubiaLockscreenWidgets.update(true,false,false,false);android.os.Handler.drain();ok(row.getVisibility()==View.GONE);NubiaLockscreenWidgets.update(false,true,true,true);android.os.Handler.drain();ok(row.getVisibility()==View.GONE&&w.getVisibility()==View.GONE);
 NubiaLockscreenWidgets.update(true,true,true,true);android.os.Handler.drain();ok(row.getVisibility()==View.VISIBLE&&w.getVisibility()==View.VISIBLE&&al.getVisibility()==View.VISIBLE&&b.getVisibility()==View.VISIBLE);
}}'''
with tempfile.TemporaryDirectory() as d:
 w=Path(d)
 for k,v in s.items():p=w/k;p.parent.mkdir(parents=True,exist_ok=True);p.write_text(v)
 prod=root/'app/src/main/java/com/drdisagree/iconify/xposed/modules/lockscreen/NubiaLockscreenWidgets.java'
 subprocess.run(['java','com.sun.tools.javac.Main','-d',d,*[str(p) for p in w.rglob('*.java')],str(prod)],check=True)
 subprocess.run(['java','-cp',d,'com.drdisagree.iconify.xposed.modules.lockscreen.WidgetTest'],check=True)
print('RedMagic lockscreen widgets passed: master gating, independent toggles, native updates and restoration')
