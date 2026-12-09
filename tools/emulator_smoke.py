#!/usr/bin/env python3
"""Cài APK vào máy ảo đang chạy trên GitHub Actions, thao tác như người chơi và chụp màn hình.

Ảnh thu nhỏ được in vào log dưới dạng base64 (dòng "B64 <tên> ...") để xem lại không cần tải tệp.
"""
import base64
import io
import os
import subprocess
import sys
import time

SDK = os.environ["ANDROID_HOME"]
ADB = os.path.join(SDK, "platform-tools", "adb")
PKG = "vn.bolac.thoitiensu"
APK = "app/build/outputs/apk/debug/app-debug.apk"
failures = []


def adb(*args, **kw):
    return subprocess.run([ADB] + list(args), capture_output=True, timeout=120, **kw).stdout


def sh(*args):
    return adb("shell", *args).decode("utf-8", "replace").strip()


def size():
    raw = adb("exec-out", "screencap", "-p")
    return int.from_bytes(raw[16:20], "big"), int.from_bytes(raw[20:24], "big"), raw


def point(x, y):
    """Đổi điểm của khung logic 426x240 sang điểm màn hình máy ảo."""
    w, h, _ = size()
    s = min(w / 426, h / 240)
    return (str(round((w - 426 * s) / 2 + (x + 0.5) * s)),
            str(round((h - 240 * s) / 2 + (y + 0.5) * s)))


def tap(x, y, wait=2.0):
    sh("input", "tap", *point(x, y))
    time.sleep(wait)


def swipe(x0, y0, x1, y1, ms=500, wait=2.0):
    sh("input", "swipe", *point(x0, y0), *point(x1, y1), str(ms))
    time.sleep(wait)


def hold_drag(x0, y0, x1, y1, wait=2.0):
    """Giữ một chút rồi kéo: quét chọn."""
    sh("input", "motionevent", "DOWN", *point(x0, y0))
    time.sleep(1.0)
    for i in range(1, 5):
        sh("input", "motionevent", "MOVE",
           *point(x0 + (x1 - x0) * i / 4, y0 + (y1 - y0) * i / 4))
    time.sleep(0.5)
    sh("input", "motionevent", "UP", *point(x1, y1))
    time.sleep(wait)


def shot(name):
    w, h, raw = size()
    from PIL import Image
    small = io.BytesIO()
    image = Image.open(io.BytesIO(raw)).convert("RGB")
    image.resize((round(360 * image.width / image.height), 360)).quantize(96).save(small, "PNG")
    text = base64.b64encode(small.getvalue()).decode()
    alive = sh("pidof", PKG)
    print("SHOT %s %dx%d pid=%s" % (name, w, h, alive or "KHONG CHAY"))
    for i in range(0, len(text), 2000):
        print("B64 %s %s" % (name, text[i:i + 2000]))
    if not alive:
        failures.append(name)
    sys.stdout.flush()


def start(wait=25):
    print(sh("am", "start", "-W", "-n", PKG + "/.MainActivity"))
    time.sleep(wait)


def log(title):
    print("==== logcat:", title)
    lines = adb("logcat", "-d", "-v", "brief").decode("utf-8", "replace").splitlines()
    keys = ("AndroidRuntime", "FATAL", "VerifyError", "Verifier", "thoitiensu", "System.err",
            "System.out", "NoSuch", "bolac", "MediaPlayer")
    for line in [ln for ln in lines if any(k in ln for k in keys)][-60:]:
        print("LOG", line[:300])


def check(what, ok):
    print("KIEMTRA", "dat " if ok else "HONG", what)
    if not ok:
        failures.append(what)
    sys.stdout.flush()


def pid():
    return sh("pidof", PKG)


def frame():
    from PIL import Image
    return Image.open(io.BytesIO(size()[2])).convert("RGB").resize((320, 180))


def moving(seconds=4):
    """Thế giới trong game có chuyển động (dân đi lại, lửa cháy) giữa hai lần chụp."""
    from PIL import ImageChops
    first = frame()
    for _ in range(3):
        time.sleep(seconds)
        if ImageChops.difference(first, frame()).getbbox():
            return True
    return False


def save_sum():
    out = sh("run-as", PKG, "md5sum", "files/rms/t1.rms")
    return out.split()[0] if out and "No such" not in out else ""


def home(wait=3.0):
    sh("input", "keyevent", "3")
    time.sleep(wait)


def front(wait=6.0):
    sh("am", "start", "-n", PKG + "/.MainActivity")
    time.sleep(wait)


