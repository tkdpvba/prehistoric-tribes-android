# Điều khiển cảm ứng

Tọa độ dưới đây tính trên khung logic 426×240 (mã trong `Touch.java`).

## Trên bản đồ

| Thao tác | Kết quả |
|---|---|
| Chạm | Đặt con trỏ vào ô đó và bấm "chọn" (chọn dân, ra lệnh đi / làm việc / đánh) |
| Kéo một ngón | Chọn vùng nhiều dân (chế độ chọn vùng sẵn có của game) |
| Kéo hai ngón | Dời bản đồ |
| Đang đặt công trình: chạm / kéo | Dời bóng công trình |
| Đang đặt công trình: chạm lại đúng ô | Xây |
| Nút Back của máy | Phím mềm phải: bỏ chọn, quay lại, mở tạm dừng |

## Thanh dưới trong trận (y ≥ 218)

| Vùng x | Nút | Phím gửi cho game |
|---|---|---|
| 0–30 | III / ✓ | phím mềm trái |
| 46–92 | `x1` (tăng tốc, của bản mod) | `*` |
| 100–146 | `mod` (menu hack) | `0` |
| 115–150 | `1~i` (chỉ khi có thông báo) | phím 1 |
| 186–215 | `7` — chạm: gọi nhóm; giữ: gán nhóm | phím 7 |
| 215–246 | `9` — như trên | phím 9 |
| 262–318 | `3~` bản đồ nhỏ | phím 3 |
| 396–426 | ≡ / ✗ | phím mềm phải |

Bản game này dùng mã chữ của bàn phím QWERTY cho các phím số (7 = `v`, 9 = `n`, 3 = `y`, 1 = `r`).

## Thanh lệnh và bảng xây

- Thanh lệnh: chạm thẳng vào biểu tượng để chọn lệnh.
- Bảng xây: chạm hình công trình để chọn; mũi tên trái/phải để đổi; bên phải khung chữ để cuộn;
  ✓ ✗ ở hai góc.

## Menu

- Chạm vào dòng cần chọn.
- Màn hỏi có/không: chạm ✓ hoặc ✗.
- Cốt truyện, hội thoại: chạm bất kỳ đâu để đi tiếp.
- Màn "Đã tạm dừng" (khi mở lại app): chạm bất kỳ đâu để chơi tiếp.
- Vuốt dọc / ngang: phím lên-xuống / trái-phải.

## Chưa có

- Chưa có phóng to / thu nhỏ bản đồ.
- Chưa thử trên màn cảm ứng thật: ngưỡng phân biệt chạm và kéo (6 px logic) có thể cần chỉnh.
