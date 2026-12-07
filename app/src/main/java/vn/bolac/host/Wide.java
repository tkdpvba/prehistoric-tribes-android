package vn.bolac.host;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Arrays;
import javax.microedition.lcdui.Canvas;
import javax.microedition.lcdui.Graphics;
import javax.microedition.lcdui.Image;

/**
 * Thu nhỏ bản đồ (zoom xa, dưới 100%).
 *
 * Game gốc chỉ vẽ một vùng 21 x 14 ô vào bộ đệm, nên thu nhỏ bằng cách co hình thì không có thêm gì để
 * thấy. Ở đây, khi mức phóng dưới 1, sau mỗi lần game dựng bản đồ ta cho game dựng thêm vài lượt
 * nữa (cùng các hàm n() = nền, u() = người, vật thể, sương mù), mỗi lượt ở một vị trí camera khác và
 * vào ảnh nháp riêng (đổi lớp vẽ của game sang ảnh nháp), rồi ghép các lượt thành một ảnh rộng.
 * Bộ đệm thật của game và mọi biến trạng thái được giữ nguyên nên khi phóng lại về 100% game không
 * thấy gì khác.
 *
 * Mỗi lượt chỉ giữ phần giữa (bỏ 3 cột sát hai mép) vì hình nhân vật / công trình vẽ theo ô gốc và
 * có thể tràn sang ô bên cạnh; hai lượt kề nhau chồng lên nhau 6 cột để phần tràn không bị cụt.
 */
public final class Wide {
    private static final int S = Screen16x9.RENDER;
    static final int TW = 22 * S, TH = 16 * S;
    private static final int MARGIN = 3;

    private static Field layersField, imagesField;
    private static Image[] scratch = new Image[2];
    private static int[] pixels = new int[0];
    private static int pixW, pixH, cellC0, cellR0;
    private static volatile boolean valid;
    /** Số lượt vừa dựng (cho kiểm thử). */
    public static volatile int lastPasses;
    public static volatile long statRenderNs, statBlitNs;
    public static volatile int statRenders, statBlits, statUncovered;

    private Wide() {}

    /** Ảnh ghép có hợp lệ cho khung hình hiện tại không. */
    static boolean valid() { return valid; }

    /** Thay f.m() trong vòng lặp game: dựng bản đồ như cũ, rồi dựng thêm các lượt khi đang thu nhỏ. */
    public static void m(Canvas game) {
        boolean wide = Camera.zoom() < 1 && GameState.getByte("v", 0) == 1;
        // đang kéo / zoom: ảnh ghép dựng sẵn (dư vài ô mỗi phía) còn phủ khung nhìn thì chỉ cần vẽ lại khung hình.
        // Bộ đệm thật của game không được hiển thị ở mức này nên cũng không cần dựng.
        boolean moving = wide && Camera.moving();
        if (moving && valid && covers() && System.currentTimeMillis() - renderedAt < REUSE_MS) {
            skipped++;
            return;
        }
        GameState.call("m");
        if (wide) {
            try {
                long t0 = System.nanoTime();
                render(game, moving);
                statRenderNs += System.nanoTime() - t0;
                statRenders++;
            } catch (Throwable t) {
                valid = false;
                t.printStackTrace();
            }
        } else {
            valid = false;
        }
    }

    public static volatile int skipped;

    private static Field staticField(Class<?> owner, Class<?> type) {
        for (Field f : owner.getDeclaredFields()) {
            if (f.getName().equals("a") && f.getType() == type && Modifier.isStatic(f.getModifiers())) {
                f.setAccessible(true);
                return f;
            }
        }
        throw new IllegalStateException("khong thay truong tinh " + type);
    }

    /** Ảnh ghép còn dùng lại được khi người chơi đang kéo (mili giây), kẻo nhân vật đứng hình lâu. */
    private static final int REUSE_MS = 450;
    /** Số ô dựng dư mỗi phía khi đang kéo, để kéo tiếp vài khung hình không phải dựng lại. */
    private static final int OVERSCAN_COLS = 4, OVERSCAN_ROWS = 3;
    private static volatile long renderedAt;
    private static volatile int cellNc, cellNr;

