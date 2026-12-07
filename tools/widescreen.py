"""Bản vá bytecode cho khung hình 16:9 (426x240), không kéo giãn hình.

Nguyên tắc:
  * Bản đồ trong trận được vẽ rộng thật: bộ đệm cuộn 460 px, 20 cột ô (bản gốc 350 px, 15 cột).
  * HUD, menu, cốt truyện giữ nguyên bố cục 320 px của game; lúc ghép khung hình, lớp
    vn.bolac.host.Layout dàn chúng ra 426 px (xem Layout.java).
Mỗi quy tắc khai báo số chỗ phải thay; số đếm lệch thì dừng ngay để tránh vá nhầm.
"""
import classfile

LAYOUT = "vn/bolac/host/Layout"
CAMERA = "vn/bolac/host/Camera"
TEXT = "vn/bolac/host/Text"
G = "Ljavax/microedition/lcdui/Graphics;"
I = "Ljavax/microedition/lcdui/Image;"
BLIT = ("f", "a", f"({G}{I}IIIIIII)Z")
PAINT = ("paint", f"({G})V")
DRAW_STRING = ("javax/microedition/lcdui/Graphics", "drawString", "(Ljava/lang/String;III)V")
OUTLINED = ("drawOutlined", f"({G}Ljava/lang/String;IIII)V")      # lớp c: vẽ chữ có viền


def constants(width):
    columns = width // 22 + 2              # 15 cột ở bản gốc -> 21 (dư 1 cột để kéo mượt)
    buffer_w = columns * 22 + 20           # 350 ở bản gốc -> 482
    buf = (350, buffer_w)
    return [
        # (lớp, method, (cũ, mới), số chỗ)
        ("e", ("c", "()V"), buf, 3),
        ("e", ("c", "()V"), (15, columns), 1),
        ("d", ("a", "()V"), buf, 1),
        ("f", ("n", "()V"), buf, 2),
        ("f", ("M", "()V"), buf, 1),
        ("f", ("O", "()V"), buf, 1),
        ("f", ("R", "()V"), buf, 2),
        # dư thêm một hàng ô (13 -> 14) để dời bản đồ từng điểm theo chiều dọc
        ("e", ("c", "()V"), (208, 224), 5),     # chiều cao bộ đệm bản đồ
        ("f", ("a", "(ZZZZZZZZZ)V"), (239, 255), 1),    # công thức số hàng nhìn thấy
    ]


def map_constants():
    """Cho bản đồ tới 128 x 128 ô (bản đồ mở rộng, BigMap.java).

    Sương mù là bitset int[đội][x / 32][y]: bản gốc 3 int (96 cột) x 96 hàng. Mảng được BigMap nới
    thành 4 x 128; ở đây đổi vòng lặp tính tầm nhìn (b.d) cho đủ 4 int và 127 hàng (hàng 127 là
    viền, không đi tới). Bản đồ nhỏ hơn chỉ dùng phần đầu nên không đổi gì.
    """
    return [
        # (lớp, method, loại, cũ, mới, thứ tự, số chỗ)
        ("b", ("d", "()V"), "iconst", 3, 4, None, 2),
        ("b", ("d", "()V"), "push", 96, 127, None, 2),
        ("b", ("d", "(III)V"), "iconst", 3, 4, None, 1),
        # lưới tìm kiếm thô (b.c[loại][y / 16][x / 16], b.n dựng lại): 6 x 6 ô lớn = 96 ô bản đồ
        # -> 8 x 8 = 128. Cận trên khi tìm (b.b(BBB): kẹp 0..5) được BigMap.clampGrid nới ra 0..7.
        ("f", ("g", "()V"), "push", 6, 8, {2, 3}, 2),
        ("b", ("n", "()V"), "push", 6, 8, None, 2),
        # mảng tạm các bước đi thẳng (b.d[3][2][96]): đủ cho quãng xa hơn trên bản đồ rộng
        ("f", ("g", "()V"), "push", 96, 127, {1}, 1),
    ]


def paint_constants(width):
    # Trong paint có 4 hằng 320: [0] ghép bản đồ, [1] màn menu (giữ nguyên), [2][3] dải đen khi rung
    return (320, width), {0, 2, 3}


MOD = "vn/bolac/host/ModMenu"
SPRITES = "vn/bolac/host/Sprites"
CANVAS = "Ljavax/microedition/lcdui/Canvas;"
BIGMAP = "vn/bolac/host/BigMap"


