package vn.bolac.host;

import javax.microedition.lcdui.Graphics;
import javax.microedition.lcdui.Image;

/**
 * Dàn bố cục 320 px của game ra khung 16:9. Chỉ dời và chèn thêm điểm ảnh, không bao giờ kéo giãn.
 * Các hàm panel/screen/underlay/splash được mã game gọi vào qua bản vá (tools/widescreen.py).
 */
public final class Layout {
    private static final int BASE = 320;

    /** Chèn thêm "add" cột nền sau cột "at", lấy mẫu từ dải trống rộng "strip" quanh đó. */
    private static final class Gap {
        final int at, add, strip;
        Gap(int at, int add, int strip) { this.at = at; this.add = add; this.strip = strip; }
    }

    private static final int ICON_BAND = 26;   // chiều cao hai nút ✓ ✗ ở góc dưới
    private static final int EDGE = 4;         // bề rộng dải giấy trơn ở mép phải dùng để nối dài

    private static final int BUBBLE = 0xFFD0C460;   // màu nền bong bóng thoại

    private static Image lastGame;
    private static Image view;                 // khung đã thêm giao diện cảm ứng, đem hiện ra
    private static int mapQ = -1;              // màn (Q) đang lấy bản đồ làm nền, -1 = không
    private static int[] row = new int[0];
    private static volatile boolean overlayShown;     // khung hiện tại là bảng đè lên bản đồ

    /** Bảng đè lên bản đồ đang hiện (thanh tài nguyên vẫn thấy). */
    static boolean overlayShown() { return overlayShown; }

    private Layout() {}

    private static int extra() { return Runtime2d.width() - BASE; }

    // ------------------------------------------------------------------ thanh HUD trong trận

    /** Vị trí chèn nền cho từng loại thanh, nhận ra theo chiều cao và vị trí trên màn hình. */
    private static Gap[] gapsFor(int h, int dy, int y) {
        int e = extra();
        int a = e / 2, b = e - a;
        if (dy == 0 && h == 22) {           // thanh tài nguyên
            int q = e / 4;
            return new Gap[] { new Gap(64, q, 12), new Gap(141, q, 6), new Gap(195, q, 6),
                    new Gap(247, e - 3 * q, 6) };
        }
        if (dy == 0 && h == 48) {           // thông tin dân làng
            return new Gap[] { new Gap(129, a, 2), new Gap(203, b, 2) };
        }
        if (dy == 218 && h == 22) {         // thanh gợi ý phím
            return new Gap[] { new Gap(70, a, 24), new Gap(290, b, 20) };
        }
        if (dy == 192) {                    // thanh lệnh / đặt công trình: nội dung giữa, nút ra góc
            return new Gap[] { new Gap(17, a, 1), new Gap(303, b, 4) };
        }
        if (dy == 154) {                    // bảng mô tả công trình: chữ ở giữa, nút ra góc
            return y >= h - 18
                    ? new Gap[] { new Gap(17, a, 1), new Gap(303, b, 4) }
                    : new Gap[] { new Gap(5, a, 1), new Gap(316, b, 4) };
        }
        if (dy > 120) {                     // thanh dưới có thêm dòng thông báo
            return y < h - 14
                    ? new Gap[] { new Gap(303, e, 4) }                      // thông báo giữ bên trái
                    : new Gap[] { new Gap(70, a, 24), new Gap(290, b, 20) };
        }
        return new Gap[] { new Gap(8, a, 8), new Gap(312, b, 8) };
    }

    // ------------------------------------------------------------------ thao tác theo điểm logic

    /** Màu của điểm logic (x, y). */
    static int get(Image img, int x, int y) {
        int s = img.hostScale();
        return img.hostPixels()[y * s * img.getWidth() * s + x * s];
    }

