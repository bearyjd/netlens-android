"""Fails unless every arm64 library in an APK has all LOAD segments aligned for 16 KB pages.

Loading alone does not show this: the Android 15 linker accepts some 4 KB layouts, which then crash
when their code runs.
"""
import struct
import sys
import zipfile

PREFIX = "lib/arm64-v8a/"
PT_LOAD = 1
failed = False
with zipfile.ZipFile(sys.argv[1]) as apk:
    names = [n for n in apk.namelist() if n.startswith(PREFIX) and n.endswith(".so")]
    for name in names:
        elf = apk.read(name)
        if elf[:5] != b"\x7fELF\x02":
            sys.exit(f"FAIL {name} is not a 64-bit ELF file")
        offset, = struct.unpack_from("<Q", elf, 32)
        size, count = struct.unpack_from("<HH", elf, 54)
        headers = [struct.unpack_from("<IIQQQQQQ", elf, offset + i * size) for i in range(count)]
        aligns = [h[7] for h in headers if h[0] == PT_LOAD]
        ok = bool(aligns) and all(a >= 0x4000 and a % 0x4000 == 0 for a in aligns)
        failed |= not ok
        print("PASS" if ok else "FAIL", f"{name[len(PREFIX):]} segment alignment :: {[hex(a) for a in aligns]}")
if not names:
    sys.exit("FAIL no arm64 libraries in the APK")
sys.exit(failed)
