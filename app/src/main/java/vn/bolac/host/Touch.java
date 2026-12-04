package vn.bolac.host;

import java.lang.reflect.Field;
import java.util.concurrent.ConcurrentLinkedQueue;
import javax.microedition.lcdui.Displayable;

/**
 * Đổi thao tác chạm (tọa độ màn hình logic 426x240) thành phím và trạng thái mà game hiểu.
 * Game chỉ biết bàn phím, nên chạm vào bản đồ = đặt con trỏ vào ô đó rồi bấm phím 5; kéo = dùng
 * chế độ chọn vùng sẵn có của game; kéo hai ngón = dời camera.
 * Mọi thay đổi trạng thái game chạy trên luồng game qua frame() (vá thay Thread.yield trong f.h()).
 */
public final class Touch {
    private static final int UP = -1, DOWN = -2, LEFT = -3, RIGHT = -4, FIRE = -5, SOFT_OK = -6,
            SOFT_BACK = -7;
    private static final int KEY_STAR = 42, KEY_ZERO = 48;
    // Gợi ý phím ở thanh dưới {x từ, x đến, mã}. Bản game này dùng mã chữ của bàn phím QWERTY:
    // 118 = phím 7, 110 = phím 9, 121 = phím 3 (bản đồ nhỏ), 114 = phím 1 (tới chỗ cảnh báo).
    private static final int[][] HINTS = {{186, 215, 118}, {215, 246, 110}, {262, 318, 121}};
    private static final int[] HINT_ALERT = {115, 150, 114};     // chỉ hiện khi có thông báo
    /** Nút tăng tốc và nút menu bản mod vẽ trong chỗ trống của thanh dưới. */
    static final int SPEED_X = 46, MOD_X = 100, BUTTON_W = 46;

    private static final int TILE_W = 22, TILE_H = 16;
    private static final int SLOP = 6;                 // xê dịch tối đa vẫn tính là chạm
    private static final int ARROW = 0xFFE9F100;       // màu hai mũi tên chỉ mục đang chọn

    private static final ConcurrentLinkedQueue<Runnable> steps = new ConcurrentLinkedQueue<Runnable>();
    private static volatile int[] frame;

    private static int downX, downY, lastX, lastY;
    private static boolean pressed, dragging;
    private static int heldKey;
    private static Zone zone = Zone.NONE;
    private static volatile int targetX, targetY;
    private static volatile boolean moveTarget;
    private static int panX, panY;
    private static volatile int panCols, panRows;

    private enum Zone { NONE, MAP, MENU, BAR }

    private Touch() {}

    static void presented(int[] pixels) {
        frame = pixels;
    }

    // ------------------------------------------------------------------ luồng game

    /** Được game gọi một lần mỗi khung hình (thay cho Thread.yield). */
    public static void frame() {
        Thread.yield();
        applyDrag();
        applyPan();
        Runnable step = steps.poll();
        if (step != null) step.run();
    }

    private static void applyDrag() {
        if (!moveTarget) return;
        moveTarget = false;
        setCursor(targetX, targetY);
    }

    private static void applyPan() {
        int dc = panCols, dr = panRows;
        if (dc == 0 && dr == 0) return;
        panCols -= dc;
        panRows -= dr;
        int mapW = GameState.getShort("c", 0), mapH = GameState.getShort("d", 0);
        int visW = GameState.getByte("O", 20), visH = GameState.getByte("P", 13);
        int col = clamp(GameState.getByte("I", 0) + dc, 0, Math.max(0, mapW - visW));
        int row = clamp(GameState.getByte("K", 0) + dr, 0, Math.max(0, mapH - 1 - visH));
        if (col == GameState.getByte("I", 0) && row == GameState.getByte("K", 0)) return;
        GameState.setByte("I", col);
        GameState.setByte("K", row);
        GameState.setBoolean("A", true);               // yêu cầu vẽ lại cả bản đồ
    }

