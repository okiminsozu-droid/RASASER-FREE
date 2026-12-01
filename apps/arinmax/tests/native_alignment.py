#!/usr/bin/env python3
"""Inspect every packaged native ELF without running untrusted binaries."""
import struct, sys, zipfile
from pathlib import Path

def inspect_elf(data):
    if data[:4] != b'\x7fELF':
        raise ValueError("not ELF")
    cls, encoding = data[4], data[5]
    if cls not in (1, 2) or encoding not in (1, 2):
        raise ValueError("invalid ELF identification")
    endian = "<" if encoding == 1 else ">"
    eh = struct.unpack_from(endian + ("HHIIIIIHHHHHH" if cls == 1 else "HHIQQQIHHHHHH"), data, 16)
    phoff, phsize, phnum = eh[4], eh[8], eh[9]
    fmt = endian + ("IIIIIIII" if cls == 1 else "IIQQQQQQ")
    if phsize < struct.calcsize(fmt) or phnum == 0 or phoff + phsize * phnum > len(data):
        raise ValueError("invalid program headers")
    loads = []
    for i in range(phnum):
        p = struct.unpack_from(fmt, data, phoff + i * phsize)
        if p[0] != 1:
            continue
        offset, vaddr, align = (p[1], p[2], p[7]) if cls == 1 else (p[2], p[3], p[7])
        loads.append((align, (vaddr-offset) % 16384 == 0))
    if not loads:
        raise ValueError("no load segments")
    return all(a >= 16384 and ok for a, ok in loads), [hex(a) for a, _ in loads]

def main():
    failures, count = [], 0
    with zipfile.ZipFile(Path(sys.argv[1])) as apk:
        for name in sorted(apk.namelist()):
            if not (name.startswith("lib/") and name.endswith(".so")):
                continue
            count += 1
            try:
                ok, align = inspect_elf(apk.read(name))
                print(("PASS" if ok else "FAIL"), name, "PT_LOAD", ",".join(align))
                if not ok:
                    failures.append(name)
            except (ValueError, struct.error, IndexError) as exc:
                print("FAIL", name, exc)
                failures.append(name)
    print(f"Native libraries: {count}; alignment failures: {len(failures)}")
    if failures:
        raise SystemExit(1)

if __name__ == "__main__":
    main()
