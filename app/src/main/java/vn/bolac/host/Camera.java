package vn.bolac.host;

import javax.microedition.lcdui.Graphics;
import javax.microedition.lcdui.Image;

/**
 * Kéo bản đồ mượt. Game chỉ biết camera nhảy từng ô (22x16) và chỉ chạy khoảng 8 nhịp mỗi giây,
 * nên ở đây:
 *  - giữ thêm phần lẻ trong ô (tính bằng điểm ảnh thật) và cộng vào lúc ghép bản đồ;
 *  - lúc game đang chờ nhịp kế (sleep), nếu camera vừa đổi thì vẽ thêm khung hình, không chạy
 *    thêm bước nào của thế giới game.
 */
public final class Camera {
    private static final int S = Screen16x9.RENDER;
    private static final int TW = 22 * S, TH = 16 * S;

    private static int offX, offY;                // phần lẻ, điểm ảnh thật
    private static int lastCol = -1, lastRow = -1;
    private static float pendingX, pendingY;      // lượng kéo chưa áp dụng (điểm ảnh thật)
    private static float speedX, speedY;          // đà trượt, điểm ảnh thật mỗi mili giây
    private static long flingTime;
    private static boolean dirty;
    private static volatile int framesDrawn;

    private Camera() {}

    static int offsetX() { return offX / S; }
    static int offsetY() { return offY / S; }
    public static int extraFrames() { return framesDrawn; }

    /** Kéo bản đồ: dx, dy là quãng ngón tay đi (điểm logic); bản đồ đi theo ngón. */
    static synchronized void drag(float dx, float dy) {
        pendingX -= dx * S;
        pendingY -= dy * S;
    }

    /** Thả tay khi đang kéo: trượt thêm theo đà (vận tốc tính bằng điểm logic mỗi mili giây). */
    static synchronized void fling(float vx, float vy) {
        speedX = -vx * S;
        speedY = -vy * S;
        flingTime = System.currentTimeMillis();
    }

    static synchronized void stop() {
        speedX = speedY = 0;
    }

    /** Camera bị game dời (tới cảnh báo, bản đồ nhỏ, tải game) thì bỏ phần lẻ. */
    private static void sync() {
        int col = GameState.getByte("I", 0), row = GameState.getByte("K", 0);
        if (col != lastCol || row != lastRow) {
            offX = offY = 0;
            lastCol = col;
            lastRow = row;
        }
    }

    /**
     * Áp lượng kéo đang chờ vào camera. Chỉ gọi trên luồng game.
     * Trả về true nếu hình cần vẽ lại.
     */
    static synchronized boolean apply() {
        if (GameState.getByte("v", 0) != 1) {
            pendingX = pendingY = speedX = speedY = 0;
            return false;
        }
        long now = System.currentTimeMillis();
        if (speedX != 0 || speedY != 0) {
            long dt = Math.min(50, now - flingTime);
            flingTime = now;
            pendingX += speedX * dt;
            pendingY += speedY * dt;
            float slow = (float) Math.exp(-dt / 220.0);
            speedX *= slow;
            speedY *= slow;
            if (Math.abs(speedX) < 0.03f && Math.abs(speedY) < 0.03f) speedX = speedY = 0;
        }
        sync();
        int dx = (int) pendingX, dy = (int) pendingY;
        pendingX -= dx;
        pendingY -= dy;

        int mapW = GameState.getShort("c", 0), mapH = GameState.getShort("d", 0);
        int cols = GameState.getByte("O", 21), rows = GameState.getByte("P", 14);
        if (mapW <= 0 || mapH <= 0) return false;
        int top = GameState.getInt("ba", 22) - GameState.getByte("ax", 0);
        int viewW = Runtime2d.width() * S;
        int viewH = (Runtime2d.height() - GameState.getInt("aZ", 22) - top) * S;
        int maxCol = Math.max(0, mapW - cols), maxRow = Math.max(0, mapH - 1 - rows);
        int maxX = Math.max(0, mapW * TW - viewW), maxY = Math.max(0, (mapH - 1) * TH - viewH);

        int col = lastCol, row = lastRow;
        int x = col * TW + offX, y = row * TH + offY;
        if (dx != 0) {
            x = clamp(x + dx, 0, maxX);
            col = Math.min(x / TW, maxCol);
        }
        if (dy != 0) {
            y = clamp(y + dy, 0, maxY);
            row = Math.min(y / TH, maxRow);
        }
        // camera do game đặt (hoặc file lưu cũ) không được vượt quá số cột/hàng của bộ đệm
        col = clamp(col, 0, maxCol);
        row = clamp(row, 0, maxRow);
        int newX = clamp(x - col * TW, 0, Math.max(0, cols * TW - viewW));
        int newY = clamp(y - row * TH, 0, Math.max(0, rows * TH - viewH));
        boolean moved = newX != offX || newY != offY;
        offX = newX;
        offY = newY;
        if (col != lastCol || row != lastRow) {
            keepPlacement(col - lastCol, row - lastRow);
            GameState.setByte("I", col);
            GameState.setByte("K", row);
            GameState.setBoolean("A", true);        // yêu cầu game vẽ lại cả bản đồ
            lastCol = col;
            lastRow = row;
            dirty = true;
            moved = true;
        }
        return moved;
    }