    /** Khung nhìn hiện tại nằm trọn trong ảnh ghép đã dựng (hoặc ảnh ghép đã chạm biên bản đồ ở phía đó). */
    static boolean covers() {
        if (!valid) return false;
        int mapW = GameState.getShort("c", 0), mapH = GameState.getShort("d", 0);
        float x0 = Camera.viewX(), y0 = Camera.viewY();
        float x1 = x0 + Camera.viewWidthPx(), y1 = y0 + Camera.viewHeightPx();
        boolean okX = (x0 >= cellC0 * TW || cellC0 == 0) && (x1 <= (cellC0 + cellNc) * TW || cellC0 + cellNc >= mapW);
        boolean okY = (y0 >= cellR0 * TH || cellR0 == 0) && (y1 <= (cellR0 + cellNr) * TH || cellR0 + cellNr >= mapH - 1);
        return okX && okY;
    }

    private static void render(Canvas game, boolean overscan) throws ReflectiveOperationException {
        if (layersField == null) {
            layersField = staticField(game.getClass(), Graphics[].class);
            imagesField = staticField(game.getClass(), Image[].class);
        }
        Graphics[] layers = (Graphics[]) layersField.get(null);
        Image[] images = (Image[]) imagesField.get(null);
        short[] index = GameState.getWords("c");
        if (layers == null || images == null || index == null) return;
        int n0 = index[0], n1 = index[1];
        Image real = images[n1];
        int bufW = real.getWidth(), bufH = real.getHeight();

        int cols = GameState.getByte("O", 21), rows = GameState.getByte("P", 14);
        int mapW = GameState.getShort("c", 0), mapH = GameState.getShort("d", 0);
        if (mapW <= 0 || mapH <= 0 || cols <= 2 * MARGIN) return;
        float viewX = Camera.viewX(), viewY = Camera.viewY();
        int viewW = Camera.viewWidthPx(), viewH = Camera.viewHeightPx();

        // ảnh ghép phủ các ô bản đồ từ (c0, r0), dư một ô mỗi phía cho phần lẻ
        int extraC = 0, extraR = 0;
        if (overscan) {
            // dư thêm cho cả lúc đang xòe / chụm: phủ luôn khung nhìn ở mức thu nhỏ hơn một chút
            float more = Camera.zoom() / Math.max(Camera.MIN_ZOOM, Camera.zoom() * 0.8f) - 1;
            extraC = OVERSCAN_COLS + (int) Math.ceil(viewW * more / TW);
            extraR = OVERSCAN_ROWS + (int) Math.ceil(viewH * more / TH);
        }
        int c0 = Math.max(0, (int) Math.floor(viewX / TW) - extraC);
        int r0 = Math.max(0, (int) Math.floor(viewY / TH) - extraR);
        int c1 = Math.min(mapW, (int) Math.ceil((viewX + viewW) / TW) + 1 + extraC);
        int r1 = Math.min(mapH - 1, (int) Math.ceil((viewY + viewH) / TH) + 1 + extraR);
        int nc = Math.max(1, c1 - c0), nr = Math.max(1, r1 - r0);
        int need = nc * TW * nr * TH;
        if (pixels.length < need) pixels = new int[need];
        pixW = nc * TW;
        pixH = nr * TH;
        Arrays.fill(pixels, 0, need, 0xFF000000);

        for (int i = 0; i < 2; i++) {
            if (scratch[i] == null || scratch[i].getWidth() != bufW || scratch[i].getHeight() != bufH) {
                scratch[i] = Image.createImage(bufW, bufH);
            }
        }
        Graphics saved0 = layers[n0], saved1 = layers[n1];
        int stepC = cols - 2 * MARGIN, stepR = rows;
        int maxCol = Math.max(0, mapW - cols), maxRow = Math.max(0, mapH - 1 - rows);
        int passes = 0;
        long started = System.nanoTime();
        // giữ khóa Camera: Touch (luồng khác) dời camera game bằng Camera.moveGame, không được xen vào giữa
        synchronized (Camera.class) {
        Snapshot snapshot = new Snapshot(game);
        // ô con trỏ trên toàn bản đồ: khung chọn, mũi tên đích, bóng công trình đều vẽ theo con trỏ
        int cursorX = GameState.getByte("I", 0) + GameState.getByte("y", 0);
        int cursorY = GameState.getByte("K", 0) + GameState.getByte("A", 0);
        int savedY = GameState.getByte("y", 0), savedA = GameState.getByte("A", 0);
        try {
            layers[n0] = scratch[0].getGraphics();
            layers[n1] = scratch[1].getGraphics();
            for (int gr = r0; gr < r1; gr += stepR) {
                int k = clamp(gr, 0, maxRow);
                for (int gc = c0; gc < c1; gc += stepC) {
                    int i = clamp(gc - MARGIN, 0, maxCol);
                    GameState.setByte("I", i);
                    GameState.setByte("K", k);
                    GameState.setByte("N", n1);
                    GameState.setBoolean("A", true);
                    GameState.setInt("ad", 0);
                    GameState.setInt("ae", 0);
                    // con trỏ tính theo vùng của lượt này (có thể ngoài 0..20 / 0..13: vẽ bị cắt ở mép ảnh nháp)
                    int cy = cursorX - i, ca = cursorY - k;
                    GameState.setByte("y", clamp(cy, -100, 100));
                    GameState.setByte("A", clamp(ca, -100, 100));
                    GameState.call("n");
                    GameState.call("w");                  // khung quét chọn, khung công trình dưới con trỏ
                    GameState.call("u");
                    callCursor(game, clamp(cy, -100, 100) * 22, clamp(ca, -100, 100) * 16);   // mũi tên đích, bóng công trình
                    passes++;
                    int fromC = Math.max(gc, i), toC = Math.min(Math.min(gc + stepC, i + cols), c1);
                    int fromR = Math.max(gr, k), toR = Math.min(Math.min(gr + stepR, k + rows), r1);
                    copy(scratch[1], i, k, fromC, toC, fromR, toR, c0, r0, bufW * S);
                    snapshot.restore();      // c() tắt cờ hiệu ứng đích khi hết hình: lượt sau phải thấy lại
                }
            }
        } finally {
            layers[n0] = saved0;
            layers[n1] = saved1;
            GameState.setByte("y", savedY);
            GameState.setByte("A", savedA);
            snapshot.restore();
        }
        }
        cellC0 = c0;
        cellR0 = r0;
        cellNc = nc;
        cellNr = nr;
        renderedAt = System.currentTimeMillis();
        if (GameState.getBoolean("u", false)) drawSelectionFrame(cursorXAtEnd(), cursorYAtEnd(), c0, r0);
        lastPasses = passes;
        valid = true;
    }

