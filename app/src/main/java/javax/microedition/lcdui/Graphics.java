package javax.microedition.lcdui;

import vn.bolac.host.Screen16x9;

import vn.bolac.host.GameFont;

public class Graphics {
    public static final int HCENTER = 1, VCENTER = 2, LEFT = 4, RIGHT = 8, TOP = 16, BOTTOM = 32, BASELINE = 64;

    private final Image dst;
    private int clipX, clipY, clipW, clipH;
    private int color = 0xFF000000;
    private Font font = Font.getFont(0, 0, 0);

    Graphics(Image dst) {
        this.dst = dst;
        clipW = dst.w;
        clipH = dst.h;
    }

    public Image hostTarget() { return dst; }

    public void setColor(int rgb) { color = 0xFF000000 | (rgb & 0xFFFFFF); }

    public void setColor(int r, int g, int b) {
        if (((r | g | b) & ~255) != 0) throw new IllegalArgumentException();
        color = 0xFF000000 | (r << 16) | (g << 8) | b;
    }

    public Font getFont() { return font; }
    public void setFont(Font f) { font = f == null ? Font.getFont(0, 0, 0) : f; }

    public int getClipX() { return clipX; }
    public int getClipY() { return clipY; }
    public int getClipWidth() { return clipW; }
    public int getClipHeight() { return clipH; }

    public void setClip(int x, int y, int width, int height) {
        clipX = x;
        clipY = y;
        clipW = Math.max(0, width);
        clipH = Math.max(0, height);
    }

    public void fillRect(int x, int y, int width, int height) {
        if (width <= 0 || height <= 0) return;
        int x0 = Math.max(Math.max(x, clipX), 0);
        int y0 = Math.max(Math.max(y, clipY), 0);
        int x1 = Math.min(Math.min(x + width, clipX + clipW), dst.w);
        int y1 = Math.min(Math.min(y + height, clipY + clipH), dst.h);
        if (x1 <= x0) return;
        int s = dst.s, stride = dst.w * s;
        for (int yy = y0 * s; yy < y1 * s; yy++) {
            int row = yy * stride;
            java.util.Arrays.fill(dst.px, row + x0 * s, row + x1 * s, color);
        }
    }

    /**
     * Phủ tối một vùng bằng hoa văn điểm đen (5/8 điểm ảnh vật lý). Vẽ lại nhiều lần cho cùng
     * một kết quả, vì game không vẽ lại nền của mọi ô ở mỗi khung hình. Chu kỳ 2x4 điểm ảnh
     * nên vẫn khớp khi game cuộn bộ đệm (66 điểm ngang, 48 điểm dọc).
     */
    public void hostShade(int x, int y, int width, int height) {
        int x0 = Math.max(Math.max(x, clipX), 0);
        int y0 = Math.max(Math.max(y, clipY), 0);
        int x1 = Math.min(Math.min(x + width, clipX + clipW), dst.w);
        int y1 = Math.min(Math.min(y + height, clipY + clipH), dst.h);
        if (x1 <= x0) return;
        int s = dst.s, stride = dst.w * s;
        for (int yy = y0 * s; yy < y1 * s; yy++) {
            for (int xx = x0 * s; xx < x1 * s; xx++) {
                if (((xx + yy) & 1) == 0 || (yy & 3) == 0) dst.px[yy * stride + xx] = 0xFF000000;
            }
        }
    }

    public void drawRect(int x, int y, int width, int height) {
        if (width < 0 || height < 0) return;
        fillRect(x, y, width + 1, 1);
        fillRect(x, y + height, width + 1, 1);
        fillRect(x, y, 1, height + 1);
        fillRect(x + width, y, 1, height + 1);
    }

    public void drawLine(int x1, int y1, int x2, int y2) {
        int dx = Math.abs(x2 - x1), dy = -Math.abs(y2 - y1);
        int sx = x1 < x2 ? 1 : -1, sy = y1 < y2 ? 1 : -1;
        int err = dx + dy;
        while (true) {
            fillRect(x1, y1, 1, 1);
            if (x1 == x2 && y1 == y2) break;
            int e2 = 2 * err;
            if (e2 >= dy) { err += dy; x1 += sx; }
            if (e2 <= dx) { err += dx; y1 += sy; }
        }
    }

    public void drawImage(Image img, int x, int y, int anchor) {
        int ax = anchorX(x, img.w, anchor);
        int ay = anchorY(y, img.h, anchor);
        blit(img, 0, 0, img.w, img.h, 0, ax, ay);
    }

