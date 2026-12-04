# Danh sách duyệt giao diện

Ảnh dưới đây là khung 1278×720 chụp trên máy tính (chưa qua chỉnh màu). Bốn ảnh `dien_thoai_*`
là ảnh đúng cỡ 1280×720 / 1920×1080 đã phóng và chỉnh màu.

Chụp lại sau khi sửa:

```bash
python3 tools/build_game_jar.py
tools/desktop/run.sh out  $(python3 tools/desktop/review_shots.py campaign)
tools/desktop/run.sh out2 $(python3 tools/desktop/review_shots.py game)
```

## Ảnh

### Menu và dẫn truyện
| | |
|---|---|
| ![](screens/01_chon_ngon_ngu.png) 01 chọn ngôn ngữ | ![](screens/02_hoi_bat_nhac.png) 02 hỏi bật nhạc |
| ![](screens/03_menu_chinh.png) 03 menu chính | ![](screens/04_che_do_choi.png) 04 chế độ |
| ![](screens/05_do_kho.png) 05 độ khó | ![](screens/06_hoi_bat_huong_dan.png) 06 hỏi hướng dẫn |
| ![](screens/07_cot_truyen.png) 07 cốt truyện | ![](screens/08_hoi_thoai_dem.png) 08 hội thoại đêm |
| ![](screens/09_canh_dem.png) 09 cảnh đêm | ![](screens/10_hoi_thoai_ban_ngay.png) 10 hội thoại ban ngày |

### Trong trận
| | |
|---|---|
| ![](screens/20_trong_tran.png) 20 màn chính | ![](screens/21_quet_chon_dan.png) 21 quét chọn |
| ![](screens/22_cham_ra_lenh.png) 22 chạm ra lệnh | ![](screens/23_keo_ban_do.png) 23 kéo bản đồ |
| ![](screens/25_bang_xay_leu.png) 25 bảng xây | ![](screens/26_bang_xay_kho.png) 26 đổi công trình |
| ![](screens/27_dat_cong_trinh.png) 27 đặt công trình | ![](screens/28_doi_vi_tri_cong_trinh.png) 28 dời công trình |
| ![](screens/29_cai_dat.png) 29 cài đặt | ![](screens/30_tuy_chon.png) 30 tùy chọn |
| ![](screens/31_hoi_ghi_de.png) 31 hỏi ghi đè | ![](screens/32_ban_do_nho.png) 32 bản đồ nhỏ |
| ![](screens/33_tang_toc.png) 33 tăng tốc | ![](screens/34_menu_mod_an.png) 34 menu mod (ẩn) |
| ![](screens/35_chon_noi_bao_dong.png) 35 báo động | ![](screens/36_mo_lai_app.png) 36 mở lại app |

### Cỡ điện thoại
![](screens/dien_thoai_1920x1080_trong_tran.png)
![](screens/dien_thoai_1920x1080_bang_xay.png)
![](screens/dien_thoai_1280x720_trong_tran.png)
![](screens/dien_thoai_1280x720_chon_ngon_ngu.png)

## Chỗ nên xem kỹ

1. Hai bên menu là ảnh soi gương (01–06): giữ vậy, hay vẽ thêm phong cảnh riêng?
2. Cỡ và vị trí các nút mới (20): đã đủ dễ bấm trên máy thật chưa?
3. Menu mod (34) vẫn chữ không dấu và che thanh tài nguyên.
4. Gợi ý phím `7 9` ở thanh dưới vẫn kiểu điện thoại phím.
5. Bản đồ chưa khám phá là mảng đen (đúng như game).
6. Mức bão hòa / tương phản.
7. Nút Back ở menu chính thoát app ngay, không hỏi lại.

## Muốn sửa gì thì ở đâu

| Đề xuất | Tệp |
|---|---|
| Màu khi phóng, độ nét (`RENDER`) | `app/src/main/java/vn/bolac/host/Screen16x9.java` |
| Cách lấp hai bên, vị trí chèn nền | `.../host/Layout.java` (`centre`, `overlay`, `gapsFor`) |
| Vị trí nút, thanh trên, thông báo | `.../host/Hud.java` |
| Hình các nút | `tools/make_ui.py` |
| Vùng chạm, cử chỉ | `.../host/Touch.java` |
| Kéo bản đồ | `.../host/Camera.java` |
| Chu kỳ tự lưu | `.../host/Saver.java` (`INTERVAL`) |
| Font | `tools/make_font.py` |

Thay hình vẽ của game (nhân vật, nền, biểu tượng) chưa có đường làm sẵn: game đọc các tệp tài
nguyên nhị phân của nó, không đọc PNG trong `art/decoded/`. Nếu cần thay hình, phải thêm công cụ
đóng gói ngược hoặc lớp thay ảnh.
