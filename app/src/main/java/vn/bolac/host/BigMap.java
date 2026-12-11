package vn.bolac.host;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import javax.microedition.lcdui.Canvas;

/**
 * Bản đồ mở rộng "Vùng Đất Rộng" (chế độ tùy chỉnh) và mở khóa chế độ tùy chỉnh.
 *
 * Game gốc giữ bản đồ trong hai mảng short[96][96] của lớp f: b (số hình của từng ô) và c (ô bị
 * chiếm: người, công trình, vật thể, -126 = không đi được...). Sương mù là bitset int[2][3][96].
 * Tọa độ ô là short có dấu (tối đa 127). Lớp này:
 *  - nới hai mảng bản đồ thành 128 x 128 và sương mù thành int[2][4][128] (bản đồ cũ chỉ dùng
 *    phần đầu nên không đổi gì);
 *  - khi người chơi chọn "Vùng Đất Rộng": để game nạp bản đồ gốc "Vùng Đất" (64 x 64, giữ nguyên
 *    dân, kẻ địch, vật thể) vào góc trên trái, rồi ghép địa hình của ba bản đồ tùy chỉnh khác vào ba
 *    góc còn lại thành 128 x 128. Dữ liệu bản đồ gốc trong file "ma" không bị sửa;
 *  - bản đồ không có trong file lưu (game dựng lại khi tải), nên ghi riêng một tệp phụ cạnh file lưu
 *    ("xmap_t1.dat"): cờ bản đồ rộng và phần sương mù ngoài 96 x 96. File lưu gốc giữ nguyên định dạng.
 * tools/widescreen.py chuyển các lời gọi f.g(), f.aM(), f.aN(), f.aw() sang đây.
 */
public final class BigMap {
    public static final int SIZE = 128;
    /** Màn chọn bản đồ của chế độ tùy chỉnh và vị trí mục "Vùng Đất" trong đó. */
    static final int MENU_SCREEN = 9, MENU_BASE_ROW = 4;
    static final String MENU_LABEL = "Map 1";
    /** Slot bản đồ gốc làm nền (góc trên trái) và ba slot lấy địa hình cho ba góc còn lại. */
    static final int BASE = 11;
    private static final int[][] QUADRANTS = {{7, 64, 0}, {8, 0, 64}, {6, 64, 64}};
    private static final int HALF = 64;
    private static final int OBJECT_SLOTS = 50, KEEP_FREE = 8;
    private static final int OBJ_X = EntityLayout.map(9733), OBJ_Y = EntityLayout.map(9783),
            OBJ_TYPE = EntityLayout.map(9833), OBJ_VALUE = EntityLayout.map(9883), OBJ_STATE = EntityLayout.map(9933);

    private static volatile boolean relocatePending;
    private static volatile boolean pending;      // người chơi vừa chọn "Vùng Đất Rộng"
    private static volatile boolean active;       // trận đang chơi là bản đồ rộng
    private static volatile String opened = "";   // kho lưu vừa mở (để biết đang tải ô nào)
    private static volatile int[][] fogToRestore;

    private BigMap() {}

    public static boolean active() { return active; }

    /** Hàng "Vùng Đất Rộng" vừa được chọn ở màn chọn bản đồ tùy chỉnh. */
    static void choose(boolean big) { pending = big; }

    // ------------------------------------------------------------------ móc vào game

    private static Method method(Object game, String name) throws ReflectiveOperationException {
        Method m = game.getClass().getDeclaredMethod(name);
        m.setAccessible(true);
        return m;
    }

    /** Trường đã đổi từ byte sang short có thể mang tên "<tên>_w" (Widen.java): thử tên đó trước. */
    private static Field field(Class<?> owner, String name, Class<?> type) {
        for (String candidate : new String[] {name + "_w", name}) {
            Field f = find(owner, candidate, type);
            if (f != null) return f;
        }
        throw new IllegalStateException("khong thay truong " + name);
    }

    private static Field find(Class<?> owner, String name, Class<?> type) {
        for (Field f : owner.getDeclaredFields()) {
            if (f.getName().equals(name) && f.getType() == type) {
                f.setAccessible(true);
                return f;
            }
        }
        return null;
    }

    /** Thay f.g() trong f.run(): tạo mảng như cũ rồi nới ra. */
    public static void setup(Canvas game) {
        call(game, "g");
        ensure(game);
    }