    private static int cursorXAtEnd() { return GameState.getByte("I", 0) + GameState.getByte("y", 0); }
    private static int cursorYAtEnd() { return GameState.getByte("K", 0) + GameState.getByte("A", 0); }

    /**
     * Khung quét chọn: game vẽ nó dày 1 điểm, thu nhỏ xuống thì mờ mất. Vẽ lại đè lên ảnh ghép với bề dày
     * đủ để sau khi thu nhỏ vẫn còn khoảng 3 điểm màn hình.
     */
    private static void drawSelectionFrame(int cx, int cy, int c0, int r0) {
        int g = GameState.getInt("G", -1), h = GameState.getInt("H", -1);
        if (g < 0 || h < 0) return;
        int left = Math.min(g, cx) * TW - c0 * TW, right = (Math.max(g, cx) + 1) * TW - c0 * TW;
        int top = Math.min(h, cy) * TH - r0 * TH, bottom = (Math.max(h, cy) + 1) * TH - r0 * TH;
        int t = Math.max(S, Math.round(3 / Math.max(0.1f, Camera.zoom())));
        int color = 0xFF10DD64;
        fillRect(left - t / 2, top - t / 2, right + t / 2, top + t - t / 2, color);
        fillRect(left - t / 2, bottom - t / 2, right + t / 2, bottom + t - t / 2, color);
        fillRect(left - t / 2, top - t / 2, left + t - t / 2, bottom + t / 2, color);
        fillRect(right - t / 2, top - t / 2, right + t - t / 2, bottom + t / 2, color);
    }

    private static void fillRect(int x0, int y0, int x1, int y1, int color) {
        x0 = clamp(x0, 0, pixW);
        x1 = clamp(x1, 0, pixW);
        y0 = clamp(y0, 0, pixH);
        y1 = clamp(y1, 0, pixH);
        for (int y = y0; y < y1; y++) Arrays.fill(pixels, y * pixW + x0, y * pixW + x1, color);
    }

    private static java.lang.reflect.Method cursorMethod;

