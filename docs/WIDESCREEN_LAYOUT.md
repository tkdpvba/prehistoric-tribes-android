# Bố cục 16:9

## Khung hình

- Khung logic **426×240** (gốc 320×240), thêm 106 px bề ngang.
- Phóng đều hai chiều: 1280×720 = 3 lần (1278×720), 1920×1080 = 4,5 lần (1917×1080). Màn hình
  không đúng 16:9 có viền đen, không kéo giãn.
- Hệ số lẻ: nhân điểm ảnh nguyên (×5) rồi co mịn, để điểm ảnh đều và cạnh vẫn nét
  (`Screen16x9.prescale`, `GameView.draw`).
- Chỉnh màu: bão hòa 1.10, tương phản 1.06 (`Screen16x9.SATURATION`, `CONTRAST`; đặt 1.0 để giữ
  đúng màu gốc).

## Từng loại màn (`Layout.java`)

| Màn | Cách mở rộng | Hàm |
|---|---|---|
| Trong trận | Bản đồ vẽ rộng thật, 20 cột ô: thấy thêm bản đồ | vá bytecode |
| Thanh tài nguyên, gợi ý phím, thanh lệnh, bảng xây | Chèn thêm nền giấy da vào các khoảng trống; nút ✓ ✗ ra hai góc | `panel`, `gapsFor` |
| Menu có phong cảnh | Giữ khối 320 ở giữa, hai bên soi gương phần rìa | `screen` → `centre` |
| Logo | Như trên | `splash` |
| Cốt truyện, trợ giúp, giới thiệu, bản đồ nhỏ | Nối dài nền giấy da, không lặp chữ | `centre` |
| Hội thoại dẫn truyện | Nối dài tấm bảng; phần cảnh soi gương, tránh bong bóng thoại | `centre` |
| Tạm dừng, hội thoại trong trận | Giữa là bảng, hai bên là khung trận gần nhất | `underlay`, `overlay` |

Nhân vật, quái, ô bản đồ, vật phẩm, chữ và biểu tượng luôn giữ nguyên kích thước điểm ảnh gốc.
"Chèn nền" chỉ lặp lại các cột trống của giấy da hoặc rìa cảnh.

## Giới hạn đã biết

- Hai bên menu và cảnh dẫn truyện là ảnh soi gương, để ý sẽ thấy đối xứng (cây, đám mây).
- Menu và hộp thoại vẫn rộng như bản 320 px, không dàn lại nội dung cho rộng hơn.
- Vị trí chèn nền được chọn theo chiều cao và vị trí từng thanh. Màn chưa chụp (thông tin dân
  làng, màn kết thúc chiến dịch, thiết lập chế độ tùy chỉnh) có thể bị chèn cắt ngang nội dung.
