package vn.bolac.host;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.HashMap;
import javax.microedition.lcdui.Graphics;
import javax.microedition.lcdui.Image;

/**
 * Giao diện cảm ứng vẽ đè lên khung hình: thanh tài nguyên có ngày giờ, các nút mới, nút ✓ ✗ lớn,
 * thông báo giữa màn hình. Danh sách nút của khung vừa vẽ cũng chính là vùng nhận chạm.
 */
public final class Hud {
    /** Một nút trên màn hình (tọa độ logic). */
    static final class Button {
        final int id, x, y, w, h;
        final String art;

        Button(int id, String art, int x, int y, int w, int h) {
            this.id = id;
            this.art = art;
            this.x = x;
            this.y = y;
            this.w = w;
            this.h = h;
        }

        boolean contains(int px, int py) {
            return px >= x - 1 && px < x + w + 1 && py >= y - 1 && py < y + h + 1;
        }
    }

    static final int OK = 1, CANCEL = 2, LEFT = 3, RIGHT = 4, GEAR = 5, SPEED = 6, BUILD = 7,
            RALLY = 8, ALARM = 9, INFO = 10, MAP = 11, PLACE_OK = 12, PLACE_CANCEL = 13, MENU = 14,
            NEXT = 15, BUILD_OK = 16, BUILD_CANCEL = 17, MINUS = 18, PLUS = 19, ARMS = 20, MINI = 21,
            PICK = 100;
    // hàng nút bên phải: dưới bảng thông tin người đang chọn (cao tới y = 48) để không đè chữ
    /** Hàng nút bên phải đứng yên dưới bản đồ cỡ đầy đủ, nên bấm nút bản đồ nhiều lần không bị trượt chỗ. */
    private static int gearY() { return 98 + (Minimap.panelTop() - BAR); }   // ngay dưới khung bản đồ nhỏ (đáy khung ở y = 95)

    private static final int SIZE = 30, CORNER_W = 36;       // nút ✓ ✗ và nút góc dưới
    private static final int SMALL = 24;                     // nút cài đặt, tua, xây, báo động...
    private static final int MSG = 38;                       // thanh dưới khi có thông báo (Phát hiện địch, dân chết...)
    private static final int BAR = 22;                       // chiều cao thanh trên / dưới
    private static final int WHITE = 0xFFFFFF, YELLOW = 0xFFE04A;
    private static final int PAUSED = 27;                    // màn "Đã tạm dừng"
    private static final int STORY = 17, TALK = 18;          // cốt truyện, hội thoại
    private static final int HELP = 15;                      // trang trợ giúp (trang cuối có thể rất ngắn)
    private static final int SPEECH = 20;                    // lời thoại trong trận: game có khung riêng
    private static final int CARD_W = 240;                   // bề rộng bảng thông báo
    // game cho người lớn bên mình thêm 1 tuổi sau mỗi 500 nhịp (4 nhịp x 125, khoảng 1 phút ở x1)
    static final int TICKS_PER_YEAR = 500;
    private static final String[] INFO_NAMES = {"Tin: Tất Cả", "Tin: Đã Chọn", "Tin: Không Có"};
    // vị trí biểu tượng trên thanh tài nguyên của game sau khi dàn ra 426 điểm: {x, rộng}
    private static final int[][] ICONS = {{2, 12}, {125, 13}, {203, 15}, {286, 15}, {365, 13}};
    private static final int ICON_H = 13;

    private static final HashMap<String, Image> art = new HashMap<String, Image>();
    private static volatile Button[] buttons = new Button[0];
    private static volatile Button pressed;
    private static volatile String toast;
    private static volatile long toastUntil;
    private static volatile int ringX = -1, ringY;

    private Hud() {}

    static Button hit(int x, int y) {
        for (Button b : buttons) {
            if (b.contains(x, y)) return b;
        }
        return null;
    }

    static void press(Button b) { pressed = b; }

