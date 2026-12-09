# Điều khiển cảm ứng

Tọa độ dưới đây tính trên khung logic 426×240 (mã trong `Touch.java`, vị trí nút trong `Hud.java`).

## Trên bản đồ

| Thao tác | Kết quả |
|---|---|
| Chạm | Đặt con trỏ vào ô đó và bấm "chọn" (chọn dân, ra lệnh đi / làm việc / đánh) |
| Kéo một ngón | Dời bản đồ (mượt theo từng điểm ảnh, thả tay còn trượt theo đà) |
| Giữ khoảng 0,35 giây (hiện vòng vàng) rồi kéo | Quét chọn nhiều dân |
| Kéo hai ngón | Cũng dời bản đồ |
| Xòe / chụm hai ngón | Phóng to tới x2, thu nhỏ tới x0,5 (thấy gấp đôi bề ngang và bề dọc; xem `Wide.java`). Khi thu nhỏ, chạm vào ô nào thì game dời vùng 21 × 14 ô của nó tới ô đó |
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

Giữ ô **dân số** ở góc trên trái (hoặc ảnh người đang chọn) khoảng 0,8 giây. Menu hiện giữa màn hình. Đóng bằng dòng "Đóng Menu" hoặc nút Back. Gồm: tài nguyên ta / địch +1000, thêm 10 chùy xương
và 10 rìu tomahawk vào kho (kho ô 9, 10; tối đa 99), đưa máu và kỹ năng đánh của người đang chọn lên tối
đa (máu theo tuổi, kỹ năng 9 là mức cao nhất của game), thêm 5 dân ta / địch, tự đóng gợi ý, **Xóa sương mù** (bật / tắt: mọi ô coi như đang nhìn thấy, thấy cả quân địch đang đi) và **Mở full map** (bật / tắt: mọi ô coi như đã khám phá, thấy hết địa hình; ô ngoài tầm nhìn vẫn tối). Cả hai chỉ đổi cách hiển thị, không đổi file lưu. Tốc độ game chỉnh bằng nút tua trên màn hình.

## Bản đồ mở rộng

Chơi → Tùy Chỉnh (mở ngay, không cần qua màn 1 chiến dịch) → độ khó → hàng vàng **"Map 1"** dưới danh sách bản đồ gốc. Bản đồ 128 × 128 ô: góc trên trái là "Vùng Đất" gốc (dân, kẻ địch,
vật thể giữ nguyên), ba góc còn lại ghép địa hình của "Hồ Lớn", "Đèo Sa Mạc", "Nhà Mới" (cắt 64 × 64),
có 8 lối đi mở qua đường ghép. File bản đồ gốc không bị sửa; chọn "Vùng Đất" thường vẫn ra bản 64 × 64.
Lưu / tải: dùng ô lưu như mọi ván tùy chỉnh, kèm tệp phụ `xmap_t2.dat` (cờ bản đồ rộng và sương mù
ngoài 96 ô). Giới hạn: vẫn 50 người / 30 công trình mỗi phe; đường đi của game chỉ tránh vật cản gần,
nên đi xa qua các góc nên chạm từng chặng.

## Toàn dân lấy vũ khí

Người lớn (từ 12 tuổi) đang tay không hoặc chỉ cầm đá được cử tới Kho gần chính người đó nhất (tính
theo đường đi thật, bỏ qua Kho không tới được). Vũ khí theo đúng luật tự trang bị của game: cận chiến
>= ném thì ưu tiên chùy xương, rìu đá, gậy, rồi rìu tomahawk, giáo, đá; ném > cận chiến thì rìu
tomahawk, giáo, đá, rồi chùy xương, rìu đá, gậy. Người cầm đá chỉ đi khi lấy được loại khác đá. Mỗi
người một cây, không cử quá số vũ khí đang có; bấm lại khi đang có người đi không tạo lệnh trùng. Người đang làm việc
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

## Bản đồ nhỏ ở góc trên phải

Trong trận, góc trên bên phải luôn có bản đồ nhỏ (`Minimap.java`): màu thật của từng loại ô nền (bảng `MinimapPalette`, đo bằng `Tests.tilePalette`), cây / đá tối hơn nền, công trình và quân hai phe (quân địch chỉ hiện khi đang thấy), vùng chưa khám phá để tối, khung vàng là phần đang nhìn. Chạm vào bản đồ nhỏ để chuyển khung nhìn tới chỗ đó. Các nút cài đặt / tua / giáo / bản đồ dời xuống dưới bản đồ nhỏ. Nút "Bản đồ" vẫn mở màn bản đồ toàn màn hình của game.

Nút bản đồ (dưới cùng cột nút bên phải) đổi cỡ bản đồ nhỏ: to (mặc định) → nhỏ hơn 40% → ẩn → to. Bản đồ toàn màn hình cũ không còn nút mở.

## Map 1: bộ lạc địch ở góc xa

Ở trận mới trên Map 1, nhịp game đầu tiên dời cả bộ lạc địch (công trình, người) sang góc trên phải (cộng 64 cột, tìm chỗ trống quanh đó) để cách người chơi khoảng 100 ô (`BigMap.relocateEnemy`). Tải bản lưu thì không dời lại.
