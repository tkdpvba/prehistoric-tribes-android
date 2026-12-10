package vn.bolac.host;

import javax.microedition.lcdui.Graphics;
import javax.microedition.lcdui.Image;

/**
 * Kéo bản đồ mượt. Game chỉ biết camera nhảy từng ô (22x16) và chỉ chạy khoảng 8 nhịp mỗi giây,
 * nên ở đây:
 *  - giữ thêm phần lẻ trong ô (tính bằng điểm ảnh thật) và cộng vào lúc ghép bản đồ;
 *  - lúc game đang chờ nhịp kế (sleep), nếu camera vừa đổi thì vẽ thêm khung hình, không chạy
 *    thêm bước nào của thế giới game;
 *  - phóng to (x1..x2) rồi thu về bằng hai ngón: chỉ phần bản đồ co giãn, giao diện giữ nguyên cỡ.
 *    Game dựng sẵn vùng đệm đủ rộng cho mức nhỏ nhất (xem tools/widescreen.py).
 */
public final class Camera {
    private static final int S = Screen16x9.RENDER;
    private static final int TW = 22 * S, TH = 16 * S;

    private static int offX, offY;                // phần lẻ, điểm ảnh thật
    private static int lastCol = -1, lastRow = -1;
    private static float pendingX, pendingY;      // lượng kéo chưa áp dụng (điểm ảnh thật)
    private static float speedX, speedY;          // đà trượt, điểm ảnh thật mỗi mili giây
    private static long flingTime;
    /** Khóa riêng cho đầu vào chạm (kéo, chụm, trượt đà): luồng giao diện không bị chặn khi game đang dựng hình giữ khóa Camera. */
    private static final Object inputLock = new Object();
    private static final Object wake = new Object();
    private static boolean woken;
    private static boolean dirty;
    private static volatile int framesDrawn;
    private static volatile long lastMoveAt;      // lần cuối khung nhìn đổi do kéo / zoom / trượt đà

    /** Thu nhỏ tới 2/3 (thấy gấp rưỡi bề ngang / bề dọc, xem Wide.java), phóng to tới 200%. */
    public static final float MIN_ZOOM = 2f / 3, MAX_ZOOM = 2f;
    private static volatile float zoom = 1;
    private static float rawZoom = 1;     // mức zoom chưa bị hít về 100%: chụm chậm từng chút vẫn thoát được 100%
    private static float wantFactor = 1, anchorX, anchorY;   // lần phóng chưa áp dụng
    private static int[] columnMap = new int[0];
    /** Khi đang thu nhỏ (zoom < 1) góc trên trái của khung nhìn là (wx, wy) trên bản đồ, điểm thật; không gắn với camera của game. */
    private static int wx, wy;

    /**
     * Chỗ trên màn hình mà hàng đầu của bản đồ được neo vào lúc thanh trên ở cỡ thường (ba 22 - ax 6).
     * Chọn một người thì thanh trên đổi thành bảng thông tin cao hơn và game vẽ bản đồ từ chỗ thấp hơn,
     * làm cả bản đồ tụt xuống. Ta giữ nguyên chỗ neo này: bảng chỉ che lên bản đồ, bản đồ đứng yên.
     */
    public static final int MAP_TOP = 16;

    private Camera() {}

    public static int offsetX() { return offX / S; }
    public static int offsetY() { return offY / S; }
    public static float zoom() { return zoom; }

    /** Góc trên trái của khung nhìn trên toàn bản đồ, tính bằng điểm thật (bội của Screen16x9.RENDER). */
    static float viewX() { return zoom < 1 ? wx : lastCol * TW + offX; }
    static float viewY() { return zoom < 1 ? wy : lastRow * TH + offY; }
    static int viewWidthPx() { return viewWidth(); }
    static int viewHeightPx() { return viewHeight(); }
    /** Góc trên trái của khung nhìn theo điểm logic (cho Hud, Touch). */
    public static float originX() { return viewX() / S; }
    public static float originY() { return viewY() / S; }

