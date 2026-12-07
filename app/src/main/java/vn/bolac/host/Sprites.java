package vn.bolac.host;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import javax.microedition.lcdui.Canvas;
import javax.microedition.lcdui.Graphics;
import javax.microedition.lcdui.Image;

/** Các chỗ vẽ trong lớp f được tools/widescreen.py chuyển sang đây: con trỏ, sương mù, mép thanh, lời thoại. */
public final class Sprites {

    private static Method sprite;
    private static Field layers;

    private Sprites() {}

    private static Method layoutMethod, frameMethod;
    private static final int TOP_EDGE = 526, BOTTOM_EDGE = 532;
    private static final int EDGE_X = 80, EDGE_Y = 8;        // gốc vẽ trong ảnh chụp mép
    private static volatile Image topEdge, bottomEdge;

    /**
     * Thay lời gọi f.a(III) trong f.m(). Hai khung mép giấy rách được chụp một lần (game tự vẽ
     * vào một ảnh riêng) rồi Hud vẽ lên màn hình (drawEdges); các khung khác vẽ như cũ.
     */
    public static void edge(Canvas game, int frame, int x, int y) {
        try {
            if (frameMethod == null) {
                frameMethod = game.getClass().getDeclaredMethod("a", int.class, int.class,
                        int.class);
                frameMethod.setAccessible(true);
            }
            if (frame != TOP_EDGE && frame != BOTTOM_EDGE) {
                frameMethod.invoke(game, frame, x, y);
                return;
            }
            if ((frame == TOP_EDGE ? topEdge : bottomEdge) != null) return;
            if (layers == null) findLayers(game);
            Graphics[] all = (Graphics[]) layers.get(null);
            int n = GameState.getByte("N", 0);
            Image shot = Image.createImage(480, 16);
            java.util.Arrays.fill(shot.hostPixels(), 0);          // nền trong suốt
            Graphics old = all[n];
            all[n] = shot.getGraphics();
            try {
                frameMethod.invoke(game, frame, EDGE_X, EDGE_Y);
            } finally {
                all[n] = old;
            }
            if (frame == TOP_EDGE) topEdge = shot; else bottomEdge = shot;
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Vẽ hai mép giấy rách sát thanh trên (y = top) và thanh dưới (y = bottom), đủ bề ngang. */
    static void drawEdges(Graphics g, int width, int top, int bottom) {
        Image t = topEdge, b = bottomEdge;
        for (int x0 = 0; x0 < width; x0 += 300) {
            if (t != null && top > 0) {
                g.drawImage(t, x0 - EDGE_X, top - EDGE_Y, Graphics.TOP | Graphics.LEFT);
            }
            if (b != null && bottom > 0) {
                g.drawImage(b, x0 - EDGE_X, bottom - EDGE_Y, Graphics.TOP | Graphics.LEFT);
            }
        }
    }

    private static void findLayers(Canvas game) {
        for (Field f : game.getClass().getDeclaredFields()) {
            if (f.getName().equals("a") && f.getType() == Graphics[].class) layers = f;
        }
        layers.setAccessible(true);
    }

    /**
     * Khung lời thoại trong trận (bố cục 12 của game, vẽ ở màn 20). Bản gốc đặt ở mép trên màn
     * hình, đè lên thanh tài nguyên / bảng thông tin người đang chọn. Dời xuống dưới các thanh đó.
     */
    public static volatile int lastMessageY = -1;            // cho kiểm thử

    public static void message(Canvas game, byte id, int x, int y) {
        int below = Math.max(22, GameState.getInt("ba", 22));
        lastMessageY = y + below;
        try {
            if (layoutMethod == null) {
                layoutMethod = game.getClass().getDeclaredMethod("a", short.class, int.class,
                        int.class);
                layoutMethod.setAccessible(true);
            }
            layoutMethod.invoke(game, id, x, y + below);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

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
            if (layers == null) findLayers(game);
            short[] index = GameState.getWords("c");
            if (index == null) return;
            ((Graphics[]) layers.get(null))[index[1]].hostShade(x + 2, y + 4, 22, 16);
        } catch (IllegalAccessException e) {
            throw new IllegalStateException(e);
        }
    }
}
