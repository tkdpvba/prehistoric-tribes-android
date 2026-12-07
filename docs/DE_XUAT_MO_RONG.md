# Các hạng mục lớn chưa làm và đề xuất kỹ thuật (12/2026)

Các yêu cầu dưới đây đụng tới cấu trúc dữ liệu của mã game gốc (bytecode J2ME chạy nguyên bản).
Theo nguyên tắc "báo rõ nguyên nhân và đề xuất trước khi thay đổi kiến trúc lớn", phần này chưa sửa.
Bằng chứng lấy từ mã giả trong `docs/handoff/code/` và từ chạy thử.

## 1. 100 nhân vật, 70 công trình mỗi bộ lạc

Tiến độ (bước M1 đã xong, M2 và M3 còn lại): xem [MO_RONG_GIOI_HAN.md](MO_RONG_GIOI_HAN.md).

Hiện tại: mỗi phe tối đa 50 người (ô 1..50 phe ta, 51..100 phe địch) và 30 công trình (1..30, 31..60).

Lý do không đổi được bằng cách sửa vài hằng số:

- Trạng thái thực thể là một mảng `byte[9983]` kiểu "mỗi thuộc tính 101 ô": thuộc tính `A` của người
  `id` nằm ở `e[A + id]` với `A` là bội của 101 (0, 101, 202 ... 9933). Các con số này nằm cứng ở
  khoảng 3.400 chỗ trong `b.class` và `f.class`. Muốn 100 người mỗi phe (200 ô) thì mọi hằng phải đổi
  sang bội của 201, kể cả các phép cộng gộp kiểu `(8749 + -v4)`.
- Mã người và công trình được ghi thẳng vào ô bản đồ (`c[y][x]`, kiểu byte có dấu): 1..100 là người,
  -1..-60 là công trình, -61 trở xuống là cây / đá / thú. 200 người hay 140 công trình vượt quá phạm vi
  byte (-128..127) và chồng lên vùng mã của vật thể.
- Danh sách nhóm quân (`byte[][50]`), các vòng lặp `< 50`, `< 30` (khoảng 70 chỗ), cách tính phe
  `(id - 1) / 50` đều cố định theo 50 / 30.

## 2. Bản đồ rộng gấp đôi: ĐÃ LÀM (Vùng Đất Rộng 128 × 128); 4 bộ lạc: chưa

Bản đồ mở rộng "Vùng Đất Rộng (Mới)" ở chế độ tùy chỉnh: 128 × 128 ô, gấp đôi rộng và cao bản
"Vùng Đất" 64 × 64 (tọa độ byte có dấu tối đa 127 nên 128 là cỡ lớn nhất dùng được). Cách làm và
giới hạn: xem `app/src/main/java/vn/bolac/host/BigMap.java` và mục "Bản đồ mở rộng" ở
[TOUCH_CONTROLS.md](TOUCH_CONTROLS.md). Bản đồ này vẫn theo giới hạn 50 người / 30 công trình mỗi
phe của mục 1.

Bốn bộ lạc: toàn bộ phần mô phỏng (lớp `b`) chỉ biết 2 phe: kho tài nguyên `a[2][...]`, đối thủ
tính bằng `phe ^ 1` (khoảng 15 chỗ), id phe từ `(id - 1) / 50`. Cần thêm dữ liệu, AI và luật thắng thua.

## 3. Thu nhỏ bản đồ dưới 100%: ĐÃ LÀM (x0,5), bằng cách dựng nhiều lượt

Nới bộ đệm của game thì lẫn hình (bảng giao diện cùng bộ đệm với bản đồ). Cách đã làm (`Wide.java`): khi
mức phóng dưới 1, sau mỗi lần game dựng bản đồ, ta gọi lại đúng các hàm vẽ nền `n()` và vẽ người / vật /
sương mù `u()` của game ở vài vị trí camera khác, mỗi lượt vẽ vào một ảnh nháp (đổi lớp vẽ của game, nên bộ
đệm thật và trạng thái game không đổi), rồi ghép các lượt (mỗi lượt giữ phần giữa, chồng 6 cột) thành ảnh
rộng và co về màn hình bằng trung bình điểm. Ở x0,5 là 6 lượt, khoảng 37 ms trên máy tính (nhịp game 120 ms);
trên điện thoại chậm hơn, chưa đo. Chạm lúc thu nhỏ: `Touch.setCursor` đổi ô chạm trên màn hình thành ô
trên toàn bản đồ rồi dời vùng 21 × 14 của game tới đó. Giới hạn: hình nhân vật / công trình rộng hơn 3 ô
sát mép giữa hai lượt có thể bị cụt; chọn quét một vùng lớn hơn 21 × 14 ô chưa được.

## 4. Hoạt ảnh nhân vật mượt hơn

Đo được: khi đứng yên màn hình vẽ 8,3 khung/giây, đúng nhịp game gốc (120 ms). Khi kéo bản đồ là 62
khung/giây. Nhân vật chỉ đổi hình và vị trí ở mỗi nhịp game, vì game cập nhật vị trí và khung hoạt
ảnh trong cùng bước mô phỏng. Vẽ lặp khung cũ thì không mượt hơn nên không làm.

## Đề xuất

| Cách | Làm gì | Ưu | Nhược |
|---|---|---|---|
| A. Viết lại phần mô phỏng | Dịch `b.pseudo.txt` (9.400 dòng) và phần dữ liệu của `f` sang Java với mảng `int`, giới hạn cấu hình được (người, công trình, phe, kích thước map). Giữ nguyên bảng số liệu và đồ họa gốc | Làm được cả 1, 2, 3, 4; dễ thêm map | Khối lượng lớn, phải kiểm thử lại toàn bộ lối chơi, file lưu cũ không dùng được |
| B. Vá bytecode từng phần | Đổi stride 101 → 201 và đổi mã ô bản đồ sang `short` bằng công cụ vá | Giữ mã gốc | Phải sửa hàng nghìn chỗ trong mã đã làm rối tên; rủi ro lỗi ngầm rất cao. Không khuyến nghị |
| C. Làm riêng phần hiển thị | Tự vẽ bản đồ và nhân vật từ dữ liệu game (ô, vị trí, khung hình), nội suy vị trí giữa hai nhịp | Làm được thu nhỏ và hoạt ảnh mượt mà không đổi lối chơi | Vẫn giữ 50 người / 30 công trình / 2 phe; khoảng 1–2 tuần |

Đề xuất: làm C trước (thu nhỏ, mượt hơn, ít rủi ro), rồi mới quyết định có làm A hay không.
