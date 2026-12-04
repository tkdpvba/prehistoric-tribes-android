"""Sửa để D8 (bộ đóng gói dex của Android) đọc được jar game.

D8 8.7.18 bị lỗi nội bộ (NullPointerException) ở method f.i(I)V ngay trên jar GỐC. Method này mở
đầu bằng goto xuống khối khởi tạo nằm cuối mã rồi nhảy ngược lên. Ở đây chỉ chuyển khối khởi tạo
lên đầu và dồn phần tăng biến đếm xuống cuối; không đổi lệnh nào khác nên hành vi giữ nguyên.
Bảng StackMap kiểu CLDC của method (JVM và D8 không dùng) được bỏ vì nó ghi theo vị trí cũ.
"""
import struct

import classfile

METHOD = ("i", "(I)V")


def apply(files):
    files["f.class"] = _reorder(files["f.class"])


def _reorder(data):
    start, length = classfile.methods(data)[METHOD]
    head = start - 14                                   # đầu thuộc tính Code
    attr_len = struct.unpack_from(">I", data, head + 2)[0]
    max_stack, max_locals = struct.unpack_from(">HH", data, head + 6)
    code = bytes(data[start:start + length])
    n_exc = struct.unpack_from(">H", data, start + length)[0]
    exc = struct.unpack_from(">HHHH", data, start + length + 2)

    # Chỉ sửa đúng hình dạng đã biết; jar khác đi thì dừng chứ không đoán.
    assert length == 303 and n_exc == 1 and exc[:3] == (15, 280, 281), "f.i(I)V khác bản đã biết"
    assert code[0:3] == bytes.fromhex("a7011b")                  # goto 283
    assert code[277:280] == bytes.fromhex("9a000e")              # ifne 291
    assert code[283:291] == bytes.fromhex("033604033da7fee3")    # v4=0; v2=0; goto 3
    assert code[291:303] == bytes.fromhex("8402011c1028a2ffefa7fee3")

    init = code[283:288]                                # 0..5
    body = bytearray(code[3:283])                       # 3..283 cũ -> 5..285 mới
    struct.pack_into(">h", body, 277 - 3 + 1, 285 - 279)          # ifne -> phần tăng biến đếm
    tail = (bytes.fromhex("8402011c1028")                         # iinc 2 1; iload_2; bipush 40
            + struct.pack(">Bh", 0xA2, 282 - 291)                 # if_icmpge -> return
            + struct.pack(">Bh", 0xA7, 17 - 294))                 # goto đầu vòng lặp
    new_code = init + bytes(body) + tail

    info = (struct.pack(">HHI", max_stack, max_locals, len(new_code)) + new_code
            + struct.pack(">HHHHH", 1, 17, 282, 283, exc[3])
            + struct.pack(">H", 0))
    return (data[:head + 2] + struct.pack(">I", len(info)) + info + data[head + 6 + attr_len:])
