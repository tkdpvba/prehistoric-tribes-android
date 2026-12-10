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

    /** Ảnh ghép còn dùng lại được khi người chơi đang kéo (mili giây), kẻo nhân vật đứng hình lâu. */
    private static final int REUSE_MS = 450;
    /** Đang kéo / trượt: mỗi lượt dựng lại tốn hàng chục ms làm khung hình bị khựng, nên dùng lại ảnh lâu hơn
     *  (miễn còn phủ khung nhìn); thả tay xong thì dựng lại ngay. */
    private static final int REUSE_MOVING_MS = 0;
    /** Đang kéo: hai lượt dựng cách nhau ít nhất chừng này (ms), giữa hai lượt vẫn vẽ khung hình mượt. */
    private static final int PASS_GAP_MS = 10;
    private static long lastPassAt;
    /** Số ô dựng dư mỗi phía khi đang kéo, để kéo tiếp vài khung hình không phải dựng lại. */
    private static final int OVERSCAN_COLS = 6, OVERSCAN_ROWS = 4;
    /** Mức thu nhỏ giả định khi dựng sẵn từ lúc còn ở 100% trở lên. */
    private static final float PREWARM_ZOOM = 0.8f;
    /** Chụm lại khi đang phóng tới mức này thì bắt đầu dựng sẵn ảnh ghép. */
    private static final float PREWARM_BELOW = 1.4f;

    private static Field layersField, imagesField;
    private static Image[] scratch = new Image[2];

    /** Ảnh ghép các lượt dựng: phủ các ô bản đồ [c0, c0 + nc) x [r0, r0 + nr). */
    private static final class Mosaic {
        int[] px = new int[0];
        int w, h, c0, r0, nc, nr, gridCols, gridRows;   // gridCols/Rows: cỡ cửa sổ game của lưới lượt dựng
        long builtAt;
    }

    /** Ba ảnh luân phiên: đang hiển thị, vừa hiển thị xong (luồng vẽ có thể còn đọc) và ảnh để dựng tiếp. */
    private static final Mosaic[] pool = {new Mosaic(), new Mosaic(), new Mosaic()};
    private static volatile Mosaic shown;
    private static Mosaic previous;

    /** Một lần dựng đang làm dở: mỗi lượt một vị trí camera của game, làm lần lượt qua nhiều khung hình. */
    private static final class Build {
        Mosaic target;
        int[] gcs, grs;
        int next;
        int passesDone;
        boolean inPlace;            // làm tươi tại chỗ một lượt trên ảnh đang hiển thị, không dựng ảnh mới
        int repairs;
        int cols, rows;         // số ô game dựng mỗi lượt lúc lập kế hoạch: giữ nguyên suốt lần dựng (P đổi theo thanh dưới)
    }
    private static Build build;
    private static float planX, planY;     // vị trí khung nhìn lúc lập kế hoạch lần trước (để biết đang kéo về đâu)
    private static volatile long prewarmUntil;

    /** Số lượt của lần dựng vừa xong (cho kiểm thử). */
    public static volatile int lastPasses;
    public static volatile long statRenderNs, statBlitNs;
    public static volatile int statRenders, statBlits, statUncovered, statSkipped, statSwaps;

    private Wide() {}

    /** Có ảnh ghép dùng được cho khung hình hiện tại không. */
    static boolean valid() { return shown != null; }

    static boolean building() { return build != null; }

    /** Người chơi đang chụm lại gần mức 100%: dựng sẵn ảnh ghép để lúc qua 100% không phải chờ. */
    static void prewarm() {
        if (Camera.zoom() < PREWARM_BELOW) prewarmUntil = System.currentTimeMillis() + 1500;
    }

    private static boolean prewarming() { return System.currentTimeMillis() < prewarmUntil; }

    /** Thay f.m() trong vòng lặp game: dựng bản đồ như cũ, rồi dựng thêm các lượt khi đang thu nhỏ. */
    public static void m(Canvas game) {
        Camera.keepRows();
        boolean wide = Camera.zoom() < 1 && GameState.getByte("v", 0) == 1;
        if (!wide) {
            if (!prewarming()) {
                shown = null;
                build = null;
            }
            GameState.call("m");
            return;
        }
        // đang kéo / zoom: ảnh ghép đã có thì chỉ vẽ lại khung hình; maintain() làm tươi nó từng lượt một.
        // Bộ đệm thật của game không được hiển thị ở mức này nên cũng không cần dựng.
        if (Camera.moving() && shown != null) {
            statSkipped++;
            return;
        }
        GameState.call("m");
        try {
            long t0 = System.nanoTime();
            if (build == null) plan(game, false, 0);
            while (build != null) runPass(game);
            statRenderNs += System.nanoTime() - t0;
            statRenders++;
        } catch (Throwable t) {
            shown = null;
            build = null;
            t.printStackTrace();
        }
    }

    /**
     * Gọi ở luồng game mỗi vòng chờ giữa hai nhịp: làm tươi ảnh ghép khi đang kéo (một lượt mỗi vòng, giữa
     * hai khung hình, nên không có khung nào bị chặn lâu) và dựng sẵn khi sắp thu nhỏ.
     */
    static void maintain(Canvas game) {
        if (game == null || GameState.getByte("v", 0) != 1) return;
        boolean wide = Camera.zoom() < 1;
        if (!wide && !prewarming()) return;
        try {
            if (build == null) {
                Mosaic cur = shown;
                long age = System.currentTimeMillis() - (cur == null ? 0 : cur.builtAt);
                if (wide) {
                    if (!Camera.moving() && cur != null) return;           // nhịp game sẽ dựng lại
                    if (cur != null && Camera.moving() && covers(cur, 2, 0)) {
                        // đang kéo mà ảnh còn phủ rộng: chỉ vẽ lại tại chỗ từng lượt nằm trong khung nhìn (mỗi lượt ~1/6 diện tích)
                        // nên nhân vật cử động đều, không phải chờ dựng cả ảnh mới
                        planInPlace(game, cur);
                    } else {
                        if (cur != null && covers(cur, 2, 0) && age < REUSE_MS) return;
                        plan(game, true, 0);
                    }
                } else {
                    if (cur != null && covers(cur, 1, PREWARM_ZOOM) && age < REUSE_MS) return;
                    plan(game, true, PREWARM_ZOOM);
                }
            }
            if (build == null) return;
            Mosaic cur = shown;
            if (wide && cur != null && covers(cur, 0, 0)) {
                // ảnh đang hiển thị còn dùng được: dựng từng lượt cách nhau, để nhân vật vẫn cử động mà khung hình không bị chặn lâu
                long now = System.currentTimeMillis();
                if (now - lastPassAt < PASS_GAP_MS) return;
                lastPassAt = now;
            }
            if (cur == null || !covers(cur, 0, wide ? 0 : PREWARM_ZOOM)) {
                if (wide) {
                    // ảnh đang hiển thị không phủ hết khung nhìn (kéo quá nhanh): dựng nốt ngay, đừng để lộ vùng đen
                    while (build != null) runPass(game);
                    return;
                }
            }
            runPass(game);
        } catch (Throwable t) {
            shown = null;
            build = null;
            t.printStackTrace();
        }
    }

    private static Field staticField(Class<?> owner, Class<?> type) {
        for (Field f : owner.getDeclaredFields()) {
            if (f.getName().equals("a") && f.getType() == type && Modifier.isStatic(f.getModifiers())) {
                f.setAccessible(true);
                return f;
            }
        }
        throw new IllegalStateException("khong thay truong tinh " + type);
    }

    /** Ảnh ghép "m" phủ trọn khung nhìn (nới "margin" ô mỗi phía, trừ phía đã chạm biên bản đồ). */
    private static boolean covers(Mosaic m, int margin, float assumedZoom) {
        int mapW = GameState.getShort("c", 0), mapH = GameState.getShort("d", 0);
        float x0 = Camera.viewX(), y0 = Camera.viewY();
        float x1 = x0 + (assumedZoom > 0 ? Camera.viewWidthAt(assumedZoom) : Camera.viewWidthPx());
        float y1 = y0 + (assumedZoom > 0 ? Camera.viewHeightAt(assumedZoom) : Camera.viewHeightPx());
        int mx = margin * TW, my = margin * TH;
        boolean okX = (x0 >= m.c0 * TW + mx || m.c0 == 0) && (x1 <= (m.c0 + m.nc) * TW - mx || m.c0 + m.nc >= mapW);
        boolean okY = (y0 >= m.r0 * TH + my || m.r0 == 0) && (y1 <= (m.r0 + m.nr) * TH - my || m.r0 + m.nr >= mapH - 1);
        return okX && okY;
    }

    /** Ảnh ghép hiện tại phủ trọn khung nhìn thật (cho kiểm thử). */
    static boolean covers() {
        Mosaic cur = shown;
        return cur != null && covers(cur, 0, 0);
    }

    private static int inPlaceTurn;
    public static volatile int statInPlace;

    /** Chọn lượt kế tiếp (lần lượt) trong các lượt của lưới ảnh ghép "cur" mà cắt khung nhìn, vẽ lại thẳng vào cur. */
    private static void planInPlace(Canvas game, Mosaic cur) {
        int cols = cur.gridCols, rows = cur.gridRows;
        if (cols <= 2 * MARGIN || rows <= 0) return;
        int stepC = cols - 2 * MARGIN, stepR = rows;
        float vx = Camera.viewX(), vy = Camera.viewY();
        int vc0 = (int) Math.floor(vx / TW), vc1 = (int) Math.ceil((vx + Camera.viewWidthPx()) / (float) TW);
        int vr0 = (int) Math.floor(vy / TH), vr1 = (int) Math.ceil((vy + Camera.viewHeightPx()) / (float) TH);
        int mapW = GameState.getShort("c", 0), mapH = GameState.getShort("d", 0);
        int c1 = Math.min(mapW, cur.c0 + cur.nc), r1 = Math.min(mapH - 1, cur.r0 + cur.nr);
        java.util.ArrayList<int[]> list = new java.util.ArrayList<int[]>();
        for (int gr = cur.r0; gr < r1; gr += stepR) {
            for (int gc = cur.c0; gc < c1; gc += stepC) {
                if (gc + stepC > vc0 && gc < vc1 && gr + stepR > vr0 && gr < vr1) list.add(new int[] {gc, gr});
            }
        }
        if (list.isEmpty()) return;
        int[] pick = list.get(inPlaceTurn++ % list.size());
        Build b = new Build();
        b.cols = cols;
        b.rows = rows;
        b.target = cur;
        b.gcs = new int[] {pick[0]};
        b.grs = new int[] {pick[1]};
        b.inPlace = true;
        build = b;
    }

    /** Lập kế hoạch một lần dựng mới (bỏ lần đang làm dở nếu có). */
    private static void plan(Canvas game, boolean overscan, float assumedZoom) {
        int cols = GameState.getByte("O", 21), rows = GameState.getByte("P", 14);
        int mapW = GameState.getShort("c", 0), mapH = GameState.getShort("d", 0);
        build = null;
        if (mapW <= 0 || mapH <= 0 || cols <= 2 * MARGIN) return;
        float viewX = Camera.viewX(), viewY = Camera.viewY();
        int viewW = assumedZoom > 0 ? Camera.viewWidthAt(assumedZoom) : Camera.viewWidthPx();
        int viewH = assumedZoom > 0 ? Camera.viewHeightAt(assumedZoom) : Camera.viewHeightPx();
        int lowC = 0, highC = 0, lowR = 0, highR = 0;
        if (overscan) {
            // dư thêm cho cả lúc đang xòe / chụm: phủ luôn khung nhìn ở mức thu nhỏ hơn một chút
            float more = Camera.zoom() / Math.max(Camera.MIN_ZOOM, Camera.zoom() * 0.8f) - 1;
            int ec = OVERSCAN_COLS + (int) Math.ceil(viewW * more / TW);
            int er = OVERSCAN_ROWS + (int) Math.ceil(viewH * more / TH);
            lowC = highC = ec;
            lowR = highR = er;
            // đang kéo về hướng nào thì dựng dư nhiều về hướng đó, ít ở phía sau
            float vx = viewX - planX, vy = viewY - planY;
            if (vx > TW) { highC = ec * 2; lowC = 2; } else if (vx < -TW) { lowC = ec * 2; highC = 2; }
            if (vy > TH) { highR = er * 2; lowR = 2; } else if (vy < -TH) { lowR = er * 2; highR = 2; }
        }
        planX = viewX;
        planY = viewY;
        // ảnh ghép phủ các ô bản đồ từ (c0, r0), dư một ô mỗi phía cho phần lẻ
        int c0 = Math.max(0, (int) Math.floor(viewX / TW) - lowC);
        int r0 = Math.max(0, (int) Math.floor(viewY / TH) - lowR);
        int c1 = Math.min(mapW, (int) Math.ceil((viewX + viewW) / TW) + 1 + highC);
        int r1 = Math.min(mapH - 1, (int) Math.ceil((viewY + viewH) / TH) + 1 + highR);
        int nc = Math.max(1, c1 - c0), nr = Math.max(1, r1 - r0);

        Mosaic target = null;
        for (Mosaic m : pool) {
            if (m != shown && m != previous) { target = m; break; }
        }
        int need = nc * TW * nr * TH;
        if (target.px.length < need) target.px = new int[need];
        target.w = nc * TW;
        target.h = nr * TH;
        target.c0 = c0;
        target.r0 = r0;
        target.nc = nc;
        target.nr = nr;
        target.gridCols = cols;
        target.gridRows = rows;
        Arrays.fill(target.px, 0, need, 0xFF000000);

        int stepC = cols - 2 * MARGIN, stepR = rows;
        int count = 0;
        for (int gr = r0; gr < r1; gr += stepR) {
            for (int gc = c0; gc < c1; gc += stepC) count++;
        }
        Build b = new Build();
        b.cols = cols;
        b.rows = rows;
        b.target = target;
        b.gcs = new int[count];
        b.grs = new int[count];
        int at = 0;
        for (int gr = r0; gr < r1; gr += stepR) {
            for (int gc = c0; gc < c1; gc += stepC) {
                b.gcs[at] = gc;
                b.grs[at] = gr;
                at++;
            }
        }
        build = b;
    }

    /** Dựng một lượt của lần dựng đang làm dở; lượt cuối xong thì đưa ảnh mới ra hiển thị. */
    private static void runPass(Canvas game) throws ReflectiveOperationException {
        Build b = build;
        if (b == null) return;
        if (layersField == null) {
            layersField = staticField(game.getClass(), Graphics[].class);
            imagesField = staticField(game.getClass(), Image[].class);
        }
        Graphics[] layers = (Graphics[]) layersField.get(null);
        Image[] images = (Image[]) imagesField.get(null);
        short[] index = GameState.getWords("c");
        if (layers == null || images == null || index == null) {
            build = null;
            return;
        }
        int n0 = index[0], n1 = index[1];
        Image real = images[n1];
        int bufW = real.getWidth(), bufH = real.getHeight();
        for (int i = 0; i < 2; i++) {
            if (scratch[i] == null || scratch[i].getWidth() != bufW || scratch[i].getHeight() != bufH) {
                scratch[i] = Image.createImage(bufW, bufH);
            }
        }
        int cols = b.cols, rows = b.rows;
        int mapW = GameState.getShort("c", 0), mapH = GameState.getShort("d", 0);
        int stepC = cols - 2 * MARGIN, stepR = rows;
        int maxCol = Math.max(0, mapW - cols), maxRow = Math.max(0, mapH - 1 - rows);
        Mosaic t = b.target;
        int c1 = Math.min(mapW, t.c0 + t.nc), r1 = Math.min(mapH - 1, t.r0 + t.nr);
        int gc = b.gcs[b.next], gr = b.grs[b.next];
        long started = System.nanoTime();
        // giữ khóa Camera: Touch (luồng khác) dời camera game bằng Camera.moveGame, không được xen vào giữa
        synchronized (Camera.class) {
            Graphics saved0 = layers[n0], saved1 = layers[n1];
            Snapshot snapshot = new Snapshot(game);
            // ô con trỏ trên toàn bản đồ: khung chọn, mũi tên đích, bóng công trình đều vẽ theo con trỏ
            int cursorX = GameState.getByte("I", 0) + GameState.getByte("y", 0);
            int cursorY = GameState.getByte("K", 0) + GameState.getByte("A", 0);
            int savedY = GameState.getByte("y", 0), savedA = GameState.getByte("A", 0);
            try {
                layers[n0] = scratch[0].getGraphics();
                layers[n1] = scratch[1].getGraphics();
                int k = clamp(gr, 0, maxRow);
                int i = clamp(gc - MARGIN, 0, maxCol);
                GameState.setByte("O", cols);              // P nhỏ đi khi thanh dưới cao lên (thông báo, chọn quân): giữ đúng
                GameState.setByte("P", rows);              // cỡ cửa sổ đã lập kế hoạch, không thì các lượt hở nhau thành hàng đen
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
                GameState.call("w");                      // khung quét chọn, khung công trình dưới con trỏ
                GameState.call("u");
                callCursor(game, clamp(cy, -100, 100) * 22, clamp(ca, -100, 100) * 16);   // mũi tên đích, bóng công trình
                int fromC = Math.max(gc, i), toC = Math.min(Math.min(gc + stepC, i + cols), c1);
                int fromR = Math.max(gr, k), toR = Math.min(Math.min(gr + stepR, k + rows), r1);
                copy(t, scratch[1], i, k, fromC, toC, fromR, toR, bufW * S);
            } finally {
                layers[n0] = saved0;
                layers[n1] = saved1;
                GameState.setByte("y", savedY);
                GameState.setByte("A", savedA);
                snapshot.restore();                      // c() tắt cờ hiệu ứng đích khi hết hình: lượt sau phải thấy lại
            }
        }
        b.passesDone++;
        b.next++;
        if (b.next < b.gcs.length) return;
        if (b.inPlace) {
            if (GameState.getBoolean("u", false)) {
                drawSelectionFrame(t, GameState.getByte("I", 0) + GameState.getByte("y", 0), GameState.getByte("K", 0) + GameState.getByte("A", 0));
            }
            statInPlace++;
            build = null;
            return;
        }
        // lượt cuối: soát hàng ô đen hoàn toàn nằm giữa hai hàng có ảnh (lượt dựng vẽ hỏng một hàng); dựng lại hàng đó
        if (b.repairs < 2) {
            if (INJECT_GAP != null && b.repairs == 0 && t.nr > 4) blank(t, t.nr / 2);
            int[] bad = gapRows(t);
            if (bad.length > 0) {
                int per = 0;
                for (int c = t.c0; c < c1; c += stepC) per++;
                int[] ngc = new int[per * bad.length], ngr = new int[per * bad.length];
                int at = 0;
                for (int r : bad) {
                    for (int c = t.c0; c < c1; c += stepC) {
                        ngc[at] = c;
                        ngr[at] = Math.max(0, t.r0 + r - 5);     // hàng hỏng nằm giữa cửa sổ dựng, không sát mép
                        at++;
                    }
                }
                b.gcs = ngc;
                b.grs = ngr;
                b.next = 0;
                b.repairs++;
                statRepairs++;
                return;
            }
        }
        // khung quét chọn, rồi đưa ảnh mới ra hiển thị
        if (GameState.getBoolean("u", false)) {
            drawSelectionFrame(t, GameState.getByte("I", 0) + GameState.getByte("y", 0), GameState.getByte("K", 0) + GameState.getByte("A", 0));
        }
        t.builtAt = System.currentTimeMillis();
        if (System.getProperty("tribes.gapcheck") != null) gapCheck(t, b);
        previous = shown;
        shown = t;
        statSwaps++;
        lastPasses = b.passesDone;
        build = null;
    }

    /**
     * Khung quét chọn: game vẽ nó dày 1 điểm, thu nhỏ xuống thì mờ mất. Vẽ lại đè lên ảnh ghép với bề dày
     * đủ để sau khi thu nhỏ vẫn còn khoảng 3 điểm màn hình.
     */
    private static void drawSelectionFrame(Mosaic m, int cx, int cy) {
        int g = GameState.getInt("G", -1), h = GameState.getInt("H", -1);
        if (g < 0 || h < 0) return;
        int left = Math.min(g, cx) * TW - m.c0 * TW, right = (Math.max(g, cx) + 1) * TW - m.c0 * TW;
        int top = Math.min(h, cy) * TH - m.r0 * TH, bottom = (Math.max(h, cy) + 1) * TH - m.r0 * TH;
        int t = Math.max(S, Math.round(3 / Math.max(0.1f, Camera.zoom())));
        int color = 0xFF10DD64;
        fillRect(m, left - t / 2, top - t / 2, right + t / 2, top + t - t / 2, color);
        fillRect(m, left - t / 2, bottom - t / 2, right + t / 2, bottom + t - t / 2, color);
        fillRect(m, left - t / 2, top - t / 2, left + t - t / 2, bottom + t / 2, color);
        fillRect(m, right - t / 2, top - t / 2, right + t - t / 2, bottom + t / 2, color);
    }

    public static volatile int statGapRows, statRepairs;
    private static final String INJECT_GAP = System.getProperty("tribes.injectgap");

    private static void blank(Mosaic m, int row) {
        Arrays.fill(m.px, row * TH * m.w, (row + 1) * TH * m.w, 0xFF000000);
    }

    /** Các hàng ô (tính từ r0) đen hoàn toàn mà hàng trên và hàng dưới đều có ảnh. */
    private static int[] gapRows(Mosaic m) {
        int rowsN = m.h / TH;
        double[] black = new double[rowsN];
        for (int r = 0; r < rowsN; r++) {
            int n = 0, tot = 0;
            for (int line = 0; line < TH; line += 4) {
                int base = (r * TH + line) * m.w;
                for (int x = 0; x < m.w; x += 4) { tot++; if ((m.px[base + x] & 0xFFFFFF) == 0) n++; }
            }
            black[r] = n / (double) Math.max(1, tot);
        }
        int[] out = new int[0];
        for (int r = 1; r < rowsN - 1; r++) {
            if (black[r] > 0.97 && black[r - 1] < 0.6 && black[r + 1] < 0.6) {
                out = Arrays.copyOf(out, out.length + 1);
                out[out.length - 1] = r;
            }
        }
        return out;
    }

    /** Kiểm thử: tìm hàng ô đen hoàn toàn nằm giữa hai hàng ô có ảnh (lượt dựng bị sót / vẽ hỏng). */
    private static void gapCheck(Mosaic m, Build b) {
        int rowsN = m.h / TH;
        double[] black = new double[rowsN];
        for (int r = 0; r < rowsN; r++) {
            int n = 0, tot = 0;
            for (int line = 0; line < TH; line += 4) {
                int base = (r * TH + line) * m.w;
                for (int x = 0; x < m.w; x += 4) { tot++; if ((m.px[base + x] & 0xFFFFFF) == 0) n++; }
            }
            black[r] = n / (double) Math.max(1, tot);
        }
        for (int r = 1; r < rowsN - 1; r++) {
            if (black[r] > 0.97 && black[r - 1] < 0.6 && black[r + 1] < 0.6) {
                statGapRows++;
                StringBuilder sb = new StringBuilder("  hang o den r0+" + r + " (hang " + (m.r0 + r) + ") mosaic r0=" + m.r0 + " nr=" + m.nr + " c0=" + m.c0 + " nc=" + m.nc + " passes:");
                for (int i = 0; i < b.gcs.length; i++) sb.append(" (").append(b.gcs[i]).append(',').append(b.grs[i]).append(')');
                System.out.println(sb);
            }
        }
    }

    private static void fillRect(Mosaic m, int x0, int y0, int x1, int y1, int color) {
        x0 = clamp(x0, 0, m.w);
        x1 = clamp(x1, 0, m.w);
        y0 = clamp(y0, 0, m.h);
        y1 = clamp(y1, 0, m.h);
        for (int y = y0; y < y1; y++) Arrays.fill(m.px, y * m.w + x0, y * m.w + x1, color);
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
    private static void copy(Mosaic m, Image pass, int winC, int winR, int fromC, int toC, int fromR, int toR,
                             int passStride) {
        if (toC <= fromC || toR <= fromR) return;
        int[] src = pass.hostPixels();
        int run = (toC - fromC) * TW;
        for (int gr = fromR; gr < toR; gr++) {
            for (int line = 0; line < TH; line++) {
                int from = ((gr - winR) * TH + line) * passStride + (fromC - winC) * TW;
                int to = ((gr - m.r0) * TH + line) * m.w + (fromC - m.c0) * TW;
                System.arraycopy(src, from, m.px, to, run);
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
        Mosaic m = shown;
        if (m == null) return false;
        long t0 = System.nanoTime();
        if (!covers(m, 0, 0)) statUncovered++;           // khung hình dùng ảnh ghép chưa phủ hết khung nhìn (chỉ để kiểm thử)
        try { return blit0(m, out, dw, dh, sx, sy, width, height, toX, toY, skip, zoom); } finally { statBlitNs += System.nanoTime() - t0; statBlits++; }
    }

    /** Trung bình hai điểm ARGB (mỗi kênh), không cần tách kênh. */
    private static int avg(int a, int b) {
        return (a & b) + (((a ^ b) & 0xFEFEFEFE) >>> 1);
    }

    private static int[] colFrom = new int[0], colSpan = new int[0], colNear = new int[0];
    /** Đang kéo / trượt: lấy một điểm gần nhất thay vì trung bình, nhanh gấp mấy lần (điện thoại yếu không kịp khung hình). */
    private static volatile boolean nearest;
    private static final boolean NEAREST_WHILE_MOVING = !"0".equals(System.getProperty("tribes.nearest"));
    private static final int[] RECIP = new int[65];
    static {
        for (int n = 1; n < RECIP.length; n++) RECIP[n] = 65536 / n + 1;
    }

    static boolean blit0(Mosaic m, int[] out, int dw, int dh, int sx, int sy, int width, int height,
                        int toX, int toY, int skip, float zoom) {
        float viewX = Camera.viewX(), viewY = Camera.viewY();
        float originX = viewX - m.c0 * TW, originY = viewY - m.r0 * TH;
        float inv = 1 / zoom;
        int[] in = m.px;
        int pixW = m.w, pixH = m.h;
        if (colFrom.length < width) {
            colFrom = new int[width];
            colSpan = new int[width];
            colNear = new int[width];
        }
        nearest = NEAREST_WHILE_MOVING && Camera.moving();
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
            colNear[x] = clamp((int) (fx + inv * 0.5f), 0, pixW - 1);
        }
        final int fSkip = skip;
        final float fOriginY = originY, fInv = inv;
        final int fPixW = pixW, fPixH = pixH, fSy = sy, fWidth = width, fToY = toY, fToX = toX, fDw = dw;
        int span = height - skip;
        if (WORKERS == 0 || span < 96) {
            rows(in, out, pixW, pixH, sy, width, toX, toY, dw, originY, inv, skip, height);
        } else {
            int parts = WORKERS + 1;
            java.util.concurrent.Future<?>[] fut = new java.util.concurrent.Future<?>[WORKERS];
            for (int p = 1; p < parts; p++) {
                final int from = skip + span * p / parts, to = skip + span * (p + 1) / parts;
                fut[p - 1] = POOL.submit(() -> rows(in, out, fPixW, fPixH, fSy, fWidth, fToX, fToY, fDw, fOriginY, fInv, from, to));
            }
            rows(in, out, pixW, pixH, sy, width, toX, toY, dw, originY, inv, skip, skip + span / parts);
            for (java.util.concurrent.Future<?> f : fut) {
                try { f.get(); } catch (Exception e) { throw new IllegalStateException(e); }
            }
            if (System.getProperty("tribes.blitcheck") != null) {          // kiểm thử: chia luồng phải ra đúng như chạy một luồng
                int[] ref = out.clone();
                rows(in, ref, pixW, pixH, sy, width, toX, toY, dw, originY, inv, skip, height);
                if (!java.util.Arrays.equals(ref, out)) statBlitMismatch++;
            }
        }
        return true;
    }

    private static final int WORKERS = Integer.getInteger("tribes.blitworkers", Math.max(0, Math.min(4, Runtime.getRuntime().availableProcessors()) - 1));
    public static volatile int statBlitMismatch;
    private static final java.util.concurrent.ExecutorService POOL = java.util.concurrent.Executors.newFixedThreadPool(Math.max(1, WORKERS), r -> {
        Thread t = new Thread(r, "wide-blit");
        t.setDaemon(true);
        return t;
    });

    /** Thu nhỏ các hàng đích [yFrom, yTo): mỗi hàng độc lập nên chia cho nhiều luồng. */
    private static void rows(int[] in, int[] out, int pixW, int pixH, int sy, int width, int toX, int toY, int dw,
                             float originY, float inv, int yFrom, int yTo) {
        for (int y = yFrom; y < yTo; y++) {
            float fy = originY + (sy * S + y) * inv;
            int y0 = (int) fy, y1 = (int) (fy + inv - 0.001f);
            if (y0 < 0) y0 = 0;
            if (y1 >= pixH) y1 = pixH - 1;
            if (y0 >= pixH) y0 = pixH - 1;
            if (y1 < y0) y1 = y0;
            int rows = y1 - y0 + 1;
            int to = (toY + y) * dw + toX;
            int base = y0 * pixW;
            if (nearest) {
                int yn = clamp((int) (fy + inv * 0.5f), 0, pixH - 1) * pixW;
                final int[] near = colNear;
                for (int x = 0; x < width; x++) out[to + x] = in[yn + near[x]] | 0xFF000000;
                continue;
            }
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
    }

    /** Chụp mọi biến số của game để trả lại sau khi dựng một lượt phụ. */
    private static final class Snapshot {
        private static Field[] fields;
        private static boolean[] skip;
        private final Object game;
        private final long[] values;

        Snapshot(Object game) {
            this.game = game;
            if (fields == null) {
                ArrayList<Field> list = new ArrayList<Field>();
                for (Field f : game.getClass().getDeclaredFields()) {
                    if (Modifier.isStatic(f.getModifiers()) || !f.getType().isPrimitive()) continue;
                    f.setAccessible(true);
                    list.add(f);
                }
                Field[] all = list.toArray(new Field[0]);
                boolean[] sk = new boolean[all.length];
                for (int i = 0; i < all.length; i++) {
                    String n = all[i].getName();
                    Class<?> t = all[i].getType();
                    // không đụng tới ô con trỏ (y, A kiểu byte) vì Touch có thể đổi nó đúng lúc đang dựng
                    sk[i] = (t == short.class || t == byte.class) && (n.equals("y") || n.equals("A") || n.equals("y_w") || n.equals("A_w"));
                }
                skip = sk;
                fields = all;
            }
            values = new long[fields.length];
            try {
                for (int i = 0; i < fields.length; i++) values[i] = read(fields[i]);
            } catch (IllegalAccessException e) {
                throw new IllegalStateException(e);
            }
        }

        private long read(Field f) throws IllegalAccessException {
            Class<?> t = f.getType();
            if (t == int.class) return f.getInt(game);
            if (t == boolean.class) return f.getBoolean(game) ? 1 : 0;
            if (t == byte.class) return f.getByte(game);
            if (t == short.class) return f.getShort(game);
            if (t == long.class) return f.getLong(game);
            if (t == char.class) return f.getChar(game);
            if (t == float.class) return Float.floatToRawIntBits(f.getFloat(game));
            return Double.doubleToRawLongBits(f.getDouble(game));
        }

        private void write(Field f, long v) throws IllegalAccessException {
            Class<?> t = f.getType();
            if (t == int.class) f.setInt(game, (int) v);
            else if (t == boolean.class) f.setBoolean(game, v != 0);
            else if (t == byte.class) f.setByte(game, (byte) v);
            else if (t == short.class) f.setShort(game, (short) v);
            else if (t == long.class) f.setLong(game, v);
            else if (t == char.class) f.setChar(game, (char) v);
            else if (t == float.class) f.setFloat(game, Float.intBitsToFloat((int) v));
            else f.setDouble(game, Double.longBitsToDouble(v));
        }

        /** Trả lại các biến mà lượt phụ đã đổi. */
        void restore() {
            for (int i = 0; i < fields.length; i++) {
                if (skip[i]) continue;
                try {
                    if (read(fields[i]) != values[i]) write(fields[i], values[i]);
                } catch (IllegalAccessException ignored) {
                    // khong xay ra sau setAccessible
                }
            }
        }
    }
}
