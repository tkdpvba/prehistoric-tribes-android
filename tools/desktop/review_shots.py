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
    for (x, y, name) in [(213, 97, "02_hoi_bat_nhac"), (62, 232, "03_menu_chinh"),
                         (213, 88, "04_che_do_choi"), (213, 119, "05_do_kho"),
                         (213, 129, "06_hoi_bat_huong_dan")]:
        tap(x, y)
        if record:
            shot(name)


def campaign():
    """Có hướng dẫn: cốt truyện, hội thoại."""
    to_story(True)
    tap(62, 232, 2500)          # ✓ = bật hướng dẫn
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
    """Không hướng dẫn: chơi, chọn quân, xây nhà, tạm dừng, trợ giúp, bản đồ nhỏ, menu mod."""
    to_story(False)
    tap(364, 232, 2000)         # ✗ = không hướng dẫn
    for _ in range(30):
        tap(213, 120, 700)
    wait(2000)
    shot("20_trong_tran")
    S.append("screen:dien_thoai_1920x1080_trong_tran:1920:1080")
    S.append("screen:dien_thoai_1280x720_trong_tran:1280:720")
    S.extend(["drag:60:60:200:150", "wait:1500"])
    shot("21_keo_chon_dan")
    tap(260, 110, 1500)
    shot("22_cham_ra_lenh")
    S.extend(["pan:66:32", "wait:900"])
    shot("23_hai_ngon_keo_ban_do")
    back()
    tap(8, 232, 1200)
    shot("24_thanh_lenh")
    tap(144, 232, 1200)
    shot("25_bang_xay_leu")
    S.append("screen:dien_thoai_1920x1080_bang_xay:1920:1080")
    tap(125, 190)
    shot("26_bang_xay_kho")
    tap(92, 190, 1200)
    shot("27_dat_cong_trinh")
    tap(300, 100)
    shot("28_doi_vi_tri_cong_trinh")
    back()
    back()
    tap(418, 232, 1200)
    shot("29_tam_dung")
    tap(213, 107)
    shot("30_tuy_chon")
    back()
    tap(213, 127)
    shot("31_tro_giup")
    back()
    back()
    tap(290, 232, 1200)
    shot("32_ban_do_nho")
    back()
    tap(123, 232)
    shot("33_menu_mod")
    tap(80, 90)
    back(2500)
    shot("34_thong_bao_o_thanh_duoi")


{"campaign": campaign, "game": game}[sys.argv[1] if len(sys.argv) > 1 else "game"]()
print(" ".join(S))
