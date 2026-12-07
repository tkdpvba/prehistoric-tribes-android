# Rà soát độ ổn định (12/2026)

## Chạy kiểm thử trên máy tính

```bash
python3 tools/build_game_jar.py
tools/desktop/test.sh                 # tất cả (khoảng 8 phút)
tools/desktop/test.sh pauseRace ui    # vài nhóm
SHOTS=/tmp/anh tools/desktop/test.sh build_save build_load   # kèm ảnh để đối chiếu công trình
```

Mỗi nhóm chạy game thật (bytecode gốc) trong một tiến trình riêng. Cặp `x_save` / `x_load`
dùng chung thư mục lưu, tương đương tắt hẳn app rồi mở lại. Máy ảo Android:
`tools/emulator_smoke.py` (workflow "Chạy thử trên máy ảo").

Nhóm `features` kiểm tra giới hạn phóng to, bảng xây, nút − + ở lò rèn và menu hack
(chạy riêng: `tools/desktop/test.sh features`). Các nhóm mới:

- `latency`: đo từ lúc nhấc ngón tay tới khi khung hình đầu tiên ở trạng thái mới được đưa ra màn
  hình, cho từng chức năng; chạy ba lượt (ít quân, 29 người, phóng to x2), kéo móng / cờ, khung/giây.
- `placeFlow`: đặt móng thành công thì tự về màn chơi, chỗ sai thì vẫn ở chế độ đặt, hủy nhanh.
- `arms`: toàn dân lấy vũ khí (số người theo số vũ khí, người có vũ khí không bị gọi, quay lại việc cũ).
- `dialogue`: lời thoại trong trận nằm dưới thanh trên.
- `oldMaps`: chọn "Vùng Đất" thường vẫn là 64 × 64, từng ô giống dữ liệu gốc (game/data/maps.json).
- `bigMap_save` / `bigMap_load`: bản đồ rộng 128 × 128, bốn góc đúng địa hình gốc (chỉ khác ở các
  lối mở), đi bộ tới cả bốn góc, một người đi tới (117,115), xây sát biên, lưu rồi mở lại (bản đồ,
  công trình, vị trí, sương mù ngoài 96 ô giữ nguyên).
- `tapJump`: chạm vào một người dân (ở 100%, đã kéo lệch phần lẻ trong ô) thì khung nhìn đứng yên,
  không nhảy theo việc game tự cuộn camera. Chạy ở mức khác bằng `-Dtribes.zoom=0.67`.
- `selectStill`: chọn một người dân ở 100%, 200% và 80% thì bản đồ trên màn hình không dịch chỗ (so điểm
  ảnh trước / sau).
- `zoomHitch` (đo): khung hình dài nhất khi chụm / xòe qua mức 100%.
- `panCover`: kéo liên tục khi thu nhỏ tối đa (2/3, thấy gấp rưỡi) trên bản đồ rộng, mọi khung hình dùng ảnh ghép phủ hết
  khung nhìn (không bị đứng hình hay lem mép).
- `fpsPan` (đo, không nằm trong bộ chạy mặc định): số khung hình/giây khi kéo ở 100%, 200%, 67%,
  75% và khi chụm/xòe; thêm `-Dtribes.prof=1` để lấy mẫu hàm tốn thời gian.
- `armsStores`: chọn Kho gần nhất theo đường đi thật (tường chắn, Kho không tới được).
- `armsSkill`: cận chiến hơn -> chùy xương, ném hơn -> rìu tomahawk, hết loại ưu tiên thì theo thứ
  tự dự phòng của game, bấm lại không trùng, người chơi đổi lệnh giữa đường không bị ghi đè, hết vũ
  khí không cử ai, Kho bị phá khi đang đi không kẹt.
- `hackOne`: chọn đúng một người vẫn mở được menu hack, chỉ người đó được tăng, vẫn giữ chọn.
- `campaignWin`: thắng màn 1, 2, 3 liên tiếp, bảng điểm đủ 6 dòng có số.

Trên GitHub Actions: workflow "Kiểm thử trên máy tính" chạy toàn bộ (một kịch bản hỏng là cả lần
chạy hỏng); "Chạy thử trên máy ảo" chạy APK thật trên Android 11, có thêm thắng màn 1, 2, lời thoại,
bản đồ rộng.

Gỡ lỗi: game gốc nuốt mọi ngoại lệ trong vòng lặp mô phỏng. Chạy kèm `-Xlog:exceptions=info` để thấy
lỗi bị nuốt (cách đã dùng để tìm lưới tìm kiếm 6 x 6 của bản đồ 96 ô).

