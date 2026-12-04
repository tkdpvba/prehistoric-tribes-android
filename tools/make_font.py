#!/usr/bin/env python3
"""Sinh phông chữ ảnh (khử răng cưa, đủ dấu tiếng Việt) cho lớp tương thích.

Nguồn: Baloo 2 ExtraBold (SIL Open Font License, xem docs/licenses/Baloo2-OFL.txt), kiểu tròn đậm
gần với chữ trong các game như Clash of Clans. Khung hình được vẽ ở độ nét gấp SCALE lần nên
chữ được dựng thẳng ở cỡ đó, không phải phóng to từ chữ nhỏ.

Mỗi ký tự có hai mặt nạ độ mờ: phần ruột và phần viền (đã gồm cả ruột).

Dùng:  python3 tools/make_font.py
"""
import os
import struct
import zlib

from PIL import Image, ImageDraw, ImageFont

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
TTF = os.path.join(ROOT, "tools", "fonts", "Baloo2-Variable.ttf")
OUT = os.path.join(ROOT, "app", "src", "main", "resources")
SCALE = 3                      # phải bằng Screen16x9.RENDER
RANGES = [(0x20, 0x7E), (0xA0, 0x17F), (0x1A0, 0x1B0), (0x300, 0x323),
          (0x1E00, 0x1EFF), (0x2013, 0x2026), (0x20AB, 0x20AC)]
# tên file, cỡ phông (điểm ảnh thật), độ dày viền, chiều cao dòng và đường chân chữ (đơn vị logic)
FACES = [("font_ui.bin", 36, 4, 16, 13), ("font_big.bin", 66, 6, 28, 23)]


def mask(font, ch, stroke, baseline):
    size = 200
    canvas = Image.new("L", (size, size), 0)
    draw = ImageDraw.Draw(canvas)
    origin = (60, 130)
    draw.text(origin, ch, font=font, fill=255, anchor="ls",
              stroke_width=stroke, stroke_fill=255)
    box = canvas.getbbox()
    if not box:
        return 0, 0, 0, 0, b""
    x0, y0, x1, y1 = box
    return x0 - origin[0], y0 - origin[1] + baseline, x1 - x0, y1 - y0, canvas.crop(box).tobytes()


def build(name, size, stroke, height, ascent):
    font = ImageFont.truetype(TTF, size)
    font.set_variation_by_name("ExtraBold")
    body = bytearray()
    count = 0
    for lo, hi in RANGES:
        for cp in range(lo, hi + 1):
            ch = chr(cp)
            advance = int(round(font.getlength(ch) * 16))
            body += struct.pack(">HH", cp, advance)
            for width in (0, stroke):
                x, y, w, h, bits = mask(font, ch, width, ascent * SCALE)
                body += struct.pack(">hhHH", x, y, w, h) + bits
            count += 1
    data = struct.pack(">BBBH", SCALE, height, ascent, count) + zlib.compress(bytes(body), 9)
    path = os.path.join(OUT, name)
    with open(path, "wb") as fh:
        fh.write(data)
    print(f"{name}: {count} ky tu, {len(data)} byte")


if __name__ == "__main__":
    for face in FACES:
        build(*face)