    /** Gọi f.c(II)V: vẽ mũi tên đích của lệnh vừa ra, con trỏ / bóng công trình ở (x, y) của bộ đệm. */
    private static void callCursor(Canvas game, int x, int y) {
        try {
            if (cursorMethod == null) {
                cursorMethod = game.getClass().getDeclaredMethod("c", int.class, int.class);
                cursorMethod.setAccessible(true);
            }
            cursorMethod.invoke(game, x, y);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Chép các ô toàn cục [fromC, toC) x [fromR, toR) của một lượt vào ảnh ghép. */
    private static void copy(Image pass, int winC, int winR, int fromC, int toC, int fromR, int toR,
                             int c0, int r0, int passStride) {
        if (toC <= fromC || toR <= fromR) return;
        int[] src = pass.hostPixels();
        int run = (toC - fromC) * TW;
        for (int gr = fromR; gr < toR; gr++) {
            for (int line = 0; line < TH; line++) {
                int from = ((gr - winR) * TH + line) * passStride + (fromC - winC) * TW;
                int to = ((gr - r0) * TH + line) * pixW + (fromC - c0) * TW;
                System.arraycopy(src, from, pixels, to, run);
            }
        }
    }

    private static int clamp(int v, int lo, int hi) {
        return Math.max(lo, Math.min(hi, v));
    }

    /**
     * Chép phần ảnh ghép lên màn hình có thu nhỏ (lấy trung bình điểm lân cận để không răng cưa).
     * (sx, sy) là phần màn hình bỏ qua, (toX, toY) là chỗ đặt, tính bằng điểm thật.
     * Trả về false nếu chưa có ảnh ghép.
     */
    static boolean blit(int[] out, int dw, int dh, int sx, int sy, int width, int height,
                        int toX, int toY, int skip, float zoom) {
        if (!valid) return false;
        long t0 = System.nanoTime();
        if (!covers()) statUncovered++;               // khung hình dùng ảnh ghép chưa phủ hết khung nhìn (chỉ để kiểm thử)
        try { return blit0(out, dw, dh, sx, sy, width, height, toX, toY, skip, zoom); } finally { statBlitNs += System.nanoTime() - t0; statBlits++; }
    }

    /** Trung bình hai điểm ARGB (mỗi kênh), không cần tách kênh. */
    private static int avg(int a, int b) {
        return (a & b) + (((a ^ b) & 0xFEFEFEFE) >>> 1);
    }

    private static int[] colFrom = new int[0], colSpan = new int[0];
    private static final int[] RECIP = new int[65];
    static {
        for (int n = 1; n < RECIP.length; n++) RECIP[n] = 65536 / n + 1;
    }

    static boolean blit0(int[] out, int dw, int dh, int sx, int sy, int width, int height,
                        int toX, int toY, int skip, float zoom) {
        float viewX = Camera.viewX(), viewY = Camera.viewY();
        float originX = viewX - cellC0 * TW, originY = viewY - cellR0 * TH;
        float inv = 1 / zoom;
        int[] in = pixels;
        if (colFrom.length < width) {
            colFrom = new int[width];
            colSpan = new int[width];
        }
        // khoảng điểm nguồn của từng cột: tính một lần cho cả khung
        for (int x = 0; x < width; x++) {
            float fx = originX + (sx * S + x) * inv;
            int x0 = (int) fx, x1 = (int) (fx + inv - 0.001f);
            if (x0 < 0) x0 = 0;
            if (x1 >= pixW) x1 = pixW - 1;
            if (x0 >= pixW) x0 = pixW - 1;
            if (x1 < x0) x1 = x0;
            colFrom[x] = x0;
            colSpan[x] = x1 - x0 + 1;
        }
        for (int y = skip; y < height; y++) {
            float fy = originY + (sy * S + y) * inv;
            int y0 = (int) fy, y1 = (int) (fy + inv - 0.001f);
            if (y0 < 0) y0 = 0;
            if (y1 >= pixH) y1 = pixH - 1;
            if (y0 >= pixH) y0 = pixH - 1;
            if (y1 < y0) y1 = y0;
            int rows = y1 - y0 + 1;
            int to = (toY + y) * dw + toX;
            int base = y0 * pixW;
            if (rows == 1) {
                for (int x = 0; x < width; x++) {
                    int x0 = colFrom[x], n = colSpan[x];
                    if (n == 1) {
                        out[to + x] = in[base + x0] | 0xFF000000;
                    } else {
                        int r = 0, g = 0, b = 0;
                        for (int xx = x0; xx < x0 + n; xx++) {
                            int c = in[base + xx];
                            r += (c >> 16) & 255;
                            g += (c >> 8) & 255;
                            b += c & 255;
                        }
                        int k = RECIP[n];
                        out[to + x] = 0xFF000000 | (((r * k) >> 16) << 16) | (((g * k) >> 16) << 8) | ((b * k) >> 16);
                    }
                }
                continue;
            }
            if (rows == 2) {                               // thu nhỏ 50 .. 100%: trung bình hai hàng, mỗi bên bằng phép bit
                int base2 = base + pixW;
                for (int x = 0; x < width; x++) {
                    int x0 = colFrom[x], n = colSpan[x];
                    if (n == 2) {
                        int top = avg(in[base + x0], in[base + x0 + 1]), bottom = avg(in[base2 + x0], in[base2 + x0 + 1]);
                        out[to + x] = avg(top, bottom) | 0xFF000000;
                    } else if (n == 1) {
                        out[to + x] = avg(in[base + x0], in[base2 + x0]) | 0xFF000000;
                    } else {
                        int r = 0, g = 0, b = 0;
                        for (int xx = x0; xx < x0 + n; xx++) {
                            int c = in[base + xx], d = in[base2 + xx];
                            r += ((c >> 16) & 255) + ((d >> 16) & 255);
                            g += ((c >> 8) & 255) + ((d >> 8) & 255);
                            b += (c & 255) + (d & 255);
                        }
                        int k = RECIP[n * 2];
                        out[to + x] = 0xFF000000 | (((r * k) >> 16) << 16) | (((g * k) >> 16) << 8) | ((b * k) >> 16);
                    }
                }
                continue;
            }
            for (int x = 0; x < width; x++) {
                int x0 = colFrom[x], n = colSpan[x];
                int r = 0, g = 0, b = 0;
                for (int row = base; row <= base + (rows - 1) * pixW; row += pixW) {
                    for (int xx = row + x0; xx < row + x0 + n; xx++) {
                        int c = in[xx];
                        r += (c >> 16) & 255;
                        g += (c >> 8) & 255;
                        b += c & 255;
                    }
                }
                int k = RECIP[n * rows];
                out[to + x] = 0xFF000000 | (((r * k) >> 16) << 16) | (((g * k) >> 16) << 8) | ((b * k) >> 16);
            }
        }
        return true;
    }

    /** Chụp mọi biến số của game để trả lại sau khi dựng các lượt phụ. */
    private static final class Snapshot {
        private final Object game;
        private final ArrayList<Field> fields = new ArrayList<Field>();
        private final ArrayList<Object> values = new ArrayList<Object>();

        Snapshot(Object game) {
            this.game = game;
            for (Field f : game.getClass().getDeclaredFields()) {
                if (Modifier.isStatic(f.getModifiers()) || !f.getType().isPrimitive()) continue;
                try {
                    f.setAccessible(true);
                    values.add(f.get(game));
                    fields.add(f);
                } catch (IllegalAccessException ignored) {
                    // khong xay ra sau setAccessible
                }
            }
        }

        /** Tên các biến số mà các lượt phụ đã làm đổi (để biết cần trả lại những biến nào). */
        String changed() {
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < fields.size(); i++) {
                try {
                    Object now = fields.get(i).get(game);
                    if (!now.equals(values.get(i))) {
                        sb.append(fields.get(i).getName()).append(':').append(fields.get(i).getType())
                                .append('=').append(values.get(i)).append("->").append(now).append(' ');
                    }
                } catch (IllegalAccessException ignored) {
                    // khong xay ra sau setAccessible
                }
            }
            return sb.toString();
        }

        /**
         * Trả lại các biến mà các lượt phụ đã đổi. Không đụng tới ô con trỏ (y, A kiểu byte) vì
         * Touch có thể đổi nó đúng lúc đang dựng.
         */
        void restore() {
            for (int i = 0; i < fields.size(); i++) {
                Field f = fields.get(i);
                if ((f.getType() == short.class || f.getType() == byte.class) && (f.getName().equals("y") || f.getName().equals("A") || f.getName().equals("y_w") || f.getName().equals("A_w"))) continue;
                try {
                    if (!f.get(game).equals(values.get(i))) f.set(game, values.get(i));
                } catch (IllegalAccessException ignored) {
                    // khong xay ra sau setAccessible
                }
            }
        }
    }
}