    private static void setCursor(int x, int y) {
        int visW = GameState.getByte("O", 20), visH = GameState.getByte("P", 13);
        int mapW = GameState.getShort("c", 0), mapH = GameState.getShort("d", 0);
        int top = GameState.getInt("ba", 22) - GameState.getByte("ax", 0);
        int col = clamp(x / TILE_W, 0, Math.min(visW - 1, mapW - 1 - GameState.getByte("I", 0)));
        int row = clamp((y - top) / TILE_H, 0,
                Math.min(visH - 1, mapH - 2 - GameState.getByte("K", 0)));
        GameState.setByte("y", col);
        GameState.setByte("A", row);
    }

    // ------------------------------------------------------------------ gửi phím

    private static void tapKey(final int code) {
        steps.add(new Runnable() {
            @Override public void run() { Runtime2d.key(code, true); }
        });
        steps.add(new Runnable() {
            @Override public void run() { Runtime2d.key(code, false); }
        });
    }

    private static boolean inGameCanvas() {
        Displayable d = Runtime2d.current();
        return d != null && d.getClass().getName().equals("f");
    }

    /** Gửi một phím; trên màn logo (chưa có vòng lặp game) thì gửi thẳng. */
    public static void press(int code) {
        if (inGameCanvas()) {
            tapKey(code);
        } else {
            Runtime2d.key(code, true);
            Runtime2d.key(code, false);
        }
    }

    /** Nút Back của Android: giống phím mềm phải (đóng / quay lại / mở menu). */
    public static void back() {
        press(GameState.modOpen() ? KEY_ZERO : SOFT_BACK);
    }

    // ------------------------------------------------------------------ một ngón

    public static synchronized void down(int x, int y) {
        downX = lastX = x;
        downY = lastY = y;
        pressed = true;
        dragging = false;
        heldKey = 0;
        zone = Zone.MENU;
        if (!inGameCanvas() || GameState.modOpen()) return;
        if (GameState.getByte("v", 0) != 1) return;

        int top = GameState.getInt("ba", 22), bottom = Math.max(22, GameState.getInt("aZ", 22));
        if (y >= Runtime2d.height() - bottom) {
            zone = Zone.BAR;
            int mode = GameState.getByte("w", 0);
            if (mode <= 1 && y >= Runtime2d.height() - 22) {
                for (int[] hint : HINTS) {
                    if (x >= hint[0] && x < hint[1]) heldKey = hint[2];
                }
                if (bottom > 22 && x >= HINT_ALERT[0] && x < HINT_ALERT[1]) heldKey = HINT_ALERT[2];
                // giữ lâu = gán nhóm, như phím thật
                if (heldKey != 0) Runtime2d.key(heldKey, true);
            }
        } else if (y >= top) {
            zone = Zone.MAP;
        } else {
            zone = Zone.NONE;
        }
    }

    public static synchronized void move(int x, int y) {
        if (!pressed) return;
        if (!dragging && Math.abs(x - downX) <= SLOP && Math.abs(y - downY) <= SLOP) return;
        boolean first = !dragging;
        dragging = true;
        if (zone == Zone.MAP) {
            dragMap(x, y, first);
        } else if (zone == Zone.MENU) {
            swipeMenu(x, y);
        }
        if (zone != Zone.MENU) {
            lastX = x;
            lastY = y;
        }
    }

    public static synchronized void up(int x, int y) {
        if (!pressed) return;
        pressed = false;
        if (heldKey != 0) {
            Runtime2d.key(heldKey, false);
            return;
        }
        if (!dragging) {
            tap(x, y);
        } else if (zone == Zone.MAP) {
            endDrag(x, y);
        }
    }

    /** Hủy thao tác đang làm (ví dụ khi đặt thêm ngón thứ hai). */
    public static synchronized void cancel() {
        if (!pressed) return;
        pressed = false;
        if (heldKey != 0) Runtime2d.key(heldKey, false);
        if (dragging && zone == Zone.MAP) endDrag(lastX, lastY);
    }

    // ------------------------------------------------------------------ bản đồ