    /** Thay f.aM() (xóa trạng thái trước khi vào màn): nới mảng nếu cần, xóa sạch cả phần nới. */
    public static void reset(Canvas game) {
        Arms.reset();                                 // việc lấy vũ khí của ván trước
        ensure(game);
        call(game, "aM");
        try {
            for (short[] row : (short[][]) field(game.getClass(), "b", short[][].class).get(game)) {
                java.util.Arrays.fill(row, (short) 0);
            }
            for (short[] row : (short[][]) field(game.getClass(), "c", short[][].class).get(game)) {
                java.util.Arrays.fill(row, (short) 0);
            }
            for (int[][] team : (int[][][]) field(game.getClass(), "a", int[][][].class).get(game)) {
                for (int[] col : team) java.util.Arrays.fill(col, 0);
            }
        } catch (IllegalAccessException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Thay f.aN() khi bắt đầu màn mới. */
    public static void loadNew(Canvas game) {
        if (System.getProperty("tribes.trace") != null) new Throwable("loadNew q=" + GameState.getByte("q", -1)).printStackTrace(System.out);
        ensure(game);
        active = pending && GameState.getByte("q", -1) == BASE;
        pending = false;
        EntityLayout.selectMap(game, active, EntityLayout.BIG_NB);
        call(game, "aN");
        if (active) {
            expand(game);
            relocatePending = true;               // quân địch chưa được đặt lúc này: dời ở nhịp game đầu tiên
        }
    }

    /** Thay f.aN() trong lúc tải bản lưu (f.d(I)Z): bản đồ rộng hay không theo tệp phụ. */
    public static void loadSaved(Canvas game) {
        if (System.getProperty("tribes.trace") != null) new Throwable("loadSaved " + opened + " q=" + GameState.getByte("q", -1)).printStackTrace(System.out);
        ensure(game);
        int[][] fog = readSidecar(opened);
        active = fog != null && GameState.getByte("q", -1) == BASE;
        fogToRestore = active ? fog : null;
        EntityLayout.selectMap(game, active, sidecarNb);
        call(game, "aN");
        if (active) expand(game);
    }

    /** Gọi mỗi nhịp game: tải xong thì trả lại phần sương mù ngoài 96 x 96 đã ghi ở tệp phụ. */
    static void tick() {
        if (relocatePending && GameState.getByte("v", 0) == 1) {
            relocatePending = false;
            Object g = Runtime2d.current();
            if (g instanceof Canvas) relocateEnemy((Canvas) g);
        } else if (enemyMoved > 0) keepEnemyHome();
        if (active && System.getProperty("tribes.wild") != null) rotateWildZone();
        if (active) skipDialog();
        int[][] fog = fogToRestore;
        if (fog == null || GameState.getByte("v", 0) != 1) return;
        fogToRestore = null;
        try {
            Object game = Runtime2d.current();
            int[][][] all = (int[][][]) field(game.getClass(), "a", int[][][].class).get(game);
            for (int i = 0; i < fog.length && i < all[0].length; i++) {
                for (int y = 0; y < fog[i].length && y < all[0][i].length; y++) all[0][i][y] |= fog[i][y];
            }
        } catch (IllegalAccessException e) {
            throw new IllegalStateException(e);
        }
    }

    /**
     * Thay b.b(v, lo, hi) trong b.b(BBB): game kẹp chỉ số lưới tìm kiếm (mỗi ô lưới 16 x 16 ô bản
     * đồ) vào 0..5 cho bản đồ 96 ô; lưới nay 8 x 8 nên kẹp vào 0..7.
     */
    public static int clampGrid(int v, int lo, int hi) {
        int top = hi == 5 ? SIZE / 16 - 1 : hi;
        return v < lo ? lo : v > top ? top : v;
    }

    /** Thay f.aw() (chọn "Tùy Chỉnh"): bản gốc bắt qua màn 1 chiến dịch (r > 0) mới cho vào. */
    public static void custom(Canvas game) {
        int progress = GameState.getByte("r", 0);
        if (progress <= 0) GameState.setByte("r", 1);
        try {
            call(game, "aw");
        } finally {
            if (progress <= 0) GameState.setByte("r", progress);
        }
    }

    private static void call(Object game, String name) {
        try {
            method(game, name).invoke(game);
        } catch (java.lang.reflect.InvocationTargetException e) {
            Throwable cause = e.getCause();
            if (cause instanceof RuntimeException) throw (RuntimeException) cause;
            throw new IllegalStateException(cause);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Nới mảng bản đồ (f.b, f.c, và bản chép f.c trong lớp b) và sương mù (f.a int[][][]). */
    static synchronized void ensure(Object game) {
        try {
            Class<?> f = game.getClass();
            Field tiles = field(f, "b", short[][].class), cells = field(f, "c", short[][].class);
            Field fog = field(f, "a", int[][][].class);
            short[][] oldTiles = (short[][]) tiles.get(game), oldCells = (short[][]) cells.get(game);
            if (oldCells != null && oldCells.length < SIZE) {
                tiles.set(game, grow(oldTiles));
                short[][] grown = grow(oldCells);
                cells.set(game, grown);
                Object sim = field(f, "a", Class.forName("b")).get(game);
                if (sim != null) field(sim.getClass(), "b", short[][].class).set(sim, grown);
            }
            int[][][] oldFog = (int[][][]) fog.get(game);
            if (oldFog != null && (oldFog[0].length < 4 || oldFog[0][0].length < SIZE)) {
                int[][][] grown = new int[oldFog.length][4][SIZE];
                for (int t = 0; t < oldFog.length; t++) {
                    for (int i = 0; i < oldFog[t].length; i++) {
                        System.arraycopy(oldFog[t][i], 0, grown[t][i], 0, oldFog[t][i].length);
                    }
                }
                fog.set(game, grown);
            }
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    private static short[][] grow(short[][] old) {
        short[][] out = new short[SIZE][SIZE];
        if (old != null) {
            for (int y = 0; y < old.length && y < SIZE; y++) {
                System.arraycopy(old[y], 0, out[y], 0, Math.min(old[y].length, SIZE));
            }
        }
        return out;
    }

    // ------------------------------------------------------------------ dựng bản đồ rộng

    /** Một vật thể (bụi quả, cá...) của bản đồ nguồn: dựng lại ở chỗ mới. */
    private static final class Thing {
        final int type, x, y;
        final short value;

        Thing(int type, int x, int y, short value) {
            this.type = type;
            this.x = x;
            this.y = y;
            this.value = value;
        }
    }

    /**
     * Gọi ngay sau khi game nạp bản đồ nền (slot BASE, 64 x 64) vào góc trên trái. Nạp lần lượt ba
     * bản đồ khác để lấy địa hình, rồi nạp lại bản đồ nền (để dân, vật thể, kịch bản của nó y như
     * gốc) và ghép thành 128 x 128.
     */
    private static void expand(Canvas game) {
        try {
            Class<?> f = game.getClass();
            short[][] tiles = (short[][]) field(f, "b", short[][].class).get(game);
            short[][] cells = (short[][]) field(f, "c", short[][].class).get(game);
            short[] e = GameState.getWords("e");
            int base = GameState.getByte("q", BASE);

            short[][][] parts = new short[QUADRANTS.length][HALF][HALF];
            java.util.ArrayList<Thing> things = new java.util.ArrayList<Thing>();
            for (int i = 0; i < OBJECT_SLOTS; i++) e[OBJ_TYPE + i] = 0;
            short[] objects = snapshotObjects(e);
            java.util.ArrayList<int[]> beasts = new java.util.ArrayList<int[]>();      // thú ở ba góc thêm: {x, y, loại, nhóm}
            for (int k = 0; k < QUADRANTS.length; k++) {
                int[] quad = QUADRANTS[k];
                GameState.setByte("q", quad[0]);
                call(game, "aN");
                for (int y = 0; y < HALF; y++) {
                    System.arraycopy(tiles[y], 0, parts[k][y], 0, HALF);
                    for (int x = 0; x < HALF; x++) {
                        int cell = cells[y][x];
                        if (cell <= -61 - EntityLayout.shift() && cell >= -61 - EntityLayout.shift() - (OBJECT_SLOTS - 1) && y > 0 && x > 0
                                && y < HALF - 1 && x < HALF - 1) {
                            int slot = -61 - EntityLayout.shift() - cell;
                            things.add(new Thing(e[OBJ_TYPE + slot], quad[1] + x, quad[2] + y,
                                    e[OBJ_VALUE + slot]));
                        }
                    }
                }
                restoreObjects(e, objects);
                for (int n = 0; n < BEASTS; n++) {                      // thú do bản đồ góc này tạo ra: nhớ lại rồi xóa
                    if (e[BEAST + 7 * BEASTS + n] == 0) continue;
                    int bx = e[BEAST + n], by = e[BEAST + BEASTS + n];
                    if (bx > 0 && by > 0 && bx < HALF - 1 && by < HALF - 1) beasts.add(new int[] {quad[1] + bx, quad[2] + by, e[BEAST + 8 * BEASTS + n], e[BEAST + 5 * BEASTS + n]});
                }
                if (System.getProperty("tribes.dbgbeast") != null) System.out.println("  dbg quad " + k + " thu thu duoc " + beasts.size());
                for (int a = 0; a < 17 * BEASTS; a++) e[BEAST + a] = 0;
                clear(tiles, cells);
            }
            GameState.setByte("q", base);
            for (int a = 0; a < 17 * BEASTS; a++) e[BEAST + a] = 0;
            for (int i = 0; i < OBJECT_SLOTS; i++) e[OBJ_TYPE + i] = 0;   // như sau f.aM()
            call(game, "aN");

            short[][] baseTiles = new short[HALF][HALF];
            for (int y = 0; y < HALF; y++) System.arraycopy(tiles[y], 0, baseTiles[y], 0, HALF);
            for (int k = 0; k < QUADRANTS.length; k++) {
                int[] quad = QUADRANTS[k];
                for (int y = 0; y < HALF; y++) {
                    System.arraycopy(parts[k][y], 0, tiles[quad[2] + y], quad[1], HALF);
                }
            }
            // ô chiếm chỗ: tính lại theo đúng luật của f.aN() cho mọi ô ngoài bản đồ nền và cho hai
            // đường viền cũ của nó (hàng 63, cột 63 nay ở giữa bản đồ)
            short[][] art = GameState.getShortTable("b");
            short[][] info = GameState.getWordTable("j");
            for (int y = 0; y < SIZE; y++) {
                for (int x = 0; x < SIZE; x++) {
                    boolean inBase = x < HALF - 1 && y < HALF - 1;
                    if (inBase && y > 0) continue;
                    if (inBase && cells[y][x] != -126 - EntityLayout.shift()) continue;       // hàng 0 của nền: viền
                    if (cells[y][x] <= -61 - EntityLayout.shift() || cells[y][x] > 0) continue; // vật thể, người của nền
                    cells[y][x] = occupancy(tiles[y][x] & 255, art, info);
                }
            }
            passes = carved = 0;
            lane = new boolean[SIZE][SIZE];
            carve(tiles, cells, true);
            carve(tiles, cells, false);
            blendSeams(tiles, cells, new short[][][] {baseTiles, parts[0], parts[1], parts[2]}, art, info);
            if (System.getProperty("tribes.noponds") == null) dropDryPonds(tiles, cells, art, info);
            for (int i = 0; i < SIZE; i++) {                           // viền mới
                cells[0][i] = (short) (-126 - EntityLayout.shift());
                cells[SIZE - 1][i] = (short) (-126 - EntityLayout.shift());
                cells[i][SIZE - 1] = (short) (-126 - EntityLayout.shift());
            }
            int beastsPlaced = 0;
            for (int[] b : beasts) {                                   // thú của ba góc thêm, đặt vào ô trống đã ghép xong
                if (cells[b[1]][b[0]] != 0) continue;
                if (spawnBeast(game, b[2], b[0], b[1], b[3])) beastsPlaced++;
            }
            animalsPlaced = beastsPlaced;
            int placed = 0;
            for (Thing t : things) {
                if (freeObjects(e) <= KEEP_FREE) break;
                if (cells[t.y][t.x] != -126 - EntityLayout.shift() && cells[t.y][t.x] != 0) continue;
                GameState.addObject(t.type, t.x, t.y, t.value);
                placed++;
                if (t.type == 5) {                                     // như hậu xử lý của aN
                    for (int dx = -1; dx <= 1; dx += 2) {
                        int n = tiles[t.y][t.x + dx] & 255;
                        if (n == 33 || n == 34 || n == 37 || n == 38) cells[t.y][t.x + dx] = (short) (-127 - EntityLayout.shift());
                    }
                }
            }
            for (String n : new String[] {"c", "d", "e", "f"}) GameState.setShort(n, SIZE);
            thingsPlaced = placed;
            if (System.getProperty("tribes.wild") != null) planWildlife(game, cells);
            else clearWildlife(game, e);
        } catch (IllegalAccessException e) {
            throw new IllegalStateException(e);
        }
    }

    private static volatile int[][] wildSpots = new int[0][];

    /**
     * Thú: game chỉ sinh thú ở một vùng cố định của bản đồ 96 gốc (1 nhóm, tối đa 3 con). Với bản 128: chọn
     * các điểm cỏ trống rải khắp bốn góc, đặt sẵn vài con và cho vùng sinh thú nhảy qua các điểm đó.
     */
    private static void planWildlife(Canvas game, short[][] cells) {
        java.util.ArrayList<int[]> spots = new java.util.ArrayList<int[]>();
        for (int y = 8; y < SIZE - 8; y += 12) {
            for (int x = 8; x < SIZE - 8; x += 12) {
                int[] at = freeSpot(cells, x, y, 3, 3, 0);
                if (at == null || Math.abs(at[0] - x) > 6 || Math.abs(at[1] - y) > 6) continue;
                if (Math.abs(at[0] - 14) < 24 && Math.abs(at[1] - 40) < 24) continue;     // xa chỗ bộ lạc ta
                spots.add(new int[] {at[0] + 1, at[1] + 1});
            }
        }
        wildSpots = spots.toArray(new int[0][]);
        int[] kinds = {0, 2, 0, 2, 1, 2, 0, 2};
        for (int i = 0; i < kinds.length && !spots.isEmpty(); i++) {
            int[] s = spots.get((i * spots.size() / kinds.length + 3) % spots.size());
            spawnBeast(game, kinds[i], s[0], s[1], 0);
        }
        short[][] tab = beastTables(game);
        if (tab != null) {
            int q = GameState.getByte("q", BASE);
            tab[1][tab[0][205] + q] = 10;           // tối đa 10 con của nhóm
            tab[1][tab[0][204] + q] = 12;           // sinh thêm sau mỗi 12 x 40 nhịp
        }
    }

    private static long lastSkip;
    public static volatile int dialogsSkipped;

    /** Trận tùy chỉnh không có hộp thoại nhân vật: nếu vẫn có hộp nào bật lên (màn 17 / 18) thì bấm "không" để đóng ngay. */
    private static void skipDialog() {
        int screen = GameState.getByte("Q", -1);
        if ((screen != 17 && screen != 18) || GameState.getByte("q", -1) < 7) return;
        long now = System.currentTimeMillis();
        if (now - lastSkip < 150) return;
        lastSkip = now;
        dialogsSkipped++;
        Touch.press(-7);
    }

    /** Thú của trận tùy chỉnh bị vẽ nhầm thành người đội mũ (không chọn được, nhảy cóc): bỏ hẳn nơi sinh thú và xóa thú đã có. */
    private static void clearWildlife(Canvas game, short[] e) {
        short[][] tab = beastTables(game);
        if (tab != null) {
            int q = GameState.getByte("q", BASE);
            tab[1][tab[0][202] + q] = 0;
        }
        for (int n = 0; n < BEASTS; n++) e[BEAST + 7 * BEASTS + n] = 0;
    }

    private static short[][] beastTables(Canvas game) {
        try {
            Object sim = null;
            for (java.lang.reflect.Field fl : game.getClass().getDeclaredFields()) {
                fl.setAccessible(true);
                if (fl.getType().getName().equals("b")) sim = fl.get(game);
            }
            if (sim == null) return null;
            short[] consts = null, table = null;
            for (java.lang.reflect.Field fl : sim.getClass().getDeclaredFields()) {
                fl.setAccessible(true);
                if (fl.getType() != short[].class) continue;
                if (fl.getName().equals("a") && ((short[]) fl.get(sim)).length > 300) consts = (short[]) fl.get(sim);
                if (fl.getName().equals("b_w")) table = (short[]) fl.get(sim);
            }
            return consts == null || table == null ? null : new short[][] {consts, table};
        } catch (IllegalAccessException ex) {
            return null;
        }
    }

    /** Mỗi nhịp: chuyển vùng sinh thú của nhóm 0 sang điểm kế tiếp trước khi game xét sinh thú. */
    private static void rotateWildZone() {
        int[][] spots = wildSpots;
        if (spots.length == 0) return;
        int c = GameState.getInt("c", 0);
        if (c % 40 != 5) return;
        Object g = Runtime2d.current();
        if (!(g instanceof Canvas)) return;
        short[][] tab = beastTables((Canvas) g);
        if (tab == null) return;
        int q = GameState.getByte("q", BASE);
        int off = tab[1][tab[0][201] + q];
        int[] spot = spots[(c / 40 * 7 + c / 480) % spots.length];
        tab[1][tab[0][199] + off] = (short) spot[0];
        tab[1][tab[0][200] + off] = (short) spot[1];
    }

    private static final int BEASTS = 22, BEAST = EntityLayout.RA;
    public static volatile int animalsPlaced;                // cho kiểm thử

    /** Gọi f.b(loại, x, y, nhóm): tạo một con thú (hàm của game chỉ dùng cho bản đồ nền), true nếu còn chỗ. */
    private static boolean spawnBeast(Canvas game, int kind, int x, int y, int group) {
        short[] e = GameState.getWords("e");
        int free = 0;
        for (int n = 0; n < BEASTS; n++) if (e[BEAST + 7 * BEASTS + n] == 0) free++;
        if (free == 0) return false;
        try {
            for (java.lang.reflect.Method m : game.getClass().getDeclaredMethods()) {
                Class<?>[] t = m.getParameterTypes();
                if (!m.getName().equals("b") || t.length != 4 || t[0] != int.class || t[3] != int.class || m.getReturnType() != void.class) continue;
                m.setAccessible(true);
                m.invoke(game, kind <= 0 ? 1 : kind, x, y, group);
                return true;
            }
        } catch (ReflectiveOperationException ex) {
            throw new IllegalStateException(ex);
        }
        return false;
    }

    /**
     * Ô nước đơn lẻ (tile 177, vẽ thành hình chữ nhật xanh trơ trọi) ở ba góc ghép thêm: giữa sa mạc trông như
     * lỗi, nên thay bằng ô nền phổ biến nhất xung quanh. Ao ở góc nền (96 x 96 gốc) giữ nguyên.
     */
    private static void dropDryPonds(short[][] tiles, short[][] cells, short[][] art, short[][] info) {
        for (int y = 1; y < SIZE - 1; y++) {
            for (int x = 1; x < SIZE - 1; x++) {
                if ((tiles[y][x] & 255) != 177 || cells[y][x] > 0) continue;
                if (x < HALF && y < HALF) continue;
                int[] count = new int[256];
                int pick = -1, best = 0;
                boolean joined = false;
                for (int dy = -1; dy <= 1; dy++) {
                    for (int dx = -1; dx <= 1; dx++) {
                        if (dx == 0 && dy == 0) continue;
                        int n = tiles[y + dy][x + dx] & 255;
                        if (n == 177) joined = true;
                        if (n >= 100 || cells[y + dy][x + dx] != 0) continue;       // chỉ lấy ô nền đi được
                        if (++count[n] > best) { best = count[n]; pick = n; }
                    }
                }
                if (joined || pick < 0) continue;
                tiles[y][x] = (short) pick;
                cells[y][x] = occupancy(pick, art, info);
            }
        }
    }

    /** Số thực thể địch đã dời / không dời được (cho kiểm thử). */
    public static volatile int enemyMoved, enemyStayed;

    /**
     * Bản đồ nền (góc trên trái) có cả hai phe cách nhau chỉ 25-35 ô. Ở bản đồ rộng, dời cả bộ lạc địch sang
     * góc dưới phải (hướng 4 giờ; cộng 64 cột và 64 hàng): công trình (id 31..60, ô chiếm -id) rồi người (id 51..100, ô chiếm id). Mỗi
     * thực thể tìm chỗ trống quanh vị trí mới; không có chỗ thì ở yên. Chỉ làm khi bắt đầu trận mới.
     */
    private static void relocateEnemy(Canvas game) {
        try {
            short[][] cells = (short[][]) field(game.getClass(), "c", short[][].class).get(game);
            short[] e = GameState.getWords("e");
            int moved = 0, stayed = 0;
            java.util.ArrayList<int[]> oldBases = new java.util.ArrayList<int[]>();      // công trình địch ở chỗ cũ
            for (int id = EntityLayout.NB + 1; id <= 2 * EntityLayout.NB; id++) if (e[B_HP + id] > 0) oldBases.add(new int[] {e[B_X + id], e[B_Y + id]});
            if (System.getProperty("tribes.dbgreloc") != null) System.out.println("  dbg antes tg71=(" + e[TARGET_X + 71] + "," + e[TARGET_Y + 71] + ") pos (" + e[71] + "," + e[Y_OFF + 71] + ") last (" + e[LAST_X + 71] + "," + e[LAST_Y + 71] + ")");
            for (int id = EntityLayout.NB + 1; id <= 2 * EntityLayout.NB; id++) {
                if (e[B_HP + id] <= 0) continue;
                int x = e[B_X + id], y = e[B_Y + id];
                int w = 0, h = 0;
                while (x + w < SIZE && cells[y][x + w] == -id) w++;
                while (y + h < SIZE && cells[y + h][x] == -id) h++;
                if (w == 0 || h == 0) continue;
                int[] at = freeSpot(cells, x + SHIFT, y + SHIFT, w, h, -id);
                if (at == null) { stayed++; continue; }
                for (int j = 0; j < h; j++) for (int i = 0; i < w; i++) cells[y + j][x + i] = 0;
                for (int j = 0; j < h; j++) for (int i = 0; i < w; i++) cells[at[1] + j][at[0] + i] = (short) -id;
                e[B_X + id] = (short) at[0];
                e[B_Y + id] = (short) at[1];
                moved++;
            }
            for (int id = EntityLayout.NP + 1; id <= 2 * EntityLayout.NP; id++) {
                if (e[HP + id] <= 0) continue;
                int x = e[id], y = e[Y_OFF + id];
                int[] at = freeSpot(cells, x + SHIFT, y + SHIFT, 1, 1, id);
                if (at == null) { stayed++; continue; }
                if (cells[y][x] == id) cells[y][x] = 0;
                cells[at[1]][at[0]] = (short) id;
                e[id] = (short) at[0];
                e[Y_OFF + id] = (short) at[1];
                if (e[TARGET_X + id] != 0 || e[TARGET_Y + id] != 0) {
                    e[TARGET_X + id] = (short) at[0];
                    e[TARGET_Y + id] = (short) at[1];
                }
                // đích cũ (nhớ lại): game cho người quay về đó khi đích hiện tại đổi, nên cũng phải dời, không thì quân địch kéo về chỗ cũ
                e[LAST_X + id] = (short) at[0];
                e[LAST_Y + id] = (short) at[1];
                moved++;
            }
            if (System.getProperty("tribes.dbgreloc") != null) System.out.println("  dbg sau tg71=(" + e[TARGET_X + 71] + "," + e[TARGET_Y + 71] + ") pos (" + e[71] + "," + e[Y_OFF + 71] + ")");
            enemyMoved = moved;
            enemyStayed = stayed;
            if (System.getProperty("tribes.noscripts") == null) shiftEnemyScripts(game, oldBases);
        } catch (IllegalAccessException ex) {
            throw new IllegalStateException(ex);
        }
    }

    /**
     * Sau khi dời bộ lạc địch xuống góc 4h, game vẫn giao cho người địch những đích cũ ở góc trên trái
     * (đích tính theo tọa độ gốc), nên họ kéo về chỗ cũ. Đích nào nằm ở góc cũ mà người đang đứng ở góc mới
     * (và không phải đi đánh nhà ta) thì dời theo + SHIFT.
     */
    private static void keepEnemyHome() {
        short[] e = GameState.getWords("e");
        for (int id = EntityLayout.NP + 1; id <= 2 * EntityLayout.NP; id++) {
            if (e[HP + id] <= 0) continue;
            int tx = e[TARGET_X + id], ty = e[TARGET_Y + id];
            if (tx <= 0 || ty <= 0 || tx >= 64 || ty >= 64) continue;
            if (nearOurBuilding(e, tx, ty)) continue;
            e[TARGET_X + id] = (short) Math.min(SIZE - 4, tx + SHIFT);
            e[TARGET_Y + id] = (short) Math.min(SIZE - 5, ty + SHIFT);
        }
    }

    /**
     * AI địch xây lại nhà theo danh sách ô cố định (b.ar: x ở S[245], y ở S[246], khoảng chỉ số ở S[247]) và cho quân
     * mới xuất hiện trong các hình chữ nhật cố định (b.n: S[266] / S[271]): tất cả theo tọa độ gốc nên kéo địch về chỗ cũ.
     * Dời danh sách xây lại theo + SHIFT, và hình chữ nhật nằm gần nhà cũ của địch.
     */
    private static void shiftEnemyScripts(Canvas game, java.util.ArrayList<int[]> oldBases) {
        short[][] tab = beastTables(game);
        if (tab == null) return;
        short[] S = tab[0], T = tab[1];
        int q = GameState.getByte("q", BASE);
        int lo = T[S[247] + q] & 255, hi = T[S[247] + q + 1] & 255;
        int spots = 0;
        for (int i = lo; i < hi && i < 200; i++) {
            int x = T[S[245] + i], y = T[S[246] + i];
            if (x <= 0 || y <= 0 || x + SHIFT > SIZE - 6 || y + SHIFT > SIZE - 6) continue;
            T[S[245] + i] = (short) (x + SHIFT);
            T[S[246] + i] = (short) (y + SHIFT);
            spots++;
        }
        int rects = 0;
        for (int base : new int[] {266, 271}) {
            int rlo = T[S[base + 1] + q] & 255, rhi = T[S[base + 1] + q + 1] & 255;
            for (int i = rlo; i < rhi && i < 64; i++) {
                int at = S[base] + i * 4;
                int x1 = T[at], y1 = T[at + 1], x2 = T[at + 2], y2 = T[at + 3];
                if (x2 + SHIFT > SIZE - 4 || y2 + SHIFT > SIZE - 5 || x1 < 0 || y1 < 0) continue;
                int cx = (x1 + x2) / 2, cy = (y1 + y2) / 2;
                boolean near = false;
                for (int[] b : oldBases) if (Math.abs(b[0] - cx) <= 26 && Math.abs(b[1] - cy) <= 26) { near = true; break; }
                if (!near) continue;
                T[at] = (short) (x1 + SHIFT); T[at + 1] = (short) (y1 + SHIFT);
                T[at + 2] = (short) (x2 + SHIFT); T[at + 3] = (short) (y2 + SHIFT);
                rects++;
            }
        }
        scriptShifts = spots * 1000 + rects;
        if (System.getProperty("tribes.dbgreloc") != null) System.out.println("  dbg enemy scripts: spots " + spots + " rects " + rects + " lo " + lo + " hi " + hi);
    }

    public static volatile int scriptShifts;

    private static boolean nearOurBuilding(short[] e, int x, int y) {
        for (int b = 1; b <= EntityLayout.NB; b++) {
            if (e[B_HP + b] <= 0) continue;
            if (Math.abs(e[B_X + b] - x) <= 16 && Math.abs(e[B_Y + b] - y) <= 16) return true;
        }
        return false;
    }

    private static final int SHIFT = 64, Y_OFF = EntityLayout.map(101), HP = EntityLayout.map(1919),
            TARGET_X = EntityLayout.map(3131), TARGET_Y = EntityLayout.map(3232),
            LAST_X = EntityLayout.map(6262), LAST_Y = EntityLayout.map(6363),
            B_X = EntityLayout.map(8383), B_Y = EntityLayout.map(8444), B_HP = EntityLayout.map(8505);

    /** Chỗ trống w x h gần (x, y) nhất (bán kính tới 24 ô), null nếu không có. */
    private static int[] freeSpot(short[][] cells, int x, int y, int w, int h, int self) {
        for (int r = 0; r <= 24; r++) {
            for (int dy = -r; dy <= r; dy++) {
                for (int dx = -r; dx <= r; dx++) {
                    if (Math.max(Math.abs(dx), Math.abs(dy)) != r) continue;
                    int nx = x + dx, ny = y + dy;
                    if (nx < 3 || ny < 3 || nx + w > SIZE - 3 || ny + h > SIZE - 4) continue;
                    boolean free = true;
                    for (int j = 0; j < h && free; j++) for (int i = 0; i < w && free; i++) free = cells[ny + j][nx + i] == 0;
                    if (free) return new int[] {nx, ny};
                }
            }
        }
        return null;
    }

    public static volatile int thingsPlaced;                 // cho kiểm thử

    static final int PASSES = 4, PASS_WIDTH = 3, REACH = 22;

    /**
     * Mỗi bản đồ nguồn có viền rừng / vách đá, nên bốn góc ghép lại bị ngăn cách. Mở vài lối đi
     * rộng 3 ô qua mỗi đường ghép (dọc x = 64, ngang y = 64), ở những chỗ hai bên gần nhau nhất:
     * các ô chặn trên lối được thay bằng ô đất trống lấy từ đầu lối. Chọn lối theo cùng một cách
     * mỗi lần nên tải lại bản lưu cho đúng bản đồ cũ.
     */
    private static void carve(short[][] tiles, short[][] cells, boolean vertical) {
        int[] cost = new int[SIZE], from = new int[SIZE], to = new int[SIZE];
        for (int k = 3; k < SIZE - 3; k++) {
            int a = -1, b = -1;
            for (int d = 1; d <= REACH && a < 0; d++) if (free(cells, vertical, k, HALF - d)) a = HALF - d;
            for (int d = 0; d < REACH && b < 0; d++) if (free(cells, vertical, k, HALF + d)) b = HALF + d;
            cost[k] = a < 0 || b < 0 ? Integer.MAX_VALUE : b - a;
            from[k] = a;
            to[k] = b;
        }
        boolean[] used = new boolean[SIZE];
        for (int n = 0; n < PASSES; n++) {
            int best = -1, bestCost = Integer.MAX_VALUE;
            // hai lối đầu: mỗi nửa đường ghép một lối (nối đủ cả bốn góc), sau đó chọn tự do
            int lo = n == 0 ? 4 : n == 1 ? HALF + 2 : 4, hi = n == 0 ? HALF - 2 : SIZE - 4;
            for (int k = lo; k < hi; k++) {
                if (used[k]) continue;
                int c = 0;
                for (int j = -1; j <= 1; j++) c = Math.max(c, cost[k + j]);
                if (c < bestCost) {
                    bestCost = c;
                    best = k;
                }
            }
            if (best < 0) break;
            for (int k = Math.max(0, best - 14); k < Math.min(SIZE, best + 15); k++) used[k] = true;
            int a = Math.min(from[best - 1], Math.min(from[best], from[best + 1]));
            int b = Math.max(to[best - 1], Math.max(to[best], to[best + 1]));
            for (int j = -1; j <= 1; j++) {
                int k = best + j;
                short ground = vertical ? tiles[k][from[k]] : tiles[from[k]][k];
                for (int t = a; t <= b; t++) {
                    int x = vertical ? t : k, y = vertical ? k : t;
                    if (cells[y][x] == 0) continue;
                    if (cells[y][x] > 0 || cells[y][x] < -2 * EntityLayout.NB && cells[y][x] > -124 - EntityLayout.shift()) continue;
                    if (tiles[y][x] != ground) carved++;
                    tiles[y][x] = ground;
                    cells[y][x] = 0;
                    lane[y][x] = true;
                }
            }
            passes++;
        }
    }

    public static volatile int passes, carved;

    // ------------------------------------------------------------------ làm liền các đường ghép

    /** Dải hai bên đường ghép (x = 64, y = 64) được tổng hợp lại cho liền mạch; thử lần lượt các bề rộng. */
    static final int[] BANDS = {6, 9, 13, 18};
    private static boolean[][] lane;                 // ô nằm trên lối đi đã mở (phải giữ đi được)
    public static volatile int blendBand;            // cho kiểm thử: bề rộng dải đã dùng (0: giữ nguyên bản ghép)
    public static volatile int blendBadWindows;      // khối 2 x 2 không có trong bản đồ nguồn còn lại ở dải

    /** Ô nằm trong dải ghép đã tổng hợp lại (cho kiểm thử). */
    public static boolean inSeamBand(int x, int y) { return blendBand > 0 && inBand(x, y, blendBand); }

    private static boolean inBand(int x, int y, int band) {
        return Math.abs(x - HALF) < band || Math.abs(y - HALF) < band || Math.abs(x - HALF + 1) < band || Math.abs(y - HALF + 1) < band;
    }

    /** Luật ghép tile học từ bản đồ nguồn: tile nào được đứng cạnh tile nào theo từng hướng, và các khối 2 x 2 hợp lệ. */
    private static final class Rules {
        final long[] right = new long[1024], left = new long[1024], down = new long[1024], up = new long[1024];
        final java.util.HashSet<Integer> windows = new java.util.HashSet<Integer>();
        final boolean[] universe = new boolean[256];

        static void set(long[] m, int a, int b) { m[a * 4 + (b >> 6)] |= 1L << (b & 63); }

        Rules(short[][][] sources) {
            for (short[][] src : sources) {
                for (int y = 0; y < HALF; y++) {
                    for (int x = 0; x < HALF; x++) {
                        int t = canon(src[y][x] & 255);
                        universe[t] = true;
                        if (x < HALF - 1) { int r = canon(src[y][x + 1] & 255); set(right, t, r); set(left, r, t); }
                        if (y < HALF - 1) { int d = canon(src[y + 1][x] & 255); set(down, t, d); set(up, d, t); }
                        if (x < HALF - 1 && y < HALF - 1) windows.add(window(canon(src[y][x] & 255), canon(src[y][x + 1] & 255), canon(src[y + 1][x] & 255), canon(src[y + 1][x + 1] & 255)));
                    }
                }
            }
        }
    }

    /** Đất nền 0..8 do game cộng ngẫu nhiên 0..2 vào loại đất (0, 3, 6): quy về loại để kết quả không phụ thuộc số ngẫu nhiên. */
    private static int canon(int t) { return t <= 8 ? t / 3 * 3 : t; }

    private static int window(int a, int b, int c, int d) { return a | b << 8 | c << 16 | d << 24; }

    /**
     * Bốn bản đồ nguồn có mép riêng (hồ, vách đá, rừng cắt thẳng ở x = 63 / 64) nên ghép lại có đường nối.
     * Học từ bốn bản đồ nguồn tile nào được đứng cạnh tile nào, rồi tổng hợp lại các ô quanh đường ghép theo kiểu
     * "wave function collapse": hai ô kề nhau luôn là cặp hợp lệ, ô nào còn giữ được tile cũ thì giữ, khi chọn
     * ưu tiên tile tạo ra khối 2 x 2 đã gặp trong bản đồ nguồn (góc viền khớp). Ô có vật thể / người / công
     * trình giữ nguyên, ô trên lối đã mở giữ khả năng đi lại. Thứ tự và lựa chọn dùng bộ sinh số cố định nên
     * tải lại bản lưu ra đúng bản đồ cũ. Không tổng hợp được (hoặc mất đường đi giữa các góc) thì giữ bản ghép thô.
     */
    private static void blendSeams(short[][] tiles, short[][] cells, short[][][] sources, short[][] art, short[][] info) {
        Rules rules = new Rules(sources);
        boolean[] free = new boolean[256];
        for (int t = 0; t < 256; t++) free[t] = occupancy(t, art, info) == 0;
        short[][] original = new short[SIZE][SIZE], savedCells = new short[SIZE][SIZE];
        for (int y = 0; y < SIZE; y++) {
            for (int x = 0; x < SIZE; x++) original[y][x] = (short) canon(tiles[y][x] & 255);
            System.arraycopy(cells[y], 0, savedCells[y], 0, SIZE);
        }
        if (DBG) { long h = 7, hc = 7; for (int y = 0; y < SIZE; y++) for (int x = 0; x < SIZE; x++) { h = h * 31 + original[y][x]; hc = hc * 31 + savedCells[y][x]; } System.out.println("blend input tiles " + h + " cells " + hc); }
        blendBand = 0;
        for (int band : BANDS) {
            boolean[][] var = new boolean[SIZE][SIZE];
            for (int y = 0; y < SIZE; y++) {
                for (int x = 0; x < SIZE; x++) {
                    int c = savedCells[y][x];
                    var[y][x] = inBand(x, y, band) && (c == 0 || c == -126 - EntityLayout.shift() || c == -125 - EntityLayout.shift() || c == -124 - EntityLayout.shift());
                }
            }
            for (int attempt = 0; attempt < 4; attempt++) {
                short[][] out = synthesize(original, var, rules, free, attempt);
                if (DBG) System.out.println("blend band " + band + " attempt " + attempt + " synth=" + (out != null));
                if (out == null) continue;
                polish(out, var, rules);
                short[][] newCells = new short[SIZE][SIZE];
                for (int y = 0; y < SIZE; y++) {
                    System.arraycopy(savedCells[y], 0, newCells[y], 0, SIZE);
                    for (int x = 0; x < SIZE; x++) {
                        if (var[y][x] && out[y][x] != original[y][x]) newCells[y][x] = occupancy(out[y][x] & 255, art, info);
                    }
                }
                if (!connected(newCells)) { if (DBG) System.out.println("blend not connected"); continue; }
                int bad = 0;
                for (int y = 0; y < SIZE - 1; y++) {
                    for (int x = 0; x < SIZE - 1; x++) {
                        if (inBand(x, y, band) && !rules.windows.contains(window(out[y][x] & 255, out[y][x + 1] & 255, out[y + 1][x] & 255, out[y + 1][x + 1] & 255))) { bad++; if (DBG) System.out.println("blend badwin " + x + "," + y); }
                    }
                }
                blendBadWindows = bad;
                for (int y = 0; y < SIZE; y++) {
                    for (int x = 0; x < SIZE; x++) {
                        if (var[y][x] && out[y][x] != original[y][x]) {
                            int t = out[y][x] & 255;
                            tiles[y][x] = (short) (t <= 8 ? t + (x * 7 + y * 13) % 3 : t);   // đất nền: biến thể cố định theo ô
                        }
                    }
                    System.arraycopy(newCells[y], 0, cells[y], 0, SIZE);
                }
                blendBand = band;
                if (DBG) { long h = 7; for (int y = 0; y < SIZE; y++) for (int x = 0; x < SIZE; x++) h = h * 31 + canon(tiles[y][x] & 255); System.out.println("blend output " + h); }
                return;
            }
        }
    }

    private static final boolean DBG = System.getProperty("tribes.dbgblend") != null;
    private static int[] trailCell = new int[1 << 12];
    private static long[] trailVal = new long[1 << 14];
    private static int trailN;
    private static final int[] DX = {1, -1, 0, 0}, DY = {0, 0, 1, -1};

    /** Một lượt WFC trên vùng "var"; trả về bản đồ ô mới hoặc null nếu mâu thuẫn. */
    private static short[][] synthesize(short[][] original, boolean[][] var, Rules rules, boolean[] free, int attempt) {
        final int N = SIZE * SIZE;
        long[] dom = new long[N * 4];
        int[] size = new int[N];
        int vn = 0;
        int[] vlist = new int[N];
        for (int i = 0; i < N; i++) {
            int x = i % SIZE, y = i / SIZE;
            if (!var[y][x]) {
                int t = original[y][x] & 255;
                dom[i * 4 + (t >> 6)] |= 1L << (t & 63);
                size[i] = 1;
            } else {
                vlist[vn++] = i;
                for (int t = 0; t < 256; t++) {
                    if (rules.universe[t]) { dom[i * 4 + (t >> 6)] |= 1L << (t & 63); size[i]++; }
                }
            }
        }
        java.util.ArrayDeque<Integer> queue = new java.util.ArrayDeque<Integer>();
        boolean[] queued = new boolean[N];
        for (int k = 0; k < vn; k++) { queue.add(vlist[k]); queued[vlist[k]] = true; }
        if (!propagate(dom, size, queue, queued, rules, var)) { if (DBG) System.out.println("blend initial AC fails"); return null; }
        long seed = 987654321L + attempt * 7919L;
        while (true) {
            int pick = -1, best = Integer.MAX_VALUE;
            for (int k = 0; k < vn; k++) {
                int i = vlist[k];
                if (size[i] > 1 && size[i] < best) { best = size[i]; pick = i; }
            }
            if (pick < 0) break;
            int x = pick % SIZE, y = pick / SIZE;
            int orig = original[y][x] & 255;
            trailN = 0;
            while (true) {
                int choice = -1, bestScore = Integer.MAX_VALUE;
                for (int t = 0; t < 256; t++) {
                    if ((dom[pick * 4 + (t >> 6)] >>> (t & 63) & 1) == 0) continue;
                    // khối 2 x 2 đã xác định hết mà không có trong nguồn: phạt nặng
                    int sc = 0;
                    for (int dy = -1; dy <= 0; dy++) {
                        for (int dx = -1; dx <= 0; dx++) {
                            int wx = x + dx, wy = y + dy;
                            if (wx < 0 || wy < 0 || wx > SIZE - 2 || wy > SIZE - 2) continue;
                            int[] w = new int[4];
                            boolean known = true;
                            for (int k = 0; k < 4; k++) {
                                int cx = wx + (k & 1), cy = wy + (k >> 1), ci = cy * SIZE + cx;
                                if (cx == x && cy == y) { w[k] = t; continue; }
                                if (size[ci] != 1) { known = false; break; }
                                for (int q = 0; q < 4; q++) if (dom[ci * 4 + q] != 0) { w[k] = q * 64 + Long.numberOfTrailingZeros(dom[ci * 4 + q]); break; }
                            }
                            if (known && !rules.windows.contains(window(w[0], w[1], w[2], w[3]))) sc += 100;
                        }
                    }
                    if (t != orig) sc += 10;
                    if (lane[y][x] && !free[t]) sc += 50;
                    seed = seed * 6364136223846793005L + 1442695040888963407L;
                    if (attempt > 0) sc += (int) ((seed >>> 33) % (3 * attempt));
                    if (sc < bestScore) { bestScore = sc; choice = t; }
                }
                long o0 = dom[pick * 4], o1 = dom[pick * 4 + 1], o2 = dom[pick * 4 + 2], o3 = dom[pick * 4 + 3];
                int mark = trailN;
                record(pick, o0, o1, o2, o3);
                for (int w = 0; w < 4; w++) dom[pick * 4 + w] = 0;
                dom[pick * 4 + (choice >> 6)] = 1L << (choice & 63);
                size[pick] = 1;
                for (int d = 0; d < 4; d++) {
                    int nx = x + DX[d], ny = y + DY[d];
                    if (nx >= 0 && ny >= 0 && nx < SIZE && ny < SIZE && var[ny][nx] && !queued[ny * SIZE + nx]) { queue.add(ny * SIZE + nx); queued[ny * SIZE + nx] = true; }
                }
                if (propagate(dom, size, queue, queued, rules, var)) break;
                undo(dom, size, mark);
                // lựa chọn này dẫn tới mâu thuẫn: loại khỏi miền rồi thử lựa chọn khác của cùng ô
                dom[pick * 4 + (choice >> 6)] &= ~(1L << (choice & 63));
                size[pick]--;
                if (size[pick] == 0) { if (DBG) System.out.println("blend dead cell " + x + "," + y); return null; }
                for (int d = 0; d < 4; d++) {
                    int nx = x + DX[d], ny = y + DY[d];
                    if (nx >= 0 && ny >= 0 && nx < SIZE && ny < SIZE && var[ny][nx] && !queued[ny * SIZE + nx]) { queue.add(ny * SIZE + nx); queued[ny * SIZE + nx] = true; }
                }
                queue.add(pick); queued[pick] = true;
                if (!propagate(dom, size, queue, queued, rules, var)) { if (DBG) System.out.println("blend fail after ban " + x + "," + y); return null; }
                trailN = 0;
                if (size[pick] == 1) break;
            }
        }
        short[][] out = new short[SIZE][SIZE];
        for (int i = 0; i < N; i++) {
            for (int q = 0; q < 4; q++) {
                if (dom[i * 4 + q] != 0) { out[i / SIZE][i % SIZE] = (short) (q * 64 + Long.numberOfTrailingZeros(dom[i * 4 + q])); break; }
            }
        }
        return out;
    }

    /** Số khối 2 x 2 quanh ô (x, y) không có trong bản đồ nguồn nếu ô mang tile t. */
    private static int badAround(short[][] m, int x, int y, int t, Rules rules) {
        int bad = 0;
        for (int wy = y - 1; wy <= y; wy++) {
            for (int wx = x - 1; wx <= x; wx++) {
                if (wx < 0 || wy < 0 || wx > SIZE - 2 || wy > SIZE - 2) continue;
                int w = 0;
                for (int k = 0; k < 4; k++) {
                    int cx = wx + (k & 1), cy = wy + (k >> 1);
                    int v = cx == x && cy == y ? t : m[cy][cx] & 255;
                    w |= v << (8 * k);
                }
                if (!rules.windows.contains(w)) bad++;
            }
        }
        return bad;
    }

    /** Leo đồi: đổi từng ô trong dải sang tile (vẫn hợp lệ theo cặp kề nhau) làm giảm số khối 2 x 2 lạ, tới khi hết cải thiện. */
    private static void polish(short[][] m, boolean[][] var, Rules rules) {
        for (int pass = 0; pass < 12; pass++) {
            int changed = 0;
            for (int y = 0; y < SIZE; y++) {
                for (int x = 0; x < SIZE; x++) {
                    if (!var[y][x]) continue;
                    int cur = m[y][x] & 255;
                    int curBad = badAround(m, x, y, cur, rules);
                    if (curBad == 0) continue;
                    long[] allow = {-1L, -1L, -1L, -1L};
                    if (x + 1 < SIZE) and4(allow, rules.left, m[y][x + 1] & 255);
                    if (x > 0) and4(allow, rules.right, m[y][x - 1] & 255);
                    if (y + 1 < SIZE) and4(allow, rules.up, m[y + 1][x] & 255);
                    if (y > 0) and4(allow, rules.down, m[y - 1][x] & 255);
                    int best = cur, bestBad = curBad;
                    for (int q = 0; q < 4; q++) {
                        long bits = allow[q];
                        while (bits != 0) {
                            int t = q * 64 + Long.numberOfTrailingZeros(bits);
                            bits &= bits - 1;
                            if (!rules.universe[t] || t == cur) continue;
                            int b = badAround(m, x, y, t, rules);
                            if (b < bestBad) { bestBad = b; best = t; }
                        }
                    }
                    if (best != cur) { m[y][x] = (short) best; changed++; }
                }
            }
            if (DBG) System.out.println("blend polish pass " + pass + " changed " + changed);
            if (changed == 0) break;
        }
    }

    private static void and4(long[] allow, long[] table, int t) {
        for (int q = 0; q < 4; q++) allow[q] &= table[t * 4 + q];
    }

    private static void record(int c, long a0, long a1, long a2, long a3) {
        if (trailN == trailCell.length) {
            trailCell = java.util.Arrays.copyOf(trailCell, trailN * 2);
            trailVal = java.util.Arrays.copyOf(trailVal, trailN * 8);
        }
        trailCell[trailN] = c;
        trailVal[trailN * 4] = a0; trailVal[trailN * 4 + 1] = a1; trailVal[trailN * 4 + 2] = a2; trailVal[trailN * 4 + 3] = a3;
        trailN++;
    }

    private static void undo(long[] dom, int[] size, int mark) {
        while (trailN > mark) {
            trailN--;
            int c = trailCell[trailN];
            for (int q = 0; q < 4; q++) dom[c * 4 + q] = trailVal[trailN * 4 + q];
            size[c] = Long.bitCount(dom[c * 4]) + Long.bitCount(dom[c * 4 + 1]) + Long.bitCount(dom[c * 4 + 2]) + Long.bitCount(dom[c * 4 + 3]);
        }
    }

    /** Lọc miền giá trị theo luật cặp ô kề nhau tới khi ổn định; false nếu có ô hết giá trị. */
    private static boolean propagate(long[] dom, int[] size, java.util.ArrayDeque<Integer> queue, boolean[] queued, Rules rules, boolean[][] var) {
        long[][] table = {rules.left, rules.right, rules.up, rules.down};   // theo hướng của láng giềng so với ô: DX/DY
        while (!queue.isEmpty()) {
            int c = queue.poll();
            queued[c] = false;
            int x = c % SIZE, y = c / SIZE;
            long a0 = dom[c * 4], a1 = dom[c * 4 + 1], a2 = dom[c * 4 + 2], a3 = dom[c * 4 + 3];
            long n0 = a0, n1 = a1, n2 = a2, n3 = a3;
            for (int d = 0; d < 4; d++) {
                int nx = x + DX[d], ny = y + DY[d];
                if (nx < 0 || ny < 0 || nx >= SIZE || ny >= SIZE) continue;
                int ni = ny * SIZE + nx;
                long[] r = table[d];   // láng giềng ở hướng d có tile t thì ô này phải thuộc r[t]
                long m0 = 0, m1 = 0, m2 = 0, m3 = 0;
                for (int q = 0; q < 4; q++) {
                    long bits = dom[ni * 4 + q];
                    while (bits != 0) {
                        int t = q * 64 + Long.numberOfTrailingZeros(bits);
                        bits &= bits - 1;
                        m0 |= r[t * 4]; m1 |= r[t * 4 + 1]; m2 |= r[t * 4 + 2]; m3 |= r[t * 4 + 3];
                    }
                }
                n0 &= m0; n1 &= m1; n2 &= m2; n3 &= m3;
            }
            if ((n0 | n1 | n2 | n3) == 0) { queue.clear(); java.util.Arrays.fill(queued, false); return false; }
            if (n0 != a0 || n1 != a1 || n2 != a2 || n3 != a3) {
                record(c, a0, a1, a2, a3);
                dom[c * 4] = n0; dom[c * 4 + 1] = n1; dom[c * 4 + 2] = n2; dom[c * 4 + 3] = n3;
                size[c] = Long.bitCount(n0) + Long.bitCount(n1) + Long.bitCount(n2) + Long.bitCount(n3);
                for (int d = 0; d < 4; d++) {
                    int nx = x + DX[d], ny = y + DY[d];
                    if (nx < 0 || ny < 0 || nx >= SIZE || ny >= SIZE || !var[ny][nx]) continue;
                    int ni = ny * SIZE + nx;
                    if (!queued[ni]) { queue.add(ni); queued[ni] = true; }
                }
            }
        }
        return true;
    }

    /** Từ một ô trống gần góc trên trái của bản nền, đi tới được mỗi góc (> 500 ô)? */
    private static boolean connected(short[][] cells) {
        int sx = -1, sy = -1;
        for (int y = 6; y < HALF - 6 && sx < 0; y++) for (int x = 6; x < HALF - 6; x++) if (cells[y][x] == 0) { sx = x; sy = y; break; }
        if (sx < 0) return false;
        boolean[][] seen = new boolean[SIZE][SIZE];
        int[] stack = new int[SIZE * SIZE];
        int sp = 0;
        stack[sp++] = sy * SIZE + sx;
        seen[sy][sx] = true;
        int[] count = new int[4];
        while (sp > 0) {
            int v = stack[--sp], x = v % SIZE, y = v / SIZE;
            count[(x >= HALF ? 1 : 0) + (y >= HALF ? 2 : 0)]++;
            for (int d = 0; d < 4; d++) {
                int nx = x + (d == 0 ? 1 : d == 1 ? -1 : 0), ny = y + (d == 2 ? 1 : d == 3 ? -1 : 0);
                if (nx < 0 || ny < 0 || nx >= SIZE || ny >= SIZE || seen[ny][nx]) continue;
                int c = cells[ny][nx];
                if (c < 0) continue;                    // chặn (đúng như phép thử đi bộ của game)
                seen[ny][nx] = true;
                stack[sp++] = ny * SIZE + nx;
            }
        }
        return count[0] > 500 && count[1] > 500 && count[2] > 500 && count[3] > 500;
    }


    private static boolean free(short[][] cells, boolean vertical, int k, int t) {
        return (vertical ? cells[k][t] : cells[t][k]) == 0;
    }

    /** Ô chiếm chỗ của một ô địa hình, theo f.aN(): -126 chặn, -125, -124 cây / đá, 0 trống. */
    static short occupancy(int tile, short[][] art, short[][] info) {
        int cell = 0;
        boolean blocked = tile >= 175 || (((art[9][tile] & 65535) >> 13) & 1) == 1;
        if (blocked) cell = -126 - EntityLayout.shift();
        if ((((info[16][tile] & 65535) >> 6) & 3) == 2) cell = -125 - EntityLayout.shift();
        if (tile >= 180 && tile <= 231) cell = -124 - EntityLayout.shift();
        return (short) cell;
    }

    private static int freeObjects(short[] e) {
        int n = 0;
        for (int i = 0; i < OBJECT_SLOTS; i++) if (e[OBJ_TYPE + i] == 0) n++;
        return n;
    }

    private static short[] snapshotObjects(short[] e) {
        short[] copy = new short[OBJECT_SLOTS * 5];
        int[] bases = {OBJ_X, OBJ_Y, OBJ_TYPE, OBJ_VALUE, OBJ_STATE};
        for (int b = 0; b < 5; b++) System.arraycopy(e, bases[b], copy, b * OBJECT_SLOTS, OBJECT_SLOTS);
        return copy;
    }

    private static void restoreObjects(short[] e, short[] copy) {
        int[] bases = {OBJ_X, OBJ_Y, OBJ_TYPE, OBJ_VALUE, OBJ_STATE};
        for (int b = 0; b < 5; b++) System.arraycopy(copy, b * OBJECT_SLOTS, e, bases[b], OBJECT_SLOTS);
    }

    private static void clear(short[][] tiles, short[][] cells) {
        for (int y = 0; y < SIZE; y++) {
            java.util.Arrays.fill(tiles[y], (short) 0);
            java.util.Arrays.fill(cells[y], (short) 0);
        }
    }

    // ------------------------------------------------------------------ tệp phụ cạnh file lưu

    /** RecordStore báo kho vừa mở (game mở "t1" ngay trước khi tải). */
    public static void opened(String name) {
        opened = name;
    }

    /** RecordStore báo game vừa ghi xong bản lưu "name": ghi / xóa tệp phụ tương ứng. */
    public static void saved(String name) {
        if (!name.matches("t[1-9]")) return;
        File file = sidecar(name);
        if (!active) {
            file.delete();
            return;
        }
        try {
            Object game = Runtime2d.current();
            int[][][] fog = (int[][][]) field(game.getClass(), "a", int[][][].class).get(game);
            File tmp = new File(file.getPath() + ".tmp");
            DataOutputStream out = new DataOutputStream(new FileOutputStream(tmp));
            try {
                out.writeInt(2);                              // phiên bản 2: có số công trình mỗi phe
                out.writeInt(EntityLayout.NB);
                out.writeInt(fog[0].length);
                out.writeInt(fog[0][0].length);
                for (int[] col : fog[0]) for (int v : col) out.writeInt(v);
            } finally {
                out.close();
            }
            if (!tmp.renameTo(file)) throw new IOException("khong doi ten duoc");
        } catch (IOException | IllegalAccessException e) {
            System.err.println("khong ghi duoc tep ban do rong: " + e);
        }
    }

    /** Sương mù đã ghi cho bản lưu "name", null nếu đó không phải bản đồ rộng. */
    private static int[][] readSidecar(String name) {
        File file = sidecar(name);
        if (!file.exists()) return null;
        try {
            DataInputStream in = new DataInputStream(new FileInputStream(file));
            try {
                int version = in.readInt();
                if (version != 1 && version != 2) return null;
                sidecarNb = version == 2 ? in.readInt() : 30;   // bản lưu cũ: mã ô theo 30 công trình
                if (sidecarNb < 30 || sidecarNb > EntityLayout.NB_MAX) return null;
                int cols = in.readInt(), rows = in.readInt();
                if (cols < 1 || cols > 8 || rows < 1 || rows > 512) return null;
                int[][] fog = new int[cols][rows];
                for (int[] col : fog) for (int i = 0; i < rows; i++) col[i] = in.readInt();
                return fog;
            } finally {
                in.close();
            }
        } catch (IOException e) {
            return null;
        }
    }

    private static int sidecarNb = 30;

    private static File sidecar(String name) {
        return new File(Runtime2d.host.storageDir(), "xmap_" + name + ".dat");
    }
}
