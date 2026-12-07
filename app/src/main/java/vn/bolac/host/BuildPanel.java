package vn.bolac.host;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import javax.microedition.lcdui.Graphics;
import javax.microedition.lcdui.Image;

/**
 * Bảng xây dựng cảm ứng. Bên trái: danh sách công trình (ảnh nhỏ + tên), chạm để chọn.
 * Bên phải, ngăn bằng một vạch: ảnh lớn, tên, mô tả, giá của công trình đang chọn; nút ✓ (trái)
 * và ✗ (phải) nâng cao hơn mép dưới cho dễ bấm.
 * Bên dưới vẫn là danh sách công trình của game (game xử lý việc chọn và xây), bảng này chỉ vẽ đè
 * lên và đổi mục đang chọn. Ảnh lấy từ đồ họa gốc (tools/make_ui.py, buildings()).
 */
public final class BuildPanel {
    private static final int COLUMNS = 2, CELL_W = 103, CELL_H = 27, STEP_X = 106, STEP_Y = 29;
    private static final int LIST_X = 8, LIST_Y = 42, DIVIDER = 222, RIGHT_X = 228;
    static final int BUTTON_Y_FROM_BOTTOM = 50;          // trước đây 33: nâng lên 17 điểm

    private static String[] names, notes;
    private static volatile boolean preloaded;

    private BuildPanel() {}

    /** Game đang ở danh sách công trình có thể xây. */
    public static boolean shown() {
        if (GameState.getByte("v", 0) != 1 || GameState.getByte("w", 0) != 2) return false;
        boolean[] modes = GameState.getBooleans("a");
        return modes != null && modes.length > 6 && modes[6];
    }

    /**
     * Loại công trình (0..11) của một mục trong danh sách xây: mã mục chính là cột của công trình
     * trong bảng 138 (tên ở bảng chữ cùng số: 2 lều, 4 bếp, 6 kho...).
     */
    static int kind(int code) {
        return code;
    }

    /** Giải mã trước chữ và ảnh để lần mở bảng đầu tiên không bị khựng. Gọi trên luồng vẽ. */
    static void preload() {
        if (preloaded) return;
        preloaded = true;
        load();
        for (int i = 0; i < 12; i++) {
            Hud.art("bld_" + i);
            Hud.art("bt_" + i);
        }
    }

    /** Vẽ bảng và thêm các vùng chạm. "icons": hình gỗ, đá, xương cắt từ thanh tài nguyên. */
    static void draw(Image screen, Graphics g, Image[] icons, ArrayList<Hud.Button> list) {
        short[] codes = GameState.getWords("r");
        int count = Math.min(12, GameState.getByte("ar", 0));
        if (codes == null || count <= 0) return;
        preload();
        int w = screen.getWidth(), h = screen.getHeight();
        int selected = Math.max(0, Math.min(count - 1, GameState.getByte("as", 0)));

        g.setColor(0x2D1804);
        g.fillRect(0, 22, w, h - 22);
        g.setColor(0x8A6A22);
        g.fillRect(2, 24, w - 4, h - 26);
        g.setColor(0xC2B651);
        g.fillRect(5, 27, w - 10, h - 32);
        text(g, "Chọn Công Trình", DIVIDER / 2 + 2, 27, 0xFFFFFF, Graphics.HCENTER);

        // danh sách bên trái
        for (int i = 0; i < count; i++) {
            int x = LIST_X + (i % COLUMNS) * STEP_X;
            int y = LIST_Y + (i / COLUMNS) * STEP_Y;
            boolean on = i == selected;
            g.setColor(on ? 0xFFE04A : 0x2D1804);
            g.fillRect(x, y, CELL_W, CELL_H);
            g.setColor(on ? 0xA0521C : 0x8A6A22);
            g.fillRect(x + 2, y + 2, CELL_W - 4, CELL_H - 4);
            Image thumb = Hud.art("bt_" + clampKind(kind(codes[i])));
            g.drawImage(thumb, x + 3 + (27 - thumb.getWidth()) / 2,
                    y + (CELL_H - thumb.getHeight()) / 2, Graphics.TOP | Graphics.LEFT);
            ArrayList<String> rows = wrap(name(codes[i]), CELL_W - 36, 2);
            int ty = y + (CELL_H - rows.size() * 11) / 2 - 2;
            for (String row : rows) {
                text(g, row, x + 33, ty, on ? 0xFFE04A : 0xFFFFFF, Graphics.LEFT);
                ty += 11;
            }
            list.add(new Hud.Button(Hud.PICK + i, "pick" + i, x, y, CELL_W, CELL_H));
        }

        // vạch ngăn
        g.setColor(0x8A6A22);
        g.fillRect(DIVIDER, 30, 3, h - 40);
        g.setColor(0x2D1804);
        g.fillRect(DIVIDER + 1, 30, 1, h - 40);

        // thông tin bên phải
        int code = codes[selected];
        int right = w - 8, mid = (RIGHT_X + right) / 2;
        g.setColor(0xB0A246);
        g.fillRect(RIGHT_X, 32, right - RIGHT_X, 72);
        Image big = Hud.art("bld_" + clampKind(kind(code)));
        g.drawImage(big, mid - big.getWidth() / 2, 68 - big.getHeight() / 2,
                Graphics.TOP | Graphics.LEFT);
        text(g, name(code), mid, 106, 0xFFE04A, Graphics.HCENTER);
        int y = 121;
        for (String line : wrap(note(code), right - RIGHT_X - 4, 4)) {
            text(g, line, mid, y, 0xFFFFFF, Graphics.HCENTER);
            y += 13;
        }
        costs(g, icons, code, mid, h - BUTTON_Y_FROM_BOTTOM - 15);

        int by = h - BUTTON_Y_FROM_BOTTOM;
        list.add(new Hud.Button(Hud.BUILD_OK, "ok", RIGHT_X + 8, by, 36, 30));
        list.add(new Hud.Button(Hud.BUILD_CANCEL, "cancel", right - 44, by, 36, 30));
    }

