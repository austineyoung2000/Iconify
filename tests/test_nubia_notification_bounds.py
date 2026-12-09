"""Check lock-screen notification spacing against the clock and fingerprint."""
from pathlib import Path
import subprocess, tempfile
root = Path(__file__).resolve().parents[1]
source = root / 'app/src/main/java/com/drdisagree/reconify/xposed/modules/lockscreen/NubiaNotificationBounds.java'
test = '''package com.drdisagree.reconify.xposed.modules.lockscreen;
public class NotificationBoundsTest {
 static void eq(float actual, float expected) { if (actual != expected) throw new AssertionError(actual + " != " + expected); }
 public static void main(String[] args) {
  eq(NubiaNotificationBounds.contentBottom(500, -1, 0), 500);
  eq(NubiaNotificationBounds.contentBottom(500, 530, 120), 650);
  eq(NubiaNotificationBounds.contentBottom(500, 100, 120), 500);
  eq(NubiaNotificationBounds.contentBottom(500, 530, 0), 500);
  eq(NubiaNotificationBounds.topPadding(150, 0, 500, 10), 510);
  eq(NubiaNotificationBounds.topPadding(150, 0, NubiaNotificationBounds.contentBottom(500, 530, 120), 10), 660);
  eq(NubiaNotificationBounds.topPadding(600, 0, 500, 10), 600);
  eq(NubiaNotificationBounds.topPadding(100, 100, 500, 10), 410);
  eq(NubiaNotificationBounds.available(900, 100, 410, 1000, 10), 480);
  eq(NubiaNotificationBounds.available(300, 100, 410, 1000, 10), 300);
  eq(NubiaNotificationBounds.available(900, 100, 910, 1000, 10), 0);
  eq(NubiaNotificationBounds.available(900, 100, 410, 0, 10), 0);
 }
}'''
with tempfile.TemporaryDirectory() as tmp:
 p = Path(tmp) / 'NotificationBoundsTest.java'; p.write_text(test)
 subprocess.run(['java', 'com.sun.tools.javac.Main', '-d', tmp, str(source), str(p)], check=True)
 subprocess.run(['java', '-cp', tmp, 'com.drdisagree.reconify.xposed.modules.lockscreen.NotificationBoundsTest'], check=True)
print('Notification bounds passed: clock, fingerprint, limited space and missing fingerprint')
