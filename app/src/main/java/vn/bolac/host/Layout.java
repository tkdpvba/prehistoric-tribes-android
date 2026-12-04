package vn.bolac.host;

import javax.microedition.lcdui.Font;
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

    private static int[] lastGame;
    private static int mapQ = -1;              // màn (Q) đang lấy bản đồ làm nền, -1 = không
    private static int[] row = new int[0];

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

    /** Dàn một hàng 320 điểm (từ src[off]) thành hàng rộng hơn ghi vào out[outOff]. */
    private static void spread(int[] src, int off, int[] out, int outOff, Gap[] gaps) {
        int s = 0, d = outOff;
        for (Gap g : gaps) {
            int n = g.at - s;
            System.arraycopy(src, off + s, out, d, n);
            d += n;
            s = g.at;
            int period = Math.max(1, 2 * g.strip);
            for (int i = 0; i < g.add; i++) {
                int k = i % period;             // lặp kiểu gương để không lộ đường nối
                int back = k < g.strip ? k : period - 1 - k;
                out[d++] = src[off + g.at - 1 - back];
            }
        }
        System.arraycopy(src, off + s, out, d, BASE - s);
    }

    /** Ghép một thanh HUD lên màn hình. */
    public static boolean panel(Graphics g, Image src, int sx, int sy, int w, int h,
                                int dx, int dy, int anchor) {
        if (w != BASE || extra() <= 0 || sx != 0 || dx != 0
                || sy < 0 || sy + h > src.getHeight()) {
            return plain(g, src, sx, sy, w, h, dx, dy, anchor);
        }
        Image dst = g.hostTarget();
        int[] in = src.hostPixels(), out = dst.hostPixels();
        for (int y = 0; y < h; y++) {
            int ty = dy + y;
            if (ty < 0 || ty >= dst.getHeight()) continue;
            spread(in, (sy + y) * src.getWidth(), out, ty * dst.getWidth(), gapsFor(h, dy, y));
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
        return plain(g, map, sx + shift, sy, w - shift, h, dx, dy, anchor);
    }

    /** Màn hiện tại có phải bảng đè lên bản đồ đang chơi (tạm dừng, tùy chọn trong trận...) không. */
    private static boolean overMap() {
        if (GameState.getByte("v", 1) != 0 || GameState.getInt("c", -1) == -1) return false;
        short[] offsets = GameState.getShorts("a");
        byte[] table = GameState.getBytes("a");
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
        if (onMap && lastGame != null && lastGame.length == dst.getWidth() * dst.getHeight()) {
            overlay(src, dst);
        } else {
            centre(src, dst, h);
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
        int[] in = src.hostPixels(), out = dst.hostPixels();
        int dw = dst.getWidth(), left = extra() / 2, right = dw - BASE - left;
        boolean[] bubble = GameState.getByte("Q", -1) == 17
                ? bubbleRows(in, src.getWidth(), h) : null;
        int middle = h / 2 * src.getWidth();     // màn phủ giấy da kín (trợ giúp, bản đồ nhỏ...)
        boolean paperScreen = isPaper(in[middle]) && isPaper(in[middle + BASE - 1]);
        for (int y = 0; y < h && y < dst.getHeight(); y++) {
            int s = y * src.getWidth(), d = y * dw;
            System.arraycopy(in, s, out, d + left, BASE);
            if (paperScreen && y >= 12) {
                for (int i = 0; i < left; i++) out[d + i] = in[middle + BASE - 1];
                for (int i = 0; i < right; i++) out[d + left + BASE + i] = in[middle + BASE - 1];
            } else if (isPaper(in[s]) && isPaper(in[s + BASE - 1])) {
                extendPaper(in, s, out, d, left, right);
            } else if (bubble != null && bubble[y]) {
                for (int i = 0; i < left; i++) out[d + left - 1 - i] = in[s + pingPong(i, 36)];
                for (int i = 0; i < right; i++) {
                    out[d + left + BASE + i] = in[s + BASE - 1 - pingPong(i, 6)];
                }
            } else {
                int skip = y >= h - ICON_BAND ? 24 : 0;
                for (int i = 0; i < left; i++) out[d + left - 1 - i] = in[s + skip + i];
                for (int i = 0; i < right; i++) out[d + left + BASE + i] = in[s + BASE - 1 - skip - i];
            }
        }
    }

    private static boolean[] bubbleRows(int[] px, int stride, int h) {
        boolean[] rows = new boolean[h];
        for (int y = 0; y < h; y++) {
            int n = 0;
            for (int x = 44; x < 312; x++) if (px[y * stride + x] == BUBBLE) n++;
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

    private static void extendPaper(int[] in, int s, int[] out, int d, int left, int right) {
        for (int i = 0; i < left; i++) out[d + left - 1 - i] = in[s + edge(i)];
        for (int i = 0; i < right; i++) out[d + left + BASE + i] = in[s + edge(i)];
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
    private static boolean isPaper(int argb) {
        int r = argb >> 16 & 255, g = argb >> 8 & 255, b = argb & 255;
        return r >= 168 && r <= 200 && g >= 153 && g <= 188 && b >= 62 && b <= 87
                && r - g >= 8 && r - g <= 20;
    }

    /** Bảng đè lên bản đồ: hai bên lấy từ khung trận gần nhất, thanh trên/dưới dàn như trong trận. */
    private static void overlay(Image src, Image dst) {
        int[] in = src.hostPixels(), out = dst.hostPixels();
        int dw = dst.getWidth(), dh = dst.getHeight();
        int left = extra() / 2, right = dw - BASE - left;
        System.arraycopy(lastGame, 0, out, 0, out.length);
        int top = GameState.getInt("ba", 22), bottom = GameState.getInt("aZ", 22);
        top = Math.max(0, Math.min(48, top));
        bottom = Math.max(0, Math.min(86, bottom));
        if (row.length != dw) row = new int[dw];
        boolean panel = true;                   // còn đang ở trong tấm bảng thoại phía trên
        for (int y = 0; y < dh; y++) {
            int s = y * src.getWidth(), d = y * dw;
            if (y >= dh - bottom) {
                spread(in, s, out, d, gapsFor(bottom, dh - bottom, y - (dh - bottom)));
                continue;
            }
            boolean hud = y < top && sameStart(in, s, lastGame, d);
            int edgeColour = in[s + BASE - 1];
            panel &= !hud && (isPaper(edgeColour) || isRope(edgeColour));
            if (hud) {
                spread(in, s, out, d, gapsFor(top, 0, y));
            } else {
                System.arraycopy(in, s, out, d + left, BASE);
                if (panel) extendPaper(in, s, out, d, left, right);
            }
        }
    }

    /** Đầu hàng còn giống thanh tài nguyên của khung trận (không bị bảng thoại che). */
    private static boolean sameStart(int[] buffer, int s, int[] game, int d) {
        int same = 0;
        for (int x = 0; x < 40; x++) if (buffer[s + x] == game[d + x]) same++;
        return same >= 36;
    }

    /** Màn logo/tiêu đề: canh giữa, hai bên soi gương phần rìa. */
    public static void splash(Graphics g, Image src, int x, int y, int anchor) {
        if (extra() <= 0) {
            g.drawImage(src, x, y, anchor);
            return;
        }
        Image dst = g.hostTarget();
        int[] in = src.hostPixels(), out = dst.hostPixels();
        int dw = dst.getWidth(), left = extra() / 2, right = dw - BASE - left;
        for (int yy = 0; yy < dst.getHeight() && yy < src.getHeight(); yy++) {
            int s = yy * src.getWidth(), d = yy * dw;
            for (int i = 0; i < left; i++) out[d + left - 1 - i] = in[s + i];
            System.arraycopy(in, s, out, d + left, BASE);
            for (int i = 0; i < right; i++) out[d + left + BASE + i] = in[s + BASE - 1 - i];
        }
    }

    /** Giữ lại khung trận gần nhất (làm nền hai bên cho bảng tạm dừng) rồi vẽ thêm nút cảm ứng. */
    static void afterPaint(Image screen) {
        if (GameState.getByte("v", 0) != 1) return;
        mapQ = -1;
        int[] px = screen.hostPixels();
        if (lastGame == null || lastGame.length != px.length) lastGame = new int[px.length];
        System.arraycopy(px, 0, lastGame, 0, px.length);
        drawButtons(screen);
    }

    /** Hai nút trong chỗ trống của thanh dưới nên không che khu vực chơi. */
    private static void drawButtons(Image screen) {
        if (extra() <= 0 || GameState.getByte("w", 0) > 1 || GameState.getInt("aZ", 22) != 22
                || GameState.modOpen()) {
            return;
        }
        Graphics g = screen.getGraphics();
        g.setFont(Font.getFont(0, 1, 8));
        button(g, Touch.SPEED_X, screen.getHeight() - 18, "x" + GameState.modSpeed());
        button(g, Touch.MOD_X, screen.getHeight() - 18, "mod");
    }

    private static void button(Graphics g, int x, int y, String label) {
        g.setColor(0x6A5624);
        g.fillRect(x + 1, y, Touch.BUTTON_W - 2, 16);
        g.fillRect(x, y + 1, Touch.BUTTON_W, 14);
        g.setColor(0xE4D47C);
        g.fillRect(x + 2, y + 2, Touch.BUTTON_W - 4, 12);
        g.setColor(0x2E1A01);
        g.drawString(label, x + (Touch.BUTTON_W - g.getFont().stringWidth(label)) / 2, y, 20);
    }
}
