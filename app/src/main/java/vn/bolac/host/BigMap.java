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
    private static final int OBJ_X = 9733, OBJ_Y = 9783, OBJ_TYPE = 9833, OBJ_VALUE = 9883,
            OBJ_STATE = 9933;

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
        call(game, "aN");
        if (active) expand(game);
    }

    /** Thay f.aN() trong lúc tải bản lưu (f.d(I)Z): bản đồ rộng hay không theo tệp phụ. */
    public static void loadSaved(Canvas game) {
        if (System.getProperty("tribes.trace") != null) new Throwable("loadSaved " + opened + " q=" + GameState.getByte("q", -1)).printStackTrace(System.out);
        ensure(game);
        int[][] fog = readSidecar(opened);
        active = fog != null && GameState.getByte("q", -1) == BASE;
        fogToRestore = active ? fog : null;
        call(game, "aN");
        if (active) expand(game);
    }

    /** Gọi mỗi nhịp game: tải xong thì trả lại phần sương mù ngoài 96 x 96 đã ghi ở tệp phụ. */
    static void tick() {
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
            for (int k = 0; k < QUADRANTS.length; k++) {
                int[] quad = QUADRANTS[k];
                GameState.setByte("q", quad[0]);
                call(game, "aN");
                for (int y = 0; y < HALF; y++) {
                    System.arraycopy(tiles[y], 0, parts[k][y], 0, HALF);
                    for (int x = 0; x < HALF; x++) {
                        int cell = cells[y][x];
                        if (cell <= -61 && cell >= -61 - (OBJECT_SLOTS - 1) && y > 0 && x > 0
                                && y < HALF - 1 && x < HALF - 1) {
                            int slot = -61 - cell;
                            things.add(new Thing(e[OBJ_TYPE + slot], quad[1] + x, quad[2] + y,
                                    e[OBJ_VALUE + slot]));
                        }
                    }
                }
                restoreObjects(e, objects);
                clear(tiles, cells);
            }
            GameState.setByte("q", base);
            for (int i = 0; i < OBJECT_SLOTS; i++) e[OBJ_TYPE + i] = 0;   // như sau f.aM()
            call(game, "aN");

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
                    if (inBase && cells[y][x] != -126) continue;       // hàng 0 của nền: viền
                    if (cells[y][x] <= -61 || cells[y][x] > 0) continue; // vật thể, người của nền
                    cells[y][x] = occupancy(tiles[y][x] & 255, art, info);
                }
            }
            passes = carved = 0;
            carve(tiles, cells, true);
            carve(tiles, cells, false);
            for (int i = 0; i < SIZE; i++) {                           // viền mới
                cells[0][i] = -126;
                cells[SIZE - 1][i] = -126;
                cells[i][SIZE - 1] = -126;
            }
            int placed = 0;
            for (Thing t : things) {
                if (freeObjects(e) <= KEEP_FREE) break;
                if (cells[t.y][t.x] != -126 && cells[t.y][t.x] != 0) continue;
                GameState.addObject(t.type, t.x, t.y, t.value);
                placed++;
                if (t.type == 5) {                                     // như hậu xử lý của aN
                    for (int dx = -1; dx <= 1; dx += 2) {
                        int n = tiles[t.y][t.x + dx] & 255;
                        if (n == 33 || n == 34 || n == 37 || n == 38) cells[t.y][t.x + dx] = -127;
                    }
                }
            }
            for (String n : new String[] {"c", "d", "e", "f"}) GameState.setShort(n, SIZE);
            thingsPlaced = placed;
        } catch (IllegalAccessException e) {
            throw new IllegalStateException(e);
        }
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
                    if (cells[y][x] > 0 || cells[y][x] < -60 && cells[y][x] > -124) continue;
                    if (tiles[y][x] != ground) carved++;
                    tiles[y][x] = ground;
                    cells[y][x] = 0;
                }
            }
            passes++;
        }
    }

    public static volatile int passes, carved;

    private static boolean free(short[][] cells, boolean vertical, int k, int t) {
        return (vertical ? cells[k][t] : cells[t][k]) == 0;
    }

    /** Ô chiếm chỗ của một ô địa hình, theo f.aN(): -126 chặn, -125, -124 cây / đá, 0 trống. */
    static short occupancy(int tile, short[][] art, short[][] info) {
        int cell = 0;
        boolean blocked = tile >= 175 || (((art[9][tile] & 65535) >> 13) & 1) == 1;
        if (blocked) cell = -126;
        if ((((info[16][tile] & 65535) >> 6) & 3) == 2) cell = -125;
        if (tile >= 180 && tile <= 231) cell = -124;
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
                out.writeInt(1);                              // phiên bản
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
                if (in.readInt() != 1) return null;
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

    private static File sidecar(String name) {
        return new File(Runtime2d.host.storageDir(), "xmap_" + name + ".dat");
    }
}
