# README_AI — Gói dữ liệu trích xuất từ game "Bộ Lạc Thời Tiền Sử" (Prehistoric Tribes, J2ME)

Tài liệu chính (master index) cho AI/lập trình viên dùng để dựng lại game trên Android (APK).
Nguồn: `Bo_Lac_Thoi_Tien_Su_menu_hack_v6.jar` (bản Việt hoá 320x240, có thêm menu hack của modder).
Mục đích: chỉ chơi cá nhân, một người. Gói này là **bước 1 = trích xuất dữ liệu**; chưa có APK.

> Đọc theo thứ tự: mục 1 → 2 → 3 (định dạng) → 8 (ẩn số còn lại) → 9 (gợi ý dựng lại).
> Mọi chỉ số/công thức dưới đây suy ra trực tiếp từ bytecode (`code/*.pseudo.txt`) và đã kiểm chứng bằng cách vẽ lại ảnh
> (xem `images/previews/`). Những gì CHƯA kiểm chứng được ghi rõ ở mục 8.

---------------------------------------------------------------------------------------------------

## 1. Cấu trúc gói

```
README_AI.md                 (file này)
GAME_SPEC.md                 [v2] bảng thông số ĐÃ GẮN NHÃN: 10 map, 12 công trình (kích thước, HP, giá), 6 vũ khí, 3 bẫy, ý nghĩa các hàng
TABLE_INDEX.md               [v2] mục lục 312 bảng của file `a`: kiểu chỉ mục (theo lớp / theo slot map / theo loại đối tượng...), số lần dùng
original/                    [v2] tài nguyên gốc nguyên bản: a, ma, pd0, pi0, pi8, pi9, sa, l0..l2, icon.png, META-INF, các file .class (tribes,b,f,e,c,d,a,H)
data/
  manifest.json              danh sách ảnh gốc (pi0/pi9/pi8) + file âm thanh, kích thước
  sprite_tables.json         MẢNG THÔ của hệ sprite pd0: S0..S10 (short), B0..B24 (byte), palette_B17, modules[]
  render_index.json          chỉ mục ảnh đã dựng sẵn: modules / frames / groups / poses -> file png + gốc toạ độ (origin) + thành phần
  maps.json                  10 bản đồ (tile id đã giải nén RLE) + bảng 12 slot -> file
  object_types.json / .csv   [v2] ma trận 24 hàng × 26 loại đối tượng (record 138) có nhãn hàng/cột + độ tin cậy + bằng chứng
  campaign_maps.json         [v2] menu map → slot → file map → kích thước → điểm nhìn đầu (đã kiểm khớp maps.json)
  class_tables.csv           [v2] 112 lớp thực thể × 28 bảng thuộc tính (cột T<n> = record n; chưa gắn nhãn cột)
  map_slot_tables.json       [v2] 26 bảng chỉ mục theo slot map (kịch bản chiến dịch/hướng dẫn) + 7 bảng nhiều bước
  table_index.json           [v2] cho mỗi record: kiểu chỉ mục, phương thức dùng, 3 dòng bằng chứng trong code, giá trị
  tables_a.json              file `a`: 312 bản ghi byte + 5 nhóm bảng short (số liệu cân bằng game, CHƯA gắn nhãn) + xref nơi dùng
  entity_state_xref.json     100 offset thuộc tính của mảng trạng thái thực thể f.e:[B (stride 101) + method nào dùng
  game_dictionary.json       từ điển ngữ nghĩa: công trình, vũ khí, bẫy, lệnh, phép, thông báo, menu, tên map, HUD, bong bóng thoại
  strings.json               toàn bộ văn bản gốc: s (228 nhãn ngắn), t (71 gợi ý/thoại), d0 (236 trang hướng dẫn/cốt truyện), tên nam/nữ
  code_constants.json        23 mảng hằng số khởi tạo trong code (màu, bảng tra...)
images/
  sheets_raw/   pi0_00..26.png (27 atlas gốc), pi9_00..05.png (6 biến thể màu), pi8_00..11.png (12 cảnh minh hoạ 240x120)
  screens/      icon.png, l0_THQ_logo.png, l1_GearGames_logo.png, l2_title_screen.png
  modules/      m0001..m1828.png  (1826 mảnh cắt từ atlas, theo bảng module)
  frames/       f0000..f1728.png  (1718 frame đã ghép = "sprite hoàn chỉnh" cỡ ô/đối tượng)
  groups/       g000..g118.png    (103 nhóm đối tượng thế giới: công trình, tài nguyên, cây, trang trí, UI composite)
  poses/        p0000..p0822.png  (823 pose nhân vật đã ghép: người nhiều lớp thân/đầu/vũ khí)
  maps/         map_file0..9_WxH.png  (mỗi bản đồ dựng thành 1 ảnh để xem)
  previews/     contact sheet có gắn nhãn id (frames/modules/groups/poses/raw) — dùng để tra id bằng mắt
audio/          track0..4.mid  (5 file MIDI tách từ blob `sa`)
code/           mã giả kiểu Java (goto/label) của toàn bộ 8 lớp + METHOD_INDEX.md (mục lục method)
tools/          extract_all.py (chạy lại toàn bộ), jdis.py (bộ dịch class), pseudo.py (bytecode -> mã giả), sprites.py (bộ dựng sprite tham chiếu)
```
Tái tạo: `python3 -I tools/extract_all.py <thư_mục_jar_giải_nén> <thư_mục_ra>` (cần Pillow; ~5 giây).