def game_threads():
    """Đếm luồng đang chạy mã vòng lặp game (lớp f / tribes) qua bản kê ngăn xếp của ART."""
    sh("rm -f /data/anr/*")
    sh("kill", "-3", pid())
    time.sleep(4)
    dump = sh("cat /data/anr/* 2>/dev/null")
    blocks = [b for b in dump.split("\n\n") if b.startswith('"')]
    n = sum(1 for b in blocks if " at f." in b or " at tribes." in b)
    print("so luong trong ban ke:", len(blocks), "- luong game:", n)
    return n


def audio(title):
    uid = sh("dumpsys package %s | grep -m1 userId= | sed 's/.*userId=//'" % PKG)
    lines = [ln.strip() for ln in sh("dumpsys", "audio").splitlines()
             if "AudioPlaybackConfiguration" in ln and uid and uid in ln]
    print("AM THANH", title, "uid", uid, lines[:6])


def no_crash(title):
    out = adb("logcat", "-d", "-v", "brief").decode("utf-8", "replace")
    bad = [ln for ln in out.splitlines()
           if ("FATAL EXCEPTION" in ln or "ANR in " + PKG in ln or "VerifyError" in ln
               or ("System.err" in ln and ("Exception" in ln or "Error" in ln)))]
    for line in bad[:20]:
        print("LOG", line[:300])
    check("khong crash / ANR / ngoai le (%s)" % title, not bad)


def win(n):
    """Thắng màn đang chơi, chạm qua màn thắng, bảng điểm, cốt truyện tới màn sau."""
    sh("am", "start", "-n", PKG + "/.MainActivity", "--es", "test", "win")
    time.sleep(9)
    shot("q%d_thang" % n)
    tap(20, 224, 3)                 # ✓ ở màn thắng
    shot("r%d_bang_diem" % n)
    tap(20, 224, 3)                 # ✓ ở bảng điểm
    for _ in range(40):
        tap(213, 120, 0.8)
    time.sleep(4)
    shot("s%d_man_sau" % n)
    check("thang man %d xong vao duoc man sau, khong do" % n, moving())


def continue_campaign():
    tap(213, 97)
    tap(20, 224, 4)
    tap(213, 90)             # chơi
    tap(213, 119)            # chiến dịch
    tap(213, 119, 10)        # tiếp tục


