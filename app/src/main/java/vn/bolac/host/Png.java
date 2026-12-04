package vn.bolac.host;

import java.io.ByteArrayOutputStream;

/**
 * Bỏ các khối chỉnh màu (gAMA, cHRM, iCCP, sRGB) khỏi PNG trước khi giải mã.
 * Ảnh của game ghi gAMA = 0,45; điện thoại J2ME bỏ qua nó, còn Android thì đổi màu theo, làm màu
 * lệch so với bảng màu gốc và lệch với các màu mà Touch/Layout dò trên khung hình.
 */
public final class Png {
    private Png() {}

    public static byte[] withoutColourChunks(byte[] data, int offset, int length) {
        ByteArrayOutputStream out = new ByteArrayOutputStream(length);
        int end = offset + length;
        int pos = offset;
        if (length >= 8 && (data[offset] & 0xFF) == 0x89 && data[offset + 1] == 'P') {
            out.write(data, pos, 8);
            pos += 8;
            while (end - pos >= 12) {
                int size = ((data[pos] & 0xFF) << 24) | ((data[pos + 1] & 0xFF) << 16)
                        | ((data[pos + 2] & 0xFF) << 8) | (data[pos + 3] & 0xFF);
                if (size < 0 || size > end - pos - 12) break;       // khối bị cụt: chép nguyên
                String type = "" + (char) data[pos + 4] + (char) data[pos + 5]
                        + (char) data[pos + 6] + (char) data[pos + 7];
                if (!type.equals("gAMA") && !type.equals("cHRM") && !type.equals("iCCP")
                        && !type.equals("sRGB")) {
                    out.write(data, pos, size + 12);
                }
                pos += size + 12;
                if (type.equals("IEND")) break;
            }
        }
        out.write(data, pos, end - pos);
        return out.toByteArray();
    }
}
