# GAME_SPEC — bảng thông số đã gắn nhãn (sinh tự động bởi tools/make_spec.py)

Độ tin cậy: **high** = có bằng chứng trực tiếp trong code (xem `evidence`), **medium** = khớp mẫu/ngữ cảnh nhưng chưa chứng minh, **low/none** = chưa rõ. Mọi con số lấy nguyên từ file `a` — không bịa. Nguồn chi tiết: `data/object_types.json`, `data/campaign_maps.json`, `TABLE_INDEX.md`.

## 1. Bản đồ chiến dịch (menu → slot → file)

| # | Tên | slot | file map | kích thước | điểm nhìn đầu (x,y ô) |
|---|---|---|---|---|---|
| 0 | bên ngoài | 0 | 0 | 64x48 | 15,5 |
| 1 | báo thù | 2 | 1 | 64x80 | 8,69 |
| 2 | đào thoát | 3 | 2 | 64x64 | 39,61 |
| 3 | đất hoang | 4 | 3 | 64x96 | 24,86 |
| 4 | nhà mới | 5 | 4 | 96x96 | 10,87 |
| 5 | hồ lớn | 7 | 5 | 96x64 | 85,44 |
| 6 | đèo sa mạc | 8 | 6 | 80x80 | 69,71 |
| 7 | bìa rừng | 9 | 7 | 96x48 | 87,24 |
| 8 | thảm sát | 10 | 8 | 48x96 | 4,83 |
| 9 | vùng đất | 11 | 9 | 64x64 | 14,44 |

Slot không có trong menu (màn kịch bản/hướng dẫn): slot 1 → file 0 (64x48), slot 6 → file 4 (96x96).

## 2. Công trình (12) — nguồn: bản ghi 138, cột 0..11 (độ tin cậy cao)

Tài nguyên res0,res1,res2 = `tribe_state[2],[3],[4]`; theo thứ tự nhãn HUD gần như chắc chắn là **gỗ, đá, xương** (đền thờ cần xương; vũ khí xương cần xương).
`cost` = giá xây; sửa chữa tính theo `cost × máu_thiếu / (2 × máu_tối_đa)`; `cost2` = giá thay thế khi không ở trạng thái sửa (nhiều khả năng giá nâng cấp).

| col | tên | rộng×cao (ô) | HP tối đa | giá xây (res0/1/2) | giá2 (res0/1/2) | row8 | row9 |
|---|---|---|---|---|---|---|---|
| 0 | kho vũ khí | 3x2 | 40 | 20/10/0 | 10/5/0 | 55 | 70 |
| 1 | phòng tập | 5x4 | 70 | 40/30/0 | 15/15/0 | 100 | 90 |
| 2 | lều | 2x2 | 25 | 15/5/0 | 5/10/0 | 40 | 90 |
| 3 | lều trưởng tộc | 4x4 | 120 | 30/20/0 | 50/50/0 | 70 | 90 |
| 4 | bếp | 4x3 | 60 | 30/20/0 | 10/20/0 | 80 | 90 |
| 5 | bãi tập ném | 6x4 | 70 | 40/30/0 | 15/15/0 | 100 | 90 |
| 6 | kho | 3x3 | 50 | 25/20/0 | 18/18/0 | 70 | 90 |
| 7 | sàn nhảy | 5x4 | 90 | 30/25/0 | 10/25/0 | 110 | 90 |
| 8 | đền thờ | 3x3 | 50 | 0/20/10 | 10/0/10 | 60 | 90 |
| 9 | trung tâm PIA | 4x4 | 60 | 30/15/0 | 10/15/0 | 80 | 90 |
| 10 | nhà trẻ | 4x4 | 40 | 20/10/0 | 10/5/0 | 50 | 90 |
| 11 | tháp | 1x1 | 50 | 10/10/0 | 10/10/0 | 70 | 90 |

## 3. Vũ khí (6) và bẫy (3) - cùng ma trận

Giá (res0/1/2) khớp hoàn hảo với tên (gậy=gỗ, đá=đá, giáo=gỗ+đá, rìu đá=gỗ+đá, chùy xương=gỗ+xương, tomahawk=gỗ+xương). Hàng 13/14/15 với vũ khí KHÔNG phải giá: hàng 14 tăng dần 2..7 theo độ mạnh vũ khí (nhiều khả năng là sức tấn công, độ tin cậy low). Các hàng còn lại để nguyên dạng thô.

