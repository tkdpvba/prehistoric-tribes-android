# Bố cục 16:9

## Khung hình

- Khung logic **426×240** (gốc 320×240), thêm 106 px bề ngang.
- Khung vẽ thật gấp 3: **1278×720** (`Screen16x9.RENDER`), rồi co đều hai chiều cho vừa màn hình
  (1920×1080: thêm 1,5 lần, lọc mịn). Màn không đúng 16:9 có viền đen, không kéo giãn.
- Đồ họa gốc được nhân điểm ảnh nguyên; chữ, nút mới vẽ ở độ phân giải thật.
- Chỉnh màu: bão hòa 1.10, tương phản 1.06 (`Screen16x9.SATURATION`, `CONTRAST`; đặt 1.0 để giữ
  đúng màu gốc).

## Từng loại màn (`Layout.java`)

| Màn | Cách mở rộng | Hàm |
|---|---|---|
| Trong trận | Bản đồ vẽ rộng thật, 21 cột ô: thấy thêm bản đồ | vá bytecode |
| Thanh tài nguyên, gợi ý phím, thanh lệnh, bảng xây | Chèn thêm nền giấy da vào các khoảng trống; nút ✓ ✗ ra hai góc | `panel`, `gapsFor` |
| Menu có phong cảnh | Giữ khối 320 ở giữa, hai bên soi gương phần rìa | `screen` → `centre` |
| Logo | Như trên | `splash` |
| Cốt truyện, trợ giúp, giới thiệu, bản đồ nhỏ | Nối dài nền giấy da, không lặp chữ | `centre` |
| Hội thoại dẫn truyện | Nối dài tấm bảng; phần cảnh soi gương, tránh bong bóng thoại | `centre` |
| Tạm dừng, hội thoại trong trận | Giữa là bảng, hai bên là khung trận gần nhất | `underlay`, `overlay` |

Nhân vật, quái, ô bản đồ, vật phẩm, chữ và biểu tượng luôn giữ nguyên kích thước điểm ảnh gốc.
"Chèn nền" chỉ lặp lại các cột trống của giấy da hoặc rìa cảnh.

## Lớp giao diện cảm ứng (`Hud.java`)

Vẽ lên một bản chép của khung hình (game chỉ vẽ lại từng phần nên không được vẽ đè vào khung của
nó): thanh trên được dựng lại (dân số, năm, bốn tài nguyên), các nút lớn, ✓ ✗ cạnh công
trình, bảng thông báo giữa màn hình.

Bộ đếm "Năm N" **không có trong game gốc**: 500 nhịp = 1 năm, đúng bằng thời gian một người lớn
phe ta tăng một tuổi (trẻ dưới 12 tuổi lớn nhanh gấp đôi). Thanh nhỏ bên dưới cho biết phần đã qua.

## Mép giấy rách, lời thoại

- Mép rách của thanh trên / dưới (khung 526, 532 của game) trước được vẽ vào lớp bản đồ ở độ cao cố
  định. Khi bản đồ dời từng điểm hoặc phóng to, mép lệch thành một sọc ngang trên bản đồ và chỉ dài bằng
  màn 320. Nay game vẽ mép một lần vào ảnh riêng, rồi ảnh được trải sát mép thanh, đủ bề ngang
  (`Sprites.edge`, `Sprites.drawEdges`).
- Lời thoại trong trận (màn 20) được dời xuống dưới thanh trên / bảng thông tin người đang chọn
  (`Sprites.message`). Bảng thông báo lớn của lớp cảm ứng không hiện ở màn này nữa, tránh in hai lần.
- Hai số 7, 9 ở giữa thanh dưới được thay bằng hoa văn khắc (`ui/ornament.png`).

## Phóng to

Chỉ ảnh bản đồ co giãn (x1 đến x2, lấy điểm gần nhất), thanh và nút giữ nguyên (`Camera.java`).

## Giới hạn đã biết

- Hai bên menu và cảnh dẫn truyện là ảnh soi gương, để ý sẽ thấy đối xứng (cây, đám mây).
- Menu và hộp thoại vẫn rộng như bản 320 px, không dàn lại nội dung cho rộng hơn.
- Vị trí chèn nền được chọn theo chiều cao và vị trí từng thanh. Màn chưa chụp (thông tin dân
  làng, màn kết thúc chiến dịch, thiết lập chế độ tùy chỉnh) có thể bị chèn cắt ngang nội dung.
