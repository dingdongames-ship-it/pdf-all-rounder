#!/usr/bin/env python3
"""Robust PNG top-left pixel check supporting all color types (incl. palette
and 1/2/4-bit depths). Reports any bitmap violating AAPT's launcher-icon rule:
top-left pixel must be opaque white or transparent."""
import os
import struct
import sys
import zlib

RES_ROOT = os.path.join("app", "src", "main", "res")

def decode_png(path):
    with open(path, "rb") as f:
        data = f.read()
    if not data.startswith(b"\x89PNG\r\n\x1a\n"):
        return None
    pos = 8
    w = h = bitd = ct = None
    palette = None
    idat = b""
    while pos < len(data):
        length = struct.unpack(">I", data[pos:pos+4])[0]
        ctype = data[pos+4:pos+8]
        chunk = data[pos+8:pos+8+length]
        pos += 12 + length
        if ctype == b"IHDR":
            w, h, bitd, ct = struct.unpack(">IIBB", chunk[:10])
        elif ctype == b"PLTE":
            palette = chunk
        elif ctype == b"IDAT":
            idat += chunk
    if w is None:
        return None
    raw = zlib.decompress(idat)

    channels = {0: 1, 2: 3, 3: 1, 4: 2, 6: 4}.get(ct)
    if channels is None:
        return None
    bytes_per_px = max(1, bitd // 8) * channels
    stride = ((w * bitd * channels) + 7) // 8
    rows = []
    pos = 0
    prev = None
    for _ in range(h):
        ft = raw[pos]
        row = raw[pos+1:pos+1+stride]
        pos += 1 + stride
        out = bytearray(row)
        bpp = max(1, (bitd * channels) // 8)
        # expand to bytes first
        if bitd < 8:
            expanded = bytearray(w * channels)
            for i in range(w * channels):
                byte_idx = (i * bitd) // 8
                shift = 8 - bitd - ((i * bitd) % 8)
                expanded[i] = (row[byte_idx] >> shift) & ((1 << bitd) - 1)
            row = bytes(expanded)
            out = bytearray(row)
            bpp = channels
        for i in range(len(row)):
            a = out[i-bpp] if i >= bpp else 0
            if ft == 0:
                pass
            elif ft == 1:
                out[i] = (row[i] + a) & 0xFF
            elif ft == 2:
                out[i] = (row[i] + (prev[i] if prev else 0)) & 0xFF
            elif ft == 3:
                out[i] = (row[i] + ((a + (prev[i] if prev else 0)) >> 1)) & 0xFF
            elif ft == 4:
                b = prev[i] if prev else 0
                c = prev[i-bpp] if prev and i >= bpp else 0
                p = a + b - c
                pa, pb, pc = abs(p-a), abs(p-b), abs(p-c)
                pr = a if (pa <= pb and pa <= pc) else (b if pb <= pc else c)
                out[i] = (row[i] + pr) & 0xFF
        rows.append(bytes(out))
        prev = rows[-1]

    def get_px(row, idx):
        base = idx * channels
        if ct == 6:  # RGBA
            r, g, b, a = row[base], row[base+1], row[base+2], row[base+3]
        elif ct == 2:  # RGB
            r, g, b, a = row[base], row[base+1], row[base+2], 255
        elif ct == 0:  # gray
            r = g = b = row[base]
            a = 255
        elif ct == 4:  # gray+alpha
            r = g = b = row[base]
            a = row[base+1]
        elif ct == 3:  # palette
            if palette:
                p = palette[row[base]*3:row[base]*3+3]
                r, g, b = p[0], p[1], p[2]
                # tRNS not parsed; assume opaque
                a = 255
            else:
                r = g = b = 0
                a = 255
        else:
            return None
        return (r, g, b, a)

    if h == 0:
        return None
    px = get_px(rows[0], 0)
    return (w, h, bitd, ct, px)

bad = []
ok = 0
for root, _, files in os.walk(RES_ROOT):
    for fn in sorted(files):
        if fn.lower().endswith(".png"):
            p = os.path.join(root, fn)
            info = decode_png(p)
            if info is None:
                print(f"SKIP {p}")
                continue
            w, h, bd, ct, px = info
            r, g, b, a = px
            is_white = a >= 250 and r >= 250 and g >= 250 and b >= 250
            is_transparent = a <= 8
            if not (is_white or is_transparent):
                bad.append((p, w, h, bd, ct, px))
            else:
                ok += 1

print(f"\nOK: {ok} PNGs pass (top-left opaque white or transparent)")
if bad:
    print(f"BAD: {len(bad)} PNGs violate the top-left rule:")
    for p, w, h, bd, ct, px in bad:
        print(f"  {p}  {w}x{h} bit={bd} colorType={ct} topLeftRGBA={px}")
    sys.exit(1)
print("All PNGs clean.")
