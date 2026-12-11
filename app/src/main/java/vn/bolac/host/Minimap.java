package vn.bolac.host;

import javax.microedition.lcdui.Canvas;
import javax.microedition.lcdui.Image;

/**
 * Bản đồ nhỏ luôn hiện ở góc trên bên phải khi đang chơi: vẽ từ dữ liệu game (nền đất, vật thể, công trình,
 * quân hai phe, sương mù) bằng màu thật của từng loại ô, kèm khung vàng cho phần đang nhìn. Chạm vào bản đồ
 * nhỏ để chuyển khung nhìn tới chỗ đó. Chỉ đổi cách hiển thị, không đụng tới dữ liệu game.
 */
final class Minimap {
    /** Cỡ khung (điểm logic) và khoảng cách tới mép / thanh trên. */
    static final int FULL = 67, SMALL = 40, MARGIN = 3;       // SMALL = nhỏ hơn 40%
    /** 0: cỡ đầy đủ (mặc định), 1: nhỏ đi 40%, 2: ẩn. */
    private static volatile int level;

    static int size() { return level == 0 ? FULL : level == 1 ? SMALL : 0; }

    /** Bấm nút bản đồ: đầy đủ -> nhỏ -> ẩn -> đầy đủ. */
    static void cycle() {
        level = (level + 1) % 3;
        builtAt = 0;
    }

    static String levelName() { return level == 0 ? "Bản đồ nhỏ: to" : level == 1 ? "Bản đồ nhỏ: nhỏ" : "Bản đồ nhỏ: ẩn"; }

    private static final int S = Screen16x9.RENDER;
    private static final int FRAME = 0xFF2D1804, FRAME_LIGHT = 0xFFE3C27A, EMPTY = 0xFF0E1A10;
    private static final int OURS = 0xFF3FB6FF, ENEMY = 0xFFFF3030, OURS_UNIT = 0xFFFFF2A0, ENEMY_UNIT = 0xFFFF5A3C;

    private static int[] cache = new int[0];
    private static long builtAt;
    private static int builtSide, builtMapW, builtMapH;
    private static float scale;
    private static int offX, offY;

    private Minimap() {}

    private static volatile int panelTop = 22;
    static int panelTop() { return panelTop; }
    static void setPanelTop(int top) { panelTop = top; }

    static int x(int screenWidth) { return screenWidth - size() - MARGIN; }
    static int y(int top) { return top + MARGIN; }

    /** Điểm (px, py) logic trong khung bản đồ nhỏ thì đổi ra vị trí trên bản đồ game (điểm thật), ngoài vùng thì null. */
    static float[] toMap(int px, int py, int screenWidth, int top) {
        int mapW = GameState.getShort("c", 0), mapH = GameState.getShort("d", 0) - 1;
        if (mapW <= 0 || mapH <= 0 || scale <= 0) return null;
        float rx = (px - x(screenWidth)) * S - offX, ry = (py - y(top)) * S - offY;
        float cx = rx / scale, cy = ry / scale;
        if (cx < 0 || cy < 0 || cx >= mapW || cy >= mapH) {
            cx = Math.max(0, Math.min(mapW - 1, cx));
            cy = Math.max(0, Math.min(mapH - 1, cy));
        }
        return new float[] {cx * 22 * S, cy * 16 * S};
    }

    static void draw(Image screen, int top) {
        short[][] tiles = GameState.getWordTable("b"), cells = GameState.getWordTable("c");
        int mapW = GameState.getShort("c", 0), mapH = GameState.getShort("d", 0) - 1;
        if (tiles == null || cells == null || mapW <= 0 || mapH <= 0) return;
        if (size() == 0) return;
        int side = size() * S;
        int[] px = screen(screen);
        int stride = screen.getWidth() * S;
        int x0 = x(screen.getWidth()) * S, y0 = y(top) * S;
        long now = System.currentTimeMillis();
        if (cache.length != side * side || builtSide != side || builtMapW != mapW || builtMapH != mapH || now - builtAt > 200) {
            build(tiles, cells, mapW, mapH, side);
            builtAt = now;
        }
        for (int y = 0; y < side; y++) System.arraycopy(cache, y * side, px, (y0 + y) * stride + x0, side);
        viewport(px, stride, x0, y0, mapW, mapH);
        frame(px, stride, x0, y0, side);
    }

    private static int[] screen(Image image) { return image.hostPixels(); }

