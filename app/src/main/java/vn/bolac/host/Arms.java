package vn.bolac.host;

import java.util.ArrayList;

/**
 * Nút "Toàn dân lấy vũ khí": cử những người lớn đang tay không hoặc chỉ cầm đá tới kho gần chính họ
 * nhất, lấy loại vũ khí hợp với sở trường của từng người, rồi giao lại đúng việc họ đang làm.
 *
 * Chọn vũ khí theo đúng luật game gốc dùng khi tự trang bị (b.L()):
 *  - e[1717 + id] là kỹ năng cận chiến, e[1616 + id] là kỹ năng ném (tầm ném e[1818] tính từ
 *    1616; đòn cận chiến b.c(III) tính từ 1717);
 *  - cận chiến >= ném: thứ tự ưu tiên bảng 103 từ ô 0: chùy xương, rìu đá, gậy, rìu tomahawk,
 *    giáo, đá; ném > cận chiến: từ ô 3: rìu tomahawk, giáo, đá, chùy xương, rìu đá, gậy.
 *  Hai chỉ số bằng nhau thì theo game: thiên cận chiến (chùy xương trước).
 * Người đang cầm đá chỉ đi khi lấy được loại khác đá. Kho vũ khí là chung cả bộ lạc (a[0][5 + mã]),
 * nên "kho có vũ khí" là mọi công trình Kho đã xây xong; mỗi người tới Kho gần mình nhất mà đường đi
 * tới được (tìm theo ô trống trên bản đồ). Không còn vũ khí hợp thì không cử ai.
 *
 * Ra lệnh bằng đúng đường của game (f.a(BB) mở danh sách kho cho người đó, chọn vũ khí như người
 * chơi), nên kho chỉ bị trừ khi người đó tới nơi. Việc cũ (ô đích e[3131], e[3232], thứ ở ô đó
 * e[4747]) được lưu trước khi đi; lấy xong thì ghi lại như một lệnh mới (e[6161] = 2). Người chơi
 * giao lệnh khác giữa đường (đích đổi) thì bỏ, không ghi đè. Mọi hàm chạy trên luồng game.
 */
public final class Arms {
    private static final int X = 0, Y = EntityLayout.map(101), AGE = EntityLayout.map(1414), HP = EntityLayout.map(1919),
            ACTION = EntityLayout.map(2828), TARGET_X = EntityLayout.map(3131), TARGET_Y = EntityLayout.map(3232),
            TARGET = EntityLayout.map(4747), ORDER = EntityLayout.map(6161), WEAPON = EntityLayout.map(6565), FLAGS = EntityLayout.map(7979);
    static final int RANGED = EntityLayout.map(1616), MELEE = EntityLayout.map(1717);
    private static final int B_X = EntityLayout.map(8383), B_Y = EntityLayout.map(8444), B_HP = EntityLayout.map(8505),
            B_TYPE = EntityLayout.map(8749), B_LEVEL = EntityLayout.map(9115);
    // hành động "đi tới kho lấy vũ khí mã k" là 44 + k (f.pseudo: e[2828] = 44 + mã - 1 + 1)
    private static final int IDLE = 69, FETCH_FIRST = 44, FETCH_LAST = 49, NO_WEAPON = 9, STONE = 1,
            STORE = 6;
    private static final int ADULT = 12;
    private static final int PREFERENCE = 103;                // bảng thứ tự vũ khí của b.L()
    private static final int GIVE_UP_TICKS = 2500;          // khoảng 5 phút game ở tốc độ x1

    /** Một người đang đi lấy vũ khí và việc cần giao lại khi xong. */
    private static final class Trip {
        final int id, oldWeapon, wanted, started, store;
        final boolean hadJob;
        final int jobX, jobY, jobTarget;
        int fetchX = -1, fetchY = -1;

        Trip(int id, int oldWeapon, int wanted, int started, int store, boolean hadJob, int jobX,
             int jobY, int jobTarget) {
            this.id = id;
            this.oldWeapon = oldWeapon;
            this.wanted = wanted;
            this.started = started;
            this.store = store;
            this.hadJob = hadJob;
            this.jobX = jobX;
            this.jobY = jobY;
            this.jobTarget = jobTarget;
        }
    }

    private static final ArrayList<Trip> trips = new ArrayList<Trip>();
    static volatile int restored, sent;                      // cho kiểm thử
    /** Ghi lại lựa chọn của lần bấm gần nhất: "id:mã vũ khí@kho" (cho kiểm thử). */
    public static volatile String lastChoices = "", lastSkipped = "";

    private Arms() {}