    private static void dragMap(final int x, final int y, boolean first) {
        int mode = GameState.getByte("w", 0);
        if (mode == 2) return;
        if (first && mode != 3) {
            final int sx = downX, sy = downY;
            steps.add(new Runnable() {
                @Override public void run() {
                    setCursor(sx, sy);
                    GameState.setInt("F", 4);           // bước kế của game sẽ bật chọn vùng
                    GameState.setBoolean("t", true);
                }
            });
            steps.add(new Runnable() {
                @Override public void run() {
                    setCursor(targetX, targetY);
                }
            });
        }
        targetX = x;
        targetY = y;
        if (steps.isEmpty() || mode == 3) moveTarget = true;
    }

    private static void endDrag(final int x, final int y) {
        if (GameState.getByte("w", 0) == 3) return;     // đang đặt công trình: thả tay chưa xây
        steps.add(new Runnable() {
            @Override public void run() { setCursor(x, y); }
        });
        steps.add(new Runnable() {
            @Override public void run() {
                if (GameState.getBoolean("u", false)) GameState.setBoolean("i", true);
            }
        });
    }

    /** Dời camera theo hai ngón; dx, dy tính bằng điểm ảnh logic. */
    public static synchronized void pan(int dx, int dy) {
        if (!inGameCanvas() || GameState.getByte("v", 0) != 1) return;
        panX += dx;
        panY += dy;
        int cols = panX / TILE_W, rows = panY / TILE_H;
        panX -= cols * TILE_W;
        panY -= rows * TILE_H;
        panCols -= cols;
        panRows -= rows;
    }

    // ------------------------------------------------------------------ chạm

    private static void tap(final int x, final int y) {
        if (!inGameCanvas()) {
            press(FIRE);
        } else if (GameState.modOpen()) {
            tapMod(x, y);
        } else if (GameState.getByte("v", 0) != 1) {
            tapMenu(x, y);
        } else if (zone == Zone.BAR) {
            tapBar(x, y);
        } else if (zone == Zone.MAP) {
            tapMap(x, y);
        }
    }

    private static void tapMap(final int x, final int y) {
        int mode = GameState.getByte("w", 0);
        if (mode == 2) return;
        steps.add(new Runnable() {
            @Override public void run() {
                int col = GameState.getByte("y", 0), row = GameState.getByte("A", 0);
                setCursor(x, y);
                boolean same = col == GameState.getByte("y", 0) && row == GameState.getByte("A", 0);
                // Đang đặt công trình: chạm lần đầu dời bóng, chạm lại đúng ô đó mới xây.
                if (GameState.getByte("w", 0) != 3 || same) tapKey(FIRE);
            }
        });
    }

    private static void tapBar(int x, int y) {
        int mode = GameState.getByte("w", 0), bottom = GameState.getInt("aZ", 22);
        boolean buildPanel = mode == 2 && GameState.getBoolean("S", false);
        int w = Runtime2d.width();
        if (x < 30 && (y >= Runtime2d.height() - 26 || mode != 2)) {
            press(SOFT_OK);
        } else if (x >= w - 30 && (y >= Runtime2d.height() - 26 || mode != 2)) {
            press(SOFT_BACK);
        } else if (buildPanel) {
            if (x >= 40 && x < 70) press(LEFT);
            else if (x >= 70 && x < 115) press(FIRE);
            else if (x >= 115 && x < 140) press(RIGHT);
            else if (x >= 350) press(y < Runtime2d.height() - bottom / 2 ? UP : DOWN);
        } else if (mode == 2) {
            tapCommand(x);
        } else if (mode <= 1 && bottom == 22) {
            if (x >= SPEED_X && x < SPEED_X + BUTTON_W) press(KEY_STAR);
            else if (x >= MOD_X && x < MOD_X + BUTTON_W) press(KEY_ZERO);
        }
    }

    /** Thanh lệnh: các biểu tượng canh giữa, cách nhau 34 điểm; chạm là chọn luôn. */
    private static void tapCommand(int x) {
        int count = GameState.getByte("ar", 0), at = GameState.getByte("as", 0);
        if (count <= 0) return;
        double first = Runtime2d.width() / 2.0 - (count - 1) * 34.25 / 2;
        int index = (int) Math.round((x - first) / 34.25);
        if (index < 0 || index >= count) return;
        for (int i = at; i < index; i++) tapKey(RIGHT);
        for (int i = at; i > index; i--) tapKey(LEFT);
        tapKey(FIRE);
    }