    private static void build(short[][] tiles, short[][] cells, int mapW, int mapH, int side) {
        if (cache.length != side * side) cache = new int[side * side];
        builtSide = side;
        builtMapW = mapW;
        builtMapH = mapH;
        scale = Math.min(side / (float) mapW, side / (float) mapH);
        offX = Math.round((side - mapW * scale) / 2);
        offY = Math.round((side - mapH * scale) / 2);
        Canvas game = Runtime2d.current() instanceof Canvas ? (Canvas) Runtime2d.current() : null;
        java.util.Arrays.fill(cache, EMPTY);
        int[] pal = MinimapPalette.COLORS;
        int x1 = Math.min(side, offX + Math.round(mapW * scale)), y1 = Math.min(side, offY + Math.round(mapH * scale));
        int inside = Math.max(1, Math.round(scale));
        for (int y = offY; y < y1; y++) {
            int cy = Math.min(mapH - 1, (int) ((y - offY) / scale));
            for (int x = offX; x < x1; x++) {
                int cx = Math.min(mapW - 1, (int) ((x - offX) / scale));
                int fog = game == null ? 0 : Fog.level(game, cx, cy);
                if (fog == 2) { cache[y * side + x] = EMPTY; continue; }
                int c = pal[tiles[cy][cx] & 255];
                int cell = cells[cy][cx];
                if (cell <= -61 - EntityLayout.shift() && cell != -126 - EntityLayout.shift() && cell != -127 - EntityLayout.shift()) {
                    c = shade(c, 0.66f);                                   // cây, đá: tối hơn nền
                } else if (cell < 0 && cell > -61 - EntityLayout.shift()) {
                    c = cell >= -EntityLayout.NB ? OURS : ENEMY;                        // công trình hai phe
                } else if (cell > 0 && cell <= 2 * EntityLayout.NP) {
                    if (cell <= EntityLayout.NP) c = OURS_UNIT;
                    else if (fog == 0) c = ENEMY_UNIT;                     // quân địch chỉ hiện khi đang thấy
                }
                if (fog == 1) c = shade(c, 0.62f);                         // đã khám phá nhưng đang khuất
                cache[y * side + x] = c;
            }
        }
        // quân hai phe vẽ dày thêm để bản đồ lớn vẫn thấy được
        if (inside < 2) {
            int[] copy = cache.clone();
            for (int y = 1; y < side - 1; y++) {
                for (int x = 1; x < side - 1; x++) {
                    int c = copy[y * side + x];
                    if (c == OURS_UNIT || c == ENEMY_UNIT || c == OURS || c == ENEMY) {
                        cache[y * side + x + 1] = c;
                        cache[(y + 1) * side + x] = c;
                        cache[(y + 1) * side + x + 1] = c;
                    }
                }
            }
        }
    }

    private static int shade(int c, float f) {
        int r = (int) ((c >> 16 & 255) * f), g = (int) ((c >> 8 & 255) * f), b = (int) ((c & 255) * f);
        return 0xFF000000 | r << 16 | g << 8 | b;
    }

    private static void viewport(int[] px, int stride, int x0, int y0, int mapW, int mapH) {
        float cw = 22 * S, ch = 16 * S;
        float vx = Camera.viewX() / cw, vy = Camera.viewY() / ch;
        float vw = Camera.viewWidthPx() / cw, vh = Camera.viewHeightPx() / ch;
        int side = builtSide;
        int left = clampTo(offX + Math.round(vx * scale), 0, side - 1), top = clampTo(offY + Math.round(vy * scale), 0, side - 1);
        int right = clampTo(offX + Math.round((vx + vw) * scale), left + 2, side - 1);
        int bottom = clampTo(offY + Math.round((vy + vh) * scale), top + 2, side - 1);
        rect(px, stride, x0 + left, y0 + top, x0 + right, y0 + bottom, 0xFF000000, 3);
        rect(px, stride, x0 + left + 1, y0 + top + 1, x0 + right - 1, y0 + bottom - 1, 0xFFFFE04A, 1);
    }

    private static int clampTo(int v, int lo, int hi) { return Math.max(lo, Math.min(hi, v)); }

    private static void rect(int[] px, int stride, int l, int t, int r, int b, int color, int w) {
        int h = px.length / stride;
        for (int k = 0; k < w; k++) {
            int a = t + k - (w > 1 ? 1 : 0), d = b - k + (w > 1 ? 1 : 0), lf = l + k - (w > 1 ? 1 : 0), rt = r - k + (w > 1 ? 1 : 0);
            for (int x = Math.max(0, lf); x <= Math.min(stride - 1, rt); x++) {
                if (a >= 0 && a < h) px[a * stride + x] = color;
                if (d >= 0 && d < h) px[d * stride + x] = color;
            }
            for (int y = Math.max(0, a); y <= Math.min(h - 1, d); y++) {
                if (lf >= 0 && lf < stride) px[y * stride + lf] = color;
                if (rt >= 0 && rt < stride) px[y * stride + rt] = color;
            }
        }
    }

    /** Khung giấy da: viền nâu đậm ngoài, viền vàng nhạt trong. */
    private static void frame(int[] px, int stride, int x0, int y0, int side) {
        for (int k = 0; k < 3; k++) rect(px, stride, x0 - 1 - k, y0 - 1 - k, x0 + side + k, y0 + side + k, k == 0 ? FRAME_LIGHT : FRAME, 1);
    }
}
