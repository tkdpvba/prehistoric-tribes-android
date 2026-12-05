package vn.bolac.host;

import java.util.ArrayList;

/**
 * Nút "Toàn dân lấy vũ khí": cử những người lớn đang tay không hoặc chỉ cầm đá tới kho gần nhất lấy
 * loại vũ khí tốt nhất còn trong kho, rồi giao lại đúng việc họ đang làm trước đó.
 *
 * Dùng đúng cách ra lệnh của game (như người chơi chọn người, chạm kho, chọn vũ khí), nên kho chỉ
 * bị trừ khi người đó tới nơi và lấy được. Những gì đã tìm ra trong mã game (f.a(BB), b.pseudo):
 *  - e[6565 + id]: vũ khí đang cầm, 0..5 = gậy, đá, giáo, rìu đá, chùy xương, rìu tomahawk
 *    (sức đánh tăng dần theo mã), 9 = tay không;
 *  - e[2828 + id]: hành động hiện tại; 69 = rảnh, 49 = đang đi lấy đồ ở kho;
 *  - e[3131 + id], e[3232 + id]: ô đích; e[4747 + id]: thứ ở ô đích (ô bản đồ, công trình là số âm);
 *    e[6161 + id] = 2: có lệnh mới, phần mô phỏng (lớp b) sẽ đọc ba ô trên và giao việc.
 * Việc cũ được lưu trước khi đi; lấy xong (vũ khí đổi) thì ghi lại đích cũ như một lệnh mới.
 * Mọi hàm ở đây chạy trên luồng game.
 */
final class Arms {
    private static final int X = 0, Y = 101, AGE = 1414, HP = 1919, ACTION = 2828, TARGET_X = 3131,
            TARGET_Y = 3232, TARGET = 4747, ORDER = 6161, WEAPON = 6565, FLAGS = 7979;
    private static final int B_X = 8383, B_Y = 8444, B_HP = 8505, B_TYPE = 8749, B_LEVEL = 9115;
    private static final int IDLE = 69, FETCH = 49, NO_WEAPON = 9, STONE = 1, STORE = 6;
    private static final int ADULT = 12;
    private static final int GIVE_UP_TICKS = 2500;          // khoảng 5 phút game ở tốc độ x1

    /** Một người đang đi lấy vũ khí và việc cần giao lại khi xong. */
    private static final class Trip {
        final int id, oldWeapon, wanted, started;
        final boolean hadJob;
        final int jobX, jobY, jobTarget;
        boolean left;                                       // đã rời trạng thái "đi lấy"

        Trip(int id, int oldWeapon, int wanted, int started, boolean hadJob, int jobX, int jobY,
             int jobTarget) {
            this.id = id;
            this.oldWeapon = oldWeapon;
            this.wanted = wanted;
            this.started = started;
            this.hadJob = hadJob;
            this.jobX = jobX;
            this.jobY = jobY;
            this.jobTarget = jobTarget;
        }
    }

    private static final ArrayList<Trip> trips = new ArrayList<Trip>();
    static volatile int restored, sent;                      // cho kiểm thử

    private Arms() {}

    static boolean pending(int id) {
        for (Trip t : trips) if (t.id == id) return true;
        return false;
    }

    /** Bấm nút. Trả về câu thông báo ngắn. */
    static String call() {
        byte[] e = GameState.getBytes("e");
        byte[][] map = GameState.getByteTable("c");
        if (e == null || map == null) return "Chưa vào trận";
        int store = nearestStore(e);
        if (store <= 0) return "Chưa có kho để lấy vũ khí";

        // người cần đi: người lớn còn sống, tay không hoặc chỉ cầm đá, chưa đang đi lấy
        ArrayList<Integer> need = new ArrayList<Integer>();
        for (int id = 1; id <= 50; id++) {
            if (e[HP + id] <= 0 || e[AGE + id] < ADULT || pending(id)) continue;
            int weapon = e[WEAPON + id];
            if (weapon == NO_WEAPON || weapon == STONE) need.add(id);
        }
        if (need.isEmpty()) return "Mọi người đều đã có vũ khí";

        int oldK = GameState.getByte("k", 0), oldF = GameState.getByte("F", -1);
        int oldX = GameState.getByte("y", 0), oldY = GameState.getByte("A", 0);
        // lệnh chọn vũ khí lấy đích là ô dưới con trỏ: đặt con trỏ vào giữa kho
        int[] door = door(e, map, store);
        if (door == null) return "Không tới được kho";
        GameState.setByte("y", door[0] - GameState.getByte("I", 0));
        GameState.setByte("A", door[1] - GameState.getByte("K", 0));
        int[] stock = null;
        int count = 0, tick = GameState.getInt("c", 0);
        for (int id : need) {
            if (GameState.getByte("v", 0) != 1) break;        // game vừa hiện lời thoại
            // mở danh sách của kho cho riêng người này (như chọn người rồi chạm vào kho)
            GameState.setByte("k", id);
            GameState.setByte("F", -1);
            GameState.order(id, -store);
            if (GameState.getByte("w", 0) != 2) continue;      // người này không nghe lệnh
            byte[] codes = GameState.getBytes("r"), amounts = GameState.getBytes("s");
            int items = GameState.getByte("ar", 0);
            if (stock == null) {                               // số trong kho lúc bấm nút
                stock = new int[6];
                for (int i = 0; i < items; i++) {
                    if (codes[i] >= 0 && codes[i] < 6) stock[codes[i]] = amounts[i] & 255;
                }
            }
            int current = e[WEAPON + id];
            int best = -1;
            for (int code = 5; code >= 0 && best < 0; code--) {
                if (stock[code] > 0 && (current == NO_WEAPON || code > current)) best = code;
            }
            int index = -1;
            for (int i = 0; best >= 0 && i < items; i++) if (codes[i] == best) index = i;
            if (index < 0) {
                Touch.keyNow(-7);                              // đóng danh sách, không làm gì
                continue;
            }
            boolean job = e[ACTION + id] != IDLE && e[ACTION + id] != FETCH && e[TARGET + id] != 0;
            Trip trip = new Trip(id, current, best, tick, job, e[TARGET_X + id] & 255,
                    e[TARGET_Y + id] & 255, e[TARGET + id]);
            GameState.setByte("as", index);
            GameState.call("ai");
            Touch.keyNow(-5);                                  // chọn vũ khí: người này đi lấy
            if (e[ACTION + id] == FETCH) {
                stock[best]--;
                trips.add(trip);
                count++;
            }
        }
        // trả lại trạng thái chọn như trước khi bấm
        for (int i = 0; i < 4 && GameState.getByte("w", 0) >= 1; i++) Touch.keyNow(-7);
        GameState.setByte("k", oldK);
        GameState.setByte("F", oldF);
        GameState.setByte("y", oldX);
        GameState.setByte("A", oldY);
        sent += count;
        if (count == 0) return "Kho không còn vũ khí phù hợp";
        return "Đã cử " + count + " người đi lấy vũ khí";
    }

