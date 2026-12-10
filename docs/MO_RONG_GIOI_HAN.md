# Mở rộng giới hạn game: tiến độ và việc còn lại (12/2026)

Mục tiêu của yêu cầu: tối đa 100 dân mỗi bên (gốc 50) và 70 công trình mỗi bên (gốc 30), trên bản đồ
mới "Vùng Đất Rộng" 128 x 128. Công việc chia ba bước (M1 -> M2 -> M3); lý do vì sao không thể chỉ đổi
vài hằng số nằm ở [DE_XUAT_MO_RONG.md](DE_XUAT_MO_RONG.md).

## M1 (XONG): mọi giá trị byte của mã game thành short

Mã người / công trình được ghi thẳng vào mảng bản đồ và bảng thực thể kiểu byte có dấu (-128..127). Muốn có
hơn 127 mã thì trước hết phải bỏ giới hạn byte. `tools/widen/Widen.java` (ASM, thư viện nằm ở
`tools/lib/asm-jb.jar`) biến đổi bytecode của lớp `b`, `f`, `H` sau khi các bản vá cũ đã chạy:

- mọi trường, tham số, kết quả, mảng `byte` thành `short` (trừ các bảng tài nguyên nạp từ tệp: `f.a`, `f.v`, `f.w`);
- `baload/bastore` thành `saload/sastore` theo kiểu mảng thật (phân tích luồng dữ liệu), `i2b` thành `i2s`;
- đọc / ghi luồng và `System.arraycopy` giữa mảng byte và short đi qua `vn.bolac.host.Wide16`
  (tệp tài nguyên: từng byte thành một short có dấu; bản lưu RecordStore: 2 byte mỗi phần tử);
- host (Arms, BigMap, Touch, ModMenu, ...) đọc trường theo tên và kiểu `short` (trùng tên thì thêm hậu tố `_w`).

Kết quả: hành vi giữ nguyên, cả 29 bộ kiểm thử (`tools/desktop/test.sh`) đều đạt, CI dựng APK thành công.
Định dạng file lưu đổi (16 bit mỗi phần tử), file lưu của bản APK trước không tải lại được.

## M2 (CHƯA LÀM): 100 dân mỗi bên

Phải đổi đồng thời, nhất quán, trong `b` và `f` (kèm host):

1. Bảng thực thể `e` (nay là `short[9983]`, mỗi thuộc tính 101 ô): bước 101 thành 201, các khối công trình (bước 61),
   khối thú / vật (bước 22) và các khối 100 / 50 ô ở cuối dời theo. Khoảng 690 chỗ truy cập có dạng
   `hằng + biến` (liệt kê bằng `tools/widen/audit/EntityIndexes.java`) và nhiều chỗ chỉ số tuyệt đối.
2. Cách đánh số: phe ta 1..100, phe địch 101..200, thú / vật 201..222 (hiện 101..122); `(id-1)/50`, `u*50`,
   các vòng lặp, danh sách nhóm quân `[5][50]` và mọi mảng cỡ 50 / 100 / 101 phải theo.
3. Hằng 50 / 51 / 99 / 100 / 101 nằm rải ở khoảng 136 phương thức (liệt kê bằng
   `tools/widen/audit/CandidateLiterals.java`); mỗi hằng có thể là mã người, số lượng, điểm ảnh hay bộ đếm nên
   cần đọc từng chỗ. Thử suy luận tự động theo "đơn vị" cho kết quả nhiễu (các trường nháp dùng chung trộn mọi loại
   số), nên cách khả thi là rà từng phương thức bằng mã giả `docs/handoff/code/*.pseudo.txt`, kiểm bằng so sánh trạng thái
   mô phỏng giữa bản gốc và bản mới (khi dân <= 50 hai bên phải giống hệt) và thử ca dân > 50.
4. Host: Arms, Touch, ModMenu, BigMap, Hud, Sprites dùng các độ lệch 101 / 50 cứng.

## M3 (CHƯA LÀM): 70 công trình mỗi bên

Mã công trình -1..-60 thành -1..-140; mã vật thể (cây, đá, thú) từ -61 trở xuống phải dời xuống dưới -140
(mọi so sánh với -60 / -61, bảng chỉ số vật thể); khối `e` của công trình bước 61 thành 141; các vòng `< 30`, `< 60`,
`(id-1)/30`.

