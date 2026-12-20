"""QR codes for emulator-checks G5 (emulator-checks M17), standard library only: a byte-mode QR encoder (error
correction level M, versions 1 to 40, mask 0), PNG pictures of a QR code, and Google Authenticator's export links
(otpauth-migration://offline?data=…, the protobuf MigrationPayload).

The encoder follows ISO/IEC 18004 as Project Nayuki's reference implementation lays it out: data codewords, Reed-
Solomon blocks, interleaving, function patterns, the zigzag placement, one fixed mask and the format and version bits.
"""

import base64
import urllib.parse
import zlib
import struct

# Level M: error correction codewords per block and number of blocks, by version (index 0 unused).
ECC_PER_BLOCK = [-1, 10, 16, 26, 18, 24, 16, 18, 22, 22, 26, 30, 22, 22, 24, 24, 28, 28, 26, 26, 26, 26, 28, 28, 28,
                 28, 28, 28, 28, 28, 28, 28, 28, 28, 28, 28, 28, 28, 28, 28, 28]
BLOCKS = [-1, 1, 1, 1, 2, 2, 4, 4, 4, 5, 5, 5, 8, 9, 9, 10, 10, 11, 13, 14, 16, 17, 17, 18, 20, 21, 23, 25, 26, 28, 29,
          31, 33, 35, 37, 38, 40, 43, 45, 47, 49]
LEVEL_M = 0             # the format information's bits for level M
MASK = 0


def _raw_modules(ver):
    n = (16 * ver + 128) * ver + 64
    if ver >= 2:
        align = ver // 7 + 2
        n -= (25 * align - 10) * align - 55
        if ver >= 7:
            n -= 36
    return n


def _data_codewords(ver):
    return _raw_modules(ver) // 8 - ECC_PER_BLOCK[ver] * BLOCKS[ver]


def _gf_mul(x, y):
    z = 0
    for i in reversed(range(8)):
        z = (z << 1) ^ ((z >> 7) * 0x11D)
        z ^= ((y >> i) & 1) * x
    return z


def _rs_divisor(degree):
    result = [0] * (degree - 1) + [1]
    root = 1
    for _ in range(degree):
        for j in range(degree):
            result[j] = _gf_mul(result[j], root)
            if j + 1 < degree:
                result[j] ^= result[j + 1]
        root = _gf_mul(root, 0x02)
    return result


def _rs_remainder(data, divisor):
    result = [0] * len(divisor)
    for b in data:
        factor = b ^ result.pop(0)
        result.append(0)
        for i, coef in enumerate(divisor):
            result[i] ^= _gf_mul(coef, factor)
    return result


def _bits(value, n):
    return [(value >> i) & 1 for i in reversed(range(n))]