---------------------------------------------------------------------------------------------------

## 2. Thông số màn hình & tile

- Màn hình J2ME: **320x240**. Ô (tile) **22x16 px**. Vùng nhìn thấy: **15x13 ô** (cao 208 px). HUD chiếm **32 px dưới cùng**.
- Bản đồ: ô tile vẽ tại `(x*22, y*16)`. Kích thước map: 48..96 ô mỗi chiều (xem `maps.json`).
- Lớp mã: `tribes` = MIDlet; `f` = Canvas (vẽ, nhập phím, UI, vòng lặp game `run`); `b` = thế giới/mô phỏng (AI dân, chiến đấu, xây dựng...);
  `e` = nạp tài nguyên; `c` = tiện ích chữ/font; `d` = canvas màn hình logo; `a` = bọc MIDI; `H` = menu hack của modder.
- Chuỗi khởi động (`tribes.run`): tạo canvas `d` → logo THQ (~1 s) → logo GearGames (~2 s) → màn hình tiêu đề (~2 s) → tạo `f` (game) và gọi `f.a()`.
  Vòng lặp chính `f.run`; vẽ ở `f.paint` rồi `H.p(g)`; phím qua `H.k`. Tài nguyên nạp bởi `e` (hàm tạo `e(f)` gọi lần lượt các bước nạp pi0/pi9/pi8, pd0, a, sa, ma, văn bản).

---------------------------------------------------------------------------------------------------

## 3. Định dạng tài nguyên (đã giải mã)

### 3.1 Ảnh `pi0`, `pi9`, `pi8` (trong jar)
Mỗi file là chuỗi PNG nối tiếp; trước mỗi PNG có **2 byte độ dài big-endian** (`len = (b0 << 8) | b1`), rồi `len` byte PNG
(xem `e.d()V` trong `code/e.pseudo.txt` cho pi0/pi9, và `f.c(B)V` trong `code/f.pseudo.txt` cho pi8; 255 ở byte đầu = dấu kết thúc).
Số ảnh: pi0 = 27, pi9 = 6, pi8 = 12. Đã tách sẵn thành PNG trong `images/sheets_raw/`. Trong code ảnh nạp vào `Image[]` — chỉ số = số trong tên file.
(pi8 chỉ nạp **một cảnh mỗi lần** theo nhu cầu: `f.c(B)V` giải nén cảnh số p1.)

### 3.2 Hệ sprite `pd0` (đã giải mã đầy đủ) — 4 cấp
Dữ liệu thô: `data/sprite_tables.json` (`S[i]` = mảng short, `B[i]` = mảng byte; byte đọc dạng có dấu trừ khi dùng `& 255`).
Tham chiếu cài đặt: `tools/sprites.py` (class `Sprites`).

