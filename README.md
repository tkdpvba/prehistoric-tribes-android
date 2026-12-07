# Bộ Lạc Thời Tiền Sử — bản Android màn hình ngang 16:9

Chuyển game J2ME *Bộ Lạc Thời Tiền Sử* (bản Việt hóa 320×240, jar `menu_hack_v6`) sang Android,
chơi bằng cảm ứng. **Chỉ dùng cá nhân.** Mã và hình ảnh gốc thuộc về chủ sở hữu bản quyền
(THQ Wireless / Gear Games) nên repository này phải giữ ở chế độ riêng tư, không phát hành APK.

## Tình trạng

| Phần | Tình trạng |
|---|---|
| Game gốc chạy trên lớp tương thích tự viết | Đã chạy trên máy tính |
| Khung 16:9, không kéo giãn, vẽ ở 1278×720 | Đã chụp kiểm tra các màn trong [docs/screens](docs/screens) |
| Cảm ứng: chạm chọn, kéo bản đồ, giữ rồi quét chọn, nút trên màn hình | Đã thử bằng kịch bản chạm trên máy tính |
| Tự lưu, tắt mở lại, "tiếp tục" | Đã thử trên máy tính |
| APK debug | GitHub Actions build được, xem [hướng dẫn](docs/BUILD_AND_INSTALL.md) |
| Chạy trên Android | Đã chạy trên **máy ảo** Android 11, 1920×1080 (`tools/emulator_smoke.py`): menu, vào trận, quét chọn, kéo bản đồ, bảng xây, đặt công trình, tăng tốc, đưa xuống nền, tắt hẳn rồi "tiếp tục" từ bản tự lưu |
| Điện thoại thật | **Chưa thử** |
| Âm thanh, thao tác hai ngón, độ mượt trên máy thật | Chưa thử |
| Phóng to x2, **thu nhỏ x0,5** (game dựng nhiều lượt rồi ghép, `Wide.java`), bảng xây dạng lưới, − + ở lò rèn, menu hack tiếng Việt | Đã thử trên máy tính |
| Hình nhân vật, công trình, bản đồ làm mịn Scale3x (bớt răng cưa; tắt bằng `-Dtribes.smooth=0` khi chạy trên máy tính) | Đã chụp so sánh trên máy tính |
| Bảng xây có ảnh, lời thoại dưới thanh trên, hết sọc ngang, hoa văn thay 7 / 9, toàn dân lấy vũ khí, mở menu không khựng | Đã thử trên máy tính |
| Bản đồ mở rộng 128 × 128 (chế độ tùy chỉnh), chế độ tùy chỉnh mở ngay, bảng điểm đủ số | Đã thử trên máy tính và máy ảo |
| Bản đồ "Map 1" 128 × 128 (gấp đôi bản 64 × 64; 128 là cỡ lớn nhất tọa độ byte của game cho phép) | Đã làm (đổi tên từ "Vùng Đất Rộng (Mới)") |
| 100 người, 70 công trình, 4 bộ lạc; tăng khung hình hoạt cảnh | **Chưa làm**, xem [đề xuất](docs/DE_XUAT_MO_RONG.md) |
| Chơi sâu (chiến đấu, các màn sau, màn kết quả, chế độ tùy chỉnh) | Chưa thử |

Tốc độ khung: hoạt cảnh nhân vật vẫn theo nhịp game gốc (khoảng 8 hình mỗi giây); kéo bản đồ, kéo
móng nhà / cờ và các thao tác chạm được vẽ thêm khung ngay (khoảng 60 khung/giây khi kéo).

## Dành cho người duyệt giao diện

Bắt đầu ở [docs/REVIEW.md](docs/REVIEW.md): ảnh từng màn, chỗ còn chưa đẹp, và tệp cần sửa cho
từng loại đề xuất.

## Cấu trúc

```
app/                      Dự án Android (Java, không thư viện ngoài)
  src/main/java/vn/bolac/thoitiensu/   Activity, SurfaceView, âm thanh, lưu trữ
  src/main/java/vn/bolac/host/         Bố cục 16:9 (Layout), nút và thông báo (Hud), cảm ứng (Touch), camera mượt (Camera), tự lưu (Saver)
  src/main/java/javax/microedition/    Lớp tương thích MIDP viết lại
  libs/tribes-game.jar                 Mã game đã vá (sinh tự động, đừng sửa tay)
  src/main/assets/game/                Tài nguyên game (sinh tự động)
game/original/            8 tệp .class và tài nguyên gốc, giữ nguyên
game/data/, game/audio/   Dữ liệu và nhạc MIDI đã trích
art/decoded/              Hình đã giải mã: modules, frames, poses, groups, maps, screens...
tools/                    Script vá jar, chạy thử và chụp màn hình trên máy tính
docs/                     Tài liệu; docs/handoff/ là gói phân tích bàn giao (có mã giả)
```

`art/decoded/` để tham khảo và đề xuất chỉnh sửa. App **không** đọc thư mục này: game tự giải mã
từ các tệp trong `app/src/main/assets/game/`, nên sửa ảnh PNG ở đó sẽ không đổi gì trong game.

## Chạy thử trên máy tính (chỉ cần JDK và Python 3)

```bash
python3 tools/build_game_jar.py
tools/desktop/run.sh out $(python3 tools/desktop/review_shots.py game)
# ảnh nằm trong out/shots/
tools/desktop/test.sh      # kiểm thử hành vi, xem docs/KIEM_THU.md
```

## Giấy phép phông chữ

Chữ trong game dùng **Baloo 2** (ExtraBold), giấy phép SIL OFL 1.1:
[docs/licenses/Baloo2-OFL.txt](docs/licenses/Baloo2-OFL.txt).

## Tài liệu

- [PORTING_DECISION.md](docs/PORTING_DECISION.md) — vì sao chạy bytecode gốc thay vì viết lại
- [WIDESCREEN_LAYOUT.md](docs/WIDESCREEN_LAYOUT.md) — cách mở rộng ra 16:9
- [TOUCH_CONTROLS.md](docs/TOUCH_CONTROLS.md) — thao tác cảm ứng và vùng chạm
- [BUILD_AND_INSTALL.md](docs/BUILD_AND_INSTALL.md) — build và cài APK
- [REVIEW.md](docs/REVIEW.md) — danh sách duyệt
- [KIEM_THU.md](docs/KIEM_THU.md) — kiểm thử, số đo độ trễ, các lỗi ổn định đã sửa
- [DE_XUAT_MO_RONG.md](docs/DE_XUAT_MO_RONG.md) — hạng mục lớn chưa làm và đề xuất kỹ thuật
