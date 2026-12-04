package vn.bolac.host;

import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.HashMap;

/** Đọc phông chữ điểm ảnh sinh bởi tools/make_font.py. */
public final class PixelFont {
    public static final class Glyph {
        public int x, y, w, h, advance;
        byte[] bits;

        public boolean bit(int gx, int gy) {
            int i = gy * w + gx;
            return (bits[i >> 3] & (0x80 >> (i & 7))) != 0;
        }
    }

    private static PixelFont instance;
    private final HashMap<Character, Glyph> glyphs = new HashMap<Character, Glyph>();
    private int height, ascent;

    public static synchronized PixelFont get() {
        if (instance == null) instance = load();
        return instance;
    }

    private static PixelFont load() {
        PixelFont f = new PixelFont();
        try {
            InputStream raw = PixelFont.class.getResourceAsStream("/vnfont.bin");
            if (raw == null) throw new IOException("thieu vnfont.bin");
            DataInputStream in = new DataInputStream(raw);
            f.height = in.readUnsignedByte();
            f.ascent = in.readUnsignedByte();
            int n = in.readUnsignedShort();
            for (int i = 0; i < n; i++) {
                char c = in.readChar();
                Glyph g = new Glyph();
                g.x = in.readByte();
                g.y = in.readByte();
                g.w = in.readUnsignedByte();
                g.h = in.readUnsignedByte();
                g.advance = in.readUnsignedByte();
                g.bits = new byte[(g.w * g.h + 7) / 8];
                in.readFully(g.bits);
                f.glyphs.put(c, g);
            }
            in.close();
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
        return f;
    }

    public int height() { return height; }
    public int ascent() { return ascent; }

    public Glyph glyph(char c) {
        Glyph g = glyphs.get(c);
        if (g == null) g = glyphs.get('?');
        return g;
    }

    public int stringWidth(String s) {
        int w = 0;
        for (int i = 0; i < s.length(); i++) w += glyph(s.charAt(i)).advance;
        return w;
    }
}
