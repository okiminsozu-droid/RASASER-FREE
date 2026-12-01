"""Validate native engine presence and 16 KiB ELF segment alignment."""
import struct
import sys
import zipfile

def alignment_ok(data):
    if data[:4] != b"\x7fELF":
        return False
    endian = "<" if data[5] == 1 else ">"
    if data[4] == 2:
        phoff = struct.unpack_from(endian + "Q", data, 32)[0]
        entsize, count = struct.unpack_from(endian + "HH", data, 54)
        align_offset, fmt = 48, "Q"
    elif data[4] == 1:
        phoff = struct.unpack_from(endian + "I", data, 28)[0]
        entsize, count = struct.unpack_from(endian + "HH", data, 42)
        align_offset, fmt = 28, "I"
    else:
        return False
    alignments = []
    for i in range(count):
        offset = phoff + i * entsize
        if struct.unpack_from(endian + "I", data, offset)[0] == 1:
            alignments.append(struct.unpack_from(endian + fmt, data, offset + align_offset)[0])
    return bool(alignments) and all(a >= 16384 for a in alignments)

with zipfile.ZipFile(sys.argv[1]) as apk:
    names = set(apk.namelist())
    for abi in ("arm64-v8a", "armeabi-v7a", "x86_64"):
        for library in ("libvlc.so", "libvlcjni.so"):
            path = f"lib/{abi}/{library}"
            if path not in names:
                raise SystemExit(f"Missing bundled native engine: {path}")
    failures = []
    for name in sorted(names):
        if name.startswith(("lib/arm64-v8a/", "lib/x86_64/")) and name.endswith(".so"):
            ok = alignment_ok(apk.read(name))
            print(name, "OK" if ok else "FAIL")
            if not ok:
                failures.append(name)
    if failures:
        raise SystemExit("16 KiB ELF alignment failed: " + ", ".join(failures))