def hooks():
    return [
        # bỏ con trỏ hình bàn tay (thao tác bằng cảm ứng)
        ("f", ("c", "(II)V"), ("f", "d", "(IIII)V"), (SPRITES, "pointer", f"({CANVAS}IIII)V"),
         {1}, 1),
        # sương mù đậm hơn
        ("f", ("u", "()V"), ("f", "b", "(III)V"), (SPRITES, "fog", f"({CANVAS}III)V"), {0}, 1),
        # mép giấy rách của thanh trên / dưới (khung 526, 532): game vẽ vào lớp bản đồ ở chỗ cố
        # định, nên khi bản đồ dời từng điểm hay phóng to thì thành một sọc ngang trên bản đồ, và
        # chỉ dài bằng màn 320. Nay vẽ thẳng lên màn hình, sát mép thanh, đủ bề ngang.
        ("f", ("m", "()V"), ("f", "a", "(III)V"), (SPRITES, "edge", f"({CANVAS}III)V"), None, 3),
        # lời thoại trong trận (màn 20, f.K): game vẽ khung ở (0, 0), đè lên thanh trên và bảng
        # thông tin người đang chọn; dời xuống ngay dưới các thanh đó
        ("f", ("K", "()V"), ("f", "a", "(BII)V"), (SPRITES, "message", f"({CANVAS}BII)V"), {0}, 1),
        # bản đồ mở rộng: nới mảng bản đồ / sương mù, dựng bản đồ 128 x 128 sau khi game nạp map
        ("f", ("run", "()V"), ("f", "g", "()V"), (BIGMAP, "setup", f"({CANVAS})V"), None, 1),
        ("f", None, ("f", "aM", "()V"), (BIGMAP, "reset", f"({CANVAS})V"), None, 7),
        ("f", ("d", "(I)Z"), ("f", "aN", "()V"), (BIGMAP, "loadSaved", f"({CANVAS})V"), None, 1),
        ("f", None, ("f", "aN", "()V"), (BIGMAP, "loadNew", f"({CANVAS})V"), None, 2),
        ("b", ("b", "(BBB)V"), ("b", "b", "(III)I"), (BIGMAP, "clampGrid", "(III)I"), None, 4),
        # chế độ tùy chỉnh mở ngay từ đầu (bản gốc bắt qua màn 1 chiến dịch)
        ("f", ("ao", "()V"), ("f", "aw", "()V"), (BIGMAP, "custom", f"({CANVAS})V"), None, 1),
        # menu hack viết lại bằng tiếng Việt có dấu (thay phần nhận phím và vẽ của lớp H)
        ("f", None, ("H", "k", "(Lf;[[S[BI)I"), (MOD, "key", f"({CANVAS}[[S[SI)I"), None, 1),
        ("f", None, ("H", "p", f"({G})V"), (MOD, "paint", f"({G})V"), None, 1),
        # (lớp, method, lời gọi gốc, hàm thay thế, thứ tự lần gọi, số chỗ)
        # paint gọi BLIT 3 lần: [0] bản đồ, [1] thanh HUD, [2] màn menu. Đổi từ sau ra trước
        # để số thứ tự của lần gọi đứng trước không bị lệch.
        ("f", PAINT, BLIT, (LAYOUT, "screen", BLIT[2]), {2}, 1),
        ("f", PAINT, BLIT, (LAYOUT, "panel", BLIT[2]), {1}, 1),
        # ghép bản đồ có tính thêm phần lẻ của camera (kéo mượt)
        ("f", PAINT, BLIT, (CAMERA, "map", BLIT[2]), {0}, 1),
        # lúc game "ngủ" chờ nhịp kế, Camera vẽ thêm khung hình nếu đang kéo bản đồ
        ("f", ("run", "()V"), ("tribes", "a", "(I)V"), (CAMERA, "sleep", "(I)V"), None, 2),
        # chữ có viền: bản gốc vẽ 4 lần lệch 1 điểm rồi vẽ ruột; nay vẽ một lần bằng phông mới
        # bảng điểm cuối màn: mẫu chữ có mã 23..28 thay bằng số liệu; lớp chữ của bản mod bỏ mất
        ("c", ("b", "(IIIIIII)V"), ("c", "wrapText", "(Ljava/lang/String;I)[Ljava/lang/String;"),
         (TEXT, "wrap", "(Ljava/lang/Object;Ljava/lang/String;I)[Ljava/lang/String;"), None, 1),
        ("c", OUTLINED, DRAW_STRING, (TEXT, "outlined", f"({G}Ljava/lang/String;III)V"), {4}, 1),
        ("c", OUTLINED, DRAW_STRING, (TEXT, "skip", f"({G}Ljava/lang/String;III)V"), None, 4),
        ("f", ("O", "()V"), BLIT, (LAYOUT, "underlay", BLIT[2]), None, 1),
        ("d", PAINT, ("javax/microedition/lcdui/Graphics", "drawImage", f"({I}III)V"),
         (LAYOUT, "splash", f"({G}{I}III)V"), None, 1),
        # thu nhỏ bản đồ (zoom xa): sau khi dựng bản đồ như thường, dựng thêm các lượt khác (Wide.java)
        ("f", ("run", "()V"), ("f", "m", "()V"), ("vn/bolac/host/Wide", "m", f"({CANVAS})V"), None, 1),
        # mức sương mù của ô (menu hack: xóa sương mù, mở full map)
        ("f", None, ("f", "a", "(II)B"), ("vn/bolac/host/Fog", "level", f"({CANVAS}II)B"), None, 11),
        # mỗi khung hình game gọi Touch.frame() để xử lý thao tác chạm trên đúng luồng game
        ("f", ("h", "()V"), ("java/lang/Thread", "yield", "()V"),
         ("vn/bolac/host/Touch", "frame", "()V"), None, 1),
    ]


def apply(files, width=426):
    for cls, method, (old, new), expected in constants(width):
        found = classfile.replace_push(files[cls + ".class"], method, old, new)
        if found != expected:
            raise SystemExit(f"{cls}.{method}: {old} -> {new}: thay {found} cho, mong doi {expected}")
    for cls, method, kind, old, new, which, expected in map_constants():
        data = files[cls + ".class"]
        found = (classfile.replace_iconst(data, method, old, new, which) if kind == "iconst"
                 else classfile.replace_push(data, method, old, new, which))
        if found != expected:
            raise SystemExit(f"{cls}.{method}: {old} -> {new}: thay {found} cho, mong doi {expected}")
    (old, new), which = paint_constants(width)
    found = classfile.replace_push(files["f.class"], PAINT, old, new, which)
    if found != len(which):
        raise SystemExit(f"f.paint: thay {found} cho, mong doi {len(which)}")
    for cls, method, callee, target, which, expected in hooks():
        files[cls + ".class"], found = classfile.redirect_calls(
            files[cls + ".class"], callee, target, method, which)
        if found != expected:
            raise SystemExit(f"{cls}.{method} -> {target[1]}: doi {found} loi goi, mong doi {expected}")
