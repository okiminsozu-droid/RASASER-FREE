#!/usr/bin/env python3
"""Verify Android's real shell cache trim on a disposable API 34/35 emulator.
This is not a Shizuku binder or OEM test. No physical device or real user data.
Run only after cache_only_emulator.py has installed the exact debug APK.
"""
import re
import shlex
import subprocess
from pathlib import Path
PKG = "com.rasaser.free.arinmax"
OUT = Path("apps/arinmax/build/core-validation")
OUT.mkdir(parents=True, exist_ok=True)
report = []
def adb(*args):
    return subprocess.check_output(["adb", *args], stderr=subprocess.STDOUT, timeout=120).decode(errors="replace").strip()
def app(command):
    return adb("shell", f"run-as {PKG} sh -c {shlex.quote(command)}")
def free_data():
    return int(adb("shell", "df", "-k", "/data").splitlines()[-1].split()[3]) * 1024
try:
    assert re.fullmatch(r"emulator-\d+", adb("get-serialno"))
    assert adb("shell", "getprop", "ro.kernel.qemu") == "1"
    api = adb("shell", "getprop", "ro.build.version.sdk")
    assert api in {"34", "35"}
    assert adb("shell", "am", "get-current-user") == "0"
    assert adb("shell", "id", "-u") == "2000", "must exercise actual shell UID, not root"
    assert re.findall(r"UserInfo\{(\d+):", adb("shell", "pm", "list", "users")) == ["0"]
    adb("shell", "am", "force-stop", PKG)
    # Explicit disposable fixture only. Do not create storage pressure with a huge file.
    app("mkdir -p cache files && printf KEEP_PRIVATE > files/trim-test.keep && dd if=/dev/zero of=cache/trim-fixture.bin bs=1048576 count=64")
    before = int(app("stat -c %s cache/trim-fixture.bin"))
    assert before == 64 * 1024 * 1024
    free = free_data()
    requested = 256 * 1024 * 1024
    target = free + requested
    assert free > requested * 2, "emulator lacks safe free-space margin"
    report.append(f"API {api}; shell UID 2000; before={before}; target={target}")
    output = adb("shell", "pm", "trim-caches", str(target), "internal")
    report.append(f"Command response: {output!r}")
    after = int(app("if test -f cache/trim-fixture.bin; then stat -c %s cache/trim-fixture.bin; else echo 0; fi"))
    report.append(f"Fixture before={before}; after={after}; net={before-after}")
    assert app("cat files/trim-test.keep") == "KEEP_PRIVATE", "private file was not preserved"
    assert app("cat files/core-test.keep") == "PRIVATE_SENTINEL", "prior private file was not preserved"
    assert after < before, "system trim returned without reducing test cache"
    report.append("PASS: actual shell cache reduction and private-file preservation")
    report.append("NOT TESTED: Shizuku IPC permission and binding, Vivo/other OEMs, remaining per-app cache")
except Exception as exc:
    report.append("FAIL: " + repr(exc))
    raise
finally:
    (OUT / "system-trim-emulator.txt").write_text("\n".join(report) + "\n")
    print("\n".join(report))
