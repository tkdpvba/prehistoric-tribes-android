package vn.bolac.host;

import java.lang.reflect.Method;
import javax.microedition.lcdui.Canvas;
import javax.microedition.lcdui.Graphics;

/**
 * Menu hack (thay cho phần vẽ và nhận phím của lớp H trong bản mod gốc, vốn viết không dấu).
 * Lớp H vẫn giữ tốc độ game (H.ff) và việc tự đóng gợi ý (H.auto); tools/widescreen.py đổi lời gọi
 * H.k và H.p trong lớp f sang key() và paint() ở đây.
 */
public final class ModMenu {
    private static final int UP = -1, DOWN = -2, FIRE = -5;
    private static final int X = 8, Y = 4, WIDTH = 236, ROW = 19;
    private static final int MAX_SKILL = 15, MAX_WEAPON = 99, MAX_STORE = 30000;
    // kho: 5..10 là gậy, đá, giáo, rìu đá, chùy xương, rìu tomahawk
    private static final int FIRST_WEAPON = 5, LAST_WEAPON = 10;
    // mảng thực thể của game, mỗi thuộc tính 101 ô
    private static final int HP = 1919, MAX_HP = 6767, AGE = 1414, MELEE = 1616, RANGED = 1717;

    private static final int RES_MINE = 0, RES_ENEMY = 1, WEAPONS = 2, POWER = 3, SPAWN_MINE = 4,
            SPAWN_ENEMY = 5, SPEED = 6, AUTO = 7, CLOSE = 8, ITEMS = 9;

    private static volatile boolean open;
    private static volatile int sel;
    private static volatile String message = "";

    private ModMenu() {}

    public static boolean isOpen() { return open; }

    /** Dòng ở vị trí chạm (tọa độ logic), -1 nếu chạm ngoài danh sách. */
    static int rowAt(int x, int y) {
        if (x < X || x >= X + WIDTH || y < Y + ROW) return -1;
        int row = (y - Y - ROW) / ROW;
        return row < ITEMS ? row : -1;
    }

    static boolean outside(int x, int y) {
        return x < X || x >= X + WIDTH || y < Y || y >= Y + (ITEMS + 2) * ROW + 6;
    }

    static void select(int row) { sel = row; }

    private static String label(int row) {
        switch (row) {
            case RES_MINE: return "Tài Nguyên Ta +1000";
            case RES_ENEMY: return "Tài Nguyên Địch +1000";
            case WEAPONS: return "Thêm 10 Vũ Khí Vào Kho";
            case POWER: return "Max Máu Và Sức Mạnh Người Chọn";
            case SPAWN_MINE: return "Thêm 5 Dân Ta";
            case SPAWN_ENEMY: return "Thêm 5 Dân Địch";
            case SPEED: return "Tốc Độ Game: x" + GameState.modSpeed();
            case AUTO: return "Tự Đóng Gợi Ý: " + (GameState.modAuto() ? "Bật" : "Tắt");
            default: return "Đóng Menu";
        }
    }

    /** Thay H.k: trả về 0 nếu phím đã được menu dùng, ngược lại trả nguyên mã phím cho game. */
    public static int key(Canvas game, short[][] store, byte[] entities, int code) {
        if (code == 42 || code == 120) {
            cycleSpeed();
            return 0;
        }
        boolean toggle = code == 48 || code == 109;
        if (!open) {
            if (!toggle) return code;
            open = true;
            sel = 0;
            message = "";
            return 0;
        }
        if (code == UP || code == 50 || code == 119) sel = (sel + ITEMS - 1) % ITEMS;
        else if (code == DOWN || code == 56 || code == 115) sel = (sel + 1) % ITEMS;
        else if (code == FIRE || code == 53 || code == 10 || code == 13 || code == 101) {
            run(game, store, entities, sel);
        } else if (toggle) {
            open = false;
        }
        return 0;
    }

    private static void cycleSpeed() {
        int now = GameState.modSpeed();
        GameState.setSpeed(now < 2 ? 2 : now < 5 ? 5 : now < 10 ? 10 : now < 20 ? 20 : 1);
        message = "Tốc độ game: x" + GameState.modSpeed();
    }

