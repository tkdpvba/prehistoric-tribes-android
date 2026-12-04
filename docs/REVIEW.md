# Danh sách duyệt giao diện

Ảnh dưới đây là khung logic 426×240 chụp trên máy tính (chưa qua chỉnh màu). Bốn ảnh
`dien_thoai_*` là ảnh đúng cỡ 1280×720 / 1920×1080 đã phóng và chỉnh màu.

Chụp lại sau khi sửa:

```bash
python3 tools/build_game_jar.py
tools/desktop/run.sh out  $(python3 tools/desktop/review_shots.py campaign)
tools/desktop/run.sh out2 $(python3 tools/desktop/review_shots.py game)
```

(Bộ kịch bản tạo các ảnh 01–10, 20–34 và `dien_thoai_*`; ảnh 11–15 và 35 được chụp riêng.)

## Ảnh

### Menu và dẫn truyện
| | |
|---|---|
| ![](screens/01_chon_ngon_ngu.png) 01 chọn ngôn ngữ | ![](screens/02_hoi_bat_nhac.png) 02 hỏi bật nhạc |
| ![](screens/03_menu_chinh.png) 03 menu chính | ![](screens/04_che_do_choi.png) 04 chế độ |
| ![](screens/05_do_kho.png) 05 độ khó | ![](screens/06_hoi_bat_huong_dan.png) 06 hỏi hướng dẫn |
| ![](screens/07_cot_truyen.png) 07 cốt truyện | ![](screens/08_hoi_thoai_dem.png) 08 hội thoại đêm |
| ![](screens/09_canh_dem.png) 09 cảnh đêm | ![](screens/10_hoi_thoai_ban_ngay.png) 10 hội thoại ban ngày |
| ![](screens/11_hoi_thoai_trong_tran.png) 11 hội thoại trong trận | ![](screens/12_tro_giup_tu_menu.png) 12 trợ giúp |
| ![](screens/13_tuy_chon_tu_menu.png) 13 tùy chọn | ![](screens/14_gioi_thieu.png) 14 giới thiệu |
| ![](screens/15_tuy_chinh_bi_khoa.png) 15 tùy chỉnh (chưa mở) | ![](screens/35_mo_lai_app.png) 35 mở lại app |

### Trong trận
| | |
|---|---|
| ![](screens/20_trong_tran.png) 20 | ![](screens/21_keo_chon_dan.png) 21 kéo chọn dân |
| ![](screens/22_cham_ra_lenh.png) 22 chạm ra lệnh | ![](screens/23_hai_ngon_keo_ban_do.png) 23 dời bản đồ |
| ![](screens/24_thanh_lenh.png) 24 thanh lệnh | ![](screens/25_bang_xay_leu.png) 25 bảng xây |
| ![](screens/26_bang_xay_kho.png) 26 bảng xây | ![](screens/27_dat_cong_trinh.png) 27 đặt công trình |
| ![](screens/28_doi_vi_tri_cong_trinh.png) 28 dời công trình | ![](screens/29_tam_dung.png) 29 tạm dừng |
| ![](screens/30_tuy_chon.png) 30 tùy chọn | ![](screens/31_tro_giup.png) 31 trợ giúp |
| ![](screens/32_ban_do_nho.png) 32 bản đồ nhỏ | ![](screens/33_menu_mod.png) 33 menu mod |
| ![](screens/34_thong_bao_o_thanh_duoi.png) 34 thông báo | |

### Cỡ điện thoại
![](screens/dien_thoai_1920x1080_trong_tran.png)
![](screens/dien_thoai_1920x1080_bang_xay.png)
![](screens/dien_thoai_1280x720_trong_tran.png)
![](screens/dien_thoai_1280x720_chon_ngon_ngu.png)

## Chỗ nên xem kỹ

1. Hai bên menu là ảnh soi gương (01–06): giữ vậy, hay vẽ thêm phong cảnh riêng?
2. Nút ✓ ✗ ở menu nằm trong khối giữa, còn trong trận nằm ở hai góc. Có cần thống nhất?
3. Hai nút `x1`, `mod` tự vẽ chưa cùng phong cách với đồ họa gốc.
4. Menu mod (33) che thanh tài nguyên, chữ không dấu, font khác game.
5. Gợi ý phím `7 9 3~` vẫn là kiểu điện thoại phím; có nên thay bằng biểu tượng?
6. Bản đồ chưa khám phá chiếm mảng đen lớn bên phải (đúng như game, nhưng rộng hơn trên 16:9).
7. Chữ dùng font thay thế; kiểm tra dấu tiếng Việt và khoảng cách chữ (ví dụ "và" bị hở).
8. Mức bão hòa / tương phản.
9. Màn "Đã tạm dừng" (35): chữ lệch trái, nền trống.
10. Nút Back ở menu chính thoát app ngay, không hỏi lại.

## Muốn sửa gì thì ở đâu

| Đề xuất | Tệp |
|---|---|
| Màu, độ nét khi phóng | `app/src/main/java/vn/bolac/host/Screen16x9.java` |
| Cách lấp hai bên, vị trí chèn nền | `.../host/Layout.java` (`centre`, `overlay`, `gapsFor`) |
| Nút tự vẽ | `Layout.drawButtons` và hằng `SPEED_X`, `MOD_X`, `BUTTON_W` trong `Touch.java` |
| Vùng chạm, cử chỉ | `.../host/Touch.java` |
| Font | `tools/make_font.py` |

Thay hình vẽ của game (nhân vật, nền, biểu tượng) chưa có đường làm sẵn: game đọc các tệp tài
nguyên nhị phân của nó, không đọc PNG trong `art/decoded/`. Nếu cần thay hình, phải thêm công cụ
đóng gói ngược hoặc lớp thay ảnh.