## Bước 0 (XONG): công cụ so sánh mô phỏng

`tools/desktop/compare_trace.sh` chạy ván tùy chỉnh (bản đồ 5) 1500 nhịp rồi so mã băm bảng thực thể, ô bản đồ và kho
với `tools/desktop/golden/trace_map5_1500.txt` (lấy từ bản M1). Lặp lại hai lần cho kết quả y hệt (đã kiểm). Để
lặp lại được, test `trace` gieo lại bộ số ngẫu nhiên của game (seed 1) ở mọi nhịp trước khi có người và chạy tốc độ
thường (tốc độ x10 làm số bước mô phỏng mỗi khung phụ thuộc thời gian). Sau mỗi bước mở rộng, khi dân <= 50 và công
trình <= 30 thì phải "GIONG BAN CHUAN". Dùng `-Dtribes.dumpAt=N` để in toàn bộ bảng ở nhịp N khi cần tìm chỉ số lệch.

## Bước 1 (ĐANG LÀM): kết quả khảo sát bảng thực thể

Bảng thực thể là `f.e_w` (short[9983], cấp phát ở lớp `e` bằng hằng 9983). Công cụ
`tools/widen/audit/EntityAccess.java` (theo dõi cả biến cục bộ giữ bảng) cho thấy:

- 696 chỗ đọc / ghi bảng, toàn bộ nằm trong lớp `f`, ở 67 phương thức (con số "3.400 chỗ" ở bản đề xuất đếm cả
  hằng ngoài bảng nên quá lớn);
- dạng chỉ số: gần như luôn `hằng + biến` (591 chỗ), 35 chỗ chỉ số hằng, 9 chỗ biến + biến;
- chỉ 142 hằng khác nhau. Phần lớn là `K * 101 + r` (K là số thứ tự thuộc tính, r là mã người cụ thể 0..100) hoặc nằm
  trong khối công trình (bắt đầu 8383, bước 61) và khối thú / vật; hằng cuối bảng 9933 xuất hiện ở `f` và `b`.

Vì vậy phần bảng thực thể có thể đổi bằng một lượt vá tự động (ánh xạ hằng theo vùng: người, công trình, thú / vật),
kiểm bằng `compare_trace.sh`. Phần khó còn lại là các hằng 50 / 51 / 100 / 101 dùng làm mã người, số lượng, vòng
lặp (khoảng 136 phương thức) và mã công trình / vật thể trong ô bản đồ.

Việc đã làm (1a, XONG): đổi bước bảng 101 thành 201 và công trình 61 thành 141 nhưng vẫn giữ 50 người / 30 công trình, rồi
chạy `compare_trace.sh`: phải "GIONG BAN CHUAN". 
Kết quả 1a: `tools/widen/Restride.java` (chạy sau Widen trong `tools/build_game_jar.py`, bỏ bằng `--old-layout`) đổi
3.459 hằng chỉ số ở 3.843 chỗ truy cập bảng (cả biểu thức kiểu `hằng + biến + biến` và `hằng + mã - 101`), cấp phát bảng
13.783 ô và đổi bảng cơ sở thuộc tính đọc từ tài nguyên (`EntityLayout.fixBases`). Bố cục mới: người bước 141,
công trình bước 91 (`EntityLayout`, host dùng chung hàm `map`). Vẫn 50 người / 30 công trình: vết 1500 nhịp
(mã băm theo ý nghĩa, không theo bố cục) giống hệt bản gốc, 30 bộ kiểm thử đạt. Bài học: host cũng giữ hằng chỉ số
(BigMap.OBJ_*, Arms, ModMenu, GameState, Touch) nên phải đi qua `EntityLayout.map`.

Việc kế tiếp (1b): nâng số người thật (70) rồi công trình (45), chỉ ở bản đồ mới.

## Công cụ

- `python3 tools/build_game_jar.py` dựng `app/libs/tribes-game.jar` (vá màn hình rộng, sắp xếp lại, rồi Widen).
- `tools/desktop/test.sh [tên...]` chạy các kịch bản kiểm thử trên máy tính.
- Gỡ lỗi: `WIDEN_LINES=1 python3 tools/build_game_jar.py --jar /tmp/x.jar --assets /tmp/x` cho jar có số dòng là chỉ số lệnh.