    /** Chép các ô logic của một hàng theo bảng cột: cột đích X lấy từ cột nguồn map[X]. */
    private static void copyRow(Image src, int sy, Image dst, int dy, int[] map, int from, int to) {
        int s = dst.hostScale();
        int[] in = src.hostPixels(), out = dst.hostPixels();
        int sw = src.getWidth() * s, dw = dst.getWidth() * s;
        for (int j = 0; j < s; j++) {
            int sr = (sy * s + j) * sw, dr = (dy * s + j) * dw;
            for (int x = from; x < to; ) {
                int run = 1;
                while (x + run < to && map[x + run] == map[x] + run) run++;
                System.arraycopy(in, sr + map[x] * s, out, dr + x * s, run * s);
                x += run;
            }
        }
    }

    private static void fillRow(Image dst, int y, int from, int to, int argb) {
        int s = dst.hostScale(), dw = dst.getWidth() * s;
        for (int j = 0; j < s; j++) {
            int d = (y * s + j) * dw;
            java.util.Arrays.fill(dst.hostPixels(), d + from * s, d + to * s, argb);
        }
    }

    private static int[] columns(int width) {
        if (row.length != width) row = new int[width];
        return row;
    }

    /** Dàn một hàng 320 điểm thành hàng rộng hơn theo các chỗ chèn. */
    private static void spread(Image src, int sy, Image dst, int dy, Gap[] gaps) {
        int[] map = columns(dst.getWidth());
        int s = 0, d = 0;
        for (Gap g : gaps) {
            while (s < g.at) map[d++] = s++;
            int period = Math.max(1, 2 * g.strip);
            for (int i = 0; i < g.add; i++) {
                int k = i % period;             // lặp kiểu gương để không lộ đường nối
                int back = k < g.strip ? k : period - 1 - k;
                map[d++] = g.at - 1 - back;
            }
        }
        while (s < BASE) map[d++] = s++;
        copyRow(src, sy, dst, dy, map, 0, d);
    }

    /** Ghép một thanh HUD lên màn hình. */
    public static boolean panel(Graphics g, Image src, int sx, int sy, int w, int h,
                                int dx, int dy, int anchor) {
        if (w != BASE || extra() <= 0 || sx != 0 || dx != 0
                || sy < 0 || sy + h > src.getHeight()) {
            return plain(g, src, sx, sy, w, h, dx, dy, anchor);
        }
        Image dst = g.hostTarget();
        for (int y = 0; y < h; y++) {
            int ty = dy + y;
            if (ty < 0 || ty >= dst.getHeight()) continue;
            spread(src, sy + y, dst, ty, gapsFor(h, dy, y));
        }
        return true;
    }

    private static boolean plain(Graphics g, Image src, int sx, int sy, int w, int h,
                                 int dx, int dy, int anchor) {
        try {
            g.drawRegion(src, sx, sy, w, h, 0, dx, dy, anchor);
            return true;
        } catch (IllegalArgumentException e) {
            return false;
        }
    }

    // ------------------------------------------------------------------ menu, cốt truyện

    /**
     * Game vẽ bản đồ làm nền cho bảng tạm dừng / hội thoại trong trận: dịch sang trái nửa phần dư
     * để sau khi canh giữa thì khớp đúng chỗ cũ trên khung rộng.
     */
    public static boolean underlay(Graphics g, Image map, int sx, int sy, int w, int h,
                                   int dx, int dy, int anchor) {
        int shift = Math.max(0, extra() / 2);
        mapQ = GameState.getByte("Q", -1);
        Image dst = g.hostTarget();
        return Camera.blit(dst, map, sx + shift, sy, w - shift, Math.min(h, dst.getHeight() - dy),
                dx, dy);
    }

    /** Màn hiện tại có phải bảng đè lên bản đồ đang chơi (tạm dừng, tùy chọn trong trận...) không. */
    private static boolean overMap() {
        if (GameState.getByte("v", 1) != 0 || GameState.getInt("c", -1) == -1) return false;
        short[] offsets = GameState.getShorts("a");
        short[] table = GameState.getWords("a");
        int q = GameState.getByte("Q", -1);
        if (offsets == null || table == null || q < 0 || offsets.length <= 153) return false;
        int i = offsets[153] + q;
        return i >= 0 && i < table.length && table[i] == 1;
    }