def matrix(text):
    """The QR code of text (UTF-8, byte mode) as rows of booleans (True is dark), without the quiet zone."""
    data = text.encode("utf-8")
    for ver in range(1, 41):
        cc = 8 if ver <= 9 else 16
        if 4 + cc + 8 * len(data) <= _data_codewords(ver) * 8:
            break
    else:
        raise ValueError("text too long for a QR code")
    capacity = _data_codewords(ver) * 8
    bits = [0, 1, 0, 0] + _bits(len(data), cc)
    for b in data:
        bits += _bits(b, 8)
    bits += [0] * min(4, capacity - len(bits))
    bits += [0] * (-len(bits) % 8)
    codewords = [int("".join(map(str, bits[i:i + 8])), 2) for i in range(0, len(bits), 8)]
    pad = 0xEC
    while len(codewords) < capacity // 8:
        codewords.append(pad)
        pad ^= 0xEC ^ 0x11
    # Blocks with their error correction, interleaved.
    nblocks, ecclen = BLOCKS[ver], ECC_PER_BLOCK[ver]
    raw = _raw_modules(ver) // 8
    nshort = nblocks - raw % nblocks
    shortlen = raw // nblocks
    divisor = _rs_divisor(ecclen)
    blocks, k = [], 0
    for i in range(nblocks):
        dat = codewords[k:k + shortlen - ecclen + (0 if i < nshort else 1)]
        k += len(dat)
        ecc = _rs_remainder(dat, divisor)
        if i < nshort:
            dat = dat + [0]
        blocks.append(dat + ecc)
    final = []
    for i in range(len(blocks[0])):
        for j, blk in enumerate(blocks):
            if i != shortlen - ecclen or j >= nshort:
                final.append(blk[i])
    size = ver * 4 + 17
    mods = [[False] * size for _ in range(size)]
    func = [[False] * size for _ in range(size)]

    def put(x, y, dark):
        mods[y][x] = dark
        func[y][x] = True

    for i in range(size):
        put(6, i, i % 2 == 0)
        put(i, 6, i % 2 == 0)
    for cx, cy in ((3, 3), (size - 4, 3), (3, size - 4)):
        for dy in range(-4, 5):
            for dx in range(-4, 5):
                x, y = cx + dx, cy + dy
                if 0 <= x < size and 0 <= y < size:
                    put(x, y, max(abs(dx), abs(dy)) not in (2, 4))
    if ver > 1:
        n = ver // 7 + 2
        step = (ver * 8 + n * 3 + 5) // (n * 4 - 4) * 2
        pos = list(reversed([size - 7 - i * step for i in range(n - 1)] + [6]))
        for i, a in enumerate(pos):
            for j, b in enumerate(pos):
                if (i == 0 and j == 0) or (i == 0 and j == n - 1) or (i == n - 1 and j == 0):
                    continue
                for dy in range(-2, 3):
                    for dx in range(-2, 3):
                        put(a + dx, b + dy, max(abs(dx), abs(dy)) != 1)

    def format_bits():
        data_ = (LEVEL_M << 3) | MASK
        rem = data_
        for _ in range(10):
            rem = (rem << 1) ^ ((rem >> 9) * 0x537)
        f = ((data_ << 10) | rem) ^ 0x5412
        bit = lambda i: (f >> i) & 1 == 1      # noqa: E731
        for i in range(6):
            put(8, i, bit(i))
        put(8, 7, bit(6))
        put(8, 8, bit(7))
        put(7, 8, bit(8))
        for i in range(9, 15):
            put(14 - i, 8, bit(i))
        for i in range(8):
            put(size - 1 - i, 8, bit(i))
        for i in range(8, 15):
            put(8, size - 15 + i, bit(i))
        put(8, size - 8, True)

    format_bits()                               # reserves the format areas before the data goes in
    if ver >= 7:
        rem = ver
        for _ in range(12):
            rem = (rem << 1) ^ ((rem >> 11) * 0x1F25)
        v = (ver << 12) | rem
        for i in range(18):
            dark = (v >> i) & 1 == 1
            a, b = size - 11 + i % 3, i // 3
            put(a, b, dark)
            put(b, a, dark)
    i = 0
    right = size - 1
    total = len(final) * 8
    while right >= 1:
        if right == 6:
            right = 5
        for vert in range(size):
            for j in range(2):
                x = right - j
                upward = ((right + 1) & 2) == 0
                y = size - 1 - vert if upward else vert
                if not func[y][x] and i < total:
                    mods[y][x] = (final[i >> 3] >> (7 - (i & 7))) & 1 == 1
                    i += 1
        right -= 2
    for y in range(size):
        for x in range(size):
            if not func[y][x] and (x + y) % 2 == 0:     # mask 0
                mods[y][x] = not mods[y][x]
    format_bits()
    return mods


