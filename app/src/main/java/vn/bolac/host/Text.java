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

    /** Mã đầu và cuối của các ô số liệu trong mẫu chữ bảng điểm (d0 234: "Dân số&\u0017&..."). */
    static final int FIRST_CODE = 23, LAST_CODE = 28;
    /** Mã k ứng với ô a[0][k - 4] của bộ lạc ta: 19 dân số ... 24 tổng điểm (f.av() cộng điểm vào 24). */
    static final int CODE_TO_STAT = -4;

    /**
     * Thay c.normalizeLong (lớp chữ của bản mod): như cũ ('&' xuống dòng, ký tự điều khiển thành
     * khoảng trắng), nhưng mã 23..28 trong mẫu bảng điểm được thay bằng số liệu của game và ghép vào
     * cùng dòng với nhãn: "Dân số: 12". Bản mod bỏ qua các mã này nên bảng điểm chỉ còn nhãn.
     */
    public static String normalize(String text) {
        short[][] tribe = GameState.getShortTable("a");
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < text.length(); i++) {
            char ch = text.charAt(i);
            if (ch >= FIRST_CODE && ch <= LAST_CODE && tribe != null) {
                // "Nhãn&<mã>&" -> "Nhãn: số" (bỏ lần xuống dòng ngay trước mã)
                int end = out.length();
                if (end > 0 && out.charAt(end - 1) == '\n') out.setLength(end - 1);
                int stat = ch + CODE_TO_STAT;
                out.append(": ").append(stat >= 0 && stat < tribe[0].length ? tribe[0][stat] : 0);
                if (i + 1 < text.length() && text.charAt(i + 1) == '&') i++;   // đã có xuống dòng
                out.append('\n');
            } else if (ch == '&') {
                out.append('\n');
            } else if (ch < 32) {
                out.append(' ');
            } else {
                out.append(ch);
            }
        }
        return out.toString();
    }

    /**
     * Thay c.wrapText trong c.b(IIIIIII) (khung chữ nhiều dòng). Mẫu bảng điểm: mỗi số liệu một
     * dòng, không chèn dòng trống giữa các mục (wrapText của bản mod chèn một dòng trống sau mỗi
     * đoạn, nên 6 mục không vừa khung, mục "Tổng điểm" bị đẩy ra ngoài). Chữ khác: như cũ.
     */
    public static String[] wrap(Object owner, String text, int width) {
        boolean stats = false;
        for (int i = 0; i < text.length() && !stats; i++) {
            stats = text.charAt(i) >= FIRST_CODE && text.charAt(i) <= LAST_CODE;
        }
        if (stats) return normalize(text).trim().split("\n");
        try {
            java.lang.reflect.Method m = owner.getClass().getDeclaredMethod("wrapText", String.class,
                    int.class);
            m.setAccessible(true);
            return (String[]) m.invoke(owner, text, width);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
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