**Cấp 1 — MODULE** (mảnh cắt từ atlas; bảng B20..B24; 1829 mục, id 1..1827 dùng thật):
```
t   = B20[m] & 255
img = t & 31                       # chỉ số atlas pi0 (0..26). img>=27 = primitive vẽ bằng palette (xem dưới)
col = (t >> 5) | ((B21[m] & 128) >> 4)   # chỉ số màu 0..13 trong palette_B17 (cho primitive)
x   = B21[m] & 127 ; y = B22[m] & 255 ; w = B23[m] & 255 ; h = B24[m] & 255   # hình chữ nhật cắt trong atlas
```
Primitive (img>=27): 27 = drawLine(x,y→w,h) ; 28 = drawRect viền ; 29 = fillRect ; 30 = fillRect nhân 4. Màu từ `palette_B17` (14 màu RGB).

**Cấp 2 — FRAME** (ghép các module/frame con; S9,B16,S10,B18,B19; 1729 frame):
```
start  = S9[f] & 8191 ; cnt = B16[f] & 63 ; shadow = ((S9[f] & 0xFFFF) >> 14) & 3
cho i trong start..start+cnt-1:
  e = S10[i] & 0xFFFF ; idx = e & 8191 ; nested = (e & 8192) >> 13       # nested=1: idx là frame con; 0: idx là module
  dx = B18[i] + (((e & 0xC000) >> 14) << 7) ; dy = B19[i]
nếu shadow != 0: vẽ trước module (shadow-1)*3+1 tại (0,0) (bóng đổ)
```
Frame id 0..1728. (Nhóm tham chiếu frame >= 1729 → bỏ qua, xem mục 8.)

**Cấp 3 — POSE** (nhân vật nhiều lớp; S8,B15,S7,B12,B13,B14; 823 pose):
```
start = S8[p] ; cnt = B15[p]
lớp i: module = S7[i], dx = B12[i], dy = B13[i], part = B14[i] & 15, is_frame = (B14[i] & 255) >> 7
vẽ: is_frame ? draw_frame(module + variant) : draw_module(module + variant)   # variant = chỉ số đầu/màu da... (xem 3.4)
```
`part` = loại bộ phận (0..15: thân, đầu, tóc, vũ khí, ...) — dùng để thay đầu/màu theo từng dân (xem `f.b(III)V`, `f.a(...)` trong `code/f.pseudo.txt`).

**Cấp 4 — GROUP** (đối tượng thế giới: công trình, tài nguyên, cây..., S0,B0,S1,B1,B2,B3; 119 nhóm):
```
start = S0[g] ; cnt = B0[g]
phần i: e = S1[i] & 0xFFFF ; frame = e & 4095
        dx = B1[i] + (((e >> 14) & 3) << 7) ; dy = B2[i] + (((e >> 12) & 3) << 7)
        flags = B3[i] & 255 ; layer = flags >> 6 ; type = flags & 7
```
Mặc định chỉ `type==0` là hình tĩnh; `type` khác (1,6,...) là phần động/hoạt hoạ/overlay (chưa giải nghĩa hết). 75 phần tham chiếu frame >= 1729 (không có trong bảng) đã bị bỏ qua.

**Hoạt hoạ đơn vị**: bảng S2/S3/B4–B6/S4/B7/B8/S5/B9/S6/B10/B11 (xem `sprite_tables.json`) điều khiển chuỗi pose theo hướng/hành động;
ý nghĩa từng cột CHƯA gắn nhãn — đọc `f.pseudo.txt` (các method vẽ nhân vật) để biết cách dùng.

### 3.3 Chỉ mục ảnh đã dựng: `data/render_index.json`
- `modules[id] = {file, img, x, y, w, h, color}`
- `frames[id]  = {file, origin_x, origin_y, w, h, shadow_module, elements:[{kind:module|frame, id, dx, dy}]}`
- `groups[id]  = {file, origin_x, origin_y, w, h, parts:[{frame, dx, dy, layer, type, flags, entry}]}`
- `poses[id]   = {file, origin_x, origin_y, w, h, layers:[{module, dx, dy, part, is_frame}]}`
`file = null` nghĩa là mục đó không có điểm ảnh khi dựng: 11 frame (176, 535, 540, 645, 646, 662, 663, 673, 862, 1610, 1728) và 16 group
(97–102, 106–109, 111, 113–117; nhiều khả năng toàn phần động `type != 0` hoặc hình do code vẽ) → khi dựng lại hãy đọc trực tiếp `parts`/`elements`.
`origin_x/origin_y` = vị trí của **điểm neo logic (0,0)** bên trong ảnh PNG đã cắt viền trong suốt. Khi vẽ lên màn hình tại (X,Y), đặt góc trái-trên ảnh ở `(X - origin_x, Y - origin_y)`.