def main():
    emu = subprocess.Popen([os.path.join(SDK, "emulator", "emulator"), "-avd", "t", "-no-window",
                            "-no-audio", "-no-boot-anim", "-no-snapshot", "-gpu",
                            "swiftshader_indirect"], stdout=open("/tmp/emu.log", "w"),
                           stderr=subprocess.STDOUT)
    try:
        subprocess.run([ADB, "wait-for-device"], timeout=300, check=True)
        for _ in range(100):
            if sh("getprop", "sys.boot_completed") == "1":
                break
            time.sleep(3)
        else:
            raise SystemExit("may ao khong khoi dong xong")
        time.sleep(20)
        sh("settings", "put", "secure", "immersive_mode_confirmations", "confirmed")
        sh("input", "keyevent", "82")
        print(adb("root").decode())
        time.sleep(5)
        print(adb("install", "-r", APK).decode())
        adb("logcat", "-c")

        # rời app ngay lúc đang tải (hai lần) rồi quay lại: chỉ được có một luồng game
        sh("am", "start", "-n", PKG + "/.MainActivity")
        time.sleep(2)
        home(1)
        front(1)
        home(1)
        front(22)
        check("app con chay sau khi roi di luc dang tai", bool(pid()))
        n = game_threads()
        check("chi co mot luong game (dem duoc %d)" % n, n == 1)
        no_crash("khoi dong")
        sh("am", "force-stop", PKG)
        time.sleep(3)
        sh("pm", "clear", PKG)
        adb("logcat", "-c")

        start()
        shot("a_chon_ngon_ngu")
        tap(213, 97)
        shot("b_hoi_nhac")
        tap(20, 224, 4)          # bật nhạc
        shot("c_menu")
        tap(213, 90)             # chơi
        tap(213, 119)            # chiến dịch
        tap(213, 129)            # độ khó
        tap(406, 224, 5)         # không hướng dẫn
        for _ in range(30):
            tap(213, 120, 0.7)
        time.sleep(5)
        shot("d_trong_tran")
        hold_drag(30, 40, 215, 190)
        shot("e_quet_chon")
        sh("input", "keyevent", "4")          # bỏ chọn
        time.sleep(2)
        swipe(150, 100, 230, 130)
        shot("e2_keo_ban_do")
        tap(15, 104, 3)          # nút búa
        shot("f_bang_xay")
        tap(254, 205, 3)         # ✓ (bên trái, dưới phần mô tả): chọn công trình
        shot("f2_dat_cong_trinh")
        tap(406, 224, 3)         # hủy
        tap(411, 153, 3)         # toàn dân lấy vũ khí (chưa có kho thì chỉ báo)
        shot("f4_lay_vu_khi")
        tap(383, 124, 3)          # tốc độ x2
        shot("f3_tang_toc")
        for _ in range(3):
            tap(383, 124, 1)      # x5, x10, về x1

        check("the gioi dang chay", moving())
        audio("trong tran")

        before = save_sum()
        home(4)
        audio("o nen")
        after = save_sum()
        check("roi app thi co ban luu moi", bool(after) and after != before)
        front(8)
        shot("g_quay_lai_app")
        tap(213, 120, 4)         # chạm để chơi tiếp
        shot("g2_choi_tiep")
        check("quay lai thi game chay tiep", moving())
        audio("quay lai")

        for i in range(10):      # chuyển qua lại thật nhanh
            sh("input", "keyevent", "3")
            time.sleep(0.15 * (i % 4))
            sh("am", "start", "-n", PKG + "/.MainActivity")
            time.sleep(0.1 * (i % 3))
        time.sleep(8)
        tap(213, 120, 4)
        shot("g3_sau_chuyen_nhanh")
        check("chuyen app don dap khong ket game", moving())

        for _ in range(3):       # tắt / mở màn hình
            sh("input", "keyevent", "223")
            time.sleep(2)
            sh("input", "keyevent", "224")
            time.sleep(1)
            sh("wm", "dismiss-keyguard")
            time.sleep(3)
        front(4)
        tap(213, 120, 4)
        shot("g4_sau_khoa_man_hinh")
        check("khoa / mo man hinh khong ket game", moving())

        tap(411, 124)             # bánh răng
        shot("h_tam_dung")
        before = save_sum()
        home(4)
        check("roi app khi dang o menu tam dung van luu", save_sum() != before)
        front(6)
        tap(213, 120, 4)
        shot("h2_quay_lai_menu")
        n = game_threads()
        check("van chi co mot luong game (dem duoc %d)" % n, n == 1)
        log("phien 1")
        no_crash("phien 1")

        # hệ thống thu hồi tiến trình khi app ở nền, rồi người chơi mở lại
        home(5)
        first = pid()
        sh("am", "kill", PKG)
        time.sleep(3)
        check("tien trinh da bi tat (%s)" % first, pid() != first)
        adb("logcat", "-c")
        start()
        tap(213, 97)
        tap(20, 224, 4)
        shot("k_mo_lai_menu")
        tap(213, 90)             # chơi
        tap(213, 119)            # chiến dịch
        shot("l_co_nut_tiep_tuc")
        tap(213, 119, 10)        # tiếp tục (chỉ có khi đã lưu)
        shot("m_van_da_luu")
        check("tiep tuc duoc van da luu", moving())
        before = save_sum()
        time.sleep(40)
        shot("n_tu_dong_luu")
        check("tu dong luu sau 30 giay", save_sum() != before)
        no_crash("phien 2")

        # thắng màn 1 rồi màn 2 (lệnh thử của bản debug), xem bảng điểm và màn kế tiếp
        for n in (1, 2):
            win(n)
        sh("am", "start", "-n", PKG + "/.MainActivity", "--es", "test", "talk")
        time.sleep(4)
        shot("w_loi_thoai")
        tap(20, 224, 3)
        check("sau loi thoai game chay tiep", moving())
        no_crash("thang man")

        sh("am", "force-stop", PKG)          # tắt hẳn
        time.sleep(3)
        sh("wm", "size", "1080x2400")        # điện thoại màn dài 20:9
        time.sleep(5)
        adb("logcat", "-c")
        start()
        continue_campaign()
        shot("o_man_20x9")
        check("man 20:9 vao duoc van da luu", moving())
        tap(15, 104, 3)
        shot("p_man_20x9_bang_xay")
        no_crash("man 20:9")

        # bản đồ mở rộng (chế độ tùy chỉnh mở ngay, không cần qua chiến dịch)
        sh("am", "force-stop", PKG)
        time.sleep(3)
        start()
        tap(213, 97)
        tap(20, 224, 4)
        tap(213, 90)             # chơi
        tap(213, 139, 3)         # tùy chỉnh (chưa có ván tùy chỉnh nào: vào thẳng chọn độ khó)
        shot("x_tuy_chinh")
        tap(213, 129, 3)         # dễ
        shot("x2_chon_ban_do")
        tap(213, 189, 10)        # Vùng Đất Rộng (Mới)
        for _ in range(30):
            tap(213, 120, 0.7)
        time.sleep(4)
        shot("y_ban_do_rong")
        check("ban do rong vao duoc va chay", moving())
        no_crash("ban do rong")
        log("phien 3")
    finally:
        adb("emu", "kill")
        emu.terminate()
    if failures:
        raise SystemExit("HONG: " + "; ".join(failures))
    print("XONG")


if __name__ == "__main__":
    main()
