#!/usr/bin/env python3
"""Sinh app/src/main/resources/vnfont.bin: phông điểm ảnh 1-bit có đủ dấu tiếng Việt.

Nguồn glyph: DejaVu Sans (giấy phép tự do, xem https://dejavu-fonts.github.io/License.html).
Dùng: python3 tools/make_font.py <DejaVuSans.ttf> <file_ra>
"""
import struct
import sys

from PIL import Image, ImageDraw, ImageFont

SIZE = 11
RANGES = [(0x20, 0x7E), (0xA0, 0x17F), (0x1A0, 0x1B0), (0x300, 0x323),
          (0x1E00, 0x1EFF), (0x2013, 0x2026), (0x20AB, 0x20AC)]


def main(ttf, out):
    font = ImageFont.truetype(ttf, SIZE)
    glyphs = []
    top, bottom = 99, 0
    for lo, hi in RANGES:
        for cp in range(lo, hi + 1):
            ch = chr(cp)
            canvas = Image.new("1", (48, 48), 0)
            draw = ImageDraw.Draw(canvas)
            draw.fontmode = "1"
            draw.text((16, 16), ch, font=font, fill=1)
            box = canvas.getbbox()
            adv = int(round(font.getlength(ch)))
            if box:
                x0, y0, x1, y1 = box
                top, bottom = min(top, y0 - 16), max(bottom, y1 - 16)
                bits = [canvas.getpixel((x, y)) for y in range(y0, y1) for x in range(x0, x1)]
                glyphs.append((cp, x0 - 16, y0 - 16, x1 - x0, y1 - y0, adv, bits))
            else:
                glyphs.append((cp, 0, 0, 0, 0, adv, []))
    height = bottom - top
    ascent = font.getmetrics()[0] - top
    data = bytearray(struct.pack(">BBH", height, ascent, len(glyphs)))
    for cp, x, y, w, h, adv, bits in glyphs:
        y = y - top if h else 0
        data += struct.pack(">HbbBBB", cp, x, y, w, h, adv)
        packed = bytearray((len(bits) + 7) // 8)
        for i, bit in enumerate(bits):
            if bit:
                packed[i >> 3] |= 0x80 >> (i & 7)
        data += packed
    with open(out, "wb") as fh:
        fh.write(data)
    print(f"{len(glyphs)} glyph, cao {height}px, {len(data)} byte -> {out}")


if __name__ == "__main__":
    main(sys.argv[1], sys.argv[2])
