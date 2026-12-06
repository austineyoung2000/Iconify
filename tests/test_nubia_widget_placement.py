"""Exercise screen-coordinate widget placement around fingerprint and shortcuts."""
from pathlib import Path
import subprocess, tempfile
root = Path(__file__).resolve().parents[1]
source = root / 'app/src/main/java/com/drdisagree/iconify/xposed/modules/lockscreen/NubiaWidgetPlacement.java'
test = '''package com.drdisagree.iconify.xposed.modules.lockscreen;
public class WidgetPlacementTest {
 static void ok(boolean value){if(!value)throw new AssertionError();}
 public static void main(String[] args){
  var full = NubiaWidgetPlacement.fit(1000, 1800, 2200, 20, 800, 200, .75f);
  ok(full != null && full.left == 100 && full.top == 1820 && full.height == 200 && full.scale == 1f);
  var scaled = NubiaWidgetPlacement.fit(1000, 1800, 2000, 20, 800, 200, .75f);
  ok(scaled != null && scaled.top >= 1820 && scaled.top + scaled.height <= 1980 && scaled.scale == .8f);
  ok(NubiaWidgetPlacement.fit(1000, 1800, 1950, 20, 800, 200, .75f) == null);
  ok(NubiaWidgetPlacement.fit(1000, 0, 2000, 20, 800, 200, .75f) == null);
  ok(NubiaWidgetPlacement.fit(1000, 1800, 0, 20, 800, 200, .75f) == null);
  ok(NubiaWidgetPlacement.fit(1000, 1800, 2200, 20, 0, 200, .75f) == null);
  ok(NubiaWidgetPlacement.fit(1000, 1800, 2200, 20, 800, 200, Float.NaN) == null);
 }
}'''
with tempfile.TemporaryDirectory() as tmp:
 p = Path(tmp) / 'WidgetPlacementTest.java'; p.write_text(test)
 subprocess.run(['java', 'com.sun.tools.javac.Main', '-d', tmp, str(source), str(p)], check=True)
 subprocess.run(['java', '-cp', tmp, 'com.drdisagree.iconify.xposed.modules.lockscreen.WidgetPlacementTest'], check=True)
print('Widget placement passed: sensor and shortcut clearance, scaling and no-space cases')