    /** Ghép các màn không phải trong trận (menu, cốt truyện, tạm dừng). */
    public static boolean screen(Graphics g, Image src, int sx, int sy, int w, int h,
                                 int dx, int dy, int anchor) {
        if (w != BASE || extra() <= 0 || dx != 0 || dy != 0 || sx != 0 || sy != 0) {
            return plain(g, src, sx, sy, w, h, dx, dy, anchor);
        }
        Image dst = g.hostTarget();
        boolean onMap = GameState.getByte("Q", -1) == mapQ || overMap();
        if (!onMap) mapQ = -1;
        overlayShown = onMap;
        if (onMap && lastGame != null
                && lastGame.hostPixels().length == dst.hostPixels().length) {
            overlay(src, dst);
        } else {
            centre(src, dst, Math.min(h, dst.getHeight()));
        }
        return true;
    }

    /**
     * Canh giữa khung 320 rồi lấp hai bên theo từng hàng:
     *  - hàng giấy da (cốt truyện, bảng chữ): nối dài dải giấy trơn, không lặp chữ;
     *  - hàng có bong bóng thoại: chỉ soi gương phần cảnh nằm ngoài bong bóng;
     *  - còn lại (menu có phong cảnh): soi gương phần rìa, tránh lấy mẫu vào hai nút ✓ ✗.
     */
    private static void centre(Image src, Image dst, int h) {
        int dw = dst.getWidth(), left = extra() / 2, right = dw - BASE - left;
        boolean[] bubble = GameState.getByte("Q", -1) == 17 ? bubbleRows(src, h) : null;
        int middle = h / 2;                      // màn phủ giấy da kín (trợ giúp, bản đồ nhỏ...)
        int paper = get(src, BASE - 1, middle);
        boolean paperScreen = isPaper(get(src, 0, middle)) && isPaper(paper);
        int[] map = columns(dw);
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < BASE; x++) map[left + x] = x;
            if (paperScreen && y >= 12) {
                copyRow(src, y, dst, y, map, left, left + BASE);
                fillRow(dst, y, 0, left, paper);
                fillRow(dst, y, left + BASE, dw, paper);
                continue;
            }
            if (isPaper(get(src, 0, y)) && isPaper(get(src, BASE - 1, y))) {
                for (int i = 0; i < left; i++) map[left - 1 - i] = edge(i);
                for (int i = 0; i < right; i++) map[left + BASE + i] = edge(i);
            } else if (bubble != null && bubble[y]) {
                for (int i = 0; i < left; i++) map[left - 1 - i] = pingPong(i, 36);
                for (int i = 0; i < right; i++) map[left + BASE + i] = BASE - 1 - pingPong(i, 6);
            } else {
                int skip = y >= h - ICON_BAND ? 24 : 0;
                for (int i = 0; i < left; i++) map[left - 1 - i] = skip + i;
                for (int i = 0; i < right; i++) map[left + BASE + i] = BASE - 1 - skip - i;
            }
            copyRow(src, y, dst, y, map, 0, dw);
        }
    }

    private static boolean[] bubbleRows(Image src, int h) {
        boolean[] rows = new boolean[h];
        for (int y = 0; y < h; y++) {
            int n = 0;
            for (int x = 44; x < 312; x++) if (get(src, x, y) == BUBBLE) n++;
            if (n > 60) {
                for (int k = Math.max(0, y - 4); k <= Math.min(h - 1, y + 4); k++) rows[k] = true;
            }
        }
        return rows;
    }

    private static int pingPong(int i, int n) {
        int k = i % (2 * n);
        return k < n ? k : 2 * n - 1 - k;
    }

    /** Cột nguồn (ở mép phải) cho điểm thứ i của dải giấy nối dài, lặp kiểu gương. */
    private static int edge(int i) {
        return BASE - 1 - pingPong(i, EDGE);
    }

    /** Màu viền dây nâu của các tấm bảng. */
    private static boolean isRope(int argb) {
        int r = argb >> 16 & 255, g = argb >> 8 & 255, b = argb & 255;
        return r >= 40 && r <= 150 && g < r && b < g && b <= 52;
    }

    /** Màu giấy da của giao diện game, kể cả sắc đậm hơn quanh hai nút ở góc. */
    static boolean isPaper(int argb) {
        int r = argb >> 16 & 255, g = argb >> 8 & 255, b = argb & 255;
        return r >= 168 && r <= 200 && g >= 153 && g <= 188 && b >= 62 && b <= 87
                && r - g >= 8 && r - g <= 20;
    }

    /** Bảng đè lên bản đồ: hai bên lấy từ khung trận gần nhất, thanh trên/dưới dàn như trong trận. */
    private static void overlay(Image src, Image dst) {
        int dw = dst.getWidth(), dh = dst.getHeight();
        int left = extra() / 2, right = dw - BASE - left;
        System.arraycopy(lastGame.hostPixels(), 0, dst.hostPixels(), 0, dst.hostPixels().length);
        int top = GameState.getInt("ba", 22), bottom = GameState.getInt("aZ", 22);
        top = Math.max(0, Math.min(48, top));
        bottom = Math.max(0, Math.min(86, bottom));
        boolean panel = true;                   // còn đang ở trong tấm bảng thoại phía trên
        for (int y = 0; y < dh; y++) {
            if (y >= dh - bottom) {
                spread(src, y, dst, y, gapsFor(bottom, dh - bottom, y - (dh - bottom)));
                continue;
            }
            boolean hud = y < top && sameStart(src, y, lastGame);
            int edgeColour = get(src, BASE - 1, y);
            panel &= !hud && (isPaper(edgeColour) || isRope(edgeColour));
            if (hud) {
                spread(src, y, dst, y, gapsFor(top, 0, y));
            } else {
                int[] map = columns(dw);
                for (int x = 0; x < BASE; x++) map[left + x] = x;
                if (panel) {
                    for (int i = 0; i < left; i++) map[left - 1 - i] = edge(i);
                    for (int i = 0; i < right; i++) map[left + BASE + i] = edge(i);
                    copyRow(src, y, dst, y, map, 0, dw);
                } else {
                    copyRow(src, y, dst, y, map, left, left + BASE);
                }
            }
        }
    }

    /** Đầu hàng còn giống thanh tài nguyên của khung trận (không bị bảng thoại che). */
    private static boolean sameStart(Image buffer, int y, Image game) {
        int same = 0;
        for (int x = 0; x < 40; x++) if (get(buffer, x, y) == get(game, x, y)) same++;
        return same >= 36;
    }

    /** Màn logo/tiêu đề: canh giữa, hai bên soi gương phần rìa. */
    public static void splash(Graphics g, Image src, int x, int y, int anchor) {
        if (extra() <= 0) {
            g.drawImage(src, x, y, anchor);
            return;
        }
        Image dst = g.hostTarget();
        int dw = dst.getWidth(), left = extra() / 2, right = dw - BASE - left;
        int[] map = columns(dw);
        for (int i = 0; i < left; i++) map[left - 1 - i] = i;
        for (int i = 0; i < BASE; i++) map[left + i] = i;
        for (int i = 0; i < right; i++) map[left + BASE + i] = BASE - 1 - i;
        for (int yy = 0; yy < dst.getHeight() && yy < src.getHeight(); yy++) {
            copyRow(src, yy, dst, yy, map, 0, dw);
        }
    }

    /**
     * Giữ lại khung trận gần nhất (làm nền hai bên cho bảng tạm dừng) rồi vẽ giao diện cảm ứng lên
     * một bản chép. Game chỉ vẽ lại từng phần màn hình nên không được vẽ đè vào khung của nó.
     */
    static Image afterPaint(Image screen) {
        if (GameState.getByte("v", 0) == 1) {
            mapQ = -1;
            overlayShown = false;
            if (lastGame == null) {
                lastGame = Image.createImage(screen.getWidth(), screen.getHeight());
            }
            System.arraycopy(screen.hostPixels(), 0, lastGame.hostPixels(), 0,
                    screen.hostPixels().length);
        }
        if (view == null || view.getWidth() != screen.getWidth()) {
            view = Image.createImage(screen.getWidth(), screen.getHeight());
        }
        System.arraycopy(screen.hostPixels(), 0, view.hostPixels(), 0, screen.hostPixels().length);
        Hud.draw(view);
        return view;
    }
}
