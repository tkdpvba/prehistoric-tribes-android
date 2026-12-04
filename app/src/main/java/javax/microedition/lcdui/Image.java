package javax.microedition.lcdui;

import java.io.IOException;
import java.util.Arrays;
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
}
