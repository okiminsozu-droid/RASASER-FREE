import hashlib
import json
import pathlib
import sys
import zipfile

apk = pathlib.Path(sys.argv[1])
report = {"apk_bytes": apk.stat().st_size, "sha256": hashlib.file_digest(apk.open("rb"), "sha256").hexdigest(), "native_libraries": {}}
with zipfile.ZipFile(apk) as z:
    for item in z.infolist():
        if item.filename.startswith("lib/") and item.filename.endswith(".so"):
            _, abi, name = item.filename.split("/", 2)
            group = report["native_libraries"].setdefault(abi, {"uncompressed_bytes": 0, "stored_bytes": 0, "files": []})
            group["uncompressed_bytes"] += item.file_size
            group["stored_bytes"] += item.compress_size
            group["files"].append(name)
    report["contains_test_media"] = any(n.startswith("assets/smoke-") or n in {"assets/tone.mp3", "assets/sample.mp4"} for n in z.namelist())
    if report["contains_test_media"]:
        raise SystemExit("Test fixture leaked into production APK")
print(json.dumps(report, indent=2, sort_keys=True))