    /** Các dòng chữ của màn menu đang hiện (cho kiểm thử). */
    public static String[] menuLines() {
        return Text.lines();
    }

    /** Khung bóng công trình / cờ đang đặt (cho kiểm thử). */
    public static int[] ghostBox() {
        return ghost();
    }

    /** Câu thông báo ngắn gần nhất (cho kiểm thử). */
    public static String lastToast() {
        return toast;
    }

    static void toast(String text) {
        toast = text;
        toastUntil = System.currentTimeMillis() + 1800;
    }

    /** Vòng báo hiệu đã giữ đủ lâu để quét chọn; x < 0 = tắt. */
    static void ring(int x, int y) {
        ringX = x;
        ringY = y;
    }

    /** Dùng cho kiểm thử: tên và tâm các nút đang hiện. */
    public static String describe() {
        StringBuilder out = new StringBuilder();
        for (Button b : buttons) {
            out.append(b.art).append('@').append(b.x + b.w / 2).append(',')
                    .append(b.y + b.h / 2).append(' ');
        }
        return out.toString();
    }

    private static final boolean NO_HUD = System.getProperty("tribes.nohud") != null;

    static void draw(Image screen) {
        ArrayList<Button> list = new ArrayList<Button>();
        int v = GameState.getByte("v", -1);
        // màn logo, hoặc menu hack đang mở (tự vẽ và tự nhận chạm)
        if (v < 0 || screen.getWidth() <= 320 || GameState.modOpen()) {
            buttons = new Button[0];
            return;
        }
        Graphics g = screen.getGraphics();
        int[] clean = NO_HUD ? screen.hostPixels().clone() : null;   // chép cả khung hình chỉ để so sánh khi kiểm thử
        if (v == 1) {
            inGame(screen, g, list);
        } else {
            menu(screen, g, list);
        }
        if (NO_HUD) {
            System.arraycopy(clean, 0, screen.hostPixels(), 0, clean.length);
            buttons = list.toArray(new Button[list.size()]);
            return;
        }
        for (Button b : list) {
            if (b.id < PICK && b.id != MINI) paint(g, b);           // ô công trình đã được bảng xây tự vẽ
        }
        decorate(g, list);
        buttons = list.toArray(new Button[list.size()]);
    }

    private static Image[] costIcons;

