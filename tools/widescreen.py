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
        ("e", ("c", "()V"), buf, 3),            # bộ đệm bản đồ
        ("e", ("c", "()V"), (15, columns), 1),  # số cột ô nhìn thấy
        ("d", ("a", "()V"), buf, 1),            # bộ đệm 0 được tạo ở màn logo
        ("f", ("n", "()V"), buf, 2),            # cuộn bản đồ
        ("f", ("M", "()V"), buf, 1),
        ("f", ("O", "()V"), buf, 1),
        ("f", ("R", "()V"), buf, 2),
        ("H", ("p", f"({G})V"), (320, width), 1),  # vùng cắt của menu bản mod
        # dư thêm một hàng ô (13 -> 14) để dời bản đồ từng điểm theo chiều dọc
        ("e", ("c", "()V"), (208, 224), 5),     # chiều cao bộ đệm bản đồ
        ("f", ("a", "(ZZZZZZZZZ)V"), (239, 255), 1),    # công thức số hàng nhìn thấy
    ]


def paint_constants(width):
    # Trong paint có 4 hằng 320: [0] ghép bản đồ, [1] màn menu (giữ nguyên), [2][3] dải đen khi rung
    return (320, width), {0, 2, 3}


def hooks():
    return [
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
        ("c", OUTLINED, DRAW_STRING, (TEXT, "outlined", f"({G}Ljava/lang/String;III)V"), {4}, 1),
        ("c", OUTLINED, DRAW_STRING, (TEXT, "skip", f"({G}Ljava/lang/String;III)V"), None, 4),
        ("f", ("O", "()V"), BLIT, (LAYOUT, "underlay", BLIT[2]), None, 1),
        ("d", PAINT, ("javax/microedition/lcdui/Graphics", "drawImage", f"({I}III)V"),
         (LAYOUT, "splash", f"({G}{I}III)V"), None, 1),
        # mỗi khung hình game gọi Touch.frame() để xử lý thao tác chạm trên đúng luồng game
        ("f", ("h", "()V"), ("java/lang/Thread", "yield", "()V"),
         ("vn/bolac/host/Touch", "frame", "()V"), None, 1),
    ]


def drop_speed_badge(data):
    """Bỏ nhãn ">> xN" của bản mod ở góc trên trái (nay đã có nút tua riêng).

    Đổi "getstatic H.ff; iconst_1; if_icmple L" thành "nop x4; goto L" (độ dài mã giữ nguyên).
    """
    start, length = classfile.methods(data)[("p", f"({G})V")]
    found = 0
    code = list(classfile.instructions(data, start, length))
    for (a, _, op_a), (b, _, op_b), (c, _, op_c) in zip(code, code[1:], code[2:]):
        if op_a == 0xB2 and op_b == 0x04 and op_c == 0xA4 and not found:
            data[a:c] = bytes(c - a)
            data[c] = 0xA7
            found += 1
    if found != 1:
        raise SystemExit("H.p: khong thay cho ve nhan toc do")


def apply(files, width=426):
    drop_speed_badge(files["H.class"])
    for cls, method, (old, new), expected in constants(width):
        found = classfile.replace_push(files[cls + ".class"], method, old, new)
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
