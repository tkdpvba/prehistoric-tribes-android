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
(chạy riêng: `tools/desktop/test.sh features`).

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
