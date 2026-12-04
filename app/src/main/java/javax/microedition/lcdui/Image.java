package javax.microedition.lcdui;

import java.io.IOException;
import java.util.Arrays;
import vn.bolac.host.Res;
import vn.bolac.host.Runtime2d;

/** Ảnh lưu dạng mảng ARGB; mọi thao tác vẽ làm bằng phần mềm nên giống nhau trên mọi máy. */
public class Image {
    final int[] px;
    final int w;
    final int h;
    private final boolean mutable;

    private Image(int[] px, int w, int h, boolean mutable) {
        this.px = px;
        this.w = w;
        this.h = h;
        this.mutable = mutable;
    }

    public static Image createImage(int width, int height) {
        if (width <= 0 || height <= 0) throw new IllegalArgumentException();
        int[] p = new int[width * height];
        Arrays.fill(p, 0xFFFFFFFF);
        return new Image(p, width, height, true);
    }

    public static Image createImage(byte[] data, int offset, int length) {
        int[] size = new int[2];
        int[] p = Runtime2d.host.decodeImage(data, offset, length, size);
        if (p == null) throw new IllegalArgumentException("khong giai ma duoc anh");
        return new Image(p, size[0], size[1], false);
    }

    public static Image createImage(String name) throws IOException {
        byte[] data = Res.bytes(name);
        if (data == null) throw new IOException("thieu tai nguyen " + name);
        return createImage(data, 0, data.length);
    }

    public Graphics getGraphics() {
        if (!mutable) throw new IllegalStateException();
        return new Graphics(this);
    }

    public int getWidth() { return w; }
    public int getHeight() { return h; }

    public int[] hostPixels() { return px; }
}
