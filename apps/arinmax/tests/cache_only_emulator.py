#!/usr/bin/env python3
"""Exercise the actual ARINMAX one-tap local cleanup on a disposable emulator.
No permission escalation, ADB cache-clear command or real user files.
"""
import re
import shlex
import subprocess
import time
import xml.etree.ElementTree as ET
from pathlib import Path

PKG = "com.rasaser.free.arinmax"
APK = Path("apps/arinmax/app/build/outputs/apk/debug/app-debug.apk")
OUT = Path("apps/arinmax/build/core-validation")
OUT.mkdir(parents=True, exist_ok=True)
log = []

def adb(*args):
    return subprocess.check_output(["adb", *args], stderr=subprocess.STDOUT, timeout=60).decode(errors="replace").strip()

def run_as(command):
    return adb("shell", f"run-as {PKG} sh -c {shlex.quote(command)}")

def nodes():
    adb("shell", "uiautomator", "dump", "/sdcard/arinmax-ci-window.xml")
    return ET.fromstring(adb("shell", "cat", "/sdcard/arinmax-ci-window.xml")).iter("node")

def wait_button(label, click=False):
    deadline = time.monotonic() + 45
    while time.monotonic() < deadline:
        for node in nodes():
            a = node.attrib
            if a.get("package") != PKG or a.get("text") != label or a.get("clickable") != "true":
                continue
            bounds = list(map(int, re.findall(r"\d+", a["bounds"])))
            if len(bounds) != 4 or bounds[0] >= bounds[2] or bounds[1] >= bounds[3]:
                continue
            if click:
                adb("shell", "input", "tap", str((bounds[0]+bounds[2])//2), str((bounds[1]+bounds[3])//2))
            return
        time.sleep(1)
    raise AssertionError("App button not found: " + label)

def assert_preserved():
    assert run_as("cat files/core-test.keep") == "PRIVATE_SENTINEL"
    assert run_as("cat cache/arinmax-compress-recent.tmp") == "EXPORT_SENTINEL"
    assert run_as("test -L cache/core-link && echo LINK") == "LINK"

try:
    assert re.fullmatch(r"emulator-\d+", adb("get-serialno")), "refusing a physical device"
    assert adb("shell", "getprop", "ro.kernel.qemu") == "1"
    assert adb("shell", "getprop", "ro.build.version.sdk") in {"34", "35"}
    assert adb("shell", "am", "get-current-user") == "0"
    assert PKG not in adb("shell", "pm", "list", "packages", PKG), "requires a fresh emulator"
    assert "Success" in adb("install", str(APK))
    adb("shell", "cmd", "locale", "set-app-locales", PKG, "--user", "0", "--locales", "en-US")
    launch = adb("shell", "am", "start", "-W", "-n", PKG + "/.MainActivity")
    assert "Status: ok" in launch, launch
    wait_button("Continue with limited access", click=True)
    wait_button("Clean")
    log.append("PASS: app reaches main screen without optional permissions or credentials")
    run_as("mkdir -p cache files && printf OLD_SENTINEL > cache/core-old.tmp && printf PRIVATE_SENTINEL > files/core-test.keep && printf FRESH_SENTINEL > cache/core-fresh.tmp && printf EXPORT_SENTINEL > cache/arinmax-compress-recent.tmp && ln -s ../files/core-test.keep cache/core-link && touch -t 202001010000 cache/core-old.tmp")
    assert run_as("cat cache/core-old.tmp") == "OLD_SENTINEL"
    assert run_as("cat cache/core-fresh.tmp") == "FRESH_SENTINEL"
    assert_preserved()
    wait_button("Clean", click=True)
    deadline = time.monotonic() + 45
    while run_as("if test -e cache/core-old.tmp; then echo PRESENT; else echo REMOVED; fi") != "REMOVED":
        assert time.monotonic() < deadline, "one-tap cleanup did not remove stale cache"
        time.sleep(1)
    wait_button("Clean")
    assert_preserved()
    assert run_as("test ! -e cache/core-fresh.tmp && echo REMOVED") == "REMOVED"
    log.append("PASS: one tap removes stale and recent ordinary cache, preserves private files, exports and symlinks")
    wait_button("Clean", click=True)
    time.sleep(3)
    wait_button("Clean")
    assert_preserved()
    log.append("PASS: repeated clean leaves protected sentinels intact")
    log.append("NOT TESTED: Android system-confirmed external cache, widget, OEM devices and expired trial")
except Exception as exc:
    log.append("FAIL: " + repr(exc))
    raise
finally:
    report = "\n".join(log) + "\n"
    (OUT / "cache-only-emulator.txt").write_text(report)
    print(report)