    /** Mỗi nhịp game: ai lấy xong thì giao lại việc cũ. */
    static void tick() {
        if (trips.isEmpty()) return;
        byte[] e = GameState.getBytes("e");
        byte[][] map = GameState.getByteTable("c");
        if (e == null || map == null || GameState.getByte("v", 0) != 1) return;
        int now = GameState.getInt("c", 0);
        for (int i = trips.size() - 1; i >= 0; i--) {
            Trip t = trips.get(i);
            int id = t.id, action = e[ACTION + id];
            if (e[HP + id] <= 0 || now - t.started > GIVE_UP_TICKS || now < t.started) {
                trips.remove(i);                               // chết, quá lâu, hoặc đã tải ván khác
                continue;
            }
            boolean armed = e[WEAPON + id] != t.oldWeapon;
            if (action == FETCH && !armed) continue;           // còn đang đi
            if (!armed && action != IDLE) {                    // người chơi đã giao việc khác
                trips.remove(i);
                continue;
            }
            if (action != IDLE && action != FETCH) {           // lấy xong và đã tự làm việc khác
                trips.remove(i);
                continue;
            }
            if (action == FETCH) continue;                     // chờ ra khỏi kho
            trips.remove(i);
            if (t.hadJob) resume(e, map, t);
        }
    }

    /** Giao lại việc cũ: ghi đích cũ như một lệnh mới (giống f.a(BB) khi người chơi chạm đích). */
    private static void resume(byte[] e, byte[][] map, Trip t) {
        int x = t.jobX, y = t.jobY;
        if (y < 0 || y >= map.length || x < 0 || x >= map[y].length) return;
        int cell = map[y][x];
        if (cell == 0 || (t.jobTarget < 0 && cell != t.jobTarget)) return;   // đích đã mất
        e[TARGET_X + t.id] = (byte) x;
        e[TARGET_Y + t.id] = (byte) y;
        e[FLAGS + t.id] = (byte) (e[FLAGS + t.id] & 223);
        e[TARGET + t.id] = (byte) cell;
        e[ORDER + t.id] = 2;
        restored++;
    }

    /** Một ô thuộc kho trên bản đồ (ô mang số -kho), ưu tiên ô giữa. */
    private static int[] door(byte[] e, byte[][] map, int store) {
        int x0 = e[B_X + store] & 255, y0 = e[B_Y + store] & 255;
        int[][] tries = {{1, 1}, {0, 0}, {1, 0}, {0, 1}, {2, 1}, {1, 2}, {2, 2}};
        for (int[] d : tries) {
            int x = x0 + d[0], y = y0 + d[1];
            if (y >= 0 && y < map.length && x >= 0 && x < map[y].length && map[y][x] == -store) {
                return new int[] {x, y};
            }
        }
        return null;
    }

    /** Kho (công trình loại 6) còn đứng, đã xây xong, gần trưởng tộc / giữa làng nhất. */
    private static int nearestStore(byte[] e) {
        short[][] tribe = GameState.getShortTable("a");
        int chief = tribe == null ? 0 : tribe[0][17];
        int cx = chief > 0 && chief <= 50 ? e[X + chief] : 0, cy = chief > 0 && chief <= 50 ? e[Y + chief] : 0;
        int best = -1, bestDistance = Integer.MAX_VALUE;
        for (int q = 1; q <= 30; q++) {
            if (e[B_TYPE + q] != STORE || e[B_HP + q] <= 0 || e[B_LEVEL + q] <= 0) continue;
            int d = Math.abs(e[B_X + q] - cx) + Math.abs(e[B_Y + q] - cy);
            if (d < bestDistance) {
                bestDistance = d;
                best = q;
            }
        }
        return best;
    }

    /** Bỏ hết việc đang theo dõi (tải ván khác, về menu chính). */
    static void reset() {
        trips.clear();
    }
}