    public void drawRegion(Image src, int xs, int ys, int width, int height, int transform,
                           int xd, int yd, int anchor) {
        if (src == dst) throw new IllegalArgumentException("nguon trung dich");
        if (xs < 0 || ys < 0 || width < 0 || height < 0 || xs + width > src.w || ys + height > src.h) {
            throw new IllegalArgumentException("vung ngoai anh");
        }
        boolean swap = transform >= 4;
        int ow = swap ? height : width;
        int oh = swap ? width : height;
        blit(src, xs, ys, width, height, transform, anchorX(xd, ow, anchor), anchorY(yd, oh, anchor));
    }

    private static int anchorX(int x, int w, int anchor) {
        if ((anchor & HCENTER) != 0) return x - w / 2;
        if ((anchor & RIGHT) != 0) return x - w;
        return x;
    }

    private static int anchorY(int y, int h, int anchor) {
        if ((anchor & VCENTER) != 0) return y - h / 2;
        if ((anchor & (BOTTOM | BASELINE)) != 0) return y - h;
        return y;
    }

    private void blit(Image src, int xs, int ys, int w, int h, int transform, int dx, int dy) {
        boolean swap = transform >= 4;
        int ow = swap ? h : w;
        int oh = swap ? w : h;
        int x0 = Math.max(Math.max(dx, clipX), 0);
        int y0 = Math.max(Math.max(dy, clipY), 0);
        int x1 = Math.min(Math.min(dx + ow, clipX + clipW), dst.w);
        int y1 = Math.min(Math.min(dy + oh, clipY + clipH), dst.h);
        if (x1 <= x0 || y1 <= y0) return;
        if (src.s == dst.s && transform == 0) {
            copy(src, xs + x0 - dx, ys + y0 - dy, x0, y0, x1 - x0, y1 - y0);
            return;
        }
        if (src.s != 1 && src.s != dst.s) throw new IllegalStateException("mat do anh khong khop");
        int s = dst.s, stride = dst.w * s;
        if (src.s == 1 && s == 3 && Screen16x9.SMOOTH_SPRITES) {
            blitSmooth(src, xs, ys, w, h, transform, dx, dy, x0, y0, x1, y1);
            return;
        }
        for (int y = y0; y < y1; y++) {
            int v = y - dy;
            for (int x = x0; x < x1; x++) {
                int u = x - dx;
                int sx, sy;
                switch (transform) {
                    case 1: sx = u;         sy = h - 1 - v; break; // MIRROR_ROT180
                    case 2: sx = w - 1 - u; sy = v;         break; // MIRROR
                    case 3: sx = w - 1 - u; sy = h - 1 - v; break; // ROT180
                    case 4: sx = v;         sy = u;         break; // MIRROR_ROT270
                    case 5: sx = v;         sy = h - 1 - u; break; // ROT90
                    case 6: sx = w - 1 - v; sy = u;         break; // ROT270
                    case 7: sx = w - 1 - v; sy = h - 1 - u; break; // MIRROR_ROT90
                    default: sx = u;        sy = v;         break;
                }
                if (src.s == 1) {                     // một điểm gốc thành ô s x s
                    int c = src.px[(ys + sy) * src.w + xs + sx];
                    int a = c >>> 24;
                    if (a == 0) continue;
                    int at = y * s * stride + x * s;
                    for (int j = 0; j < s; j++, at += stride) {
                        for (int i = 0; i < s; i++) {
                            dst.px[at + i] = a == 255 ? c : blend(dst.px[at + i], c, a);
                        }
                    }
                } else {                              // ảnh nét lật/xoay (hiếm): lấy theo ô
                    int from = (ys + sy) * s * src.w * s + (xs + sx) * s;
                    int at = y * s * stride + x * s;
                    for (int j = 0; j < s; j++, at += stride, from += src.w * s) {
                        for (int i = 0; i < s; i++) put(at + i, src.px[from + i]);
                    }
                }
            }
        }
    }

