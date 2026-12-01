#!/usr/bin/env python3
"""Non-destructive first-launch smoke tests on a disposable Android emulator."""
import subprocess, time, re, xml.etree.ElementTree as ET
from pathlib import Path
PKG="com.rasaser.free.arinmax"
OUT=Path("apps/arinmax/build/smoke");OUT.mkdir(parents=True,exist_ok=True)
def adb(*args):
    return subprocess.check_output(["adb",*args],stderr=subprocess.STDOUT,timeout=45).decode(errors="replace")
def tree():
    adb("shell","uiautomator","dump","/sdcard/arinmax-ui.xml")
    return ET.fromstring(adb("shell","cat","/sdcard/arinmax-ui.xml"))
def find(label,scroll=False,attempts=10):
    for _ in range(attempts):
        try:
            for n in tree().iter("node"):
                if n.get("text")==label or n.get("content-desc")==label:
                    bounds=[int(x) for x in re.findall(r"\d+",n.get("bounds",""))]
                    if len(bounds)==4 and bounds[2]>bounds[0] and bounds[3]>bounds[1]:return bounds
        except (ET.ParseError,subprocess.SubprocessError):pass
        if scroll:
            size=adb("shell","wm","size")
            w,h=map(int,re.findall(r"(\d+)x(\d+)",size)[-1])
            adb("shell","input","swipe",str(w//2),str(h*3//4),str(w//2),str(h//3),"350")
        time.sleep(.8)
    raise AssertionError("Missing UI: "+label)
def tap(label,scroll=False):
    x,y,x2,y2=find(label,scroll)
    adb("shell","input","tap",str((x+x2)//2),str((y+y2)//2));time.sleep(.7)
def back():
    adb("shell","input","keyevent","4");time.sleep(.7)
def shot(name):
    (OUT/(name+".xml")).write_text(ET.tostring(tree(),encoding="unicode"))
    (OUT/(name+".png")).write_bytes(subprocess.check_output(["adb","exec-out","screencap","-p"],timeout=20))
def launch():
    result=adb("shell","am","start","-W","-n",PKG+"/.MainActivity")
    assert "Error" not in result,result
    time.sleep(2)
try:
    adb("install","-r","apps/arinmax/app/build/outputs/apk/debug/app-debug.apk")
    adb("shell","pm","clear",PKG)
    adb("logcat","-c")
    launch()
    # Explicitly select English in the app instead of assuming emulator locale.
    tap("Language");tap("English")
    find("Initial permissions")
    shot("01-permissions")
    tap("Continue with limited access",True)
    find("Scan")
    shot("02-home")
    tap("Scan")
    find("Scan results")
    shot("03-categories")
    # Empty emulator inventory is acceptable; category and selection controls must still exist.
    for _ in range(4):
        try:
            for n in tree().iter("node"):
                if (n.get("text") or "").startswith("All accessible files"):
                    bounds=[int(x) for x in re.findall(r"\\d+",n.get("bounds",""))]
                    if len(bounds)==4:
                        adb("shell","input","tap",str((bounds[0]+bounds[2])//2),str((bounds[1]+bounds[3])//2))
                        time.sleep(.7);break
            else:
                time.sleep(1);continue
            break
        except (ET.ParseError,subprocess.SubprocessError):time.sleep(1)
    find("Select all")
    shot("04-selection")
    back()
    find("Scan")
    find("Scan results",True)
    shot("04b-retained-results")
    tap("Settings",True)
    find("Premium settings",True)
    shot("05-settings")
    back()
    find("Scan")
    tap("Language");tap("Türkçe")
    find("Tara")
    shot("06-turkish")
    adb("shell","am","force-stop",PKG);launch()
    find("Tara")
    shot("07-relaunch")
    print("PASS: install, limited access, simplified scan, category list, selection controls, settings, Turkish and relaunch")
finally:
    logs=adb("logcat","-d","-s","AndroidRuntime:E")
    (OUT/"android-runtime.txt").write_text(logs)
    if re.search(r"Process: "+re.escape(PKG)+r"(?:,|\s)",logs):
        raise AssertionError("ARINMAX runtime crash; see android-runtime.txt")
