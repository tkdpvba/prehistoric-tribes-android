package javax.microedition.lcdui;

import vn.bolac.host.PixelFont;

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
        for (int yy = y0; yy < y1; yy++) {
            int row = yy * dst.w;
            java.util.Arrays.fill(dst.px, row + x0, row + x1, color);
        }
    }

    public void drawRect(int x, int y, int width, int height) {
        if (width < 0 || height < 0) return;
        fillRect(x, y, width + 1, 1);
        fillRect(x, y + height, width + 1, 1);
        fillRect(x, y, 1, height + 1);
        fillRect(x + width, y, 1, height + 1);
    }

    private void plot(int x, int y, int argb) {
        if (x < clipX || y < clipY || x >= clipX + clipW || y >= clipY + clipH) return;
        if (x < 0 || y < 0 || x >= dst.w || y >= dst.h) return;
        dst.px[y * dst.w + x] = argb;
    }

    public void drawLine(int x1, int y1, int x2, int y2) {
        int dx = Math.abs(x2 - x1), dy = -Math.abs(y2 - y1);
        int sx = x1 < x2 ? 1 : -1, sy = y1 < y2 ? 1 : -1;
        int err = dx + dy;
        while (true) {
            plot(x1, y1, color);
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
        for (int y = y0; y < y1; y++) {
            int v = y - dy;
            int di = y * dst.w + x0;
            for (int x = x0; x < x1; x++, di++) {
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
                int s = src.px[(ys + sy) * src.w + xs + sx];
                int a = s >>> 24;
                if (a == 255) dst.px[di] = s;
                else if (a != 0) dst.px[di] = blend(dst.px[di], s, a);
            }
        }
    }

    private static int blend(int d, int s, int a) {
        int ia = 255 - a;
        int r = (((s >> 16) & 255) * a + ((d >> 16) & 255) * ia) / 255;
        int g = (((s >> 8) & 255) * a + ((d >> 8) & 255) * ia) / 255;
        int b = ((s & 255) * a + (d & 255) * ia) / 255;
        return 0xFF000000 | (r << 16) | (g << 8) | b;
    }

    public void drawString(String s, int x, int y, int anchor) {
        PixelFont f = PixelFont.get();
        int w = f.stringWidth(s);
        int ax = anchorX(x, w, anchor);
        int ay = y;
        if ((anchor & BASELINE) != 0) ay = y - f.ascent();
        else if ((anchor & BOTTOM) != 0) ay = y - f.height();
        for (int i = 0; i < s.length(); i++) {
            PixelFont.Glyph gl = f.glyph(s.charAt(i));
            for (int gy = 0; gy < gl.h; gy++) {
                for (int gx = 0; gx < gl.w; gx++) {
                    if (gl.bit(gx, gy)) plot(ax + gl.x + gx, ay + gl.y + gy, color);
                }
            }
            ax += gl.advance;
        }
    }
}
