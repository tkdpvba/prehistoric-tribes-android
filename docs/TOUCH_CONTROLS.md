# Điều khiển cảm ứng

Tọa độ dưới đây tính trên khung logic 426×240 (mã trong `Touch.java`, vị trí nút trong `Hud.java`).

## Trên bản đồ

| Thao tác | Kết quả |
|---|---|
| Chạm | Đặt con trỏ vào ô đó và bấm "chọn" (chọn dân, ra lệnh đi / làm việc / đánh) |
| Kéo một ngón | Dời bản đồ (mượt theo từng điểm ảnh, thả tay còn trượt theo đà) |
| Giữ khoảng 0,35 giây (hiện vòng vàng) rồi kéo | Quét chọn nhiều dân |
| Kéo hai ngón | Cũng dời bản đồ |
| Đang đặt công trình: chạm, hoặc kéo chính bóng công trình | Dời bóng |
| Đang đặt công trình: ✓ / ✗ cạnh bóng | Xây / hủy |
| Nút Back của máy | Phím mềm phải: bỏ chọn, quay lại, mở cài đặt |

## Nút trong trận

| Vị trí | Nút | Việc làm |
|---|---|---|
| Góc trên phải | Bánh răng | Mở menu cài đặt / tạm dừng |
| Cạnh bánh răng | ▶▶ `x1` | Tốc độ x1 → x2 → x5 → x10 |
| Giữa mép trái | Búa | Mở bảng xây |
| Dưới búa | Loa | Báo động (chọn nơi rồi ✓); bấm lần nữa để giải trừ |
| | Cờ | Tập hợp (chọn nơi rồi ✓); bấm lần nữa để giải tán |
| | Bảng tin | Lọc tin: tất cả / đã chọn / không có |
| Giữa mép phải | Bản đồ | Bản đồ nhỏ |
| Hai góc dưới (khi có việc cần) | ☰ ✓ ✗ ▶ | Phím mềm của game |
| Bảng xây | ◀ ▶ lớn trên ✓ ✗ | Đổi công trình |
| Thanh dưới | `7` `9` | Chạm: gọi nhóm; giữ: gán nhóm |

## Menu hack (ẩn)

Giữ ô **dân số** ở góc trên trái khoảng 1,5 giây. Đóng bằng dòng "Dong menu" hoặc nút Back.

## Menu

- Chạm vào dòng nào thì chọn ngay dòng đó.
- Thông báo và câu hỏi ngắn hiện thành bảng giữa màn hình; trả lời bằng ✓ ✗ ở hai góc.
- Cốt truyện, hội thoại: chạm bất kỳ đâu để đi tiếp.
- Màn "Đã tạm dừng" (khi mở lại app): chạm bất kỳ đâu để chơi tiếp.
- Vuốt dọc / ngang: phím lên-xuống / trái-phải.

## Tự động lưu

Sau mỗi 30 giây chơi ở trạng thái thường (không đang chọn quân hay xây), và khi app bị đưa xuống
nền. Ghi vào đúng ô mà mục "lưu" dùng, nên **thay thế bản lưu tay** trước đó.

## Chưa có

- Chưa có phóng to / thu nhỏ bản đồ.
- Chưa thử trên màn cảm ứng thật: ngưỡng chạm / kéo / giữ có thể cần chỉnh.
