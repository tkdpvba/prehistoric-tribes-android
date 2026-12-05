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


def arms(pen):
    """Toàn dân lấy vũ khí: giáo và chùy xương bắt chéo."""
    # giáo: cán gỗ, mũi đá
    pen.line([(16, 92), (70, 26)], 9, WOOD)
    pen.line([(18, 92), (70, 29)], 3, WOOD_DARK)
    pen.poly([(64, 24), (90, 4), (80, 36)], STONE)
    pen.poly([(72, 30), (90, 4), (80, 36)], STONE_DARK)
    # chùy xương: cán xương, đầu xương to
    bone, bone_dark = (246, 238, 214, 255), (196, 182, 150, 255)
    pen.line([(84, 92), (40, 40)], 10, bone)
    pen.line([(86, 90), (42, 42)], 3, bone_dark)
    pen.ellipse(18, 14, 46, 42, bone)
    pen.ellipse(30, 26, 52, 48, bone)
    pen.ellipse(24, 20, 40, 34, bone_dark)
    pen.ellipse(84, 84, 96, 96, bone)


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


def minus(pen):
    pen.rect(12, 40, 88, 60, 8, WHITE)


def plus(pen):
    pen.rect(12, 40, 88, 60, 8, WHITE)
    pen.rect(40, 12, 60, 88, 8, WHITE)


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


def main():
    os.makedirs(OUT, exist_ok=True)
    # nút trên màn hình trận đấu: 24 điểm (nhỏ hơn bản trước 20%)
    make("gear", 24, 24, "gold", gear, 17.5)
    make("build", 24, 24, "gold", hammer, 18.5)
    make("rally", 24, 24, "gold", flag, 17)
    make("rally_on", 24, 24, "active", flag, 17)
    make("alarm", 24, 24, "gold", horn, 17.5)
    make("alarm_on", 24, 24, "active", horn, 17.5)
    make("info", 24, 24, "gold", scroll, 17)
    make("map", 24, 24, "gold", folded_map, 18.5)
    make("arms", 24, 24, "gold", arms, 18.5)
    # nút tua nhanh: hai tam giác ở nửa trên, mức tua do phông chữ của game viết bên dưới
    img = button(24, 24, "gold")
    pen = Pen(img, 12)
    pen.oy = 3.5 * SCALE * SS
    fast(pen)
    img.alpha_composite(outlined(pen.layer, 0.8))
    finish(img, "speed")

    make("ok", 36, 30, "green", check, 22)
    make("cancel", 36, 30, "red", cross, 21)
    make("left", 36, 30, "gold", left, 21)
    make("right", 36, 30, "gold", right, 21)
    make("menu", 36, 30, "green", bars, 20)
    make("next", 36, 30, "green", play, 19)
    make("minus", 36, 30, "red", minus, 20)
    make("plus", 36, 30, "green", plus, 20)
    make("place_ok", 30, 30, "green", check, 21)
    make("place_cancel", 30, 30, "red", cross, 20)

    buildings()
    ornament()
    print("da ve", len(os.listdir(OUT)), "anh vao", OUT)


GROUPS = os.path.join(ROOT, "art", "decoded", "groups")


def ornament():
    """Hoa văn kiểu khắc đá thay chỗ hai số 7, 9 ở giữa thanh dưới (96 x 16 điểm logic).

    Mặt trời xoắn ở giữa, hai bên là dải răng cưa giữa hai đường chỉ, chấm tròn và mũi giáo ở hai
    đầu; màu nâu đậm có viền sáng như nét khắc trên nền giấy da của thanh.
    """
    w, h = 96, 16
    u = SCALE * SS
    img = Image.new("RGBA", (w * u, h * u), (0, 0, 0, 0))
    deep, light = (112, 84, 30, 255), (236, 222, 150, 200)

    def strokes(d, colour, grow, dx, dy):
        line = int(1.3 * u) + grow
        cy = h * u / 2
        # mặt trời xoắn ở giữa
        cx = w * u / 2
        pts = []
        for i in range(0, 200):
            t = i / 200 * 3.2 * math.pi
            r = (0.7 + t * 0.52) * u
            pts.append((cx + dx + r * math.cos(t), cy + dy + r * math.sin(t)))
        d.line(pts, fill=colour, width=line, joint="curve")
        for side in (-1, 1):
            x0, x1 = cx + side * 9 * u, cx + side * 40 * u
            lo, hi = min(x0, x1), max(x0, x1)
            # hai đường chỉ
            for yy in (cy - 5 * u, cy + 5 * u):
                d.line([(lo + dx, yy + dy), (hi + dx, yy + dy)], fill=colour, width=line)
            # răng cưa
            step = 5 * u
            zig = []
            n = int((hi - lo) / step)
            for i in range(n + 1):
                zig.append((lo + i * step + dx, cy + (-3 if i % 2 == 0 else 3) * u + dy))
            d.line(zig, fill=colour, width=line, joint="curve")
            # chấm và mũi giáo ở đầu
            tip = cx + side * 44 * u
            d.ellipse([tip - 1.6 * u + dx, cy - 1.6 * u + dy, tip + 1.6 * u + dx,
                       cy + 1.6 * u + dy], fill=colour)
            d.polygon([(cx + side * 41 * u + dx, cy - 4 * u + dy), (cx + side * 41 * u + dx,
                       cy + 4 * u + dy), (cx + side * 47.5 * u + dx, cy + dy)], outline=colour,
                      width=line)

    strokes(ImageDraw.Draw(img), light, 0, 0.6 * u, 0.6 * u)   # viền sáng lệch xuống: nét khắc
    strokes(ImageDraw.Draw(img), deep, 0, 0, 0)
    finish(img, "ornament")


def buildings():
    """Ảnh công trình cho bảng xây, lấy từ đồ họa gốc (nhóm hình type+1 của game).

    bld_N: ảnh lớn, phóng nguyên lần (giữ điểm ảnh gốc) cho vừa khung 176x66 điểm logic.
    bt_N: ảnh nhỏ cho nút trong danh sách, vừa khung 27x19 điểm logic.
    """
    for kind in range(12):
        src = Image.open(os.path.join(GROUPS, "g%03d.png" % (kind + 1))).convert("RGBA")
        times = max(1, min(176 // src.width, 66 // src.height, 3))
        big = src.resize((src.width * times * SCALE, src.height * times * SCALE), Image.NEAREST)
        big.save(os.path.join(OUT, "bld_%d.png" % kind), optimize=True)
        fit = min(27 * SCALE / src.width, 19 * SCALE / src.height)
        # phóng điểm ảnh lên trước rồi thu nhỏ: giữ nét hơn là thu nhỏ thẳng
        up = src.resize((src.width * 4, src.height * 4), Image.NEAREST)
        small = up.resize((max(1, round(src.width * fit)), max(1, round(src.height * fit))),
                          Image.LANCZOS)
        # ảnh độ nét cao phải có cạnh chia hết cho SCALE: đệm viền trong suốt
        w3 = -(-small.width // SCALE) * SCALE
        h3 = -(-small.height // SCALE) * SCALE
        padded = Image.new("RGBA", (w3, h3), (0, 0, 0, 0))
        padded.paste(small, ((w3 - small.width) // 2, (h3 - small.height) // 2))
        padded.save(os.path.join(OUT, "bt_%d.png" % kind), optimize=True)


if __name__ == "__main__":
    main()