    /**
     * Touch dời vùng 21 x 14 của game tới chỗ chạm (khi đang thu nhỏ, ô chạm có thể nằm ngoài vùng
     * đó). Khung nhìn của người chơi không đổi: Camera không coi đây là game tự dời camera.
     */
    static synchronized void moveGame(int col, int row) {
        GameState.setByte("I", col);
        GameState.setByte("K", row);
        GameState.setBoolean("A", true);
        lastCol = col;
        lastRow = row;
        if (zoom >= 1) dirty = true;
    }

    /** Chuyển khung nhìn để điểm (mapX, mapY) (điểm thật trên bản đồ) nằm giữa màn hình. */
    static void jumpTo(float mapX, float mapY) {
        synchronized (inputLock) {
            pendingX += mapX - viewWidth() / 2f - viewX();
            pendingY += mapY - viewHeight() / 2f - viewY();
            speedX = speedY = 0;
            lastMoveAt = System.currentTimeMillis();
        }
        wake();
    }

    /** Chụm / xòe hai ngón: nhân mức phóng với "factor", giữ nguyên điểm bản đồ ở (x, y). */
    static void pinch(float factor, float x, float y) {
        synchronized (inputLock) {
            wantFactor *= factor;
            if (factor < 1) Wide.prewarm();           // sắp thu nhỏ: dựng sẵn ảnh ghép từng lượt, tới lúc qua 100% không bị khựng
            anchorX = x;
            anchorY = y;
            lastMoveAt = System.currentTimeMillis();
        }
        wake();
    }
    public static int extraFrames() { return framesDrawn; }

    /** Người chơi vừa kéo / zoom / trượt đà bản đồ (trong 350 ms qua). */
    static boolean moving() { return System.currentTimeMillis() - lastMoveAt < 350; }

    /** Kéo bản đồ: dx, dy là quãng ngón tay đi (điểm logic); bản đồ đi theo ngón. */
    static void drag(float dx, float dy) {
        synchronized (inputLock) {
            pendingX -= dx * S / zoom;
            pendingY -= dy * S / zoom;
            lastMoveAt = System.currentTimeMillis();
        }
        wake();
    }

    /** Thả tay khi đang kéo: trượt thêm theo đà (vận tốc tính bằng điểm logic mỗi mili giây). */
    static void fling(float vx, float vy) {
        synchronized (inputLock) {
            speedX = -vx * S / zoom;
            speedY = -vy * S / zoom;
            flingTime = System.currentTimeMillis();
        }
        wake();
    }

    static void stop() {
        synchronized (inputLock) {
            speedX = speedY = 0;
        }
    }

    /** Camera bị game dời (tới cảnh báo, bản đồ nhỏ, tải game) thì bỏ phần lẻ. */
    /**
     * Chạm vào một người dân thì game tự cuộn camera vài ô (để người đó nằm giữa), trong khi người đó đã
     * ở ngay trên màn hình: bản đồ nhảy một cái. Nếu ô con trỏ vẫn nằm trọn trong khung nhìn thì giữ khung
     * nhìn như cũ: trả camera game về chỗ cũ và đổi con trỏ sang tọa độ tương ứng. Chỉ làm ở luồng game.
     * Trả về true nếu camera game đang bị dời kiểu đó (đã giữ khung nhìn, hoặc chờ luồng game xử lý).
     */
    private static boolean keepView(int col, int row, boolean gameThread) {
        if (lastCol < 0 || GameState.getByte("v", 0) != 1 || !Touch.touchedWithin(1500)) return false;
        int dc = col - lastCol, dr = row - lastRow;
        if (Math.abs(dc) > 4 || Math.abs(dr) > 4) return false;
        int cols = GameState.getByte("O", 21), rows = GameState.getByte("P", 14);
        int gx = col + GameState.getByte("y", 0), gy = row + GameState.getByte("A", 0);
        if (zoom < 1) {
            // thu nhỏ: khung nhìn không phụ thuộc camera của game, chỉ cần không kéo khung nhìn theo nó
            if (gx * TW < wx || (gx + 1) * TW > wx + viewWidth() || gy * TH < wy || (gy + 1) * TH > wy + viewHeight()) return false;
            lastCol = col;
            lastRow = row;
            dirty = true;
            return true;
        }
        int x0 = lastCol * TW + offX, y0 = lastRow * TH + offY;
        if (gx * TW < x0 || (gx + 1) * TW > x0 + viewWidth() || gy * TH < y0 || (gy + 1) * TH > y0 + viewHeight()) return false;
        int relX = gx - lastCol, relY = gy - lastRow;
        if (relX < 0 || relX >= cols || relY < 0 || relY >= rows) return false;
        if (gameThread) {
            GameState.setByte("I", lastCol);
            GameState.setByte("K", lastRow);
            GameState.setByte("y", relX);
            GameState.setByte("A", relY);
            GameState.setBoolean("A", true);               // vẽ lại cả bản đồ ở camera cũ
            dirty = true;
        }
        return true;
    }

