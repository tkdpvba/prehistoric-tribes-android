#!/usr/bin/env python3
"""Vẽ các nút cảm ứng và biểu tượng mới vào app/src/main/resources/ui/*.png.

Ảnh dựng ở kích thước thật (gấp SCALE lần kích thước logic), theo màu của game: gỗ/da vàng, viền
nâu đậm; nút đồng ý xanh, nút hủy đỏ để không lẫn vào bản đồ.

Dùng:  python3 tools/make_ui.py
"""
import math
import os

from PIL import Image, ImageDraw, ImageFilter

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
OUT = os.path.join(ROOT, "app", "src", "main", "resources", "ui")
SCALE = 3          # phải bằng Screen16x9.RENDER
SS = 4             # vẽ lớn hơn rồi thu nhỏ để mịn cạnh

INK = (45, 24, 4, 255)
WHITE = (255, 250, 232, 255)
FACES = {
    "gold": ((252, 214, 104), (214, 146, 36)),
    "green": ((132, 220, 70), (62, 140, 28)),
    "red": ((244, 104, 80), (176, 36, 24)),
    "active": ((255, 150, 60), (204, 72, 12)),
}
STONE, STONE_DARK, WOOD, WOOD_DARK = (186, 184, 176, 255), (132, 128, 120, 255), (168, 104, 44, 255), (122, 70, 24, 255)


def canvas(w, h):
    return Image.new("RGBA", (w * SCALE * SS, h * SCALE * SS), (0, 0, 0, 0))


