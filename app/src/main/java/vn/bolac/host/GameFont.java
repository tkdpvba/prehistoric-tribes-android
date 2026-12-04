package vn.bolac.host;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.HashMap;
import java.util.zip.InflaterInputStream;

/**
 * Phông chữ ảnh khử răng cưa sinh bởi tools/make_font.py, dựng sẵn ở độ nét của khung hình
 * (gấp Screen16x9.RENDER lần). Chiều rộng, chiều cao trả về theo đơn vị logic như phông cũ.
 */
public final class GameFont {
    /** Một mặt nạ độ mờ; x, y tính bằng điểm ảnh thật từ đầu bút và mép trên của dòng. */
    private static final class Mask {
        int x, y, w, h;
        byte[] alpha;
    }

    private static final class Glyph {
        int advance;                       // 1/16 điểm ảnh thật
        Mask fill, edge;
    }

    private static GameFont ui, big;

    private final HashMap<Character, Glyph> glyphs = new HashMap<Character, Glyph>();
    private int scale, height, ascent;

    public static synchronized GameFont ui() {
        if (ui == null) ui = load("/font_ui.bin");
        return ui;
    }

    public static synchronized GameFont big() {
        if (big == null) big = load("/font_big.bin");
        return big;
    }

    public int height() { return height; }
    public int ascent() { return ascent; }

    public int stringWidth(String s) {
        long w = 0;
        for (int i = 0; i < s.length(); i++) w += glyph(s.charAt(i)).advance;
        return (int) ((w + 16 * scale - 1) / (16 * scale));
    }

    private Glyph glyph(char c) {
        Glyph g = glyphs.get(c);
        if (g == null) g = glyphs.get('?');
        return g;
    }

    /**
     * Vẽ chuỗi vào mảng điểm ảnh thật. (px, py) là đầu bút và mép trên của dòng; chỉ vẽ trong
     * khung [x0,x1) x [y0,y1).
     */
    public void render(int[] dst, int stride, int x0, int y0, int x1, int y1,
                       String s, int px, int py, int argb, boolean edge) {
        int pen = px * 16;
        for (int i = 0; i < s.length(); i++) {
            Glyph g = glyph(s.charAt(i));
            Mask m = edge ? g.edge : g.fill;
            int left = (pen >> 4) + m.x, top = py + m.y;
            for (int v = Math.max(0, y0 - top); v < m.h && top + v < y1; v++) {
                int row = (top + v) * stride + left;
                for (int u = Math.max(0, x0 - left); u < m.w && left + u < x1; u++) {
                    int a = m.alpha[v * m.w + u] & 255;
                    if (a == 0) continue;
                    dst[row + u] = a == 255 ? argb : mix(dst[row + u], argb, a);
                }
            }
            pen += g.advance;
        }
    }

    private static int mix(int d, int s, int a) {
        int ia = 255 - a;
        int r = (((s >> 16) & 255) * a + ((d >> 16) & 255) * ia) / 255;
        int g = (((s >> 8) & 255) * a + ((d >> 8) & 255) * ia) / 255;
        int b = ((s & 255) * a + (d & 255) * ia) / 255;
        return 0xFF000000 | (r << 16) | (g << 8) | b;
    }

    private static GameFont load(String name) {
        GameFont f = new GameFont();
        try {
            InputStream raw = GameFont.class.getResourceAsStream(name);
            if (raw == null) throw new IOException("thieu " + name);
            ByteArrayOutputStream all = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            for (int n = raw.read(buf); n > 0; n = raw.read(buf)) all.write(buf, 0, n);
            raw.close();
            byte[] data = all.toByteArray();
            f.scale = data[0];
            f.height = data[1];
            f.ascent = data[2];
            int count = ((data[3] & 255) << 8) | (data[4] & 255);
            DataInputStream in = new DataInputStream(new InflaterInputStream(
                    new ByteArrayInputStream(data, 5, data.length - 5)));
            for (int i = 0; i < count; i++) {
                char c = in.readChar();
                Glyph g = new Glyph();
                g.advance = in.readUnsignedShort();
                g.fill = mask(in);
                g.edge = mask(in);
                f.glyphs.put(c, g);
            }
            in.close();
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
        return f;
    }

    private static Mask mask(DataInputStream in) throws IOException {
        Mask m = new Mask();
        m.x = in.readShort();
        m.y = in.readShort();
        m.w = in.readUnsignedShort();
        m.h = in.readUnsignedShort();
        m.alpha = new byte[m.w * m.h];
        in.readFully(m.alpha);
        return m;
    }
}