    private static void inGame(Image screen, Graphics g, ArrayList<Button> list) {
        int w = screen.getWidth(), h = screen.getHeight();
        int mode = GameState.getByte("w", 0);
        int top = GameState.getInt("ba", BAR), bottom = GameState.getInt("aZ", BAR);
        BuildPanel.preload();
        if (BuildPanel.shown()) {
            topBar(screen, g, true);
            if (costIcons == null) {                     // gỗ, đá, xương: cắt một lần rồi giữ lại
                Image[] cost = new Image[3];
                for (int i = 0; i < 3; i++) {
                    int at = 195 + i * 53, wide = ICONS[i + 2][1];
                    cost[i] = Image.createImage(wide, ICON_H);
                    cost[i].getGraphics().drawRegion(screen, at, 2, wide, ICON_H, 0, 0, 0, 20);
                }
                costIcons = cost;
            }
            BuildPanel.draw(screen, g, costIcons, list);
            return;
        }
        if (top == BAR) topBar(screen, g, false);

        if (mode <= 1) {
            // nằm dưới thanh tài nguyên để không đè lên số liệu
            // bảng nhân vật (chọn 1 dân) cao hơn thanh tài nguyên: bản đồ nhỏ và các nút bên phải dời xuống dưới bảng để khỏi che thông tin
            Minimap.setPanelTop(Math.max(BAR, top));
            int gy = gearY();
            int mt = Minimap.panelTop();
            if (Minimap.size() > 0) list.add(new Button(MINI, null, Minimap.x(w), Minimap.y(mt), Minimap.size(), Minimap.size()));
            if (!NO_HUD) Minimap.draw(screen, mt);
            list.add(new Button(GEAR, "gear", w - SMALL - 3, gy, SMALL, SMALL));
            list.add(new Button(SPEED, "speed", w - 2 * SMALL - 7, gy, SMALL, SMALL));
            String rally = GameState.getBoolean("L", false) || GameState.getBoolean("M", false)
                    ? "rally_on" : "rally";
            String alarm = GameState.getBoolean("N", false) || GameState.getBoolean("O", false)
                    ? "alarm_on" : "alarm";
            list.add(new Button(BUILD, "build", 3, 92, SMALL, SMALL));
            list.add(new Button(ALARM, alarm, 3, 121, SMALL, SMALL));
            list.add(new Button(RALLY, rally, 3, 150, SMALL, SMALL));
            list.add(new Button(INFO, "info", 3, 179, SMALL, SMALL));
            list.add(new Button(ARMS, "arms", w - SMALL - 3, gy + 29, SMALL, SMALL));
            list.add(new Button(MAP, "map", w - SMALL - 3, gy + 58, SMALL, SMALL));
            cleanHintBar(screen);
            if (bottom == BAR || bottom == MSG) ornament(screen, g);
            if (bottom == MSG) {
                // khi có thông báo, gợi ý phím "1-1" lệch sang trái hơn: xóa nốt bằng giấy trơn
                int h2 = screen.getHeight();
                for (int x = 76; x < 160; x++) column(screen, 270 + mirror(x - 76, 8), x, h2 - 18, h2);
                wipeStrayBar(screen);
            }
        }
        if (!NO_HUD) frame(g, w, h, top, bottom);
        String leftIcon = corner(screen, false), rightIcon = corner(screen, true);
        if (mode == 0) {
            // hai biểu tượng góc đã được thay bằng nút búa và bánh răng
            erase(screen, false);
            erase(screen, true);
        } else {
            addCorner(list, screen, false, leftIcon);
            addCorner(list, screen, true, rightIcon);
        }
        if (mode == 2) {
            // thanh lệnh dài hơn màn hình: hai mũi tên để cuộn
            if (GameState.getByte("ar", 0) > GameState.getInt("aV", 99)) {
                list.add(new Button(LEFT, "left", 2, h - bottom - SIZE - 2, CORNER_W, SIZE));
                list.add(new Button(RIGHT, "right", w - CORNER_W - 2, h - bottom - SIZE - 2,
                        CORNER_W, SIZE));
            }
            quantity(g, w, h - bottom - SIZE - 4, list);
        }
        if (mode == 3) placement(w, h, list);
    }

    /** Lò rèn: đang chọn một loại vũ khí thì hiện nút bớt / thêm số lượng cần rèn. */
    private static void quantity(Graphics g, int w, int y, ArrayList<Button> list) {
        int index = GameState.getByte("as", -1);
        if (!Touch.adjustable(index)) return;
        short[] codes = GameState.getWords("r"), amounts = GameState.getWords("s");
        if (codes == null || amounts == null || index >= amounts.length) return;
        int code = codes[index];
        String label = BuildPanel.name(12 + code) + ": " + amounts[index];
        int wide = Math.max(96, GameFont.ui().stringWidth(label) + 16);
        int x = (w - wide) / 2;
        g.setColor(0x2D1804);
        g.fillRect(x, y + 4, wide, 22);
        g.setColor(0x8A6A22);
        g.fillRect(x + 2, y + 6, wide - 4, 18);
        g.setColor(WHITE);
        g.hostOutlinedString(GameFont.ui(), label, w / 2, y + 7, Graphics.HCENTER | Graphics.TOP);
        list.add(new Button(MINUS, "minus", x - CORNER_W - 6, y, CORNER_W, SIZE));
        list.add(new Button(PLUS, "plus", x + wide + 6, y, CORNER_W, SIZE));
    }

    private static volatile int bigRowY = -1;