    /** Đang đặt công trình: giữ bóng công trình ở nguyên chỗ trên bản đồ khi kéo. */
    private static void keepPlacement(int dc, int dr) {
        if (GameState.getByte("w", 0) != 3) return;
        int cols = GameState.getByte("O", 21), rows = GameState.getByte("P", 14);
        GameState.setByte("y", clamp(GameState.getByte("y", 0) - dc, 1, cols - 3));
        GameState.setByte("A", clamp(GameState.getByte("A", 0) - dr, 1, rows - 4));
    }

    /** Ghép bản đồ lên khung hình (thay lời gọi drawRegion trong paint). */
    public static boolean map(Graphics g, Image src, int sx, int sy, int w, int h,
                              int dx, int dy, int anchor) {
        synchronized (Camera.class) {
            sync();
            return blit(g.hostTarget(), src, sx, sy, w, h, dx, dy);
        }
    }

    /** Chép vùng bản đồ có cộng phần lẻ của camera. */
    static boolean blit(Image dst, Image src, int sx, int sy, int w, int h, int dx, int dy) {
        int sw = src.getWidth() * S, sh = src.getHeight() * S;
        int dw = dst.getWidth() * S, dh = dst.getHeight() * S;
        int fromX = sx * S + offX, fromY = sy * S + offY;
        int toX = dx * S, toY = dy * S;
        int skip = Math.max(0, -toY);
        int width = Math.min(Math.min(w * S, sw - fromX), dw - toX);
        int height = Math.min(Math.min(h * S, sh - fromY), dh - toY);
        if (width <= 0 || toX < 0) return false;
        for (int y = skip; y < height; y++) {
            System.arraycopy(src.hostPixels(), (fromY + y) * sw + fromX,
                    dst.hostPixels(), (toY + y) * dw + toX, width);
        }
        return true;
    }

    /** Thay cho lệnh ngủ giữa hai nhịp của game: trong lúc chờ, vẽ thêm khung hình khi cần. */
    public static void sleep(int ms) {
        long end = System.currentTimeMillis() + Math.max(0, ms);
        do {
            Touch.poll();
            boolean redraw = apply() || dirty;
            if (redraw && GameState.getByte("v", 0) == 1) {
                drawExtraFrame();
            }
            long left = end - System.currentTimeMillis();
            if (left <= 0) break;
            try {
                Thread.sleep(Math.min(redraw ? 2 : 8, left));
            } catch (InterruptedException e) {
                return;
            }
        } while (System.currentTimeMillis() < end);
    }

    private static void drawExtraFrame() {
        if (dirty) {
            dirty = false;
            GameState.call("m");                      // dựng lại bộ đệm bản đồ và nhân vật
        }
        GameState.call("l");                          // yêu cầu vẽ ra màn hình
        long limit = System.currentTimeMillis() + 60;
        while (GameState.getBoolean("z", false) && System.currentTimeMillis() < limit) {
            try { Thread.sleep(1); } catch (InterruptedException e) { return; }
        }
        framesDrawn++;
    }

    private static int clamp(int v, int lo, int hi) {
        return Math.max(lo, Math.min(hi, v));
    }
}