## Đo độ trễ (máy tính, 12/2026)

Khoảng thời gian từ lúc nhấc ngón tới khi hình mới hiện ra.

| Thao tác | Trước | Sau (ít quân / 29 người / phóng to x2) |
|---|---|---|
| Mở bảng xây | 999 ms | 35 / 46 / 10 ms |
| Đóng bảng xây (✗) | 877 ms | 20 / 18 / 16 ms |
| Mở tập hợp | 1355 ms | 31 / 14 / 15 ms |
| Hủy tập hợp | 1358 ms | 10 / 23 / 25 ms |
| Mở báo động | 1368 ms | 20 / 14 / 18 ms |
| Hủy báo động | 1353 ms | 25 / 21 / 18 ms |
| Hủy đặt móng | 1356 ms | 21 / 20 / 20 ms |
| Đặt móng xong, về màn chơi | (game mở lại bảng xây) | 20–25 ms |
| Kéo móng nhà 1 ô | 50 ms | 18 ms |
| Kéo cờ tập hợp 1 ô | 123 ms | 9 ms |
| Mở / đóng cài đặt | 153 / 248 ms | 39 / 129 ms |
| Mở menu hack | giữ 1,5 s | giữ 0,8 s (cố ý, menu ẩn) |

Khung hình: đứng yên 8,3 khung/giây (nhịp game gốc 120 ms, không đổi); kéo bản đồ 62 khung/giây.

Nguyên nhân khựng: game gốc chỉ nhận một phím mỗi nhịp 120 ms. Mỗi nút trên màn hình được làm bằng
một chuỗi phím giả lập (mở thanh lệnh, chọn lệnh, bấm, lùi ra), mất 8-10 nhịp, và màn hình bị giữ
nguyên trong lúc đó để khỏi thấy thanh lệnh cũ. Nay `Touch.keyNow` cho game xử lý phím ngay, đúng các
bước f.h() vẫn làm (ae() ở thanh lệnh, V() và k() ở chế độ thường, xóa cờ phím), cả chuỗi xong trong
một bước trên luồng game; chạm cũng được xử lý lúc game nghỉ giữa hai nhịp (`Camera.sleep`).

## Lỗi đã sửa

| Lỗi | Nguyên nhân | Nhóm kiểm thử |
|---|---|---|
| pause/resume sát nhau làm game kẹt ở trạng thái tạm dừng | `pause()` chỉ đặt cờ khi việc trong hàng đợi chạy, `resume()` đọc cờ cũ rồi bỏ qua | pauseRace |
| Rời app lúc đang tải rồi quay lại sinh luồng game thứ hai | `resume` gọi `startApp()` khi màn chơi chưa dựng xong | pauseLoading |
| Ghi lưu hỏng một lần thì không lưu được nữa cho tới khi mở lại app | kho giữ dấu "đã xóa", lần xóa sau báo lỗi | store, saveFailure |
| Rời app khi đang ở menu tạm dừng không lưu | `saveNow()` chỉ nhận lúc đang trong trận | menu_save |
| Hai lần chạm nhanh: lần đầu bấm vào chỗ của lần sau | phím sinh ra trong một bước bị xếp sau lần chạm kế tiếp | doubleTap |
| Ba ngón rồi nhấc một ngón làm bản đồ nhảy | không xử lý `ACTION_POINTER_UP` | gestures |
| Nguy cơ treo (deadlock) khi rời app lúc đổi nhạc | hai khóa lấy ngược thứ tự | audio |
| Nhạc đã dừng tự kêu lại, hoặc kêu khi app ở nền | trạng thái tạm dừng nhạc không đủ | audio |
| Trang cuối của trợ giúp bị phóng thành bảng thông báo | nhận nhầm văn bản ngắn là thông báo | (xem ảnh) |

Phụ: file lưu hỏng không còn làm xin bộ nhớ vô lý; ghi lưu có `fsync`; lưu hỏng thì báo trên
màn hình và thử lại sau 10 giây; file nhạc tạm được xóa ngay; nhớ kết quả tìm biến bằng reflection.

## Không đổi

- (Đợt rà soát này) gameplay, tốc độ, chỉ số, nhiệm vụ, tài nguyên gốc, định dạng file lưu.
- Phông chữ: đủ mọi ký tự tiếng Việt và ký tự game dùng.
- Camera bản đồ nhỏ: bản đồ nhỏ nhất 48 ô, khung nhìn 21 × 14 ô, nên không có trường hợp
  bản đồ bé hơn màn hình.
