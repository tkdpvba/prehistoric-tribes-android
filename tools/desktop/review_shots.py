#!/usr/bin/env python3
"""In kịch bản chụp bộ ảnh duyệt giao diện (chỉ dùng thao tác chạm như trên điện thoại).

Dùng:  tools/desktop/run.sh out $(python3 tools/desktop/review_shots.py campaign)
       tools/desktop/run.sh out2 $(python3 tools/desktop/review_shots.py game)
"""
import sys

S = []


def wait(ms):
    S.append("wait:%d" % ms)


def shot(name):
    S.append("shot:" + name)


def tap(x, y, ms=900):
    S.extend(["tap:%d:%d" % (x, y), "wait:%d" % ms])


def back(ms=900):
    S.extend(["back", "wait:%d" % ms])


def to_story(record):
    wait(9000)
    if record:
        shot("01_chon_ngon_ngu")
        S.append("screen:dien_thoai_1280x720_chon_ngon_ngu:1280:720")
    for (x, y, name) in [(213, 97, "02_hoi_bat_nhac"), (20, 224, "03_menu_chinh"),
                         (213, 90, "04_che_do_choi"), (213, 119, "05_do_kho"),
                         (213, 129, "06_hoi_bat_huong_dan")]:
        tap(x, y)
        if record:
            shot(name)


def campaign():
    """Có hướng dẫn: cốt truyện, hội thoại."""
    to_story(True)
    tap(20, 224, 2500)          # ✓ = bật hướng dẫn
    shot("07_cot_truyen")
    for _ in range(3):
        tap(213, 120)
    wait(1500)
    for _ in range(3):
        tap(213, 120)
    shot("08_hoi_thoai_dem")
    for _ in range(8):
        tap(213, 120)
    shot("09_canh_dem")
    for _ in range(6):
        tap(213, 120, 700)
    shot("10_hoi_thoai_ban_ngay")


def game():
    """Không hướng dẫn: chơi, kéo, quét chọn, xây nhà, tạm dừng, bản đồ nhỏ, menu mod."""
    to_story(False)
    tap(406, 224, 2000)         # ✗ = không hướng dẫn
    for _ in range(30):
        tap(213, 120, 700)
    wait(2000)
    shot("20_trong_tran")
    S.append("screen:dien_thoai_1920x1080_trong_tran:1920:1080")
    S.append("screen:dien_thoai_1280x720_trong_tran:1280:720")
    S.extend(["select:30:40:215:200", "wait:1500"])
    shot("21_quet_chon_dan")
    tap(260, 110, 1500)
    shot("22_cham_ra_lenh")
    back()
    S.extend(["drag:150:100:215:130", "wait:900"])
    shot("23_keo_ban_do")
    tap(18, 101, 2000)          # búa
    shot("25_bang_xay_leu")
    S.append("screen:dien_thoai_1920x1080_bang_xay:1920:1080")
    tap(406, 189, 1200)         # mũi tên ▶
    shot("26_bang_xay_kho")
    tap(20, 224, 1500)          # ✓
    shot("27_dat_cong_trinh")
    tap(300, 120)
    shot("28_doi_vi_tri_cong_trinh")
    tap(406, 224, 1200)         # ✗ hủy hẳn
    tap(409, 17, 1500)          # bánh răng
    shot("29_cai_dat")
    tap(213, 118, 1500)         # chạm thẳng "tùy chọn" (đã tự lưu nên có thêm mục "tải")
    shot("30_tuy_chon")
    back()
    tap(213, 98, 1500)          # "lưu": game hỏi lại trước khi ghi đè
    shot("31_hoi_ghi_de")
    tap(406, 224)
    back()
    wait(1000)
    tap(408, 101, 1500)         # bản đồ nhỏ
    shot("32_ban_do_nho")
    back()
    wait(800)
    tap(376, 17, 1000)
    shot("33_tang_toc")
    for _ in range(3):
        tap(376, 17, 300)
    S.extend(["longtap:20:10:1900", "wait:900"])
    shot("34_menu_mod_an")
    back(1200)
    tap(18, 132, 1800)          # loa = báo động
    shot("35_chon_noi_bao_dong")
    tap(406, 224, 1500)
    S.extend(["pause", "wait:600", "resume", "wait:1500"])
    shot("36_mo_lai_app")


{"campaign": campaign, "game": game}[sys.argv[1] if len(sys.argv) > 1 else "game"]()
print(" ".join(S))