    static boolean fetching(int action) {
        return action >= FETCH_FIRST && action <= FETCH_LAST;
    }

    static boolean pending(int id) {
        for (Trip t : trips) if (t.id == id) return true;
        return false;
    }

    /** Thứ tự vũ khí người này muốn (mã 0..5), theo luật b.L() của game. */
    public static int[] preference(short[] e, int id) {
        int from = e[MELEE + id] >= e[RANGED + id] ? 0 : 3;
        int[] order = new int[6];
        for (int i = 0; i < 6; i++) order[i] = GameState.table(PREFERENCE, from + i);
        return order;
    }

    /** Bấm nút. Trả về câu thông báo ngắn. */
    public static String call() {
        short[] e = GameState.getWords("e");
        short[][] map = GameState.getWordTable("c");
        short[][] tribe = GameState.getShortTable("a");
        if (e == null || map == null || tribe == null) return "Chưa vào trận";
        ArrayList<Integer> stores = stores(e);
        if (stores.isEmpty()) return "Chưa có kho để lấy vũ khí";

        // số vũ khí trong kho chung (ô 5 + mã; đá: cần 5 đá cho một viên như danh sách của kho)
        int[] stock = new int[6];
        for (int code = 0; code < 6; code++) {
            stock[code] = code == STONE ? tribe[0][3] / 5 : tribe[0][5 + code];
        }

        ArrayList<Integer> need = new ArrayList<Integer>();
        for (int id = 1; id <= EntityLayout.NP; id++) {
            if (e[HP + id] <= 0 || e[AGE + id] < ADULT || pending(id)) continue;
            int weapon = e[WEAPON + id];
            if (weapon == NO_WEAPON || weapon == STONE) need.add(id);
        }
        if (need.isEmpty()) {
            lastChoices = "";
            lastSkipped = "khong ai can";
            return "Mọi người đều đã có vũ khí";
        }

        int oldK = GameState.getByte("k", 0), oldF = GameState.getByte("F", -1);
        int oldX = GameState.getByte("y", 0), oldY = GameState.getByte("A", 0);
        int count = 0, tick = GameState.getInt("c", 0);
        StringBuilder log = new StringBuilder(), skipped = new StringBuilder();
        for (int id : need) {
            if (GameState.getByte("v", 0) != 1) break;        // game vừa hiện lời thoại
            int current = e[WEAPON + id];
            int best = -1;
            for (int code : preference(e, id)) {
                if (code < 0 || code > 5 || stock[code] <= 0) continue;
                if (current == STONE && code == STONE) continue;     // đang cầm đá: đổi loại khác
                best = code;
                break;
            }
            if (best < 0) {                                    // không còn loại nào hợp
                skipped.append(id).append(":het ");
                continue;
            }
            int store = nearestReachable(e, map, stores, id);
            if (store <= 0) {                                  // không tới được kho nào
                skipped.append(id).append(":khongtoi ");
                continue;
            }
            int[] door = door(e, map, store);
            if (door == null) continue;
            // lệnh chọn vũ khí lấy đích là ô dưới con trỏ: đặt con trỏ vào kho của người này
            GameState.setByte("y", door[0] - GameState.getByte("I", 0));
            GameState.setByte("A", door[1] - GameState.getByte("K", 0));
            GameState.setByte("k", id);
            GameState.setByte("F", -1);
            GameState.order(id, -store);
            if (GameState.getByte("w", 0) != 2) {              // người này không nghe lệnh
                skipped.append(id).append(":w").append(GameState.getByte("w", 0)).append(' ');
                continue;
            }
            short[] codes = GameState.getWords("r");
            int items = GameState.getByte("ar", 0), index = -1;
            for (int i = 0; i < items; i++) if (codes[i] == best) index = i;
            if (index < 0) {
                Touch.keyNow(-7);
                continue;
            }
            boolean job = e[ACTION + id] != IDLE && !fetching(e[ACTION + id]) && e[TARGET + id] != 0;
            Trip trip = new Trip(id, current, best, tick, store, job, e[TARGET_X + id] & 255,
                    e[TARGET_Y + id] & 255, e[TARGET + id]);
            GameState.setByte("as", index);
            GameState.call("ai");
            Touch.keyNow(-5);                                  // chọn vũ khí: người này đi lấy
            if (!fetching(e[ACTION + id])) skipped.append(id).append(":khongnhan").append(e[ACTION + id]).append(' ');
            if (fetching(e[ACTION + id])) {
                trip.fetchX = e[TARGET_X + id] & 255;
                trip.fetchY = e[TARGET_Y + id] & 255;
                stock[best]--;
                trips.add(trip);
                count++;
                log.append(id).append(':').append(best).append('@').append(store).append(' ');
            }
            for (int i = 0; i < 4 && GameState.getByte("w", 0) >= 1; i++) Touch.keyNow(-7);
        }
        // trả lại trạng thái chọn như trước khi bấm
        for (int i = 0; i < 4 && GameState.getByte("w", 0) >= 1; i++) Touch.keyNow(-7);
        GameState.setByte("k", oldK);
        GameState.setByte("F", oldF);
        GameState.setByte("y", oldX);
        GameState.setByte("A", oldY);
        lastChoices = log.toString().trim();
        lastSkipped = (skipped + " kho=" + stores + " can=" + need).trim();
        sent += count;
        if (count == 0) return "Kho không còn vũ khí phù hợp";
        return "Đã cử " + count + " người đi lấy vũ khí";
    }

