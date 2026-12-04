package javax.microedition.lcdui;

import vn.bolac.host.PixelFont;

/** Chỉ có một phông chữ điểm ảnh (đủ dấu tiếng Việt), dùng cho mọi cỡ. */
public final class Font {
    private static final Font INSTANCE = new Font();

    public static Font getFont(int face, int style, int size) { return INSTANCE; }

    public int getHeight() { return PixelFont.get().height(); }

    public int stringWidth(String s) { return PixelFont.get().stringWidth(s); }
}
