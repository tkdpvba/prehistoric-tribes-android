"""Bản vá bytecode cho khung hình 16:9 (426x240), không kéo giãn hình.

Nguyên tắc:
  * Bản đồ trong trận được vẽ rộng thật: bộ đệm cuộn 460 px, 20 cột ô (bản gốc 350 px, 15 cột).
  * HUD, menu, cốt truyện giữ nguyên bố cục 320 px của game; lúc ghép khung hình, lớp
    vn.bolac.host.Layout dàn chúng ra 426 px (xem Layout.java).
Mỗi quy tắc khai báo số chỗ phải thay; số đếm lệch thì dừng ngay để tránh vá nhầm.
"""
import classfile

LAYOUT = "vn/bolac/host/Layout"
G = "Ljavax/microedition/lcdui/Graphics;"
I = "Ljavax/microedition/lcdui/Image;"
BLIT = ("f", "a", f"({G}{I}IIIIIII)Z")
PAINT = ("paint", f"({G})V")


def constants(width):
    columns = width // 22 + 1              # 15 cột ở bản gốc -> 20
    buffer_w = columns * 22 + 20           # 350 ở bản gốc -> 460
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
        ("f", ("O", "()V"), BLIT, (LAYOUT, "underlay", BLIT[2]), None, 1),
        ("d", PAINT, ("javax/microedition/lcdui/Graphics", "drawImage", f"({I}III)V"),
         (LAYOUT, "splash", f"({G}{I}III)V"), None, 1),
        # mỗi khung hình game gọi Touch.frame() để xử lý thao tác chạm trên đúng luồng game
        ("f", ("h", "()V"), ("java/lang/Thread", "yield", "()V"),
         ("vn/bolac/host/Touch", "frame", "()V"), None, 1),
    ]


def apply(files, width=426):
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
