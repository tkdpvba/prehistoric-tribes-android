package javax.microedition.lcdui;

import java.io.IOException;
import java.util.Arrays;
import java.util.concurrent.ConcurrentHashMap;
import vn.bolac.host.Res;
import vn.bolac.host.Runtime2d;
import vn.bolac.host.Screen16x9;

/**
 * Ảnh lưu dạng mảng ARGB; mọi thao tác vẽ làm bằng phần mềm nên giống nhau trên mọi máy.
 *
 * Mỗi ảnh có "mật độ" s: một điểm logic (đơn vị game dùng) gồm s x s điểm thật. Ảnh nạp từ file
 * có s = 1 (giữ nguyên điểm ảnh gốc, không tốn thêm bộ nhớ); ảnh để vẽ lên có s = RENDER để chữ
 * và nút mới được vẽ nét.
 */
public class Image {
    final int[] px;
    final int w;
    final int h;
    final int s;
    private final boolean mutable;

    private Image(int[] px, int w, int h, int s, boolean mutable) {
        this.px = px;
        this.w = w;
        this.h = h;
        this.s = s;
        this.mutable = mutable;
    }

    public static Image createImage(int width, int height) {
        if (width <= 0 || height <= 0) throw new IllegalArgumentException();
        int s = Screen16x9.RENDER;
        int[] p = new int[width * s * height * s];
        Arrays.fill(p, 0xFFFFFFFF);
        return new Image(p, width, height, s, true);
    }

    public static Image createImage(byte[] data, int offset, int length) {
        int[] size = new int[2];
        int[] p = Runtime2d.host.decodeImage(data, offset, length, size);
        if (p == null) throw new IllegalArgumentException("khong giai ma duoc anh");
        return new Image(p, size[0], size[1], 1, false);
    }

    public static Image createImage(String name) throws IOException {
        byte[] data = Res.bytes(name);
        if (data == null) throw new IOException("thieu tai nguyen " + name);
        return createImage(data, 0, data.length);
    }

    /** Ảnh đã vẽ sẵn ở độ nét cao (kích thước thật chia hết cho RENDER). */
    public static Image hostHighRes(byte[] data) {
        Image raw = createImage(data, 0, data.length);
        int s = Screen16x9.RENDER;
        return new Image(raw.px, raw.w / s, raw.h / s, s, false);
    }

    public Graphics getGraphics() {
        if (!mutable) throw new IllegalStateException();
        return new Graphics(this);
    }

    public int getWidth() { return w; }
    public int getHeight() { return h; }

    /** Mảng điểm thật, mỗi hàng getWidth() * hostScale() phần tử. */
    public int[] hostPixels() { return px; }
    public int hostScale() { return s; }

    // ------------------------------------------------------------ làm mịn điểm ảnh (Scale3x)

    /** Bản làm mịn 3x của từng vùng đã vẽ, nhớ lại để lần sau vẽ lại không phải tính (chỉ ảnh gốc, s = 1). */
    private final ConcurrentHashMap<Long, int[]> smoothed = new ConcurrentHashMap<Long, int[]>();

    /**
     * Vùng (xs, ys, w, h) của ảnh gốc, phóng 3x bằng thuật toán Scale3x (AdvMAME3x): vẫn là điểm ảnh
     * vuông, không nhòe, nhưng đường chéo và nét cong bớt răng cưa. Điểm ngoài vùng coi như lặp lại
     * điểm sát mép, nên ô bản đồ nằm cạnh nhau trong tệp ảnh không "ăn màu" của nhau. Kết quả có
     * 3w x 3h phần tử, mỗi hàng 3w, cộng một phần tử cờ ở cuối (1: ảnh đặc hoàn toàn).
     */
    public int[] hostSmoothed(int xs, int ys, int w, int h) {
        long key = ((long) xs << 48) | ((long) ys << 32) | ((long) w << 16) | h;
        int[] out = smoothed.get(key);
        if (out != null) return out;
        out = new int[w * 3 * h * 3 + 1];                 // phần tử cuối: 1 nếu mọi điểm đều đặc (không trong suốt)
        int ow = w * 3;
        for (int y = 0; y < h; y++) {
            int ym = Math.max(0, y - 1), yp = Math.min(h - 1, y + 1);
            for (int x = 0; x < w; x++) {
                int xm = Math.max(0, x - 1), xp = Math.min(w - 1, x + 1);
                int a = at(xs + xm, ys + ym), b = at(xs + x, ys + ym), c = at(xs + xp, ys + ym);
                int d = at(xs + xm, ys + y), e = at(xs + x, ys + y), f = at(xs + xp, ys + y);
                int g = at(xs + xm, ys + yp), hh = at(xs + x, ys + yp), i = at(xs + xp, ys + yp);
                int e0 = e, e1 = e, e2 = e, e3 = e, e5 = e, e6 = e, e7 = e, e8 = e;
                if (b != hh && d != f) {
                    e0 = d == b ? d : e;
                    e1 = (d == b && e != c) || (b == f && e != a) ? b : e;
                    e2 = b == f ? f : e;
                    e3 = (d == b && e != g) || (d == hh && e != a) ? d : e;
                    e5 = (b == f && e != i) || (hh == f && e != c) ? f : e;
                    e6 = d == hh ? d : e;
                    e7 = (d == hh && e != i) || (hh == f && e != g) ? hh : e;
                    e8 = hh == f ? f : e;
                }
                if (Screen16x9.SMOOTH_MODE == 2) {
                    // viền chéo: trộn nửa màu điểm gốc với màu lân cận được Scale3x chọn, cạnh mượt hơn mà vẫn nét
                    e0 = soft(e, e0); e1 = soft(e, e1); e2 = soft(e, e2);
                    e3 = soft(e, e3); e5 = soft(e, e5);
                    e6 = soft(e, e6); e7 = soft(e, e7); e8 = soft(e, e8);
                }
                int o = y * 3 * ow + x * 3;
                out[o] = e0; out[o + 1] = e1; out[o + 2] = e2;
                o += ow;
                out[o] = e3; out[o + 1] = e; out[o + 2] = e5;
                o += ow;
                out[o] = e6; out[o + 1] = e7; out[o + 2] = e8;
            }
        }
        boolean opaque = true;
        for (int i = 0; i < out.length - 1 && opaque; i++) opaque = (out[i] >>> 24) == 255;
        out[out.length - 1] = opaque ? 1 : 0;
        if (smoothed.size() > 6000) smoothed.clear();     // chặn tốn bộ nhớ quá mức
        smoothed.put(key, out);
        return out;
    }

    /** Trộn đều hai màu đặc; nếu một trong hai trong suốt thì giữ nguyên "c". */
    private static int soft(int e, int c) {
        if (c == e || (e >>> 24) != 255 || (c >>> 24) != 255) return c;
        return 0xFF000000 | ((((e & 0xFF00FF) + (c & 0xFF00FF)) >> 1) & 0xFF00FF) | ((((e & 0x00FF00) + (c & 0x00FF00)) >> 1) & 0x00FF00);
    }

    /** Điểm ảnh gốc; mọi điểm trong suốt coi như một màu để so sánh. */
    private int at(int x, int y) {
        int c = px[y * w + x];
        return (c >>> 24) == 0 ? 0 : c;
    }
}