    /**
     * Số hàng ô bản đồ game vẽ vào bộ đệm tính theo chỗ neo cố định MAP_TOP. Chọn một người thì game coi
     * bản đồ bắt đầu thấp hơn (bảng thông tin) nên giảm số hàng xuống 12: phần lẻ cuộn bị cắt về 0 và đáy
     * bản đồ thiếu 10 điểm. Ta giữ số hàng như lúc thường (bảng chỉ che lên bản đồ). Chỉ gọi ở luồng game.
     */
    static void keepRows() {
        if (GameState.getByte("v", 0) != 1) return;
        int rows = (255 - MAP_TOP - GameState.getInt("aZ", 22)) / 16 + 1;
        if (GameState.getByte("P", rows) < rows) GameState.setByte("P", rows);
    }

    private static void sync(boolean gameThread) {
        if (gameThread) keepRows();
        int col = GameState.getByte("I", 0), row = GameState.getByte("K", 0);
        if ((col != lastCol || row != lastRow) && keepView(col, row, gameThread)) return;
        if (col != lastCol || row != lastRow) {
            // game đặt camera giữa vùng đệm: lấy phần giữa tương ứng với khung đang nhìn
            int cols = GameState.getByte("O", 21), rows = GameState.getByte("P", 14);
            int mapW = GameState.getShort("c", 0), mapH = GameState.getShort("d", 0);
            if (zoom < 1) {
                // đang thu nhỏ: đưa tâm khung nhìn về tâm vùng game vừa chọn
                wx = clamp(col * TW + (cols * TW - viewWidth()) / 2, 0, Math.max(0, mapW * TW - viewWidth()));
                wy = clamp(row * TH + (rows * TH - viewHeight()) / 2, 0,
                        Math.max(0, (mapH - 1) * TH - viewHeight()));
                offX = offY = 0;
            } else {
                offX = zoom == 1 || col <= 0 ? 0
                        : col >= mapW - cols ? Math.max(0, cols * TW - viewWidth())
                        : Math.max(0, (cols * TW - viewWidth()) / 2);
                offY = zoom == 1 || row <= 0 ? 0
                        : row >= mapH - 1 - rows ? Math.max(0, rows * TH - viewHeight())
                        : Math.max(0, (rows * TH - viewHeight()) / 2);
            }
            lastCol = col;
            lastRow = row;
        }
    }

    /** Bề rộng, cao của phần bản đồ đang nhìn thấy, tính bằng điểm ảnh thật của vùng đệm. */
    private static int viewWidth() {
        return viewWidthAt(zoom);
    }

    static int viewWidthAt(float z) {
        return Math.round(Runtime2d.width() * S / z);
    }

    static int viewHeightAt(float z) {
        return Math.round((Runtime2d.height() - GameState.getInt("aZ", 22) - MAP_TOP) * S / z);
    }

    private static int viewHeight() {
        return viewHeightAt(zoom);
    }

    /**
     * Áp lượng kéo đang chờ vào camera. Chỉ gọi trên luồng game.
     * Trả về true nếu hình cần vẽ lại.
     */
    static synchronized boolean apply() {
        synchronized (inputLock) {
            return apply0();
        }
    }

