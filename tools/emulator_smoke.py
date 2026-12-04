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
    Image.open(io.BytesIO(raw)).convert("RGB").resize((640, 360)).quantize(96).save(small, "PNG")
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
        print(adb("install", "-r", APK).decode())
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
        tap(18, 101, 3)          # nút búa
        shot("f_bang_xay")
        tap(20, 224, 3)          # chọn công trình
        shot("f2_dat_cong_trinh")
        tap(406, 224, 3)         # hủy
        tap(376, 17, 3)          # tốc độ x2
        shot("f3_tang_toc")
        for _ in range(3):
            tap(376, 17, 1)      # x5, x10, về x1

        sh("input", "keyevent", "3")          # về màn hình chính rồi quay lại
        time.sleep(5)
        start(8)
        shot("g_quay_lai_app")
        tap(213, 120, 4)         # chạm để chơi tiếp
        shot("g2_choi_tiep")
        tap(409, 17)             # bánh răng
        shot("h_tam_dung")
        tap(213, 98, 4)          # lưu (đã có mục "tải" vì app tự lưu khi xuống nền)
        shot("i_da_luu")
        log("phien 1")

        sh("am", "force-stop", PKG)
        time.sleep(3)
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
        time.sleep(35)
        shot("n_tu_dong_luu")
        log("phien 2")
    finally:
        adb("emu", "kill")
        emu.terminate()
    if failures:
        raise SystemExit("app khong con chay o: " + ", ".join(failures))
    print("XONG")


if __name__ == "__main__":
    main()
