package vn.bolac.host;

import java.lang.reflect.Method;
import javax.microedition.lcdui.Canvas;
import javax.microedition.lcdui.Graphics;

/**
 * Menu hack (thay cho phần vẽ và nhận phím của lớp H trong bản mod gốc, vốn viết không dấu).
 * Lớp H vẫn giữ tốc độ game (H.ff, chỉnh bằng nút tua trên màn hình) và việc tự đóng gợi ý
 * (H.auto); tools/widescreen.py đổi lời gọi H.k và H.p trong lớp f sang key() và paint() ở đây.
 * Menu nằm giữa màn hình.
 */
public final class ModMenu {
    private static final int UP = -1, DOWN = -2, FIRE = -5;
    private static final int WIDTH = 250, ROW = 19;
    // Kỹ năng của game chạy 0..9: bảng 124 (đòn cận chiến) có 10 ô, và biểu tượng cấp kỹ năng trên
    // đầu nhân vật là khung 601 + kỹ năng, khung 611 trở đi là thanh máu. Đặt 15 (bản trước) làm
    // game vẽ nhầm một thanh máu dài nửa xanh nửa đen và đọc lệch bảng khi đánh.
    static final int MAX_SKILL = 9;
    private static final int MAX_WEAPON = 99, MAX_STORE = 30000;
    // kho của bộ lạc: ô 5 + k là vũ khí loại k (f.pseudo: danh sách kho vũ khí đọc a[0][5 + v1],
    // tên ở bảng chữ 12 + k): 0 gậy, 1 đá, 2 giáo, 3 rìu đá, 4 chùy xương, 5 rìu tomahawk.
    // Hai loại làm từ xương (giá cần xương, sức đánh 6 và 7 - cao nhất): chùy xương và tomahawk.
    static final int BONE_CLUB = 5 + 4, TOMAHAWK = 5 + 5;
    // mảng thực thể của game (bố cục: Layout)
    private static final int HP = EntityLayout.map(1919), MAX_HP = EntityLayout.map(6767), AGE = EntityLayout.map(1414),
            MELEE = EntityLayout.map(1616), RANGED = EntityLayout.map(1717);

    private static final int RES_MINE = 0, RES_ENEMY = 1, WEAPONS = 2, POWER = 3, SPAWN_MINE = 4,
            SPAWN_ENEMY = 5, AUTO = 6, NO_FOG = 7, FULL_MAP = 8, DIFFICULTY = 9, HAPPY = 10, CLOSE = 11, ITEMS = 12;

    private static volatile boolean open;
    private static volatile int sel;
    private static volatile String message = "";

    private ModMenu() {}

    public static boolean isOpen() { return open; }

    private static int height() { return (ITEMS + 2) * ROW + 6; }
    private static int left() { return (Runtime2d.width() - WIDTH) / 2; }
    private static int top() { return (Runtime2d.height() - height()) / 2; }

    /** Dòng ở vị trí chạm (tọa độ logic), -1 nếu chạm ngoài danh sách. */
    static int rowAt(int x, int y) {
        int X = left(), Y = top();
        if (x < X || x >= X + WIDTH || y < Y + ROW) return -1;
        int row = (y - Y - ROW) / ROW;
        return row < ITEMS ? row : -1;
    }

    static boolean outside(int x, int y) {
        int X = left(), Y = top();
        return x < X || x >= X + WIDTH || y < Y || y >= Y + height();
    }

    static void select(int row) { sel = row; }

    private static String label(int row) {
        switch (row) {
            case RES_MINE: return "Tài Nguyên Ta +1000";
            case RES_ENEMY: return "Tài Nguyên Địch +1000";
            case WEAPONS: return "Thêm 10 Chùy Xương Và 10 Rìu Tomahawk";
            case POWER: return "Max Máu Và Sức Mạnh Người Chọn";
            case SPAWN_MINE: return "Thêm 5 Dân Ta";
            case SPAWN_ENEMY: return "Thêm 5 Dân Địch";
            case AUTO: return "Tự Đóng Gợi Ý: " + (GameState.modAuto() ? "Bật" : "Tắt");
            case NO_FOG: return "Xóa Sương Mù: " + (Fog.cleared() ? "Bật" : "Tắt");
            case FULL_MAP: return "Mở Full Map: " + (Fog.fullMap() ? "Bật" : "Tắt");
            case DIFFICULTY: return "Độ Khó Địch (Map 1): " + Difficulty.name();
            case HAPPY: return "Cả Làng No Đủ, Khỏe Và Vui";
            default: return "Đóng Menu";
        }
    }

    /** Thay H.k: trả về 0 nếu phím đã được menu dùng, ngược lại trả nguyên mã phím cho game. */
    public static int key(Canvas game, short[][] store, short[] entities, int code) {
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

    private static void run(Canvas game, short[][] store, short[] entities, int row) {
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
                message = addBoneWeapons(store);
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
            case AUTO:
                GameState.setModAuto(!GameState.modAuto());
                message = label(AUTO);
                break;
            case NO_FOG:
                Fog.toggleClear();
                message = label(NO_FOG);
                break;
            case FULL_MAP:
                Fog.toggleFull();
                message = label(FULL_MAP);
                break;
            case HAPPY:
                message = cheer(entities);
                break;
            case DIFFICULTY:
                Difficulty.cycle();
                message = label(DIFFICULTY);
                break;
            default:
                open = false;
                break;
        }
    }

