# Điều khiển cảm ứng

Tọa độ dưới đây tính trên khung logic 426×240 (mã trong `Touch.java`, vị trí nút trong `Hud.java`).

## Trên bản đồ

| Thao tác | Kết quả |
|---|---|
| Chạm | Đặt con trỏ vào ô đó và bấm "chọn" (chọn dân, ra lệnh đi / làm việc / đánh) |
| Kéo một ngón | Dời bản đồ (mượt theo từng điểm ảnh, thả tay còn trượt theo đà) |
| Giữ khoảng 0,35 giây (hiện vòng vàng) rồi kéo | Quét chọn nhiều dân |
| Kéo hai ngón | Cũng dời bản đồ |
| Xòe / chụm hai ngón | Phóng to tới x2 / thu về x1 (chưa thu nhỏ quá cỡ gốc) |
| Đang đặt công trình / cờ: kéo bóng | Bóng bám theo ngón tay từng ô, vẽ lại ngay (không chờ nhịp game) |
| Đang đặt công trình: chạm, hoặc kéo chính bóng công trình | Dời bóng |
| Đang đặt công trình: ✓ / ✗ cạnh bóng | Xây (đặt được thì tự đóng bảng xây, về màn chơi; chỗ sai thì vẫn ở chế độ đặt) / hủy |
| Nút Back của máy | Phím mềm phải: bỏ chọn, quay lại, mở cài đặt |

## Nút trong trận

| Vị trí | Nút | Việc làm |
|---|---|---|
| Góc phải, dưới bảng thông tin người đang chọn | Bánh răng | Mở menu cài đặt / tạm dừng |
| Cạnh bánh răng | ▶▶ `x1` | Tốc độ x1 → x2 → x5 → x10 |
| Giữa mép trái | Búa | Mở bảng xây |
| Dưới búa | Loa | Báo động (chọn nơi rồi ✓); bấm lần nữa để giải trừ |
| | Cờ | Tập hợp (chọn nơi rồi ✓); bấm lần nữa để giải tán |
| | Bảng tin | Lọc tin: tất cả / đã chọn / không có |
| Mép phải | Giáo và chùy | Toàn dân lấy vũ khí (xem dưới) |
| Dưới nút giáo | Bản đồ | Bản đồ nhỏ |
| Hai góc dưới (khi có việc cần) | ☰ ✓ ✗ ▶ | Phím mềm của game |
| Bảng xây | Danh sách bên trái (ảnh + tên) | Chạm để xem ảnh lớn, mô tả, giá bên phải; ✓ (trái) để xây, ✗ (phải) để đóng |
| Lò rèn | Biểu tượng vũ khí, rồi − + | Chọn loại, giảm / tăng số lượng đặt rèn |
| Thanh dưới | Hoa văn giữa thanh (thay số 7, 9) | Vùng cũ của phím 7 và 9 vẫn nhận chạm: chạm để gọi nhóm, giữ để gán nhóm |

## Menu hack (ẩn)

Giữ ô **dân số** ở góc trên trái khoảng 0,8 giây. Menu hiện giữa màn hình. Đóng bằng dòng "Đóng Menu" hoặc nút Back. Gồm: tài nguyên ta / địch +1000, thêm 10 chùy xương
và 10 rìu tomahawk vào kho (kho ô 9, 10; tối đa 99), đưa máu và sức mạnh của người đang chọn lên tối
đa, thêm 5 dân ta / địch, tự đóng gợi ý. Tốc độ game chỉnh bằng nút tua trên màn hình.

## Toàn dân lấy vũ khí

Người lớn (từ 12 tuổi) đang tay không hoặc chỉ cầm đá được cử tới kho (công trình "Kho") gần nhất, lấy
loại tốt nhất còn trong kho (thứ tự: rìu tomahawk, chùy xương, rìu đá, giáo, đá, gậy; người cầm đá chỉ
đổi khi có loại tốt hơn). Mỗi người một cây, không cử quá số vũ khí đang có. Người đang làm việc
(chặt cây, làm trong nhà...) được ghi lại việc cũ và **tự quay lại đúng việc đó** sau khi lấy xong.
Người đã có vũ khí không bị gọi. Nếu người chơi giao việc khác giữa chừng thì không giao lại việc cũ.
Việc ghi nhớ này không lưu vào file lưu: tải lại ván giữa chừng thì người đó lấy xong sẽ đứng rảnh.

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

- Chưa thu nhỏ bản đồ để nhìn xa hơn cỡ gốc (xem [DE_XUAT_MO_RONG.md](DE_XUAT_MO_RONG.md)).
- Chưa thử trên màn cảm ứng thật: ngưỡng chạm / kéo / giữ có thể cần chỉnh.
