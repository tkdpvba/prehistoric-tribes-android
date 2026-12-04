package vn.bolac.host;

import java.util.ArrayList;
import javax.microedition.lcdui.Graphics;

/**
 * Chữ có viền của game. Bản gốc vẽ bốn lần lệch một điểm bằng màu đen rồi mới vẽ ruột; bản vá
 * (tools/widescreen.py) bỏ bốn lần đầu và đổi lần cuối sang outlined() để có viền mịn, có bóng.
 * Các dòng chữ của lần vẽ gần nhất được giữ lại để dựng thông báo cỡ lớn giữa màn hình.
 */
public final class Text {
    private static final ArrayList<String> drawing = new ArrayList<String>();
    private static String[] lines = new String[0];
    private static int screenId = -1;

    private static final int BAR = 22;

    private Text() {}

    public static void skip(Graphics g, String s, int x, int y, int anchor) {
        // viền đã được vẽ trong outlined()
    }

    public static void outlined(Graphics g, String s, int x, int y, int anchor) {
        if (y >= BAR) drawing.add(s);          // số trên thanh tài nguyên không phải nội dung màn
        g.hostOutlinedString(GameFont.ui(), s, x, y, anchor);
    }

    /** Gọi sau mỗi lần game vẽ xong (cùng luồng vẽ). */
    static void painted() {
        int now = GameState.getByte("v", -1) == 0 ? GameState.getByte("Q", -1) : -1;
        if (!drawing.isEmpty() || now != screenId) {
            lines = drawing.toArray(new String[drawing.size()]);
            screenId = now;
            drawing.clear();
        }
    }

    /** Các dòng chữ đang hiện trên màn menu. */
    static String[] lines() {
        return lines;
    }
}
