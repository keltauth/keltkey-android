#!/usr/bin/env python3
"""Make otpauth-migration:// test links for the import-confirmation device checks.

Usage: python3 docs/scripts/mklink.py > links.txt
Open a link on the phone with:
    adb shell "am start -a android.intent.action.VIEW -d '<link>'"

Every link holds the RFC 6238 test secret "12345678901234567890", never a real key.
See .kiro/specs/import-confirmation/device-test.md for the checks that use them.
"""
import base64, urllib.parse
def varint(n):
    out = b""
    while True:
        b, n = n & 0x7F, n >> 7
        if n: out += bytes([b | 0x80])
        else: return out + bytes([b])
def ld(f, data): return varint(f << 3 | 2) + varint(len(data)) + data
def vi(f, n): return varint(f << 3) + varint(n)
SEED = b"12345678901234567890"
def acc(name, issuer, secret=SEED, alg=1, digits=1, typ=2):
    return ld(1, ld(1, secret) + ld(2, name.encode()) + ld(3, issuer.encode()) + vi(4, alg) + vi(5, digits) + vi(6, typ))
def link(accounts, size=1, index=0, batch=0):
    p = b"".join(accounts) + vi(3, size) + vi(4, index) + (vi(5, batch) if batch else b"")
    return "otpauth-migration://offline?data=" + urllib.parse.quote(base64.b64encode(p).decode(), safe="")
MIX = [acc("alpha@example.com", "Alpha"), acc("beta@example.com", "Beta", alg=2, digits=2),
       acc("counter", "Counter", typ=1), acc("md5", "Weird", alg=4), acc("nine", "Nine", digits=3),
       acc("short", "Short", secret=b"1234"), acc("mystery", "Mystery", typ=0)]
print("MIX", link(MIX))
print("NONE", link(MIX[2:]))
print("P1", link([acc("one", "PartOne")], size=2, index=0, batch=77))
print("P2", link([acc("two", "PartTwo")], size=2, index=1, batch=77))
print("OTHER", link([acc("other", "OtherExport")], size=1, index=0, batch=88))
