#!/usr/bin/env python3
"""Disposable CI emulator only. Test synthetic cache and private-data sentinels.
This validates Android's cache-only command, NOT the app's wireless ADB pairing.
"""
import re, shlex, subprocess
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

try:
    serial = adb("get-serialno")
    assert re.fullmatch(r"emulator-\d+", serial), "refusing a physical device"
    assert adb("shell", "getprop", "ro.kernel.qemu") == "1", "not a disposable emulator"
    assert adb("shell", "getprop", "ro.build.version.sdk") == "35"
    assert adb("shell", "am", "get-current-user") == "0"
    assert PKG not in adb("shell", "pm", "list", "packages", PKG), "requires a fresh emulator"
    assert "Success" in adb("install", str(APK))
    help_text = adb("shell", "pm", "help")
    assert re.search(r"(?m)^\s*clear\s+[^\r\n]*--cache-only[^\r\n]*PACKAGE\s*$", help_text), "cache-only not advertised"
    run_as("mkdir -p cache files && printf CACHE_SENTINEL > cache/core-test.tmp && printf PRIVATE_SENTINEL > files/core-test.keep")
    assert run_as("cat cache/core-test.tmp") == "CACHE_SENTINEL"
    assert run_as("cat files/core-test.keep") == "PRIVATE_SENTINEL"
    log.append("PASS: synthetic cache and private data created")
    result = adb("shell", "pm", "clear", "--user", "0", "--cache-only", PKG)
    assert result == "Success", result
    assert run_as("if test -e cache/core-test.tmp; then echo PRESENT; else echo REMOVED; fi") == "REMOVED"
    assert run_as("cat files/core-test.keep") == "PRIVATE_SENTINEL"
    log.append("PASS: cache removed; private data retained")
    launch = adb("shell", "am", "start", "-W", "-n", PKG + "/.MainActivity")
    assert "Error" not in launch
    assert "Status: ok" in launch, launch
    log.append("PASS: app launches after cache-only action")
    log.append("NOT TESTED: wireless pairing, OEM devices, widget advanced cleanup")
except Exception as exc:
    log.append("FAIL: " + repr(exc))
    raise
finally:
    text = "\n".join(log) + "\n"
    (OUT / "cache-only-emulator.txt").write_text(text)
    print(text)