    private static int clampKind(int kind) {
        return Math.max(0, Math.min(11, kind));
    }

    /** Giá xây, canh giữa quanh "mid"; số đỏ = đang thiếu. */
    private static void costs(Graphics g, Image[] icons, int code, int mid, int y) {
        short[][] store = GameState.getShortTable("a");
        GameFont font = GameFont.ui();
        int total = 0;
        for (int res = 0; res < 3; res++) {
            int need = GameState.table(138, (10 + res) * 26 + code) & 255;
            if (need > 0) total += icons[res].getWidth() + 3 + font.stringWidth("" + need) + 12;
        }
        int x = mid - (total - 12) / 2;
        for (int res = 0; res < 3; res++) {
            int need = GameState.table(138, (10 + res) * 26 + code) & 255;
            if (need == 0) continue;
            boolean enough = store == null || store[0][GameState.table(146, res + 2)] >= need;
            g.drawImage(icons[res], x, y, Graphics.TOP | Graphics.LEFT);
            x += icons[res].getWidth() + 3;
            text(g, String.valueOf(need), x, y, enough ? 0xFFFFFF : 0xFF5040, Graphics.LEFT);
            x += font.stringWidth(String.valueOf(need)) + 12;
        }
    }

    private static void text(Graphics g, String s, int x, int y, int colour, int anchor) {
        g.setColor(colour);
        g.hostOutlinedString(GameFont.ui(), s, x, y, anchor | Graphics.TOP);
    }

    private static ArrayList<String> wrap(String text, int width, int most) {
        ArrayList<String> rows = new ArrayList<String>();
        StringBuilder row = new StringBuilder();
        for (String word : text.split(" ")) {
            if (row.length() > 0 && GameFont.ui().stringWidth(row + " " + word) > width) {
                rows.add(row.toString());
                row.setLength(0);
                if (rows.size() == most) return rows;
            }
            if (row.length() > 0) row.append(' ');
            row.append(word);
        }
        if (row.length() > 0 && rows.size() < most) rows.add(row.toString());
        return rows;
    }

    static String name(int code) {
        load();
        return code >= 0 && code < names.length ? names[code] : "";
    }

    private static String note(int code) {
        return code >= 0 && code < notes.length ? notes[code] : "";
    }

    /** Tên và mô tả công trình, đọc từ đúng file chữ mà game dùng. */
    private static synchronized void load() {
        if (names == null) names = read("0/s");
        if (notes == null) notes = read("0/t");
    }

    private static String[] read(String asset) {
        try {
            InputStream in = Runtime2d.host.openAsset(asset);
            if (in == null) throw new IOException("thieu " + asset);
            ByteArrayOutputStream all = new ByteArrayOutputStream();
            byte[] buf = new byte[4096];
            for (int n = in.read(buf); n > 0; n = in.read(buf)) all.write(buf, 0, n);
            in.close();
            return new String(all.toByteArray(), "UTF-8").split("\\|", -1);
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }
}
