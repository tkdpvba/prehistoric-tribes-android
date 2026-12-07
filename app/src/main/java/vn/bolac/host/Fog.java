package vn.bolac.host;

import java.lang.reflect.Field;
import javax.microedition.lcdui.Canvas;

/**
 * Hai nút của menu hack về sương mù (chỉ đổi cách hiển thị, không đổi dữ liệu game nên không ảnh
 * hưởng file lưu, AI, tầm nhìn thật của quân):
 *  - "Xóa sương mù": mọi ô coi như đang nhìn thấy (thấy cả quân địch đang di chuyển);
 *  - "Mở full map": mọi ô coi như đã khám phá (thấy hết địa hình, ô ngoài tầm nhìn vẫn tối).
 * Game hỏi mức sương mù của ô qua f.a(II)B: 0 đang thấy, 1 đã khám phá, 2 chưa khám phá.
 * tools/widescreen.py chuyển mọi lời gọi f.a(II)B sang level().
 */
public final class Fog {
    private static volatile boolean clear, full;
    private static Field bits;

    private Fog() {}

    public static boolean cleared() { return clear; }
    public static boolean fullMap() { return full; }
    static void toggleClear() { clear = !clear; Camera.redraw(); }
    static void toggleFull() { full = !full; Camera.redraw(); }

    /** Thay f.a(II)B: giống bản gốc (bitset đã khám phá a[0], đang thấy a[1]) rồi áp hai chế độ. */
    public static byte level(Canvas game, int x, int y) {
        if (clear) return 0;
        try {
            if (bits == null) {
                for (Field f : game.getClass().getDeclaredFields()) {
                    if (f.getName().equals("a") && f.getType() == int[][][].class) {
                        f.setAccessible(true);
                        bits = f;
                    }
                }
            }
            int[][][] fog = (int[][][]) bits.get(game);
            if (((fog[0][x >> 5][y] >> x) & 31 & 1) == 0) return (byte) (full ? 1 : 2);
            return (byte) (((fog[1][x >> 5][y] >> x) & 31 & 1) == 0 ? 1 : 0);
        } catch (IllegalAccessException e) {
            throw new IllegalStateException(e);
        }
    }
}
