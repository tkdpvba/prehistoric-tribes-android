package javax.microedition.lcdui;

import vn.bolac.host.GameFont;

/** Chỉ có một phông chữ (đủ dấu tiếng Việt), dùng cho mọi cỡ game yêu cầu. */
public final class Font {
    private static final Font INSTANCE = new Font();

    public static Font getFont(int face, int style, int size) { return INSTANCE; }

    public int getHeight() { return GameFont.ui().height(); }

    public int stringWidth(String s) { return GameFont.ui().stringWidth(s); }
}