    private static boolean apply0() {
        if (GameState.getByte("v", 0) != 1) {
            pendingX = pendingY = speedX = speedY = 0;
            return false;
        }
        long now = System.currentTimeMillis();
        if (speedX != 0 || speedY != 0) {
            long dt = Math.min(24, now - flingTime);   // khung bị khựng không làm bản đồ nhảy một bước dài
            flingTime = now;
            pendingX += speedX * dt;
            pendingY += speedY * dt;
            float slow = (float) Math.exp(-dt / 220.0);
            speedX *= slow;
            speedY *= slow;
            if (Math.abs(speedX) < 0.03f && Math.abs(speedY) < 0.03f) speedX = speedY = 0;
        }
        sync(true);
        boolean zoomed = false;
        float prevZoom = zoom;
        if (wantFactor != 1) {
            rawZoom = Math.max(MIN_ZOOM, Math.min(MAX_ZOOM, rawZoom * wantFactor));
            float next = Math.abs(rawZoom - 1) < 0.03f ? 1 : rawZoom;
            wantFactor = 1;
            if (next != zoom) {
                int screenTop = MAP_TOP;
                pendingX += anchorX * S * (1 / zoom - 1 / next);
                pendingY += Math.max(0, anchorY - screenTop) * S * (1 / zoom - 1 / next);
                zoom = next;
                zoomed = true;
            }
        }
        int dx = (int) pendingX, dy = (int) pendingY;
        pendingX -= dx;
        pendingY -= dy;

        int mapW = GameState.getShort("c", 0), mapH = GameState.getShort("d", 0);
        int cols = GameState.getByte("O", 21), rows = GameState.getByte("P", 14);
        if (mapW <= 0 || mapH <= 0) return false;
        int viewW = viewWidth(), viewH = viewHeight();
        int maxCol = Math.max(0, mapW - cols), maxRow = Math.max(0, mapH - 1 - rows);
        int maxX = Math.max(0, mapW * TW - viewW), maxY = Math.max(0, (mapH - 1) * TH - viewH);

        int col = lastCol, row = lastRow;
        // vị trí khung nhìn trước khi kéo / phóng (lúc trước đó đang thu nhỏ thì lấy theo wx, wy)
        int x = prevZoom < 1 ? wx : col * TW + offX, y = prevZoom < 1 ? wy : row * TH + offY;
        if (zoom < 1) {
            // thu nhỏ: khung nhìn tự do trên bản đồ, camera của game đứng yên (Wide dựng nhiều lượt)
            int nx = clamp(x + dx, 0, maxX), ny = clamp(y + dy, 0, maxY);
            boolean moved = zoomed || nx != wx || ny != wy;
            wx = nx;
            wy = ny;
            if (moved) lastMoveAt = System.currentTimeMillis();
            return moved;
        }
        boolean fromWide = prevZoom < 1;
        if (dx != 0 || zoomed) {
            x = clamp(x + dx, 0, maxX);
            col = Math.min(x / TW, maxCol);
        } else if (fromWide) {
            col = Math.min(x / TW, maxCol);
        }
        if (dy != 0 || zoomed) {
            y = clamp(y + dy, 0, maxY);
            row = Math.min(y / TH, maxRow);
        } else if (fromWide) {
            row = Math.min(y / TH, maxRow);
        }
        // camera do game đặt (hoặc file lưu cũ) không được vượt quá số cột/hàng của bộ đệm
        col = clamp(col, 0, maxCol);
        row = clamp(row, 0, maxRow);
        int newX = clamp(x - col * TW, 0, Math.max(0, cols * TW - viewW));
        int newY = clamp(y - row * TH, 0, Math.max(0, rows * TH - viewH));
        boolean moved = zoomed || fromWide || newX != offX || newY != offY;
        offX = newX;
        offY = newY;
        if (col != lastCol || row != lastRow || fromWide) {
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
            sync(false);
            // bảng thông tin che xuống thấp hơn chỗ neo: lấy phần bản đồ tương ứng để nội dung không dịch chỗ
            int shift = GameState.getByte("v", 0) == 1 && dy > MAP_TOP ? dy - MAP_TOP : 0;
            boolean done = blit(g.hostTarget(), src, sx, sy + shift, w, h, dx, dy);
            // mép giấy rách của hai thanh: vẽ theo màn hình, không theo bản đồ (hết sọc ngang)
            if (GameState.getByte("v", 0) == 1) {
                Sprites.drawEdges(g, g.hostTarget().getWidth(), GameState.getInt("ba", 22),
                        Runtime2d.height() - GameState.getInt("aZ", 22));
            }
            return done;
        }
    }