    /** Mỗi nhịp game: ai lấy xong thì giao lại việc cũ. */
    static void tick() {
        if (trips.isEmpty()) return;
        short[] e = GameState.getWords("e");
        short[][] map = GameState.getWordTable("c");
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
            boolean redirected = !armed && ((e[TARGET_X + id] & 255) != t.fetchX
                    || (e[TARGET_Y + id] & 255) != t.fetchY);
            if (redirected) {                                  // người chơi giao lệnh khác
                trips.remove(i);
                continue;
            }
            if (fetching(action) && !armed) continue;          // còn đang đi
            if (!armed && action != IDLE) {                    // người chơi đã giao việc khác
                trips.remove(i);
                continue;
            }
            if (action != IDLE && !fetching(action)) {         // lấy xong và đã tự làm việc khác
                trips.remove(i);
                continue;
            }
            if (fetching(action)) continue;                    // chờ ra khỏi kho
            trips.remove(i);
            if (t.hadJob) resume(e, map, t);
        }
    }

    /** Giao lại việc cũ: ghi đích cũ như một lệnh mới (giống f.a(BB) khi người chơi chạm đích). */
    private static void resume(short[] e, short[][] map, Trip t) {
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
    private static int[] door(short[] e, short[][] map, int store) {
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

    /** Các Kho (công trình loại 6) của ta còn đứng và đã xây xong. */
    private static ArrayList<Integer> stores(short[] e) {
        ArrayList<Integer> out = new ArrayList<Integer>();
        for (int q = 1; q <= EntityLayout.NB; q++) {
            if (e[B_TYPE + q] == STORE && e[B_HP + q] > 0 && e[B_LEVEL + q] > 0) out.add(q);
        }
        return out;
    }

    /**
     * Kho gần người "id" nhất tính theo số bước đi thật (tìm theo ô trống từ chỗ người đó đứng tới
     * ô kề kho), không phải đường chim bay hay kho mới xây. Không tới được kho nào: 0.
     */
    public static int nearestReachable(short[] e, short[][] map, ArrayList<Integer> stores, int id) {
        int w = GameState.getShort("c", map[0].length), h = GameState.getShort("d", map.length);
        int sx = e[X + id], sy = e[Y + id];
        if (sx < 0 || sy < 0 || sx >= w || sy >= h) return 0;
        int[] dist = new int[w * h];
        java.util.Arrays.fill(dist, -1);
        int[] queue = new int[w * h];
        int head = 0, tail = 0;
        queue[tail++] = sy * w + sx;
        dist[sy * w + sx] = 0;
        int best = 0, bestDistance = Integer.MAX_VALUE;
        while (head < tail) {
            int at = queue[head++], x = at % w, y = at / w;
            for (int k = 0; k < 4; k++) {
                int nx = x + (k == 0 ? 1 : k == 1 ? -1 : 0), ny = y + (k == 2 ? 1 : k == 3 ? -1 : 0);
                if (nx < 0 || ny < 0 || nx >= w || ny >= h || dist[ny * w + nx] >= 0) continue;
                int cell = map[ny][nx];
                if (cell < 0 && cell >= -2 * EntityLayout.NB) {                // ô của một công trình
                    int q = -cell;
                    if (stores.contains(q) && dist[at] + 1 < bestDistance) {
                        bestDistance = dist[at] + 1;
                        best = q;
                    }
                    continue;
                }
                if (cell != 0 && cell <= 0) continue;          // ô chặn (người đứng thì vẫn đi qua)
                dist[ny * w + nx] = dist[at] + 1;
                queue[tail++] = ny * w + nx;
            }
        }
        return best;
    }

    /** Bỏ hết việc đang theo dõi (tải ván khác, về menu chính). */
    static void reset() {
        trips.clear();
    }
}
