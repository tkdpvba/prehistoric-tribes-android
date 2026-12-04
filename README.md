# Bộ Lạc Thời Tiền Sử — bản Android màn hình ngang 16:9

Chuyển game J2ME *Bộ Lạc Thời Tiền Sử* (bản Việt hóa 320×240, jar `menu_hack_v6`) sang Android,
chơi bằng cảm ứng. **Chỉ dùng cá nhân.** Mã và hình ảnh gốc thuộc về chủ sở hữu bản quyền
(THQ Wireless / Gear Games) nên repository này phải giữ ở chế độ riêng tư, không phát hành APK.

## Tình trạng

| Phần | Tình trạng |
|---|---|
| Game gốc chạy trên lớp tương thích tự viết | Đã chạy trên máy tính |
| Khung 16:9 (426×240), không kéo giãn | Đã chụp kiểm tra các màn trong [docs/screens](docs/screens) |
| Cảm ứng: chạm chọn, kéo chọn vùng, hai ngón kéo bản đồ | Đã thử bằng kịch bản chạm trên máy tính |
| Lưu game, tắt mở lại, "tiếp tục" | Đã thử trên máy tính và máy ảo Android |
| APK debug | GitHub Actions build được, xem [hướng dẫn](docs/BUILD_AND_INSTALL.md) |
| Chạy trên Android | Đã chạy trên **máy ảo** Android 11, 1920×1080: menu, vào trận, kéo chọn dân, thanh lệnh, đưa xuống nền rồi mở lại, lưu |
| Điện thoại thật | **Chưa thử** |
| Âm thanh, thao tác hai ngón, độ mượt, 1280×720 trên Android | Chưa thử |
| Chơi sâu (chiến đấu, các màn sau, màn kết quả, chế độ tùy chỉnh) | Chưa thử |

## Dành cho người duyệt giao diện

Bắt đầu ở [docs/REVIEW.md](docs/REVIEW.md): ảnh từng màn, chỗ còn chưa đẹp, và tệp cần sửa cho
từng loại đề xuất.

## Cấu trúc

```
app/                      Dự án Android (Java, không thư viện ngoài)
  src/main/java/vn/bolac/thoitiensu/   Activity, SurfaceView, âm thanh, lưu trữ
  src/main/java/vn/bolac/host/         Bố cục 16:9 (Layout), cảm ứng (Touch), phóng hình (Screen16x9)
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
```

## Tài liệu

- [PORTING_DECISION.md](docs/PORTING_DECISION.md) — vì sao chạy bytecode gốc thay vì viết lại
- [WIDESCREEN_LAYOUT.md](docs/WIDESCREEN_LAYOUT.md) — cách mở rộng ra 16:9
- [TOUCH_CONTROLS.md](docs/TOUCH_CONTROLS.md) — thao tác cảm ứng và vùng chạm
- [BUILD_AND_INSTALL.md](docs/BUILD_AND_INSTALL.md) — build và cài APK
- [REVIEW.md](docs/REVIEW.md) — danh sách duyệt