| col | loại | tên | giá (res0/1/2) | hàng13 | hàng14 | hàng15 | hàng2 | hàng18 | hàng19 |
|---|---|---|---|---|---|---|---|---|---|
| 12 | weapon | gậy | 5/0/0 | 0 | 2 | 0 | 4 | 1 | 1 |
| 13 | weapon | đá | 0/5/0 | 1 | 3 | 0 | 4 | 1 | 1 |
| 14 | weapon | giáo | 5/2/0 | 1 | 4 | 0 | 4 | 2 | 2 |
| 15 | weapon | rìu đá | 4/4/0 | 0 | 5 | 0 | 3 | 2 | 2 |
| 16 | weapon | chùy xương | 5/0/3 | 0 | 6 | 0 | 2 | 2 | 2 |
| 17 | weapon | rìu tomahawk | 4/0/4 | 1 | 7 | 0 | 2 | 2 | 2 |
| 18 | unknown | col_18 | 0/0/0 | 0 | 0 | 0 | 1 | 0 | 0 |
| 19 | unknown | col_19 | 0/0/0 | 0 | 0 | 0 | 1 | 0 | 0 |
| 20 | trap | bẫy lưới | 10/0/0 | 0 | 0 | 0 | 0 | 1 | 1 |
| 21 | trap | bẫy bật | 10/5/0 | 0 | 0 | 0 | 0 | 2 | 1 |
| 22 | trap | hố bẫy | 5/10/0 | 0 | 0 | 0 | 0 | 3 | 1 |
| 23 | unknown | col_23 | 10/10/4 | 10 | 10 | 4 | 0 | 0 | 0 |
| 24 | unknown | col_24 | 0/0/0 | 0 | 0 | 0 | 0 | 0 | 0 |
| 25 | unknown | col_25 | 0/0/0 | 0 | 0 | 0 | 0 | 0 | 0 |

Cột 18, 19, 23, 24, 25 chưa rõ (không khớp nhãn nào). Cột 20..22 = 3 bẫy (độ tin cậy medium). Cột 12..17 khớp nhãn vũ khí theo đúng thứ tự (high).

## 4. Ý nghĩa các hàng của ma trận (record 138, 24 hàng × 26 cột)

| hàng | nhãn | tin cậy | bằng chứng |
|---|---|---|---|
| 0 | row_00 | none | unlabelled |
| 1 | row_01 | none | unlabelled |
| 2 | row_02 | none | unlabelled |
| 3 | type_id_plus_1 | high | identity 1..26 |
| 4 | footprint_width_tiles | high | b.pseudo:1618 passes rows 4,5 as (w,h) together with tile x,y of the object |
| 5 | footprint_height_tiles | high | same call as row 4 |
| 6 | flag_row6 | low | 0 or 255(-1); tested >=0 at b.pseudo:2197 |
| 7 | max_hp | high | f.pseudo:8091  e[8566+id] = row7[e[9237+id]]  (8566 = max hp, 8505 = current hp/progress) |
| 8 | row_08 | none | unlabelled |
| 9 | row_09 | none | unlabelled |
| 10 | cost_res0 | high | tribe_state[2+0]; cost to build, repair costs cost*missing_hp/(2*max_hp): b.pseudo:4917 |
| 11 | cost_res1 | high | tribe_state[2+1] |
| 12 | cost_res2 | high | tribe_state[2+2] |
| 13 | cost2_res0 | medium | tribe_state[2+0]; used instead of repair formula when e[8627+id]!=2 (likely upgrade/full cost): b.pseudo:4934 |
| 14 | cost2_res1 | medium |  |
| 15 | cost2_res2 | medium |  |
| 16 | icon_or_group_index | low | f.pseudo:5940, b.pseudo:8705 |
| 17 | row_17 | none | unlabelled |
| 18 | ui_cost_columns | low | f.pseudo:3114/3137 layout of cost icons |
| 19 | row_19 | none | unlabelled |
| 20 | hp_bar_height_x8 | low | f.pseudo:2476  y = y0 - row20[type]*8 - 5 |
| 21 | row_21 | none | unlabelled |
| 22 | row_22 | none | unlabelled |
| 23 | row_23 | none | unlabelled |
