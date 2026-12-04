package vn.bolac.host;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import javax.microedition.lcdui.Graphics;
import javax.microedition.lcdui.Image;

/**
 * Bảng xây dựng cảm ứng: hiện hết công trình một lần, chạm một ô để xem thông tin, nút ✓ ở giữa.
 * Bên dưới vẫn là danh sách công trình của game (dùng nút xây của game để vào), bảng này chỉ vẽ đè
 * lên và đổi mục đang chọn.
 */
final class BuildPanel {
    private static final int COLUMNS = 4, CELL_W = 99, CELL_H = 30, GAP = 4;
    private static final int LEFT_EDGE = 9, GRID_Y = 44, INFO_Y = 146;

    private static String[] names, notes;

    private BuildPanel() {}

    /** Game đang ở danh sách công trình có thể xây. */
    static boolean shown() {
        if (GameState.getByte("v", 0) != 1 || GameState.getByte("w", 0) != 2) return false;
        boolean[] modes = GameState.getBooleans("a");
        return modes != null && modes.length > 6 && modes[6];
    }

    /** Vẽ bảng và thêm các vùng chạm. "icons": hình gỗ, đá, xương cắt từ thanh tài nguyên. */
    static void draw(Image screen, Graphics g, Image[] icons, ArrayList<Hud.Button> list) {
        byte[] codes = GameState.getBytes("r");
        int count = Math.min(12, GameState.getByte("ar", 0));
        if (codes == null || count <= 0) return;
        load();
        int w = screen.getWidth(), h = screen.getHeight();
        int selected = Math.max(0, Math.min(count - 1, GameState.getByte("as", 0)));

        g.setColor(0x2D1804);
        g.fillRect(0, 22, w, h - 22);
        g.setColor(0x8A6A22);
        g.fillRect(2, 24, w - 4, h - 26);
        g.setColor(0xC2B651);
        g.fillRect(5, 27, w - 10, h - 32);
        text(g, "Chọn Công Trình", w / 2, 27, 0xFFFFFF, Graphics.HCENTER);

        for (int i = 0; i < count; i++) {
            int x = LEFT_EDGE + (i % COLUMNS) * (CELL_W + GAP);
            int y = GRID_Y + (i / COLUMNS) * (CELL_H + GAP);
            g.setColor(i == selected ? 0xFFE04A : 0x2D1804);
            g.fillRect(x, y, CELL_W, CELL_H);
            g.setColor(i == selected ? 0xA0521C : 0x8A6A22);
            g.fillRect(x + 2, y + 2, CELL_W - 4, CELL_H - 4);
            text(g, name(codes[i]), x + CELL_W / 2, y + 7, i == selected ? 0xFFE04A : 0xFFFFFF,
                    Graphics.HCENTER);
            list.add(new Hud.Button(Hud.PICK + i, "pick" + i, x, y, CELL_W, CELL_H));
        }

        int code = codes[selected];
        text(g, name(code), w / 2, INFO_Y, 0xFFE04A, Graphics.HCENTER);
        int y = INFO_Y + 15;
        for (String line : wrap(note(code), w - 24, 2)) {
            text(g, line, w / 2, y, 0xFFFFFF, Graphics.HCENTER);
            y += 14;
        }
        costs(g, icons, code, w);

        list.add(new Hud.Button(Hud.BUILD_CANCEL, "cancel", LEFT_EDGE, h - 33, 36, 30));
        list.add(new Hud.Button(Hud.BUILD_OK, "ok", w / 2 - 18, h - 33, 36, 30));
    }

    /** Chi phí ở góc dưới phải; số đỏ = đang thiếu. */
    private static void costs(Graphics g, Image[] icons, int code, int w) {
        short[][] store = GameState.getShortTable("a");
        int x = w - 12;
        for (int res = 2; res >= 0; res--) {
            int need = GameState.table(138, (10 + res) * 26 + code) & 255;
            if (need == 0) continue;
            String label = String.valueOf(need);
            x -= GameFont.ui().stringWidth(label);
            boolean enough = store == null || store[0][GameState.table(146, res + 2)] >= need;
            text(g, label, x, h(), enough ? 0xFFFFFF : 0xFF5040, Graphics.LEFT);
            x -= icons[res].getWidth() + 3;
            g.drawImage(icons[res], x, h(), Graphics.TOP | Graphics.LEFT);
            x -= 12;
        }
    }

    private static int h() {
        return Runtime2d.height() - 24;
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