    /**
     * Chép vùng bản đồ có cộng phần lẻ của camera và mức phóng. (sx, sy) là phần màn hình bỏ qua,
     * (dx, dy) là chỗ đặt, w x h là cỡ vùng trên màn hình.
     */
    static boolean blit(Image dst, Image src, int sx, int sy, int w, int h, int dx, int dy) {
        int sw = src.getWidth() * S, sh = src.getHeight() * S;
        int dw = dst.getWidth() * S, dh = dst.getHeight() * S;
        int toX = dx * S, toY = dy * S;
        float z = zoom;
        int skip = Math.max(0, -toY);
        int width = Math.min(w * S, dw - toX);
        int height = Math.min(h * S, dh - toY);
        if (width <= 0 || height <= 0 || toX < 0) return false;
        int[] in = src.hostPixels(), out = dst.hostPixels();
        if (z < 1) return Wide.blit(out, dw, dh, sx, sy, width, height, toX, toY, skip, z);
        if (z == 1) {
            int fromX = sx * S + offX, fromY = sy * S + offY;
            width = Math.min(width, sw - fromX);
            height = Math.min(height, sh - fromY);
            if (width <= 0) return false;
            for (int y = skip; y < height; y++) {
                System.arraycopy(in, (fromY + y) * sw + fromX, out, (toY + y) * dw + toX, width);
            }
            return true;
        }
        if (columnMap.length < width) columnMap = new int[width];
        for (int x = 0; x < width; x++) {
            columnMap[x] = Math.min(sw - 1, offX + (int) ((sx * S + x + 0.5f) / z));
        }
        for (int y = skip; y < height; y++) {
            int from = Math.min(sh - 1, offY + (int) ((sy * S + y + 0.5f) / z)) * sw;
            int to = (toY + y) * dw + toX;
            for (int x = 0; x < width; x++) out[to + x] = in[from + columnMap[x]];
        }
        return true;
    }

    /** Thay cho lệnh ngủ giữa hai nhịp của game: trong lúc chờ, vẽ thêm khung hình khi cần. */
    /** Có thay đổi cần thấy ngay (chạm vừa đổi trạng thái game): vẽ thêm một khung lúc nghỉ. */
    static void redraw() {
        dirty = true;
        wake();
    }

    /** Có việc mới cho luồng game (chạm, kéo, zoom): đánh thức vòng chờ giữa hai nhịp, khỏi đợi hết bước ngủ. */
    static void wake() {
        synchronized (wake) {
            woken = true;
            wake.notifyAll();
        }
    }

    public static volatile long statOutsideNs, statSleepNs, statExtraNs;
    private static long leftSleepAt;

    public static void sleep(int ms) {
        long enter = System.nanoTime();
        if (leftSleepAt != 0) statOutsideNs += enter - leftSleepAt;
        try { sleep0(ms); } finally { leftSleepAt = System.nanoTime(); statSleepNs += leftSleepAt - enter; }
    }

    private static void sleep0(int ms) {
        long end = System.currentTimeMillis() + Math.max(0, ms);
        do {
            Touch.poll();
            Touch.runSteps();                         // chạm được xử lý ngay, không chờ nhịp sau
            Touch.applyDrag();
            boolean redraw = apply() || dirty;
            if (Runtime2d.current() instanceof javax.microedition.lcdui.Canvas) {
                Wide.maintain((javax.microedition.lcdui.Canvas) Runtime2d.current());
            }
            if (redraw && GameState.getByte("v", 0) == 1) {
                drawExtraFrame();
            }
            long left = end - System.currentTimeMillis();
            if (left <= 0) break;
            try {
                synchronized (wake) {
                    // có khung hình cần vẽ thì nghỉ ngắn; rảnh thì chờ tối đa 8 ms nhưng dậy ngay khi có chạm / kéo
                    if (!woken) wake.wait(Math.min(redraw ? 2 : 8, left));
                    woken = false;
                }
            } catch (InterruptedException e) {
                return;
            }
        } while (System.currentTimeMillis() < end);
    }

    private static void drawExtraFrame() {
        long t0 = System.nanoTime();
        try { drawExtraFrame0(); } finally { statExtraNs += System.nanoTime() - t0; }
    }

    private static void drawExtraFrame0() {
        if (dirty) {
            dirty = false;
            Wide.m((javax.microedition.lcdui.Canvas) Runtime2d.current());   // dựng lại bộ đệm bản đồ và nhân vật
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