    private static void run(Canvas game, short[][] store, byte[] entities, int row) {
        switch (row) {
            case RES_MINE:
            case RES_ENEMY: {
                int team = row == RES_MINE ? 0 : 1;
                for (int i = 0; i < 5; i++) {
                    store[team][i] = (short) Math.min(MAX_STORE, store[team][i] + 1000);
                }
                message = "Đã cộng 1000 cho " + (team == 0 ? "ta" : "địch");
                break;
            }
            case WEAPONS:
                for (int i = FIRST_WEAPON; i <= LAST_WEAPON; i++) {
                    store[0][i] = (short) Math.min(MAX_WEAPON, store[0][i] + 10);
                }
                message = "Đã thêm 10 mỗi loại vũ khí";
                break;
            case POWER:
                message = empower(entities);
                break;
            case SPAWN_MINE:
                spawn(game, entities, 0);
                break;
            case SPAWN_ENEMY:
                spawn(game, entities, 1);
                break;
            case SPEED:
                cycleSpeed();
                break;
            case AUTO:
                GameState.setModAuto(!GameState.modAuto());
                message = label(AUTO);
                break;
            default:
                open = false;
                break;
        }
    }

    /** Đưa máu tối đa (theo giới hạn của tuổi) và kỹ năng đánh của những người đang chọn lên mức cao nhất. */
    private static String empower(byte[] e) {
        int group = GameState.getByte("F", -1), single = GameState.getByte("k", 0);
        int[] ids;
        byte[][] groups = GameState.getByteTable("a");
        if (group >= 0 && groups != null && group < groups.length) {
            ids = new int[groups[group].length];
            for (int i = 0; i < ids.length; i++) ids[i] = groups[group][i];
        } else {
            ids = new int[] {single};
        }
        int count = 0;
        for (int id : ids) {
            if (id <= 0 || id > 50 || e[HP + id] <= 0) continue;
            int age = Math.max(0, e[AGE + id]);
            int top = GameState.table(98, age);
            e[MAX_HP + id] = (byte) Math.max(e[MAX_HP + id], top);
            e[HP + id] = e[MAX_HP + id];
            e[MELEE + id] = MAX_SKILL;
            e[RANGED + id] = MAX_SKILL;
            count++;
        }
        return count == 0 ? "Hãy chọn người trước" : "Đã tăng sức cho " + count + " người";
    }

    private static int living(byte[] e, int team) {
        int n = 0;
        for (int id = 1 + team * 50; id <= (team + 1) * 50; id++) {
            if (e[HP + id] != 0) n++;
        }
        return n;
    }

    private static void spawn(Canvas game, byte[] e, int team) {
        int before = living(e, team);
        try {
            for (Method m : Class.forName("H").getDeclaredMethods()) {
                if (m.getName().equals("spawn")) {
                    m.setAccessible(true);
                    m.invoke(null, game, e, team, 5);
                }
            }
        } catch (Exception ex) {
            ex.printStackTrace();
        }
        int added = Math.max(0, living(e, team) - before);
        String who = team == 0 ? " dân ta" : " dân địch";
        message = added == 5 ? "Đã thêm 5" + who
                : added == 0 ? "Không thêm được" + who : "Đã đầy, chỉ thêm " + added + who;
    }

    /** Thay H.p. */
    public static void paint(Graphics g) {
        if (!open) return;
        g.setClip(0, 0, Runtime2d.width(), Runtime2d.height());
        int height = (ITEMS + 2) * ROW + 6;
        g.setColor(0x101010);
        g.fillRect(X, Y, WIDTH, height);
        g.setColor(0xFFD020);
        g.drawRect(X, Y, WIDTH, height);
        GameFont f = GameFont.ui();
        g.hostOutlinedString(f, "MENU HACK", X + 8, Y + 3, Graphics.TOP | Graphics.LEFT);
        for (int i = 0; i < ITEMS; i++) {
            int top = Y + ROW * (i + 1);
            if (i == sel) {
                g.setColor(0x505000);
                g.fillRect(X + 3, top, WIDTH - 5, ROW - 1);
            }
            g.setColor(i == sel ? 0xFFFF80 : 0xFFFFFF);
            g.drawString(label(i), X + 8, top + 2, Graphics.TOP | Graphics.LEFT);
        }
        g.setColor(0x80FF80);
        g.drawString(message, X + 8, Y + ROW * (ITEMS + 1) + 3, Graphics.TOP | Graphics.LEFT);
    }
}