    /**
     * Màn chọn bản đồ tùy chỉnh: thêm một hàng "Vùng Đất Rộng (Mới)" ngay dưới các bản đồ gốc (bảng
     * mục của game không bị sửa; chọn hàng này = chọn "Vùng Đất" kèm cờ bản đồ rộng).
     */
    private static void bigMapRow(Graphics g, String[] lines) {
        int last = -1;
        for (int i = 0; i < lines.length; i++) if (lines[i].startsWith("Vùng Đất")) last = i;
        int arrow = Touch.arrowRow();
        if (last < 0 || lines.length < 5 || arrow < 0) {
            bigRowY = -1;
            return;
        }
        // các mục cách nhau 20 điểm; mục đang chọn (mũi tên) cho biết vị trí của cả cột
        int selected = GameState.getInt("Z", 0);
        int y = arrow - 4 + (lines.length - selected) * 20 - 6;
        bigRowY = y;
        g.setColor(0xFFE04A);
        g.hostOutlinedString(GameFont.ui(), BigMap.MENU_LABEL, Runtime2d.width() / 2, y,
                Graphics.HCENTER | Graphics.TOP);
    }

    /** Chạm trúng hàng "Vùng Đất Rộng" (tọa độ dọc logic). */
    static boolean bigMapRow(int y) {
        int row = bigRowY;
        return row >= 0 && y >= row - 4 && y < row + 16;
    }

    private static void menu(Image screen, Graphics g, ArrayList<Button> list) {
        int screenId = GameState.getByte("Q", -1);
        if (Layout.overlayShown()) {
            topBar(screen, g, false);
            cleanHintBar(screen);
            // khung trận phía sau (tạm dừng, lời thoại) cũng không còn số 7, 9
            if (GameState.getInt("aZ", BAR) == BAR) ornament(screen, g);
        }
        String leftIcon = corner(screen, false), rightIcon = corner(screen, true);
        String[] lines = Text.lines();
        if (screenId == PAUSED) {
            notice(screen, g, new String[] {"Đã tạm dừng"}, "Chạm để chơi tiếp");
        } else if (screenId != STORY && screenId != TALK && screenId != HELP && screenId != SPEECH
                && lines.length >= 1
                && lines.length <= 3 && Touch.arrowRow() < 0) {
            notice(screen, g, lines, null);          // thông báo, câu hỏi ngắn
        }
        if (screenId == BigMap.MENU_SCREEN) bigMapRow(g, lines);
        addCorner(list, screen, false, screenId == PAUSED ? "ok" : leftIcon);
        addCorner(list, screen, true, rightIcon);
    }

    /** Thông báo: một tấm bảng nhỏ giữa màn hình, chữ cỡ vừa đọc. */
    private static void notice(Image screen, Graphics g, String[] text, String hint) {
        GameFont font = GameFont.ui();
        ArrayList<String> rows = new ArrayList<String>();
        StringBuilder row = new StringBuilder();
        for (String line : text) {
            for (String word : line.split(" ")) {
                if (word.length() == 0) continue;
                if (row.length() > 0 && font.stringWidth(row + " " + word) > CARD_W - 24) {
                    rows.add(row.toString());
                    row.setLength(0);
                }
                if (row.length() > 0) row.append(' ');
                row.append(word);
            }
        }
        if (row.length() > 0) rows.add(row.toString());

        int w = screen.getWidth(), line = font.height() + 2;
        int textHeight = rows.size() * line + (hint == null ? 0 : line + 4);
        int height = Math.max(48, textHeight + 24);
        // màn tiêu đề: đặt thấp hơn để không che chữ "Bộ Lạc"
        int middle = GameState.getInt("c", -1) < 0 ? 128 : 106;
        int x = (w - CARD_W) / 2, y = Math.max(16, middle - height / 2);
        g.setColor(0x2D1804);
        g.fillRect(x, y, CARD_W, height);
        g.setColor(0x8A6A22);
        g.fillRect(x + 2, y + 2, CARD_W - 4, height - 4);
        g.setColor(0xC2B651);
        g.fillRect(x + 5, y + 5, CARD_W - 10, height - 10);
        int ty = y + (height - textHeight) / 2;
        g.setColor(WHITE);
        for (String s : rows) {
            g.hostOutlinedString(font, s, w / 2, ty, Graphics.HCENTER | Graphics.TOP);
            ty += line;
        }
        if (hint != null) {
            g.setColor(YELLOW);
            g.hostOutlinedString(font, hint, w / 2, ty + 4,
                    Graphics.HCENTER | Graphics.TOP);
        }
    }

