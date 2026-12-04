# Quyết định cách chuyển sang Android

Gói bàn giao đưa ra hai hướng: **A** viết lại game từ đặc tả, **B** chạy mã J2ME gốc trên lớp
tương thích. Đã chọn **B**.

## Lý do

- Yêu cầu là giữ đúng đồ họa và lối chơi gốc. Chạy chính bytecode gốc thì luật chơi, AI, hoạt
  ảnh, chiến dịch giống bản gốc mà không phải đoán lại từ mã giả đã làm rối.
- Phần API MIDP game dùng khá nhỏ (Canvas, Graphics, Image, RecordStore, Player), viết lại được.
- Phần vẽ làm bằng phần mềm vào mảng ARGB, nên máy tính và Android cho ra cùng điểm ảnh; nhờ vậy
  thử và chụp màn hình được mà không cần thiết bị.

## Đánh đổi

- Logic game vẫn là mã làm rối; sửa luật chơi phải vá bytecode.
- Cảm ứng được dịch thành phím và vài biến trạng thái của game, đọc ghi bằng reflection.
- Dùng Java thay vì Kotlin: lớp tương thích phải khớp chữ ký API Java mà bytecode gọi, và dự án
  không cần thư viện nào.

## Những gì bị thay đổi so với jar gốc

`game/original/` không bị sửa. `tools/build_game_jar.py` sinh `app/libs/tribes-game.jar` với các vá:

1. Bộ đệm bản đồ 350 → 460 px, 15 → 20 cột ô (`tools/widescreen.py`).
2. Chuyển vài lời gọi vẽ sang `vn.bolac.host.Layout` để dàn HUD và menu ra 426 px.
3. Mỗi khung hình gọi `vn.bolac.host.Touch.frame()` (thay một lời gọi `Thread.yield`).
4. `Class.getResourceAsStream` → `vn.bolac.host.Res.open`, vì game đọc tài nguyên bằng một lần
   `read()` duy nhất, luồng nén trong jar/APK chỉ trả về một phần.
5. Đổi thứ tự khối lệnh của `f.i(int)` (`tools/dex_fix.py`). Công cụ D8 của Android bị lỗi nội bộ ở
   method này ngay trên jar gốc; các lệnh xử lý giữ nguyên.

Ngoài ra, app bỏ khối `gAMA` của PNG trước khi giải mã (`vn/bolac/host/Png.java`), vì Android đổi
màu theo khối đó, khác với bảng màu gốc.

## Phần của người mod

Jar nguồn là bản đã mod, không phải bản phát hành gốc:

- Lớp `H` (tăng tốc) và font tiếng Việt trong lớp `c` là của modder. Phần nhận phím và vẽ của
  menu hack được thay bằng `ModMenu.java`. Menu hack giờ ẩn: giữ ô dân số 1,5 giây (`Touch.poll`). Nút tốc độ trên màn hình đặt x1/x2/x5/x10.
- Người mod có thể đã đổi một số hằng (giới hạn dân, công trình, tốc độ). Chưa đối chiếu lại.

## Thiếu hoặc phải dựng lại

- Gói bàn giao không có thư mục chữ `0/` của jar. Ba tệp `0/s`, `0/t`, `0/d0` được dựng lại từ
  `game/data/strings.json` (`tools/rebuild_text.py`). Chưa so được với tệp gốc.
- Ảnh `/l3` được mã game gọi tới nhưng không có trong gói; lỗi này được game tự bỏ qua.
- J2ME dùng font hệ thống của điện thoại. Ở đây dùng **Baloo 2 ExtraBold** (SIL OFL 1.1), sinh
  sẵn thành bảng chữ khử răng cưa (`tools/make_font.py` → `font_ui.bin`, `font_big.bin`).

## Bản vá thêm cho độ nét và độ mượt

- Ảnh đích của game (màn hình, bộ đệm) lưu gấp 3 lần (`Screen16x9.RENDER`); ảnh gốc được nhân
  điểm ảnh nguyên khi vẽ, chữ và nút vẽ thẳng ở độ phân giải thật.
- Bộ đệm bản đồ rộng thêm một cột; lời gọi vẽ bản đồ và lệnh ngủ giữa hai nhịp được chuyển sang
  `Camera` để kéo mượt theo điểm ảnh. Thế giới game vẫn chạy đúng nhịp cũ (120 ms).
- Chữ có viền của game được vẽ một lần bằng `Text.outlined`.
