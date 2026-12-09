"""Exercise native-clock/widget ancestry selection using Android-shaped view stubs."""
from pathlib import Path
import subprocess,tempfile
root=Path(__file__).resolve().parents[1]
sources={
'android/view/View.java':'''package android.view;public class View {public static final int GONE=8;public int visibility;public int getVisibility(){return visibility;}public ViewGroup parent;public ViewGroup.LayoutParams params=new ViewGroup.MarginLayoutParams();public Object getParent(){return parent;}public ViewGroup.LayoutParams getLayoutParams(){return params;}}''',
'android/view/ViewGroup.java':'''package android.view;public class ViewGroup extends View {public static class LayoutParams{}public static class MarginLayoutParams extends LayoutParams{}public java.util.ArrayList<View> children=new java.util.ArrayList<>();public void add(View v){children.add(v);v.parent=this;}public int indexOfChild(View v){return children.indexOf(v);}public int getChildCount(){return children.size();}public View getChildAt(int i){return children.get(i);}}''',
'android/widget/LinearLayout.java':'''package android.widget;public class LinearLayout extends android.view.ViewGroup {public static final int VERTICAL=1;public int orientation=1;public int getOrientation(){return orientation;}}''',
'com/drdisagree/reconify/xposed/modules/lockscreen/ReflowTest.java':'''package com.drdisagree.reconify.xposed.modules.lockscreen;import android.view.*;import android.widget.*;import java.util.*;public class ReflowTest {static void ok(boolean x){if(!x)throw new AssertionError();}public static void main(String[] x){
 var item=new LinearLayout();var nativeClock=new LinearLayout();item.add(nativeClock);var clockRow=new ViewGroup();var dateRow=new View();var status=new LinearLayout();nativeClock.add(clockRow);nativeClock.add(dateRow);nativeClock.add(status);var hours=new View();var minutes=new View();clockRow.add(hours);clockRow.add(minutes);var nested=new ViewGroup();var widget=new View();status.add(nested);nested.add(widget);
 ok(NubiaClockReflow.widgetBranch(widget,List.of(hours,minutes,dateRow),item)==status);
 var otherItem=new LinearLayout();var clock=new View();var direct=new View();otherItem.add(clock);otherItem.add(direct);ok(NubiaClockReflow.widgetBranch(direct,List.of(clock),otherItem)==direct);
 var reversed=new LinearLayout();var before=new View();var after=new View();reversed.add(before);reversed.add(after);ok(NubiaClockReflow.widgetBranch(before,List.of(after),reversed)==null);
 otherItem.orientation=0;ok(NubiaClockReflow.widgetBranch(direct,List.of(clock),otherItem)==null);
 ok(NubiaClockReflow.positionedWidgetBranch(direct,List.of(clock),733,650)==direct);
 ok(NubiaClockReflow.positionedWidgetBranch(direct,List.of(clock),600,650)==null);
 var unsafe=new LinearLayout();var partInside=new View();unsafe.add(partInside);otherItem.add(unsafe);
 ok(NubiaClockReflow.positionedWidgetBranch(unsafe,List.of(partInside),733,650)==null);
 int extra=0;
 for(int i=0;i<12;i++) extra=NubiaClockReflow.adjustedWidgetMargin(extra,733+(extra/2),833,0);
 ok(733+extra/2>=832 && 733+extra/2<=834);
 ok(NubiaClockReflow.adjustedWidgetMargin(50,800,700,0)==0);
 otherItem.children.remove(unsafe);
 ok(!NubiaClockReflow.canExpandNative(otherItem,clock));direct.visibility=View.GONE;ok(NubiaClockReflow.canExpandNative(otherItem,clock));
 otherItem.orientation=1;direct.visibility=0;ok(NubiaClockReflow.canExpandNative(otherItem,clock));
 ok(NubiaClockReflow.widgetBranch(widget,List.of(new View()),item)==null);
}}'''
}
with tempfile.TemporaryDirectory() as d:
 w=Path(d)
 for name,content in sources.items():p=w/name;p.parent.mkdir(parents=True,exist_ok=True);p.write_text(content)
 prod=root/'app/src/main/java/com/drdisagree/reconify/xposed/modules/lockscreen/NubiaClockReflow.java'
 subprocess.run(['java','com.sun.tools.javac.Main','-d',d,*[str(p) for p in w.rglob('*.java')],str(prod)],check=True)
 subprocess.run(['java','-cp',d,'com.drdisagree.reconify.xposed.modules.lockscreen.ReflowTest'],check=True)
print('Lockscreen reflow passed: nested and sibling widgets, sibling order and unsupported parents')