    // ------------------------------------------------------------------ nút

    static Image art(String name) {
        Image img = art.get(name);
        if (img != null) return img;
        try {
            InputStream in = Hud.class.getResourceAsStream("/ui/" + name + ".png");
            if (in == null) throw new IOException("thieu anh " + name);
            ByteArrayOutputStream all = new ByteArrayOutputStream();
            byte[] buf = new byte[4096];
            for (int n = in.read(buf); n > 0; n = in.read(buf)) all.write(buf, 0, n);
            in.close();
            img = Image.hostHighRes(all.toByteArray());
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
        art.put(name, img);
        return img;
    }

    private static void paint(Graphics g, Button b) {
        Button down = pressed;
        int shift = down != null && down.id == b.id ? 1 : 0;     // lún xuống khi đang bấm
        g.drawImage(art(b.art), b.x, b.y + shift, Graphics.TOP | Graphics.LEFT);
    }

    private static void decorate(Graphics g, ArrayList<Button> list) {
        for (Button b : list) {
            if (b.id == SPEED) {
                int speed = GameState.modSpeed();
                g.setColor(speed > 1 ? YELLOW : WHITE);
                g.hostOutlinedString(GameFont.ui(), "x" + speed, b.x + b.w / 2, b.y + 8,
                        Graphics.HCENTER | Graphics.TOP);
            }
        }
        if (ringX >= 0) {
            g.setColor(YELLOW);
            for (int a = 0; a < 48; a++) {
                double t = a * Math.PI / 24;
                g.fillRect(ringX + (int) Math.round(14 * Math.cos(t)) - 1,
                        ringY + (int) Math.round(14 * Math.sin(t)) - 1, 2, 2);
            }
        }
        String text = toast;
        if (text != null && System.currentTimeMillis() < toastUntil) {
            int width = GameFont.ui().stringWidth(text) + 16;
            int x = (Runtime2d.width() - width) / 2, y = 36;
            g.setColor(0x2D1804);
            g.fillRect(x + 2, y, width - 4, 20);
            g.fillRect(x, y + 2, width, 16);
            g.setColor(WHITE);
            g.hostOutlinedString(GameFont.ui(), text, x + 8, y + 2, Graphics.TOP | Graphics.LEFT);
        }
    }

    /** Cột trái của biểu tượng góc mà game vẽ: sát mép trong trận, thụt vào ở màn canh giữa. */
    private static int cornerColumn(int width, boolean right) {
        boolean centred = GameState.getByte("v", 0) != 1 && !Layout.overlayShown();
        int side = centred ? (width - 320) / 2 : 0;
        return right ? width - side - 18 : side;
    }

    /** Thay biểu tượng góc của game bằng nút lớn ở góc màn hình. */
    private static void addCorner(ArrayList<Button> list, Image screen, boolean right, String icon) {
        if (icon == null) return;
        erase(screen, right);
        int x = right ? screen.getWidth() - CORNER_W - 2 : 2;
        int id = "cancel".equals(icon) ? CANCEL : "menu".equals(icon) ? MENU
                : "next".equals(icon) ? NEXT : OK;
        // khi thanh dưới cao lên (có thông báo) nút nằm sát mép bản đồ, không chìm xuống đáy màn hình
        int h = screen.getHeight(), bottom = GameState.getInt("aZ", BAR);
        int y = bottom > BAR ? Math.min(h - SIZE - 1, h - bottom + 3) : h - SIZE - 1;
        list.add(new Button(id, icon, x, y, CORNER_W, SIZE));
    }

    private static final int FRAME_DARK = 0x2D1804, FRAME_LIGHT = 0x8A6A22;

    /** Viền đậm ngăn bản đồ với thanh trên và thanh dưới. */
    private static void frame(Graphics g, int w, int h, int top, int bottom) {
        if (top > 0 && top < h / 2) {
            g.setColor(FRAME_DARK);
            g.fillRect(0, top - 1, w, 3);
            g.setColor(FRAME_LIGHT);
            g.fillRect(0, top + 2, w, 1);
        }
        if (bottom > 0 && bottom < h / 2) {
            g.setColor(FRAME_LIGHT);
            g.fillRect(0, h - bottom - 3, w, 1);
            g.setColor(FRAME_DARK);
            g.fillRect(0, h - bottom - 2, w, 3);
        }
    }

    private static boolean near(int c, int r, int g, int b) {
        return Math.abs((c >> 16 & 255) - r) <= 10 && Math.abs((c >> 8 & 255) - g) <= 10
                && Math.abs((c & 255) - b) <= 10;
    }

    /** Màu ruột của dấu ✓, ba vạch, mũi tên trong bộ biểu tượng gốc. */
    private static boolean isGreen(int c) {
        return near(c, 26, 195, 0) || near(c, 15, 123, 0) || near(c, 147, 255, 134);
    }

    private static boolean isRed(int c) {
        return near(c, 255, 48, 7) || near(c, 195, 0, 0) || near(c, 255, 107, 78);
    }

    /** Nhận ra biểu tượng game vẽ ở góc dưới: "ok", "menu", "next", "cancel" hoặc null. */
    private static String corner(Image screen, boolean right) {
        int x0 = cornerColumn(screen.getWidth(), right), y0 = screen.getHeight() - 18;
        int green = 0, red = 0, minX = 99, maxX = -1;
        int[] perColumn = new int[18];
        for (int x = 0; x < 18; x++) {
            for (int y = 0; y < 18; y++) {
                int c = Layout.get(screen, x0 + x, y0 + y);
                if (isGreen(c)) {
                    green++;
                    perColumn[x]++;
                    minX = Math.min(minX, x);
                    maxX = Math.max(maxX, x);
                } else if (isRed(c)) {
                    red++;
                }
            }
        }
        if (red >= 18) return "cancel";                 // dấu ✗ hoặc ba vạch đỏ
        if (green < 18) return null;
        int gaps = 0, tallest = 0;
        for (int x = minX; x <= maxX; x++) {
            if (perColumn[x] == 0) gaps++;
            tallest = Math.max(tallest, perColumn[x]);
        }
        if (gaps >= 1) return "menu";                   // ba vạch đứng
        if (perColumn[minX] >= tallest - 2 && perColumn[maxX] <= tallest / 3) return "next";
        return "ok";
    }

    /** Xóa biểu tượng góc bằng dải nền ngay bên cạnh. */
    private static void erase(Image screen, boolean right) {
        int w = screen.getWidth(), h = screen.getHeight();
        int x0 = cornerColumn(w, right);
        for (int i = 0; i < 19; i++) {
            if (x0 >= 12) {
                column(screen, x0 - 1 - mirror(i, 8), Math.min(w - 1, x0 + i), h - 19, h);
            } else {
                column(screen, 20 + mirror(i, 8), 18 - i, h - 19, h);
            }
        }
    }

    /** Bỏ gợi ý "3 → bản đồ nhỏ" (đã có nút bản đồ). */
    private static void cleanHintBar(Image screen) {
        int h = screen.getHeight();
        for (int x = 256; x < 328; x++) {
            column(screen, 255 - mirror(x - 256, 8), x, h - 18, h);
        }
    }

    /**
     * Thay hai số 7, 9 (gợi ý phím gọi nhóm quân) ở giữa thanh dưới bằng hoa văn cổ. Xóa bằng giấy
     * trơn của chính thanh rồi vẽ ảnh hoa văn (tools/make_ui.py, ornament()). Vùng chạm gọi / gán
     * nhóm 7, 9 vẫn giữ như cũ.
     */
    private static void ornament(Image screen, Graphics g) {
        int h = screen.getHeight();
        for (int x = 160; x < 256; x++) {
            column(screen, 255 - mirror(x - 160, 8), x, h - 18, h);
        }
        g.drawImage(art("ornament"), 213 - 48, h - 18, Graphics.TOP | Graphics.LEFT);
    }

    /**
     * Khi có thông báo, hàng chữ thông báo nằm trên cùng thanh dưới. Có lúc game vẽ cả thanh tài nguyên gốc
     * vào đó (biểu tượng + số), chồng lên thanh ta đã dựng ở trên. Nhận ra bằng biểu tượng dân số rồi
     * xóa hàng đó bằng giấy trơn của thanh; hàng thông báo thật không có biểu tượng này nên giữ nguyên.
     */
    static boolean wipeStrayBar(Image screen) {
        int h = screen.getHeight();
        Image icon = art("hud_ic0");
        int iw = icon.getWidth(), ih = icon.getHeight();
        boolean found = false;
        for (int y0 = h - MSG; y0 <= h - MSG + 5 && !found; y0++) {
            for (int x0 = 0; x0 <= 8 && !found; x0++) {
                int same = 0;
                for (int y = 0; y < ih; y++) {
                    for (int x = 0; x < iw; x++) {
                        if (Layout.get(screen, x0 + x, y0 + y) == Layout.get(icon, x, y)) same++;
                    }
                }
                found = same * 100 >= iw * ih * 85;
            }
        }
        if (!found) return false;
        int w = screen.getWidth();
        for (int x = 0; x < w; x++) column(screen, 250 + mirror(x, 3), x, h - MSG + 2, h - 22);
        return true;
    }

    private static int mirror(int i, int n) {
        int k = i % (2 * n);
        return k < n ? k : 2 * n - 1 - k;
    }

    private static void column(Image img, int from, int to, int y0, int y1) {
        int s = img.hostScale(), stride = img.getWidth() * s;
        int[] px = img.hostPixels();
        for (int y = y0 * s; y < y1 * s; y++) {
            System.arraycopy(px, y * stride + from * s, px, y * stride + to * s, s);
        }
    }

    /** Hai nút xây / hủy ngay cạnh bóng công trình đang đặt. */
    private static void placement(int w, int h, ArrayList<Button> list) {
        int[] box = ghost();
        int middle = box[0] + box[2] / 2;
        int x = Math.max(36, Math.min(w - 36 - 2 * SIZE - 12, middle - SIZE - 6));
        int y = box[1] - SIZE - 5;
        if (y < 24) y = box[1] + box[3] + 5;
        y = Math.max(24, Math.min(h - 2 * SIZE - 6, y));
        list.add(new Button(PLACE_CANCEL, "place_cancel", x, y, SIZE, SIZE));
        list.add(new Button(PLACE_OK, "place_ok", x + SIZE + 12, y, SIZE, SIZE));
    }

    /** Khung của bóng công trình trên màn hình: {x, y, rộng, cao}. */
    static int[] ghost() {
        int type = GameState.getInt("s", 100);
        int cols = 1, rows = 1;
        if (type >= 0 && type < 26) {
            cols = Math.max(1, Math.min(6, GameState.table(138, 104 + type)));
            rows = Math.max(1, Math.min(6, GameState.table(138, 130 + type)));
        }
        int top = Camera.MAP_TOP;
        float z = Camera.zoom();
        int cellX, cellY;
        synchronized (Camera.class) {       // Wide đổi tạm camera game khi dựng lượt thu nhỏ
            cellX = GameState.getByte("I", 0) + GameState.getByte("y", 0);
            cellY = GameState.getByte("K", 0) + GameState.getByte("A", 0);
        }
        int x = (int) (((cellX - cols / 2) * 22 - Camera.originX()) * z);
        int y = top + (int) (((cellY - rows / 2) * 16 - Camera.originY()) * z);
        return new int[] {x, y, (int) (cols * 22 * z), (int) (rows * 16 * z)};
    }

    // ------------------------------------------------------------------ thanh tài nguyên

    /**
     * Vẽ lại cả thanh trên: dân số, ngày giờ và bốn loại tài nguyên. (Bản trước chỉ chèn nền vào
     * thanh 320 điểm nên cắt ngang những số có nhiều chữ số.)
     */
    private static void topBar(Image screen, Graphics g, boolean covered) {
        short[][] store = GameState.getShortTable("a");
        if (store == null || store.length == 0) return;
        // biểu tượng lấy từ ảnh dựng sẵn: không chép từ khung hình nữa, vì có lúc game vẽ thanh tài nguyên ở chỗ khác
        // (chọn công trình, thu nhỏ bản đồ) và chép ra ô bản đồ
        Image[] icons = new Image[ICONS.length];
        for (int i = 0; i < ICONS.length; i++) icons[i] = art("hud_ic" + i);
        // bảng giá công trình của game đè lên góc trái thanh: giữ nguyên, chỉ vẽ phần còn lại
        // (bảng xây dựng của ta che bảng giá của game nên không cần chừa chỗ)
        boolean prices = !covered && pricesShown(screen);
        int from = prices ? POPUP : 0;
        // nền: lặp kiểu gương một đoạn giấy trơn của chính thanh đó
        for (int x = from; x < screen.getWidth(); x++) {
            if (x < PAPER || x >= PAPER + 10) column(screen, PAPER + mirror(x, 10), x, 0, BAR - 1);
        }
        int y = 2;
        g.setColor(WHITE);
        if (!prices) {
            g.drawImage(icons[0], 2, y, 20);
            label(g, store[0][GameState.table(146, 0)] + "/" + store[0][16], 15, 2);

            // một năm trên thanh = một tuổi của dân làng; vạch dưới cho biết sắp sang năm chưa
            int ticks = Math.max(0, GameState.getInt("c", 0));
            label(g, "Năm " + (ticks / TICKS_PER_YEAR + 1), 70, 1);
            g.setColor(0x2D1804);
            g.fillRect(70, 17, 46, 3);
            g.setColor(YELLOW);
            g.fillRect(71, 18, 44 * (ticks % TICKS_PER_YEAR) / TICKS_PER_YEAR, 1);
            g.setColor(WHITE);
        }

        for (int i = 0; i < 4; i++) {
            int x = 142 + i * 53;
            g.drawImage(icons[i + 1], x, y, 20);
            label(g, String.valueOf(store[0][GameState.table(146, i + 1)]), x + ICONS[i + 1][1] + 2, 2);
        }
    }

    private static boolean pricesShown(Image screen) {
        int mode = GameState.getByte("w", 0);
        return GameState.getByte("v", 0) == 1 && (mode == 2 || mode == 3)
                && Layout.isPaper(Layout.get(screen, 8, BAR + 4))
                && Layout.isPaper(Layout.get(screen, 8, BAR + 16));
    }

    private static final int POPUP = 66;                     // bề rộng bảng giá
    private static final int PAPER = 72;                     // dải giấy trơn để lấy mẫu nền

    private static void label(Graphics g, String text, int x, int y) {
        g.setColor(WHITE);
        g.hostOutlinedString(GameFont.ui(), text, x, y, 20);
    }
}
