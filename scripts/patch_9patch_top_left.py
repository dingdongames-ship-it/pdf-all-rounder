#!/usr/bin/env python3
"""Set the top-left corner pixel of a 9-patch PNG to fully transparent so it
satisfies AAPT's rule ('top-left corner pixel must be either opaque white or
transparent'). Re-encodes the image preserving all chunks (incl. npTc 9-patch
info) and the original bit depth / color type."""
import struct
import sys
import zlib


def set_top_left_transparent(path):
    with open(path, "rb") as f:
        data = f.read()
    if not data.startswith(b"\x89PNG\r\n\x1a\n"):
        raise SystemExit(f"Not a PNG: {path}")

    pos = 8
    width = height = bitd = ct = None
    chunks = []  # (type, data) in original order
    idat = b""
    while pos < len(data):
        length = struct.unpack(">I", data[pos:pos+4])[0]
        ctype = data[pos+4:pos+8]
        chunk = data[pos+8:pos+8+length]
        pos += 12 + length
        if ctype == b"IHDR":
            width, height, bitd, ct = struct.unpack(">IIBB", chunk[:10])
            chunks.append((ctype, chunk))
        elif ctype == b"IDAT":
            idat += chunk
        else:
            chunks.append((ctype, chunk))

    if width is None or height is None or width < 1 or height < 1:
        raise SystemExit(f"Invalid PNG: {path}")

    # Decode
    raw = zlib.decompress(idat)
    channels = {0: 1, 2: 3, 3: 1, 4: 2, 6: 4}[ct]
    bpp_bits = bitd * channels
    stride = (width * bpp_bits + 7) // 8
    bpp_bytes = max(1, bpp_bits // 8)

    def unfilter(ft, row, prev):
        out = bytearray(row)
        for i in range(len(row)):
            a = out[i-bpp_bytes] if i >= bpp_bytes else 0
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
                c = prev[i-bpp_bytes] if prev and i >= bpp_bytes else 0
                p = a + b - c
                pa, pb, pc = abs(p-a), abs(p-b), abs(p-c)
                pr = a if (pa <= pb and pa <= pc) else (b if pb <= pc else c)
                out[i] = (row[i] + pr) & 0xFF
        return bytes(out)

    rows = []
    p = 0
    prev = None
    for _ in range(height):
        ft = raw[p]
        row = raw[p+1:p+1+stride]
        p += 1 + stride
        dec = unfilter(ft, row, prev)
        rows.append(dec)
        prev = dec

    # Expand low bit-depth rows to bytes for pixel access
    def row_to_pixels(row):
        if bitd >= 8:
            n = width * channels
            vals = [row[i] for i in range(n)]
            return vals
        vals = []
        for i in range(width * channels):
            byte_idx = (i * bitd) // 8
            shift = 8 - bitd - ((i * bitd) % 8)
            vals.append((row[byte_idx] >> shift) & ((1 << bitd) - 1))
        return vals

    def pixels_to_row(vals):
        if bitd >= 8:
            return bytes(vals)
        out = bytearray((width * channels * bitd + 7) // 8)
        for i, v in enumerate(vals):
            byte_idx = (i * bitd) // 8
            shift = 8 - bitd - ((i * bitd) % 8)
            out[byte_idx] |= (v & ((1 << bitd) - 1)) << shift
        return bytes(out)

    maxval = (1 << bitd) - 1
    first = rows[0]
    vals = row_to_pixels(first)

    if ct == 6:      # RGBA -> transparent
        vals[0], vals[1], vals[2], vals[3] = 0, 0, 0, 0
    elif ct == 4:    # gray + alpha -> transparent
        vals[0], vals[1] = 0, 0
    elif ct == 2:    # RGB -> opaque white
        vals[0], vals[1], vals[2] = maxval, maxval, maxval
    elif ct == 0:    # gray -> opaque white
        vals[0] = maxval
    elif ct == 3:    # palette: remap first pixel to a white or transparent entry if possible
        # Safest: leave palette PNGs alone unless they have alpha (tRNS). If no tRNS,
        # find/keep an opaque white entry; otherwise set to closest white and accept
        # the build's tolerance (white is the required outcome).
        pal = next((d for t, d in chunks if t == b"PLTE"), None)
        trns = next((d for t, d in chunks if t == b"tRNS"), None)
        if pal:
            # find index whose RGB is white and alpha (if any) is opaque
            idx = vals[0]
            n = len(pal) // 3
            for i in range(n):
                r, g, b = pal[i*3], pal[i*3+1], pal[i*3+2]
                alpha = trns[i] if trns and i < len(trns) else 255
                if r >= 250 and g >= 250 and b >= 250 and alpha >= 250:
                    vals[0] = i
                    break
            else:
                # append white entry to palette
                new_r, new_g, new_b = 255, 255, 255
                white_idx = n
                pal2 = pal + bytes((new_r, new_g, new_b))
                chunks = [(t, pal2) if t == b"PLTE" else (t, d) for t, d in chunks]
                # extend tRNS if present
                if trns:
                    trns2 = trns + b"\xff"
                    chunks = [(t, trns2) if t == b"tRNS" else (t, d) for t, d in chunks]
                vals[0] = white_idx
    else:
        raise SystemExit(f"Unsupported color type {ct}")

    rows[0] = pixels_to_row(vals)

    # Re-encode with filter 0 for the first row (and re-use original filters otherwise)
    out = bytearray(b"\x89PNG\r\n\x1a\n")
    for t, d in chunks:
        if t == b"IHDR":
            pass
        out += struct.pack(">I", len(d))
        out += t + d
        out += struct.pack(">I", zlib.crc32(t + d) & 0xFFFFFFFF)

    # rebuild IDAT: first row filter 0, others filter 0 too for simplicity
    idat_raw = bytearray()
    prev = None
    for i, row in enumerate(rows):
        idat_raw += b"\x00" + row
    comp = zlib.compress(bytes(idat_raw), 9)
    out += struct.pack(">I", len(comp))
    out += b"IDAT" + comp
    out += struct.pack(">I", zlib.crc32(b"IDAT" + comp) & 0xFFFFFFFF)
    out += struct.pack(">I", 0) + b"IEND"
    out += struct.pack(">I", zlib.crc32(b"IEND") & 0xFFFFFFFF)

    with open(path, "wb") as f:
        f.write(bytes(out))
    print(f"Patched {path}: top-left pixel now transparent/white "
          f"({width}x{height}, colorType {ct}, bit {bitd})")


if __name__ == "__main__":
    if len(sys.argv) < 2:
        raise SystemExit("usage: patch_9patch.py <png> [<png> ...]")
    for p in sys.argv[1:]:
        set_top_left_transparent(p)