## Bước 1b (đang dở): nâng dân lên 70 ở bản đồ mới

Đã có: `EntityLayout.NP/NB` (số người/công trình đang dùng, mặc định 50/30, test đặt bằng `-Dtribes.np`), `NPM/NBM` (cỡ tối đa 70/45),
`tools/widen/idrules.txt` (99 luật đổi hằng giới hạn người thành `NP`...), Restride áp luật + phóng to 12 mảng trong `f.g()`.
Ở NP=50 vết mô phỏng vẫn đúng từng bit so với bản gốc.

Chặn chính (phát hiện khi chạy NP=70): lưới ô bản đồ `f.c` là `byte[][]` lưu mã đối tượng trong ô (người 1..100, thú 101..122,
công trình âm, vật thể ≤ -61). Mã tối đa 127 nên người + thú chỉ chứa được ~52 người/phe. Muốn 70 người cần:
1. mở rộng lưới ô byte→short (Widen) và đánh số lại mã (thú = 2*NP+1.., công trình/vật thể âm theo NB);
2. thay các hằng 51/101/122... còn lại là mã đối tượng (xem `docs/handoff/code`), đặc biệt chỗ sinh phe địch dùng 51 cố định;
3. test tương đương NP=70 (so từng thuộc tính theo mã logic) rồi mới sang 45 công trình.


## Cập nhật: 70 dân trên map mới (xong), 45 công trình (chưa)

- Lưới ô bản đồ vốn đã là short; bảng dữ liệu `f.a` (tài nguyên "/a") được nới thành short và nạp lại theo NP
  (`EntityLayout.applyTables`). Khoảng mã: ta 1..NP, địch NP+1..2NP, thú 2NP+1..2NP+22.
- NP chọn theo bản đồ lúc nạp (`EntityLayout.selectMap`): map mới 70, map cũ 50 (giống hệt bản gốc, trace khớp golden).
- Công trình 45 chưa làm: mã ô công trình âm (-1..-30 ta, -31..-60 địch) đụng dải vật thể (<= -61), cần dời dải vật thể
  và ~240 hằng số 29/30/31/60/61/62 trong lớp b/f/H (liệt kê bằng `RESTRIDE_LIST=b`), phần lớn là hệ số thời gian
  hoặc mặt nạ bit nên phải phân loại thủ công từng chỗ.

### Công trình 45: nền móng đã làm (NB vẫn 30, chạy y hệt bản gốc)

- Đã gắn NB cho 23 chỗ hệ số theo phe (`u*30`) và ~27 vòng lặp theo ô công trình; trace 1500 tick khớp golden.
- Còn lại: mọi mã ô <= -61 (khoảng 106 hằng số -61..-128 trong b/f/H, liệt kê bằng `RESTRIDE_LIST=b`) phải dời thêm 2*(NB-30), cùng các hằng 31/60/61/62 chỉ phe địch, và mã trong host (Arms, Minimap, BigMap).
- Nới lên 31..45 đều cần dời dải này, nên làm một lần cho trọn.

### Công trình 45: đã làm (map mới 45 / map cũ 30)

- Mã ô: ta -1..-NB, địch -(NB+1)..-2NB; dải vật thể và mã đặc biệt (-61..-128 gốc) dời xuống 2*(NB-30) bằng `Restride.shiftEligible` (105 hằng) + luật ranh giới trong idrules (lô A/B/C). Host: Arms, BigMap, Minimap dùng `EntityLayout.shift()`.
- `EntityLayout.applyTables` đặt lại các khoảng mã trong bảng "/a" (mục 89 / 90 / 92) theo NB.
- NB chọn theo bản đồ lúc nạp; tệp phụ bản lưu phiên bản 2 ghi NB (bản lưu cũ = 30). `-Dtribes.nb=30` ép về 30 (compare_trace.sh dùng cùng -Dtribes.np=50).
- Kiểm chứng: NB=30 khớp golden; NB=45 chạy trận dài (test `aiBuild`: địch xây 36 công trình, id tới 81, không lỗi mới); toàn bộ 31 test đạt. Test `manyBuild` (đặt công trình phe ta bằng giao diện) chạy rất chậm nên chưa dùng làm tiêu chí.
- Bản lưu Map 1 tạo trước phiên bản này (NB=30) vẫn tải được nhờ phiên bản tệp phụ.
