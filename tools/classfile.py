"""Đọc file .class đủ để tìm và thay toán hạng bipush/sipush tại chỗ (không đổi độ dài mã)."""
import struct

# độ dài lệnh (tính cả opcode) cho các lệnh có độ dài cố định khác 1
_LEN = {0x10: 2, 0x11: 3, 0x12: 2, 0x13: 3, 0x14: 3, 0x15: 2, 0x16: 2, 0x17: 2, 0x18: 2, 0x19: 2,
        0x36: 2, 0x37: 2, 0x38: 2, 0x39: 2, 0x3A: 2, 0x84: 3, 0xA9: 2, 0xB9: 5, 0xBA: 5, 0xBB: 3,
        0xBC: 2, 0xBD: 3, 0xC0: 3, 0xC1: 3, 0xC5: 4, 0xC6: 3, 0xC7: 3, 0xC8: 5, 0xC9: 5}
_LEN.update({op: 3 for op in range(0x99, 0xA9)})
_LEN.update({op: 3 for op in range(0xB2, 0xB9)})


def _utf8_pool(data):
    count = struct.unpack_from(">H", data, 8)[0]
    pos, i, utf = 10, 1, {}
    while i < count:
        tag = data[pos]
        pos += 1
        if tag == 1:
            n = struct.unpack_from(">H", data, pos)[0]
            utf[i] = bytes(data[pos + 2:pos + 2 + n]).decode("utf-8", "replace")
            pos += 2 + n
        elif tag in (3, 4, 9, 10, 11, 12, 17, 18):
            pos += 4
        elif tag in (5, 6):
            pos += 8
            i += 1
        elif tag in (7, 8, 16, 19, 20):
            pos += 2
        elif tag == 15:
            pos += 3
        else:
            raise ValueError(f"tag hang so la {tag}")
        i += 1
    return utf, pos


def methods(data):
    """Trả về {(tên, mô_tả): (vị_trí_đầu_mã, độ_dài_mã)}."""
    utf, pos = _utf8_pool(data)
    pos += 6
    n_if = struct.unpack_from(">H", data, pos)[0]
    pos += 2 + 2 * n_if

    def skip_attrs(p):
        n = struct.unpack_from(">H", data, p)[0]
        p += 2
        out = []
        for _ in range(n):
            name, length = struct.unpack_from(">HI", data, p)
            out.append((utf[name], p + 6, length))
            p += 6 + length
        return out, p

    n_fields = struct.unpack_from(">H", data, pos)[0]
    pos += 2
    for _ in range(n_fields):
        _, pos = skip_attrs(pos + 6)
    n_methods = struct.unpack_from(">H", data, pos)[0]
    pos += 2
    result = {}
    for _ in range(n_methods):
        _, name, desc = struct.unpack_from(">HHH", data, pos)
        attrs, pos = skip_attrs(pos + 6)
        for attr, start, _length in attrs:
            if attr == "Code":
                code_len = struct.unpack_from(">I", data, start + 4)[0]
                result[(utf[name], utf[desc])] = (start + 8, code_len)
    return result


def instructions(data, start, length):
    """Duyệt (vị_trí_trong_file, offset_trong_method, opcode)."""
    off = 0
    while off < length:
        op = data[start + off]
        yield start + off, off, op
        if op in (0xAA, 0xAB):
            base = off + 1 + (3 - off % 4)
            if op == 0xAA:
                low, high = struct.unpack_from(">ii", data, start + base + 4)
                off = base + 12 + 4 * (high - low + 1)
            else:
                pairs = struct.unpack_from(">i", data, start + base + 4)[0]
                off = base + 8 + 8 * pairs
        elif op == 0xC4:
            off += 6 if data[start + off + 1] == 0x84 else 4
        else:
            off += _LEN.get(op, 1)


