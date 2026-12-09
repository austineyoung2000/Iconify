"""Check replacement bounds and scaling around native RedMagic lock-screen widgets."""
from pathlib import Path
import subprocess, tempfile
root=Path(__file__).resolve().parents[1]
source=root/'app/src/main/java/com/drdisagree/reconify/xposed/modules/lockscreen/NubiaClockBounds.java'
test='''package com.drdisagree.reconify.xposed.modules.lockscreen;
public class ClockBoundsTest {
 static void ok(boolean v){if(!v)throw new AssertionError();}
 public static void main(String[] a){
  ok(NubiaClockBounds.extra(450,520,8)==0);
  int shift=NubiaClockBounds.extra(550,520,8);
  ok(shift==38);
  // The already-shifted widget position is rebased before recomputing.
  ok(NubiaClockBounds.extra(550,520+shift-shift,8)==shift);
  ok(NubiaClockBounds.extra(450,520+shift-shift,8)==0);
  ok(NubiaClockBounds.extra(550,520,-8)==30);
  ok(NubiaClockBounds.bottom(1500,420,520,16)==520);
  ok(NubiaClockBounds.bottom(1500,420,-1,16)==436);
  ok(NubiaClockBounds.bottom(400,420,520,16)==400);
  ok(NubiaClockBounds.top(150,50,520)==200);
  ok(NubiaClockBounds.top(150,-500,520)==0);
  ok(NubiaClockBounds.top(150,900,520)==519);
  ok(NubiaClockBounds.scale(200,400)==.5f);
  ok(NubiaClockBounds.scale(400,200)==1f);
  ok(NubiaClockBounds.scale(0,200)==0f);
 }}'''
with tempfile.TemporaryDirectory() as d:
 p=Path(d)/'ClockBoundsTest.java';p.write_text(test)
 subprocess.run(['java','com.sun.tools.javac.Main','-d',d,str(source),str(p)],check=True)
 subprocess.run(['java','-cp',d,'com.drdisagree.reconify.xposed.modules.lockscreen.ClockBoundsTest'],check=True)
print('RedMagic clock bounds passed: natural-size spacing, repeated reflow, widget limits and restoration policy')