def finish(img, name):
    img = img.resize((img.width // SS, img.height // SS), Image.LANCZOS)
    img.save(os.path.join(OUT, name + ".png"), optimize=True)


def button(w, h, face):
    """Nền nút bo góc: bóng đổ, viền đậm, mặt chuyển màu, vệt sáng phía trên."""
    img = canvas(w, h)
    u = SCALE * SS
    W, H = img.size
    d = ImageDraw.Draw(img)
    r = 7 * u
    d.rounded_rectangle([0, u * 1.5, W - 1, H - 1], r, fill=(0, 0, 0, 110))
    d.rounded_rectangle([0, 0, W - 1, H - 1 - 1.5 * u], r, fill=INK)
    d.rounded_rectangle([1.5 * u, 1.5 * u, W - 1 - 1.5 * u, H - 1 - 3 * u], r - 1.5 * u,
                        fill=(255, 236, 170, 255))
    top, bottom = FACES[face]
    grad = Image.new("RGBA", (W, H))
    g = ImageDraw.Draw(grad)
    for y in range(H):
        t = y / H
        g.line([0, y, W, y], fill=tuple(int(a + (b - a) * t) for a, b in zip(top, bottom)) + (255,))
    mask = Image.new("L", (W, H), 0)
    ImageDraw.Draw(mask).rounded_rectangle(
        [2.5 * u, 2.5 * u, W - 1 - 2.5 * u, H - 1 - 4 * u], r - 2.5 * u, fill=255)
    img.paste(grad, (0, 0), mask)
    return img


def outlined(layer, width):
    """Thêm viền đậm quanh phần đã vẽ trên lớp biểu tượng."""
    alpha = layer.getchannel("A")
    size = max(3, int(width * SCALE * SS) * 2 + 1)      # nới đều "width" điểm logic mỗi phía
    grown = alpha.filter(ImageFilter.MaxFilter(size))
    out = Image.new("RGBA", layer.size, (0, 0, 0, 0))
    out.paste(Image.new("RGBA", layer.size, INK), (0, 0), grown)
    out.alpha_composite(layer)
    return out


class Pen:
    """Vẽ trong hệ tọa độ 0..100 đặt giữa nút."""

    def __init__(self, img, box):
        self.layer = Image.new("RGBA", img.size, (0, 0, 0, 0))
        self.d = ImageDraw.Draw(self.layer)
        u = SCALE * SS
        self.k = box * u / 100.0
        self.ox = (img.width - box * u) / 2
        self.oy = (img.height - 1.5 * u - box * u) / 2

    def p(self, x, y):
        return self.ox + x * self.k, self.oy + y * self.k

    def poly(self, pts, fill):
        self.d.polygon([self.p(*q) for q in pts], fill=fill)

    def ellipse(self, x0, y0, x1, y1, fill):
        self.d.ellipse([self.p(x0, y0), self.p(x1, y1)], fill=fill)

    def rect(self, x0, y0, x1, y1, r, fill):
        self.d.rounded_rectangle([self.p(x0, y0), self.p(x1, y1)], r * self.k, fill=fill)

    def line(self, pts, width, fill):
        q = [self.p(*a) for a in pts]
        self.d.line(q, fill=fill, width=int(width * self.k), joint="curve")
        for x, y in (q[0], q[-1]):
            w = width * self.k / 2
            self.d.ellipse([x - w, y - w, x + w, y + w], fill=fill)


def gear(pen):
    teeth = 8
    pts = []
    for i in range(teeth):
        a = 2 * math.pi * i / teeth
        for da, r in ((-0.26, 36), (-0.17, 49), (0.17, 49), (0.26, 36)):
            pts.append((50 + r * math.cos(a + da), 50 + r * math.sin(a + da)))
    pen.poly(pts, STONE)
    pen.ellipse(18, 18, 82, 82, STONE)
    pen.ellipse(28, 28, 72, 72, STONE_DARK)
    pen.ellipse(37, 37, 63, 63, INK)


def hammer(pen):
    """Búa đá cán gỗ."""
    pen.line([(24, 88), (62, 42)], 15, WOOD)
    pen.line([(27, 88), (63, 45)], 4, WOOD_DARK)
    pen.poly([(34, 20), (56, 4), (96, 40), (90, 54), (76, 62), (68, 54), (40, 32)], STONE)
    pen.poly([(76, 62), (90, 54), (96, 40), (82, 48), (68, 54)], STONE_DARK)
    pen.line([(52, 30), (68, 44)], 8, (230, 190, 90, 255))


def flag(pen):
    pen.line([(24, 8), (24, 94)], 10, WOOD)
    pen.poly([(28, 10), (92, 24), (66, 38), (90, 56), (28, 54)], (60, 150, 236, 255))
    pen.poly([(28, 40), (66, 38), (90, 56), (28, 54)], (34, 106, 190, 255))
    pen.ellipse(17, 2, 31, 16, (255, 220, 90, 255))


def horn(pen):
    """Tù và báo động."""
    pen.poly([(10, 42), (30, 36), (84, 10), (92, 14), (92, 82), (84, 86), (30, 62), (10, 58)],
             (244, 232, 196, 255))
    pen.poly([(30, 52), (92, 68), (92, 82), (84, 86), (30, 62)], (206, 182, 130, 255))
    pen.ellipse(76, 10, 96, 86, (196, 60, 36, 255))
    pen.ellipse(81, 24, 93, 72, (110, 24, 12, 255))
    pen.line([(30, 36), (30, 62)], 8, WOOD_DARK)
    pen.line([(54, 24), (54, 74)], 8, WOOD_DARK)


def scroll(pen):
    """Cuộn thông tin có chữ i."""
    pen.rect(18, 12, 82, 88, 8, (250, 238, 200, 255))
    pen.rect(10, 6, 90, 22, 8, (214, 176, 110, 255))
    pen.rect(10, 80, 90, 96, 8, (214, 176, 110, 255))
    pen.ellipse(43, 28, 57, 42, (30, 96, 190, 255))
    pen.rect(43, 47, 57, 75, 3, (30, 96, 190, 255))


def folded_map(pen):
    pen.poly([(6, 22), (34, 10), (34, 78), (6, 90)], (244, 226, 164, 255))
    pen.poly([(34, 10), (66, 22), (66, 90), (34, 78)], (214, 190, 126, 255))
    pen.poly([(66, 22), (94, 10), (94, 78), (66, 90)], (244, 226, 164, 255))
    pen.poly([(8, 55), (24, 40), (34, 48), (34, 66), (20, 74), (8, 68)], (88, 170, 56, 255))
    pen.poly([(66, 52), (80, 44), (92, 52), (92, 66), (78, 72), (66, 68)], (60, 140, 220, 255))
    pen.line([(18, 30), (40, 40), (52, 60), (70, 40)], 5, (150, 60, 20, 255))
    pen.line([(72, 26), (86, 40)], 6, (210, 30, 20, 255))
    pen.line([(86, 26), (72, 40)], 6, (210, 30, 20, 255))


def fast(pen):
    pen.poly([(10, 4), (50, 28), (10, 52)], WHITE)
    pen.poly([(50, 4), (90, 28), (50, 52)], WHITE)


def check(pen):
    pen.line([(14, 52), (40, 77), (86, 24)], 20, WHITE)


def cross(pen):
    pen.line([(22, 22), (78, 78)], 20, WHITE)
    pen.line([(78, 22), (22, 78)], 20, WHITE)


def left(pen):
    pen.poly([(14, 50), (66, 8), (66, 32), (88, 32), (88, 68), (66, 68), (66, 92)], WHITE)


def right(pen):
    pen.poly([(86, 50), (34, 8), (34, 32), (12, 32), (12, 68), (34, 68), (34, 92)], WHITE)


def bars(pen):
    for y in (18, 43, 68):
        pen.rect(12, y, 88, y + 15, 6, WHITE)


def play(pen):
    pen.poly([(24, 10), (86, 50), (24, 90)], WHITE)


def make(name, w, h, face, draw, box, outline=1.0):
    img = button(w, h, face)
    pen = Pen(img, box)
    draw(pen)
    img.alpha_composite(outlined(pen.layer, outline))
    finish(img, name)


def clock_icon(name, draw):
    img = canvas(13, 13)
    pen = Pen(img, 11)
    pen.oy = (img.height - 11 * SCALE * SS) / 2
    draw(pen)
    img.alpha_composite(outlined(pen.layer, 0.8))
    finish(img, name)


def sun(pen):
    for i in range(8):
        a = math.pi * i / 4
        pen.line([(50 + 34 * math.cos(a), 50 + 34 * math.sin(a)),
                  (50 + 48 * math.cos(a), 50 + 48 * math.sin(a))], 10, (255, 170, 20, 255))
    pen.ellipse(24, 24, 76, 76, (255, 220, 40, 255))


def moon(pen):
    pen.ellipse(8, 8, 92, 92, (206, 226, 255, 255))
    hole = Image.new("L", pen.layer.size, 0)
    ImageDraw.Draw(hole).ellipse([pen.p(34, -4), pen.p(112, 74)], fill=255)
    pen.layer.paste((0, 0, 0, 0), (0, 0), hole)


def main():
    os.makedirs(OUT, exist_ok=True)
    make("gear", 30, 30, "gold", gear, 22)
    make("build", 30, 30, "gold", hammer, 23)
    make("rally", 30, 30, "gold", flag, 21)
    make("rally_on", 30, 30, "active", flag, 21)
    make("alarm", 30, 30, "gold", horn, 22)
    make("alarm_on", 30, 30, "active", horn, 22)
    make("info", 30, 30, "gold", scroll, 21)
    make("map", 30, 30, "gold", folded_map, 23)
    # nút tua nhanh: hai tam giác ở nửa trên, mức tua do phông chữ của game viết bên dưới
    img = button(30, 30, "gold")
    pen = Pen(img, 15)
    pen.oy = 4.5 * SCALE * SS
    fast(pen)
    img.alpha_composite(outlined(pen.layer, 0.8))
    finish(img, "speed")

    make("ok", 36, 30, "green", check, 22)
    make("cancel", 36, 30, "red", cross, 21)
    make("left", 36, 30, "gold", left, 21)
    make("right", 36, 30, "gold", right, 21)
    make("menu", 36, 30, "green", bars, 20)
    make("next", 36, 30, "green", play, 19)
    make("place_ok", 30, 30, "green", check, 21)
    make("place_cancel", 30, 30, "red", cross, 20)
    clock_icon("sun", sun)
    clock_icon("moon", moon)
    print("da ve", len(os.listdir(OUT)), "anh vao", OUT)


if __name__ == "__main__":
    main()