    /** Như vòng vẽ chính nhưng lấy từng điểm con của bản làm mịn 3x (Image.hostSmoothed). */
    private void blitSmooth(Image src, int xs, int ys, int w, int h, int transform,
                            int dx, int dy, int x0, int y0, int x1, int y1) {
        int[] hi = src.hostSmoothed(xs, ys, w, h);
        boolean opaque = hi[hi.length - 1] == 1;
        int hw = w * 3, hh = h * 3, stride = dst.w * 3;
        int[] out = dst.px;
        if (transform == 0) {                              // trường hợp thường gặp: không lật, không xoay
            int len = (x1 - x0) * 3;
            int u0 = x0 * 3 - dx * 3;
            for (int y = y0 * 3; y < y1 * 3; y++) {
                int from = (y - dy * 3) * hw + u0, to = y * stride + x0 * 3;
                if (opaque) {
                    System.arraycopy(hi, from, out, to, len);
                    continue;
                }
                for (int i = 0; i < len; i++) {
                    int c = hi[from + i];
                    int a = c >>> 24;
                    if (a == 255) out[to + i] = c;
                    else if (a != 0) out[to + i] = blend(out[to + i], c, a);
                }
            }
            return;
        }
        for (int y = y0 * 3; y < y1 * 3; y++) {
            int v = y - dy * 3;
            int row = y * stride;
            for (int x = x0 * 3; x < x1 * 3; x++) {
                int u = x - dx * 3;
                int sx, sy;
                switch (transform) {
                    case 1: sx = u;          sy = hh - 1 - v; break;
                    case 2: sx = hw - 1 - u; sy = v;          break;
                    case 3: sx = hw - 1 - u; sy = hh - 1 - v; break;
                    case 4: sx = v;          sy = u;          break;
                    case 5: sx = v;          sy = hh - 1 - u; break;
                    case 6: sx = hw - 1 - v; sy = u;          break;
                    case 7: sx = hw - 1 - v; sy = hh - 1 - u; break;
                    default: sx = u;         sy = v;          break;
                }
                int c = hi[sy * hw + sx];
                int a = c >>> 24;
                if (a == 0) continue;
                out[row + x] = a == 255 ? c : blend(out[row + x], c, a);
            }
        }
    }

    /** Chép thẳng giữa hai ảnh cùng mật độ. */
    private void copy(Image src, int xs, int ys, int x, int y, int w, int h) {
        int s = dst.s, from = ys * s * src.w * s + xs * s, to = y * s * dst.w * s + x * s;
        int[] in = src.px, out = dst.px;
        for (int j = 0; j < h * s; j++, from += src.w * s, to += dst.w * s) {
            for (int i = 0; i < w * s; i++) {
                int c = in[from + i];
                int a = c >>> 24;
                if (a == 255) out[to + i] = c;
                else if (a != 0) out[to + i] = blend(out[to + i], c, a);
            }
        }
    }

    private void put(int at, int c) {
        int a = c >>> 24;
        if (a == 255) dst.px[at] = c;
        else if (a != 0) dst.px[at] = blend(dst.px[at], c, a);
    }

    private static int blend(int d, int s, int a) {
        int ia = 255 - a;
        int r = ((s >> 16) & 255) * a + ((d >> 16) & 255) * ia + 128;
        int g = ((s >> 8) & 255) * a + ((d >> 8) & 255) * ia + 128;
        int b = (s & 255) * a + (d & 255) * ia + 128;
        r = (r + (r >> 8)) >> 8;                           // chia 255 làm tròn, không dùng phép chia
        g = (g + (g >> 8)) >> 8;
        b = (b + (b >> 8)) >> 8;
        return 0xFF000000 | (r << 16) | (g << 8) | b;
    }

    public void drawString(String s, int x, int y, int anchor) {
        text(GameFont.ui(), s, x, y, anchor, color, false);
    }

    /** Chữ có viền tối và bóng đổ, ruột theo màu đang chọn. */
    public void hostOutlinedString(GameFont font, String s, int x, int y, int anchor) {
        text(font, s, x, y, anchor, 0xFF000000, true);
        text(font, s, x, y, anchor, color, false);
    }

    private void text(GameFont f, String str, int x, int y, int anchor, int argb, boolean edge) {
        int ax = anchorX(x, f.stringWidth(str), anchor);
        int ay = y;
        if ((anchor & BASELINE) != 0) ay = y - f.ascent();
        else if ((anchor & BOTTOM) != 0) ay = y - f.height();
        int s = dst.s;
        int x0 = Math.max(clipX, 0) * s, y0 = Math.max(clipY, 0) * s;
        int x1 = Math.min(clipX + clipW, dst.w) * s, y1 = Math.min(clipY + clipH, dst.h) * s;
        if (edge) {                                    // bóng đổ xuống dưới cho nổi chữ
            f.render(dst.px, dst.w * s, x0, y0, x1, y1, str, ax * s, ay * s + s, argb, true);
        }
        f.render(dst.px, dst.w * s, x0, y0, x1, y1, str, ax * s, ay * s, argb, edge);
    }
}