    private static void tapMenu(int x, int y) {
        int screen = GameState.getByte("Q", -1);
        int w = Runtime2d.width();
        if (screen == 27) {                            // "Đã tạm dừng": chạm đâu cũng chơi tiếp
            press(SOFT_OK);
            return;
        }
        if (y >= Runtime2d.height() - 28) {            // hai nút ✓ ✗
            if (x < 100) press(screen == 17 || screen == 18 ? FIRE : SOFT_OK);
            else if (x >= w - 100) press(SOFT_BACK);
            return;
        }
        if (screen == 17 || screen == 18) {            // cốt truyện, hội thoại: chạm để đi tiếp
            press(FIRE);
            return;
        }
        int arrow = arrowRow();
        if (arrow < 0) return;
        if (x < 130 || x >= w - 130) return;
        int delta = Math.round((y - arrow) / 20f);
        if (delta == 0) {
            if (x < 156) press(LEFT);
            else if (x >= w - 156) press(RIGHT);
            else press(FIRE);
        } else if (hasText(arrow + delta * 20)) {
            for (int i = 0; i < Math.abs(delta); i++) tapKey(delta > 0 ? DOWN : UP);
            tapKey(FIRE);
        }
    }

    private static void swipeMenu(int x, int y) {
        int dx = x - lastX, dy = y - lastY;
        if (Math.abs(dy) >= 20 && Math.abs(dy) >= Math.abs(dx)) {
            press(dy > 0 ? UP : DOWN);                 // vuốt lên = xem tiếp phía dưới
        } else if (Math.abs(dx) >= 30) {
            press(dx > 0 ? LEFT : RIGHT);
        } else {
            return;
        }
        lastX = x;
        lastY = y;
    }

    /** Tâm theo chiều dọc của dòng đang chọn (tìm theo màu mũi tên trên khung hình), -1 nếu không có. */
    private static int arrowRow() {
        int[] px = frame;
        if (px == null) return -1;
        int w = Runtime2d.width(), top = Integer.MAX_VALUE, bottom = -1;
        for (int y = 40; y < 210; y++) {
            for (int x = 120; x < w - 120; x++) {
                if (near(px[y * w + x], ARROW)) {
                    top = Math.min(top, y);
                    bottom = Math.max(bottom, y);
                }
            }
        }
        return bottom < 0 || bottom - top > 12 ? -1 : (top + bottom) / 2 + 4;
    }

    /** So màu có dung sai: bộ giải mã ảnh mỗi máy có thể lệch vài đơn vị. */
    private static boolean near(int a, int b) {
        return Math.abs(((a >> 16) & 0xFF) - ((b >> 16) & 0xFF)) <= 10
                && Math.abs(((a >> 8) & 0xFF) - ((b >> 8) & 0xFF)) <= 10
                && Math.abs((a & 0xFF) - (b & 0xFF)) <= 10;
    }

    private static boolean hasText(int centre) {
        int[] px = frame;
        int w = Runtime2d.width(), count = 0;
        for (int y = Math.max(0, centre - 7); y < Math.min(Runtime2d.height(), centre + 7); y++) {
            for (int x = 160; x < w - 160; x++) if (px[y * w + x] == 0xFFFFFFFF) count++;
        }
        return count > 8;
    }

    /** Menu của bản mod (lớp H): mỗi dòng cao bằng chữ + 3. */
    private static void tapMod(int x, int y) {
        int row = (y - 14) / GameState.modRowHeight() - 1;
        if (x <= 210 && row >= 0 && row < GameState.modItems()) {
            GameState.setModSelection(row);
            press(FIRE);
        } else {
            press(KEY_ZERO);
        }
    }

    private static int clamp(int v, int lo, int hi) {
        return Math.max(lo, Math.min(hi, v));
    }

    /** Dùng cho kiểm thử: còn bước nào chờ luồng game xử lý không. */
    static boolean idle() {
        return steps.isEmpty();
    }
}