    /** Thêm 10 chùy xương và 10 rìu tomahawk vào kho của ta (tối đa 99 mỗi loại). */
    static String addBoneWeapons(short[][] store) {
        int club = Math.min(MAX_WEAPON, store[0][BONE_CLUB] + 10) - store[0][BONE_CLUB];
        int axe = Math.min(MAX_WEAPON, store[0][TOMAHAWK] + 10) - store[0][TOMAHAWK];
        store[0][BONE_CLUB] += club;
        store[0][TOMAHAWK] += axe;
        if (club == 10 && axe == 10) return "Đã thêm 10 chùy xương, 10 rìu tomahawk";
        return "Kho đầy: thêm " + club + " chùy xương, " + axe + " rìu tomahawk";
    }

    /** Đưa máu tối đa (theo giới hạn của tuổi) và kỹ năng đánh của những người đang chọn lên mức cao nhất. */
    private static String empower(short[] e) {
        int group = GameState.getByte("F", -1), single = GameState.getByte("k", 0);
        int[] ids;
        short[][] groups = GameState.getWordTable("a");
        if (group >= 0 && groups != null && group < groups.length) {
            ids = new int[groups[group].length];
            for (int i = 0; i < ids.length; i++) ids[i] = groups[group][i];
        } else {
            ids = new int[] {single};
        }
        int count = 0;
        for (int id : ids) {
            if (id <= 0 || id > EntityLayout.NP || e[HP + id] <= 0) continue;
            int age = Math.max(0, e[AGE + id]);
            int top = GameState.table(98, age);
            e[MAX_HP + id] = (short) Math.max(e[MAX_HP + id], top);
            e[HP + id] = e[MAX_HP + id];
            e[MELEE + id] = MAX_SKILL;
            e[RANGED + id] = MAX_SKILL;
            count++;
        }
        return count == 0 ? "Hãy chọn người trước" : "Đã tăng sức cho " + count + " người";
    }

    /** Dân ta: no, hết mệt, đầy máu, mặt vui - dân buồn / đói / mệt thì lờ lệnh. */
    private static String cheer(short[] e) {
        int hunger = EntityLayout.map(2020), rest = EntityLayout.map(2121), mood = EntityLayout.map(2222);
        int count = 0;
        for (int id = 1; id <= EntityLayout.NP; id++) {
            if (e[HP + id] <= 0) continue;
            e[hunger + id] = 99;
            e[rest + id] = 99;
            e[mood + id] = 0;
            e[HP + id] = (short) Math.max(e[HP + id], e[MAX_HP + id]);
            count++;
        }
        return "Đã làm vui " + count + " dân ta";
    }

    private static int living(short[] e, int team) {
        int n = 0;
        for (int id = 1 + team * EntityLayout.NP; id <= (team + 1) * EntityLayout.NP; id++) {
            if (e[HP + id] != 0) n++;
        }
        return n;
    }

    /** Dân mới xuất hiện quanh nhà trẻ (loại 10) của phe, không có thì quanh lều trưởng tộc (loại 3); trả về số dân thêm được, -1 nếu phe không có hai công trình đó. */
    private static int spawnAtHome(Canvas game, short[] e, int team, int count) {
        int nb = EntityLayout.NB;
        int[] home = null;
        for (int want : new int[] {10, 3}) {
            for (int id = 1 + team * nb; id <= (team + 1) * nb && home == null; id++) {
                if (e[EntityLayout.map(8505) + id] <= 0 || e[EntityLayout.map(8749) + id] != want) continue;
                home = new int[] {e[EntityLayout.map(8383) + id], e[EntityLayout.map(8444) + id]};
            }
            if (home != null) break;
        }
        if (home == null) return -1;
        short[][] cells = GameState.getWordTable("c");
        java.lang.reflect.Method make = null;
        for (Method m : game.getClass().getDeclaredMethods()) {
            Class<?>[] t = m.getParameterTypes();
            if (m.getName().equals("a") && t.length == 5 && t[0] == short.class && t[4] == short.class && m.getReturnType() == short.class) make = m;
        }
        if (make == null || cells == null) return -1;
        make.setAccessible(true);
        int added = 0;
        for (int r = 1; r <= 8 && added < count; r++) {
            for (int dy = -r; dy <= r && added < count; dy++) {
                for (int dx = -r; dx <= r && added < count; dx++) {
                    if (Math.max(Math.abs(dx), Math.abs(dy)) != r) continue;
                    int x = home[0] + dx, y = home[1] + dy;
                    if (x < 2 || y < 2 || x >= cells[0].length - 2 || y >= cells.length - 2 || cells[y][x] != 0) continue;
                    try {
                        int id = (Short) make.invoke(game, (short) team, (short) x, (short) y, (short) 2, (short) (added % 2 == 0 ? 0 : 32));
                        if (System.getProperty("tribes.dbgspawn") != null) System.out.println("  dbg spawn " + x + "," + y + " -> id " + id + " cell " + cells[y][x]);
                        if (id < 0) return added;
                        added++;
                        cells[y][x] = (short) id;
                    } catch (Exception ex) {
                        ex.printStackTrace();
                        return added;
                    }
                }
            }
        }
        return added;
    }

    private static void spawn(Canvas game, short[] e, int team) {
        int before = living(e, team);
        if (spawnAtHome(game, e, team, 5) >= 0) {
            int added = Math.max(0, living(e, team) - before);
            String who = team == 0 ? " dân ta" : " dân địch";
            message = added == 5 ? "Đã thêm 5" + who : added == 0 ? "Không thêm được" + who : "Đã đầy, chỉ thêm " + added + who;
            return;
        }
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
        int height = height(), X = left(), Y = top();
        g.setColor(0x101010);
        g.fillRect(X, Y, WIDTH, height);
        g.setColor(0xFFD020);
        g.drawRect(X, Y, WIDTH, height);
        GameFont f = GameFont.ui();
        g.setColor(0xFFD020);
        g.hostOutlinedString(f, "Menu Hack", X + WIDTH / 2, Y + 3, Graphics.TOP | Graphics.HCENTER);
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
