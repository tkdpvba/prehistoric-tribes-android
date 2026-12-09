package vn.bolac.host;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;

/**
 * Đọc / ghi mảng của game qua luồng. Sau khi tools/widen/Widen.java đổi các mảng byte của game thành
 * short, mọi lời gọi InputStream.read(byte[]) / OutputStream.write(byte[]) trong mã game đi qua đây:
 * mảng byte (dữ liệu nạp từ tệp, bản lưu dạng byte) xử lý như cũ; mảng short ghi / đọc 2 byte một phần tử.
 */
public final class Wide16 {
    private Wide16() {}

    public static int read(InputStream in, Object array) throws IOException {
        if (array instanceof short[]) {
            short[] a = (short[]) array;
            return readShorts(in, a, 0, a.length);
        }
        return in.read((byte[]) array);
    }

    public static int read(InputStream in, Object array, int offset, int length) throws IOException {
        if (array instanceof short[]) return readShorts(in, (short[]) array, offset, length);
        return in.read((byte[]) array, offset, length);
    }

    /** Đọc từng byte (có dấu) vào mảng short: bảng dữ liệu tài nguyên của game đã được nới sang short (xem Restride.tableLoader). */
    public static int readBytes(InputStream in, Object array, int offset, int length) throws IOException {
        if (array instanceof short[]) {
            short[] a = (short[]) array;
            byte[] raw = new byte[length];
            int got = 0;
            while (got < length) {
                int n = in.read(raw, got, length - got);
                if (n < 0) break;
                got += n;
            }
            if (got == 0 && length > 0) return -1;
            for (int i = 0; i < got; i++) a[offset + i] = raw[i];
            return got;
        }
        return in.read((byte[]) array, offset, length);
    }

    private static int readShorts(InputStream in, short[] a, int offset, int length) throws IOException {
        byte[] raw = new byte[length * 2];
        int got = 0;
        while (got < raw.length) {
            int n = in.read(raw, got, raw.length - got);
            if (n < 0) break;
            got += n;
        }
        if (got == 0 && length > 0) return -1;
        int count = got / 2;
        for (int i = 0; i < count; i++) {
            a[offset + i] = (short) (((raw[2 * i] & 0xFF) << 8) | (raw[2 * i + 1] & 0xFF));
        }
        return count;
    }

    public static void write(OutputStream out, Object array) throws IOException {
        if (array instanceof short[]) {
            short[] a = (short[]) array;
            write(out, a, 0, a.length);
        } else {
            out.write((byte[]) array);
        }
    }

    public static void write(OutputStream out, Object array, int offset, int length) throws IOException {
        if (array instanceof short[]) {
            short[] a = (short[]) array;
            byte[] raw = new byte[length * 2];
            for (int i = 0; i < length; i++) {
                raw[2 * i] = (byte) (a[offset + i] >> 8);
                raw[2 * i + 1] = (byte) a[offset + i];
            }
            out.write(raw);
        } else {
            out.write((byte[]) array, offset, length);
        }
    }

    // ---- tệp tài nguyên: mỗi byte là một phần tử (có dấu như byte gốc)

    public static int read8(InputStream in, Object array) throws IOException {
        if (array instanceof short[]) {
            short[] a = (short[]) array;
            return read8(in, array, 0, a.length);
        }
        return in.read((byte[]) array);
    }

    public static int read8(InputStream in, Object array, int offset, int length) throws IOException {
        if (!(array instanceof short[])) return in.read((byte[]) array, offset, length);
        short[] a = (short[]) array;
        byte[] raw = new byte[length];
        int n = in.read(raw, 0, length);
        for (int i = 0; i < n; i++) a[offset + i] = raw[i];
        return n;
    }

    public static void write8(OutputStream out, Object array) throws IOException {
        if (array instanceof short[]) {
            short[] a = (short[]) array;
            write8(out, array, 0, a.length);
        } else {
            out.write((byte[]) array);
        }
    }

    public static void write8(OutputStream out, Object array, int offset, int length) throws IOException {
        if (array instanceof short[]) {
            short[] a = (short[]) array;
            byte[] raw = new byte[length];
            for (int i = 0; i < length; i++) raw[i] = (byte) a[offset + i];
            out.write(raw);
        } else {
            out.write((byte[]) array, offset, length);
        }
    }

    /** System.arraycopy chịu được nguồn byte[] và đích short[] (và ngược lại): đổi từng phần tử, byte có dấu. */
    public static void arraycopy(Object src, int srcPos, Object dst, int dstPos, int length) {
        if (src instanceof byte[] && dst instanceof short[]) {
            byte[] s = (byte[]) src;
            short[] d = (short[]) dst;
            if (srcPos < 0 || dstPos < 0 || length < 0 || srcPos + length > s.length || dstPos + length > d.length) {
                throw new ArrayIndexOutOfBoundsException();
            }
            for (int i = 0; i < length; i++) d[dstPos + i] = s[srcPos + i];
        } else if (src instanceof short[] && dst instanceof byte[]) {
            short[] s = (short[]) src;
            byte[] d = (byte[]) dst;
            if (srcPos < 0 || dstPos < 0 || length < 0 || srcPos + length > s.length || dstPos + length > d.length) {
                throw new ArrayIndexOutOfBoundsException();
            }
            for (int i = 0; i < length; i++) d[dstPos + i] = (byte) s[srcPos + i];
        } else {
            System.arraycopy(src, srcPos, dst, dstPos, length);
        }
    }
}