def replace_push(data, method, old, new, which=None):
    """Thay bipush/sipush có giá trị old trong method bằng new.

    which: chỉ thay các lần xuất hiện có số thứ tự này (từ 0). Trả về số chỗ đã thay.
    """
    start, length = methods(data)[method]
    count = seen = 0
    for pos, _off, op in list(instructions(data, start, length)):
        fmt = {0x11: ">h", 0x10: ">b"}.get(op)
        if fmt and struct.unpack_from(fmt, data, pos + 1)[0] == old:
            if which is None or seen in which:
                struct.pack_into(fmt, data, pos + 1, new)
                count += 1
            seen += 1
    return count


def replace_iconst(data, method, old, new, which=None):
    """Thay iconst_<old> (0..5) bằng iconst_<new> trong method (cùng độ dài lệnh). Trả về số chỗ."""
    start, length = methods(data)[method]
    count = seen = 0
    for pos, _off, op in list(instructions(data, start, length)):
        if op == 0x03 + old:
            if which is None or seen in which:
                data[pos] = 0x03 + new
                count += 1
            seen += 1
    return count


def _pool(data):
    count = struct.unpack_from(">H", data, 8)[0]
    pos, i, entries = 10, 1, {}
    while i < count:
        tag = data[pos]
        if tag == 1:
            n = struct.unpack_from(">H", data, pos + 1)[0]
            entries[i] = (tag, bytes(data[pos + 3:pos + 3 + n]).decode("utf-8", "replace"))
            pos += 3 + n
        elif tag in (3, 4, 9, 10, 11, 12, 17, 18):
            entries[i] = (tag,) + struct.unpack_from(">HH", data, pos + 1)
            pos += 5
        elif tag in (5, 6):
            pos += 9
            i += 1
        elif tag in (7, 8, 16, 19, 20):
            entries[i] = (tag, struct.unpack_from(">H", data, pos + 1)[0])
            pos += 3
        elif tag == 15:
            pos += 4
        else:
            raise ValueError(f"tag hang so la {tag}")
        i += 1
    return count, entries, pos


def _utf(text):
    raw = text.encode("utf-8")
    return struct.pack(">BH", 1, len(raw)) + raw


def redirect_calls(data, callee, target, method=None, which=None):
    """Đổi các lệnh gọi method `callee` thành invokestatic `target`.

    callee, target: (lớp, tên, mô_tả). Nếu callee không phải static thì mô tả của target phải có
    thêm đối tượng nhận ở đầu. method: chỉ sửa trong method (tên, mô_tả) này; None = mọi method.
    which: chỉ sửa các lần gọi có số thứ tự này (đếm từ 0 trong từng method).
    Trả về (dữ liệu mới, số lời gọi đã đổi).
    """
    count, entries, pool_end = _pool(data)

    def class_name(i):
        return entries[entries[i][1]][1]

    refs = set()
    for index, entry in entries.items():
        if entry[0] == 10:
            nat = entries[entry[2]]
            if (class_name(entry[1]), entries[nat[1]][1], entries[nat[2]][1]) == callee:
                refs.add(index)
    if not refs:
        return data, 0

    first = count
    extra = (_utf(target[0]) + struct.pack(">BH", 7, first)
             + _utf(target[1]) + _utf(target[2])
             + struct.pack(">BHH", 12, first + 2, first + 3)
             + struct.pack(">BHH", 10, first + 1, first + 4))
    new = bytearray(data[:pool_end]) + extra + data[pool_end:]
    struct.pack_into(">H", new, 8, count + 6)

    changed = 0
    for name, (start, length) in methods(new).items():
        if method is not None and name != method:
            continue
        seen = 0
        for p, _off, op in list(instructions(new, start, length)):
            if op in (0xB6, 0xB7, 0xB8) and struct.unpack_from(">H", new, p + 1)[0] in refs:
                if which is None or seen in which:
                    new[p] = 0xB8
                    struct.pack_into(">H", new, p + 1, first + 5)
                    changed += 1
                seen += 1
    return new, changed