### 3.4 Biến thể màu (pi9)
`pi9` chứa 6 ảnh biến thể; thay thế atlas `pi0` khi vẽ theo `variant` (xem `f.b(III)V`):
`pi0#5 → pi9#0` · `pi0#9 → pi9#1..3` (3 biến thể) · `pi0#14 → pi9#4` · `pi0#15 → pi9#5` (bảng `Sprites.sheets9_map`).
Các biến thể màu/đầu **chưa được dựng sẵn thành PNG** — muốn có, gọi `Sprites.draw_pose(..., variant=k)` hoặc tự thay atlas khi cắt module.

---------------------------------------------------------------------------------------------------

## 4. Danh mục ảnh gốc (`images/sheets_raw`)

### 4.1 `pi0` — 27 atlas (kích thước w×h)
| # | w×h | Nội dung |
|---|-----|----------|
| 0 | 128×136 | atlas biểu tượng HUD/UI |
| 1 | 100×113 | atlas vật phẩm / cây trồng |
| 2 | 121×151 | khuôn mặt nam |
| 3 | 114×62 | khuôn mặt nữ / trẻ em |
| 4 | 61×69 | dây leo, mép nước |
| 5 | 76×111 | thân hình dân làng (có biến thể pi9#0) |
| 6 | 50×87 | tường đá |
| 7 | 52×132 | cây, bụi |
| 8 | 66×48 | mẫu ô cỏ / đất / nước (tile địa hình) |
| 9 | 105×35 | sprite hoa văn tối (biến thể pi9#1..3) |
| 10 | 34×125 | vật phẩm nhỏ |
| 11 | 94×28 | dải đá |
| 12 | 102×71 | khung UI / bảng |
| 13 | 28×108 | bóng đổ, bong bóng thoại |
| 14 | 40×100 | sprite nâu (biến thể pi9#4) |
| 15 | 40×46 | sprite (biến thể pi9#5) |
| 16 | 77×72 | mây |
| 17 | 176×30 | núi |
| 18 | 190×59 | logo tiêu đề |
| 19 | 35×76 | sprite |
| 20 | 57×26 | biểu tượng nhỏ |
| 21 | 37×54 | tia sáng / hiệu ứng |
| 22 | 50×38 | sinh vật nâu/cam |
| 23 | 84×26 | sinh vật nâu/cam |
| 24 | 38×38 | sinh vật nâu/cam |
| 25 | 181×39 | font bitmap lớn |
| 26 | 70×24 | font số nhỏ |
(Mô tả là nhận xét bằng mắt từ `images/previews/raw_pi0_*.png`; id module→atlas nằm ở `render_index.modules[id].img`.)

### 4.1b Nhóm đối tượng thế giới (`images/groups`, xem `previews/groups_00_0-118.png`) — quan sát bằng mắt
- g000 = ô cỏ nhỏ · **g001–g026 = các công trình/khu vực có viền đá** (sân bao đá, lều, bếp, kho, ... ở nhiều giai đoạn; g013–g017 và g025–g026 trông như các cấp/giai đoạn xây-nâng cấp-hư hỏng của cùng một kiểu công trình) ·
  g012, g018–g024 = vật nhỏ/đồ đạc, hàng rào, giàn ·
  g027–g096 = **cảnh quan**: cây, bụi, hoa, nấm, xương, nước, mép nước/cỏ cao (nhiều biến thể mỗi loại) ·
  g103–g105 = vật phẩm rơi/tài nguyên nhỏ · g110, g112 = hạt/tia hiệu ứng · g118 = nền trời + cảnh làng (màn hình tiêu đề/nền) ·
  g097–g102, g106–g109, g111, g113–g117 = rỗng khi dựng (xem 3.3).
- Chưa xác nhận g-id ↔ id công trình trong engine; tra bằng `f.paint`/`b` (nơi gọi `draw group`) khi cần.

### 4.2 `pi8` — 12 cảnh minh hoạ (dùng cho cốt truyện/màn chuyển)
0 rừng mùa hè với voi ma mút · 1 mùa đông · 2 hang có lửa · 3 dựng lều · 4 chiến binh · 5 gia đình bộ lạc · 6 hành quân sa mạc ·
7 núi lửa / Jafar · 8 cặp đôi bên hồ · 9 vũ điệu ăn thịt người · 10 (155×175) trưởng tộc chiến thắng · 11 (226×165) nướng tù binh.
Mười ảnh đầu 240×120.

### 4.3 `images/screens`
`icon.png` (icon MIDlet), `l0_THQ_logo.png`, `l1_GearGames_logo.png`, `l2_title_screen.png`.

---------------------------------------------------------------------------------------------------

## 5. Bản đồ (`data/maps.json`, `images/maps/`)

- 10 khối nén RLE trong file `ma`, 12 "slot" chơi (slot→file ở `maps.json.slots`; slot 0&1 dùng chung file 0, slot 5&6 dùng chung file 4).
- Giải nén (đã kiểm: độ dài luồng khớp cả 12 slot):
```
runlen = [4,4,2,2,2,2] ; runval = [3,0,43,6,3,0]   # từ bảng recs[197]
r7 = 0 ; r8 = 0 ; pos = 0
cho mỗi ô:
   nếu r7 >= recs[197][r8]:            # hết lượt lặp hiện tại
       v = ma[base+pos]; pos += 1
       nếu v >= 250: r7 = 0; r8 = v-250; v = recs[197][6+r8]     # mã lặp (escape 250..255)
   r7 += 1
```
`maps.json.files[i].tiles[y][x]` đã là số nguyên tile id (giá trị lưu gốc; engine cộng thêm random 0..2 cho id ≤ 8 để đa dạng cỏ).
- Tile id < 175 = **frame id** (ô 22×16, vẽ tại `x*22, y*16`).
- Tile id 175..231 = tile đặc biệt/đối tượng (nhóm = `id - 146` trong `groups`); 232..243 xuất hiện nhưng ý nghĩa chưa rõ.
- Lớp đối tượng `f.c` (runtime) dùng giá trị âm (-123..-1, -124..-127) để trỏ thực thể/công trình — chỉ hiểu một phần.
- Tên 10 map (thứ tự trong bảng chữ, `game_dictionary.map_names`): bên ngoài · báo thù · đào thoát · đất hoang · nhà mới · hồ lớn · đèo sa mạc · bìa rừng · thảm sát · vùng đất.
  **Ánh xạ tên ↔ slot ↔ file đã giải mã (v2): xem `data/campaign_maps.json` và mục 10.**

---------------------------------------------------------------------------------------------------

## 6. Dữ liệu số: file `a` và trạng thái thực thể

### 6.1 `data/tables_a.json`
- `records[0..311]`: mảng byte (giá trị 0..255; code dùng cả dạng `(byte)` có dấu). Mỗi bản ghi có `used_in` = danh sách method dùng nó (241/312 bản ghi có xref).
  Offset dùng trong code: `this.a:[S[i]` = vị trí bắt đầu (cộng dồn) trong blob 17638 byte.
- `groups[0..4]` = 5 bảng short (kích thước 122/121/6/24/12) ghép thành `f.b:[S` (570 short) với offset bắt đầu `f.c:[S = [0,122,243,249,273]`.
- **Ý nghĩa cột (giá, HP, sát thương, thời gian...) CHƯA gắn nhãn.** Cách xác định nhanh: tra `used_in` → mở method tương ứng trong `code/*.pseudo.txt`.
  Ví dụ: bản ghi 1 dùng ở `f.a(IIIIB)V`, `f.a(B)V`, `f.b(II)V`; bản ghi 197 = bảng RLE bản đồ.

### 6.2 Trạng thái thực thể `f.e:[B` (9983 byte) — struct-of-arrays
- Thuộc tính `A` của thực thể `slot` nằm ở `e[base_A + slot]`, **stride = 101** (mỗi thuộc tính 101 byte; slot 0..100).
- Slot ≤ 50 = dân làng của người chơi; 51..100 = thực thể khác (kẻ địch/thú/công trình...). Một số đoạn dùng chỉ số âm (`-v4`) để trỏ công trình/đối tượng.
- `data/entity_state_xref.json` liệt kê 100 offset (`base_offset`, bội số của 101, số lần dùng, method dùng, trích đoạn mẫu).
- Quan sát có bằng chứng trong code (chưa gắn nhãn chắc chắn):
  - `e[1414+slot]` = **loại thực thể**; giá trị `< 12` xử lý như loại công trình/đối tượng, `>= 12` loại khác (tên vật phẩm/vũ khí bắt đầu ở nhãn #12).
  - `e[8383+id]`, `e[8444+id]` = toạ độ ô (x, y) của đối tượng; `e[8505+id]` / `e[8566+id]` = máu hiện tại / máu tối đa (thanh máu vẽ ở `f.paint`).
  - `e[1919+slot]`, `e[1010+slot]`, `e[2828+slot]`, `e[2929+slot]`, `e[6767+slot]` được khởi tạo cùng lúc khi sinh một dân (xem `b`/`f` quanh đoạn `p4 >= 12`).

---------------------------------------------------------------------------------------------------

## 7. Văn bản, từ điển & âm thanh

### 7.1 Từ điển (`data/game_dictionary.json`, tiếng Việt)
**12 công trình** (thứ tự theo bảng nhãn; chỉ số số học nội bộ chưa xác nhận trùng thứ tự này):
0 kho vũ khí (thợ rèn chế vũ khí) · 1 phòng tập (chiến binh luyện cận chiến) · 2 lều (nghỉ ngơi/sinh con, chứa 4 người) ·
3 lều trưởng tộc (trưởng tộc ở; bô lão họp) · 4 bếp (ăn uống; cần đầu bếp) · 5 bãi tập ném (luyện kỹ năng ném) · 6 kho (cất tài nguyên/vũ khí) ·
7 sàn nhảy (vui chơi, nhảy, uống tigerilla; cần DJ) · 8 đền thờ (pháp sư; chữa trị, niệm phép) · 9 trung tâm PIA (huấn luyện trinh sát) ·
10 nhà trẻ (trẻ nhỏ chơi ở đây) · 11 tháp (lính gác nhìn xa, ném vũ khí).

**6 vũ khí** (nhãn #12–17): gậy, đá, giáo, rìu đá, chùy xương, rìu tomahawk.
**3 bẫy** (#18–20): bẫy lưới, bẫy bật, hố bẫy.
**Lệnh** (#21–40): xây dựng, tập hợp!, báo động!, dân làng, giải tán, về làm việc, nâng cấp, phá bỏ, ra ngoài!, hồi máu, phòng thủ, thuốc tình yêu, dịch bệnh, tin: tất cả/đã chọn/không có, sửa chữa, hủy nâng cấp, hủy sửa chữa, dỡ hàng.
**4 phép** (pháp sư): hồi máu, phòng thủ, thuốc tình yêu, dịch bệnh.
**Tài nguyên HUD**: dân số, chỗ ở, thức ăn, gỗ, đá, xương.
**Thuộc tính dân làng**: giới tính, tuổi, hạnh phúc, máu tối đa, đói, mệt, vũ khí, kỹ năng chiến đấu tốt nhất, tốc độ, đồ đang mang, việc hiện tại, kỹ năng dân sự tốt nhất.
**Vai trò**: trưởng tộc, pháp sư; đầu bếp, thợ rèn, DJ (xuất hiện trong thông báo "cần ...").
**Ngôn ngữ trong game**: Tiếng Việt, français, italiano, deutsch, español (jar này chỉ có bản Việt thực sự; thư mục 0..4 là bản sao).
Còn lại (thông báo sự kiện, menu, hộp thoại, 21 bong bóng thoại/cảnh báo, gợi ý) — xem file JSON.

### 7.2 `data/strings.json`
`s` (228 nhãn ngắn) · `t` (71 gợi ý/thoại dài) · `d0` (236 đoạn: hướng dẫn + cốt truyện + trợ giúp; phân cách `|`, `&&` = ngắt đoạn,
ký tự điều khiển U+0001..U+0010 bên trong = mã biểu tượng kỹ năng) · `first_names_male` (63) · `first_names_female` (58) — tên ngẫu nhiên khi sinh dân.

### 7.3 Âm thanh
`audio/track0..4.mid` — 5 bản MIDI (nhạc nền/jingle). Đã tách từ blob `sa` (bảng offset trong `manifest.json`). Chưa gán track→màn (xem `a.pseudo.txt`).

---------------------------------------------------------------------------------------------------

## 8. Ẩn số & lưu ý (chưa xác minh hoặc chưa trích)

1. **Số liệu cân bằng**: [v2] ma trận loại đối tượng (record 138: công trình/vũ khí/bẫy: kích thước, HP, giá) ĐÃ gắn nhãn; **bảng theo lớp thực thể** (`class_tables.csv`, 28 cột) và các bảng kịch bản theo slot map **chưa gắn nhãn cột** — chỉ có chỉ mục + bằng chứng (`TABLE_INDEX.md`).
2. **Id số của công trình**: [v2] đã xác nhận = thứ tự nhãn (cột 0..11 của record 138; kích thước/giá khớp: tháp 1×1, đền thờ cần xương, lều trưởng tộc 4×4 HP 120). Vũ khí = cột 12..17. Bẫy = cột 20..22 (medium). Cột 18,19,23..25 chưa rõ.
3. **Ánh xạ map**: [v2] đã giải mã: menu 10 map → slot {0,2,3,4,5,7,8,9,10,11}; slot 1 và 6 là màn kịch bản (dùng chung dữ liệu nền với slot 0 và 5). Độ tin cậy medium-high (giả định thứ tự tên = thứ tự menu).
4. **Bảng hoạt hoạ đơn vị** (S2,S3,B4..B6,S4,B7,B8…) — chưa gắn nhãn cột.
5. **75 phần của group tham chiếu frame >= 1729** — không có trong bảng frame (có thể là đối tượng sinh động từ code).
6. **Biến thể màu/đầu chưa dựng sẵn** (xem 3.4).
7. **Tile đặc biệt 175–243 & lớp đối tượng `f.c`** chỉ hiểu một phần.
8. **Mã giả** là goto-style, chưa cấu trúc hoá (không có vòng lặp/if lồng) nhưng đủ đọc; kiểu long/double có thể hiển thị chưa hoàn hảo. Class `H` (menu hack) và `c` (font Việt) là phần của modder, KHÔNG phải game gốc.
9. Menu hack v6 có thể đã thay đổi một số hằng (giới hạn dân/công trình, tốc độ game) so với bản gốc — kiểm tra trong `H.pseudo.txt` và `f.run`.
10. Âm thanh chưa gán nhãn; không có hiệu ứng âm thanh riêng ngoài 5 MIDI.

---------------------------------------------------------------------------------------------------

## 9. Gợi ý dựng lại trên Android

**Cách A — dùng ảnh dựng sẵn (nhanh nhất):**
- Tile địa hình/đối tượng: `frames/f####.png` + `render_index.frames[id].origin_*`; công trình/cây/tài nguyên: `groups/g###.png`; nhân vật: `poses/p####.png` (chưa có biến thể màu).
- Bản đồ: `maps.json.files[i].tiles` → vẽ frame tương ứng tại `(x*22, y*16)`; id 175..231 tra `groups[id-146]`.

**Cách B — viết lại engine sprite (chính xác 100%, hỗ trợ biến thể màu/đầu):**
- Port `tools/sprites.py` sang Kotlin/Java: nạp `pi0`/`pi9`, `sprite_tables.json`, vẽ module → frame → pose → group đúng công thức mục 3.
- Dùng tỉ lệ nguyên (2x/3x) với lọc "nearest" để giữ nét pixel; khung logic 320×240.

**Logic game:** dịch từ `code/b.pseudo.txt` (mô phỏng) và `code/f.pseudo.txt` (UI/vòng lặp). Dùng `code/METHOD_INDEX.md` để tìm method.
Điều khiển cảm ứng: thay `f.keyPressed`/`H.k` bằng sự kiện chạm (chạm chọn nhân vật, kéo chọn vùng) — xem `f.keyPressed`.
Khi cần số liệu cụ thể → tra `tables_a.json.records[i].used_in` → mở method trong mã giả → gắn nhãn cột rồi lưu lại thành bảng riêng.

---------------------------------------------------------------------------------------------------

## 10. Bổ sung v2 — dữ liệu đã gắn nhãn & cách dùng

### 10.1 Cái gì đã có nhãn (đọc `GAME_SPEC.md` trước)
- Menu 10 map → slot → file → kích thước → điểm nhìn đầu (`campaign_maps.json`). Bảng slot→file (record 248) và kích thước (record 149) khớp 100% với `maps.json`.
- 12 công trình + 6 vũ khí + 3 bẫy: kích thước ô, HP tối đa, giá 3 tài nguyên (gỗ, đá, xương theo thứ tự `tribe_state[2..4]`), giá thay thế/nâng cấp (xem `object_types.json`, mỗi hàng có `confidence` + `evidence` trỏ vào dòng mã giả).
- Sửa chữa công trình tốn `giá × (HP_tối_đa − HP_hiện_tại) / (2 × HP_tối_đa)` (b.pseudo:4837, 4917).

### 10.2 Bảng chưa gắn nhãn nhưng đã có chỉ mục (`TABLE_INDEX.md`, `data/table_index.json`)
Mỗi record có `kind` tự phân loại theo cách code chỉ mục: **per_class** (25 bảng dài 112 + 3 bảng dài 112 khác chỉ mục gián tiếp, chỉ mục `e[2828+slot]` = lớp thực thể 0..111 → `class_tables.csv`),
**per_map_slot** (26 bảng dài 12, chỉ mục `f.q` → `map_slot_tables.json`), **per_object_type** (chỉ mục `e[8749/9237+id]`), **per_entity_type** (`e[1414+slot]`), **campaign_step** (`b.g`, kịch bản hướng dẫn),
và 91 record chưa được tham chiếu trực tiếp / 147 `other` (bảng con truy cập theo offset trong cùng blob — xem `evidence`).
Muốn gắn nhãn một bảng: mở `table_index.json[rec].evidence` → đọc dòng mã giả quanh `code/<lớp>.pseudo.txt:<dòng>` → xem giá trị so sánh/gán sang thuộc tính nào.

### 10.3 Bản đồ thuộc tính thực thể (một phần, chỉ những gì có bằng chứng)
`e[base+id]`, stride 101: `e[0+id]`, `e[101+id]` = toạ độ ô x, y (so sánh khoảng cách ≤4 ô với trưởng tộc: b.pseudo:4569) · `e[1414]` = loại thực thể (so với 12) ·
`e[1515]` = cờ giới tính 0/1 (khi sinh dân tăng `tribe_state[12]` hoặc `[13]` = số nam/nữ) · `e[1919]` = máu hiện tại (≤0 = chết) · `e[2828]` = **lớp** (chỉ mục các bảng per_class) ·
`e[8383]`,`e[8444]` = ô x,y của đối tượng thế giới/công trình (id âm trong lớp `f.c`: `slot = -(c+61)`) · `e[8505]`/`e[8566]` = HP hiện tại / HP tối đa của công trình (thanh máu vẽ ở `f.paint`) ·
`e[8749]`,`e[9237]` = loại công trình (cột của record 138) · `e[8627]` = trạng thái công trình (giá trị 2 → code đi nhánh tính phí sửa chữa; ý nghĩa suy ra) · `e[9833]` = trạng thái đối tượng thế giới (id âm) 0..7 (so sánh với 0,5,6,7).
`tribe_state` = `b.a:[[S[tribe][i]` (tribe 0 = người chơi, 1 = địch): `[2],[3],[4]` = kho 3 tài nguyên, `[12]`,`[13]` = số nam/nữ, `[17]` = id trưởng tộc (nhiều khả năng), `[18]` = trạng thái/sự kiện (-1 = không). Phần còn lại: `entity_state_xref.json`.

### 10.4 Hướng dựng lại khuyến nghị
1. **Port trung thành** (chính xác nhất): game hoàn toàn điều khiển bằng bảng; dịch `code/b.pseudo.txt` (mô phỏng) + `code/f.pseudo.txt` (UI/vòng lặp) sang Kotlin/Java, đọc bảng trực tiếp từ `original/a` (hoặc `tables_a.json`) — không cần hiểu hết nhãn cột để chạy đúng.
2. **Chạy lại class gốc** (J2ME shim): `original/*.class` + tài nguyên gốc có thể chạy trên Android qua lớp tương thích MIDP/LCDUI (Canvas, Graphics, Image, RecordStore, MIDI) giống J2ME Loader; thêm lớp chuyển cảm ứng → phím. Trong sandbox này có JDK + Gradle nhưng KHÔNG có Android SDK và không có mạng, nên chưa dựng/ký APK được ở đây.
3. Đường nào cũng dùng `images/` + `render_index.json` cho hình, `maps.json` cho bản đồ.