def png(text, scale=8, quiet=4, size=None):
    """A PNG picture (bytes) of the QR code of text: black modules on white with a quiet zone of quiet modules. With
    size, the module scale is the largest that fits a size × size picture, centred."""
    m = matrix(text)
    n = len(m) + 2 * quiet
    if size:
        scale = max(1, size // n)
    side = size or n * scale
    off = (side - n * scale) // 2
    white, black = b"\xff\xff\xff", b"\x00\x00\x00"
    rows = []
    for y in range(side):
        my = (y - off) // scale - quiet
        row = bytearray()
        for x in range(side):
            mx = (x - off) // scale - quiet
            dark = 0 <= my < len(m) and 0 <= mx < len(m) and m[my][mx]
            row += black if dark else white
        rows.append(bytes(row))
    return encode_png(side, side, rows)


def encode_png(w, h, rows):
    raw = b"".join(b"\x00" + r for r in rows)

    def chunk(t, d):
        c = struct.pack(">I", len(d)) + t + d
        return c + struct.pack(">I", zlib.crc32(t + d) & 0xFFFFFFFF)
    return (b"\x89PNG\r\n\x1a\n" + chunk(b"IHDR", struct.pack(">IIBBBBB", w, h, 8, 2, 0, 0, 0))
            + chunk(b"IDAT", zlib.compress(raw, 6)) + chunk(b"IEND", b""))


def scene(text, w=1280, h=960, side=400, cx=0.29, cy=0.51):
    """The picture of the emulator's back camera (F4): the QR code of text, side × side with its quiet zone, on a
    white w × h picture, centred at (cx·w, cy·h). The emulator shows a picture file enlarged and anchored near its
    top left corner (run 48732828722: the preview showed the picture's x 9-733 and y 131-855 of 1280 × 960), so the
    code sits in that part. Without text, white only."""
    rows = [b"\xff\xff\xff" * w for _ in range(h)]
    if text:
        m = matrix(text)
        quiet = 4
        n = len(m) + 2 * quiet
        scale = max(1, side // n)
        x0, y0 = int(cx * w) - n * scale // 2, int(cy * h) - n * scale // 2
        for my, line in enumerate(m):
            dark_row = bytearray(b"\xff\xff\xff" * w)
            for mx, dark in enumerate(line):
                if dark:
                    x = x0 + (mx + quiet) * scale
                    dark_row[3 * x:3 * (x + scale)] = b"\x00\x00\x00" * scale
            for k in range(scale):
                rows[y0 + (my + quiet) * scale + k] = bytes(dark_row)
    return encode_png(w, h, rows)


def blank(size=64):
    """A white PNG without a QR code."""
    return encode_png(size, size, [b"\xff\xff\xff" * size] * size)


# ---------------------------------------------------------------- Google Authenticator exports

def _varint(n):
    out = bytearray()
    while True:
        b = n & 0x7F
        n >>= 7
        out.append(b | 0x80 if n else b)
        if not n:
            return bytes(out)


def _field(number, value):
    if isinstance(value, int):
        return _varint(number << 3) + _varint(value)
    value = value.encode("utf-8") if isinstance(value, str) else value
    return _varint(number << 3 | 2) + _varint(len(value)) + value


ALGORITHMS = {"SHA1": 1, "SHA256": 2, "SHA512": 3, "MD5": 4}
DIGITS = {6: 1, 8: 2}
TYPES = {"HOTP": 1, "TOTP": 2}


def migration(accounts, batch_size=1, batch_index=0, batch_id=1):
    """An otpauth-migration link. accounts: dicts with secret (base32), name, issuer and optionally algorithm
    ("SHA1"), digits (6), type ("TOTP")."""
    payload = b""
    for a in accounts:
        secret = base64.b32decode(a["secret"] + "=" * (-len(a["secret"]) % 8))
        otp = (_field(1, secret) + _field(2, a.get("name", "")) + _field(3, a.get("issuer", ""))
               + _field(4, ALGORITHMS[a.get("algorithm", "SHA1")]) + _field(5, DIGITS.get(a.get("digits", 6), 3))
               + _field(6, TYPES[a.get("type", "TOTP")]))
        payload += _field(1, otp)
    payload += _field(2, 1) + _field(3, batch_size) + _field(4, batch_index) + _field(5, batch_id)
    return "otpauth-migration://offline?data=" + urllib.parse.quote(base64.b64encode(payload).decode(), safe="")
