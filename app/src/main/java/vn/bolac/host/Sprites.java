package vn.bolac.host;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import javax.microedition.lcdui.Canvas;
import javax.microedition.lcdui.Graphics;

/** Hai chỗ vẽ trong lớp f được tools/widescreen.py chuyển sang đây: con trỏ và sương mù. */
public final class Sprites {

    private static Method sprite;
    private static Field layers;

    private Sprites() {}

    /** Thay lời gọi vẽ con trỏ: bỏ các hình bàn tay (32..39), giữ biểu tượng đặt vị trí, cờ... */
    public static void pointer(Canvas game, int kind, int x, int y, int frame) {
        if (kind >= 32 && kind <= 39) return;
        try {
            if (sprite == null) {
                sprite = game.getClass().getDeclaredMethod("d", int.class, int.class, int.class,
                        int.class);
                sprite.setAccessible(true);
            }
            sprite.invoke(game, kind, x, y, frame);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Thay lớp lưới mờ của sương mù bằng một lớp đen đậm phủ kín ô (kiểu Đế Chế). */
    public static void fog(Canvas game, int group, int x, int y) {
        try {
            if (layers == null) {
                for (Field f : game.getClass().getDeclaredFields()) {
                    if (f.getName().equals("a") && f.getType() == Graphics[].class) layers = f;
                }
                layers.setAccessible(true);
            }
            byte[] index = GameState.getBytes("c");
            if (index == null) return;
            ((Graphics[]) layers.get(null))[index[1]].hostShade(x + 2, y + 4, 22, 16);
        } catch (IllegalAccessException e) {
            throw new IllegalStateException(e);
        }
    }
}
