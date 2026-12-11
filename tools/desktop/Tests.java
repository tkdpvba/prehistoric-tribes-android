import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.PrintStream;
import java.nio.file.Files;
import java.util.Arrays;
import java.util.function.BooleanSupplier;
import javax.microedition.rms.RecordStore;
import vn.bolac.host.BuildPanel;
import vn.bolac.host.Clips;
import vn.bolac.host.GameState;
import vn.bolac.host.Gestures;
import vn.bolac.host.Hud;
import vn.bolac.host.Runtime2d;
import vn.bolac.host.Touch;

/**
 * Kiểm thử hành vi trên máy tính: chạy game thật rồi đọc trạng thái để đối chiếu.
 * Dùng: tools/desktop/test.sh  (mỗi kịch bản chạy trong một tiến trình riêng).
 */
public class Tests {
    private static int failed;
    private static File save;

    public static void main(String[] args) throws Exception {
        save = new File(args[1]);
        save.mkdirs();
        DesktopRunner host = new DesktopRunner();
        host.save = save;
        screen = host;
        String name = args[0];
        if (name.equals("store") || name.equals("gestures") || name.equals("audio")
                || name.equals("armsStores")) {
            Runtime2d.host = host;
            Tests.class.getDeclaredMethod(name).invoke(null);
        } else {
            Runtime2d.start(host, "tribes", 426, 240);
            Tests.class.getDeclaredMethod(name).invoke(null);
            check("khong co ngoai le", Runtime2d.lastError() == null);
        }
        System.out.println(failed == 0 ? "KET QUA " + name + ": DAT" : "KET QUA " + name + ": HONG " + failed);
        System.exit(failed == 0 ? 0 : 1);
    }

    // ------------------------------------------------------------------ tiện ích

    static void check(String what, boolean ok) {
        System.out.println((ok ? "  dat  " : "  HONG ") + what);
        if (!ok) failed++;
    }

    static void sleep(long ms) {
        try { Thread.sleep(ms); } catch (InterruptedException e) { throw new RuntimeException(e); }
    }

    static boolean waitFor(BooleanSupplier cond, long ms) {
        long end = System.currentTimeMillis() + ms;
        while (System.currentTimeMillis() < end) {
            if (cond.getAsBoolean()) return true;
            sleep(20);
        }
        return cond.getAsBoolean();
    }

    static int v() { return GameState.getByte("v", -1); }
    static int q() { return GameState.getByte("Q", -1); }
    static int w() { return GameState.getByte("w", -1); }
    static int ticks() { return GameState.getInt("c", -1); }
    static boolean playing() { return v() == 1 && q() == 28; }

    static short resource(int i) {
        short[][] a = GameState.getShortTable("a");
        return a == null ? -1 : a[0][i];
    }

    static void tap(int x, int y) {
        Touch.down(x, y);
        sleep(60);
        Touch.up(x, y);
    }

    static void tapWait(int x, int y, long ms) {
        tap(x, y);
        sleep(ms);
    }

    static void toLanguage() {
        sleep(9000);                    // logo; màn chọn ngôn ngữ chỉ nhận chạm sau khi đã vẽ xong
        waitFor(() -> q() == 14, 20000);
    }

    static void toTitle() {
        toLanguage();
        tapWait(213, 97, 900);          // tiếng Việt
        tapWait(20, 224, 1200);         // bật nhạc
    }

    static void newCampaign() {
        toTitle();
        tapWait(213, 88, 900);          // chơi
        tapWait(213, 119, 900);         // chiến dịch
        tapWait(213, 129, 900);         // độ khó
        tapWait(406, 224, 2000);        // không hướng dẫn
        for (int i = 0; i < 45 && !playing(); i++) tapWait(213, 120, 500);
        sleep(1500);
        for (int i = 0; i < 10 && !playing(); i++) tapWait(213, 120, 500);
        check("vao duoc tran", playing());
    }

    /** Vào chế độ tùy chỉnh, chọn bản đồ (hàng thứ "row", 5 = Vùng Đất Rộng). */
    static void newCustom(int row) {
        toTitle();
        tapWait(213, 88, 900);          // chơi
        tapWait(213, 139, 1200);        // tùy chỉnh
        if (q() == 3) tapWait(213, 139, 1200);     // đã có ván lưu: "Chơi Mới"
        check("vao duoc che do tuy chinh khi chua choi chien dich (Q=" + q() + ")", q() == 13);
        tapWait(213, 129, 1200);        // dễ
        check("toi man chon ban do (Q=" + q() + ")", q() == 9);
        snap("custom-maps");
        tapWait(213, 89 + 20 * row, 1500);
        for (int i = 0; i < 45 && !playing(); i++) tapWait(213, 120, 500);
        sleep(1500);
        for (int i = 0; i < 10 && !playing(); i++) tapWait(213, 120, 500);
        check("vao duoc tran tuy chinh", playing());
    }

    /** Hình ô gốc của bản đồ trong file "ma" (game/data/maps.json, files[index].tiles). */
    static int[][] sourceTiles(int fileIndex) {
        try {
            String json = new String(Files.readAllBytes(new File(System.getProperty("tribes.assets"),
                    "../../../../../game/data/maps.json").toPath()), "utf-8");
            int at = json.indexOf("\"files\"");
            at = json.indexOf("\"file_index\": " + fileIndex + ",", at);
            int start = json.indexOf("\"tiles\": [[", at) + 10;
            int end = json.indexOf("]]", start);
            String[] rows = json.substring(start, end).split("\\],\\s*\\[");
            int[][] out = new int[rows.length][];
            for (int y = 0; y < rows.length; y++) {
                String[] nums = rows[y].replaceAll("[\\[\\]\\s]", "").split(",");
                out[y] = new int[nums.length];
                for (int x = 0; x < nums.length; x++) out[y][x] = Integer.parseInt(nums[x]);
            }
            return out;
        } catch (java.io.IOException e) {
            throw new RuntimeException(e);
        }
    }

    /** Số ô trong vùng (ox, oy, w, h) của bản đồ đang chơi khác hình gốc (bỏ qua biến thể 0..2). */
    static int tileDiff(int[][] src, int ox, int oy, int w, int h) {
        short[][] tiles = GameState.getWordTable("b");
        int bad = 0;
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                if (vn.bolac.host.BigMap.inSeamBand(ox + x, oy + y)) continue;   // dải ghép được tổng hợp lại, không so với nguồn
                int got = tiles[oy + y][ox + x] & 255, want = src[y][x];
                boolean same = want <= 8 ? got >= want && got <= want + 2 && got <= 10 : got == want;
                if (!same) bad++;
            }
        }
        return bad;
    }

    static void continueCampaign() {
        toTitle();
        tapWait(213, 88, 900);
        tapWait(213, 119, 1500);        // chiến dịch
        tapWait(213, 119, 4000);        // tiếp tục
    }

    static boolean advancing() {
        int before = ticks();
        sleep(1500);
        return ticks() > before + 3;
    }

    static int gameThreads() {
        int n = 0;
        for (StackTraceElement[] stack : Thread.getAllStackTraces().values()) {
            for (StackTraceElement frame : stack) {
                String c = frame.getClassName();
                if (c.equals("tribes") || c.equals("f")) {
                    n++;
                    break;
                }
            }
        }
        return n;
    }

    // ------------------------------------------------------------------ pause / resume

    static void pauseRace() {
        newCampaign();
        for (int i = 0; i < 20; i++) {          // gọi sát nhau, không chờ
            Runtime2d.pause();
            Runtime2d.resume();
        }
        sleep(1500);
        if (v() != 1) tapWait(213, 120, 1500);  // "Đã tạm dừng"
        check("game chay tiep sau pause/resume dồn dap", playing() && advancing());
        for (int i = 0; i < 10; i++) {
            Runtime2d.pause();
            sleep(i * 15);
            Runtime2d.resume();
            sleep((9 - i) * 15);
        }
        sleep(1500);
        if (v() != 1) tapWait(213, 120, 1500);
        check("game chay tiep sau pause/resume xen ke", playing() && advancing());
        check("chi co mot luong game", gameThreads() == 1);
        Runtime2d.pause();
        sleep(500);
        int frozen = ticks();
        sleep(1500);
        check("dang tam dung thi the gioi dung yen", ticks() - frozen <= 1);
        Runtime2d.resume();
        sleep(1500);
        if (v() != 1) tapWait(213, 120, 1500);
        check("mo lai thi chay tiep", playing() && advancing());
    }

    static void pauseLoading() {
        sleep(1500);                            // đang ở màn logo, chưa tạo xong game
        Runtime2d.pause();
        sleep(200);
        Runtime2d.resume();
        sleep(300);
        Runtime2d.pause();
        Runtime2d.resume();
        sleep(9000);
        check("chi co mot luong game (co " + gameThreads() + ")", gameThreads() == 1);
        check("toi duoc man chon ngon ngu", q() == 14);
    }

    // ------------------------------------------------------------------ chạm

    /** Hai lần chạm sát nhau: mỗi lần bấm phím 5 phải đúng ô của lần chạm đó. */
    static void doubleTap() {
        newCampaign();
        System.setProperty("tribes.keylog", "1");
        PrintStream real = System.out;
        ByteArrayOutputStream log = new ByteArrayOutputStream();
        System.setOut(new PrintStream(log, true));
        Touch.down(60, 60);
        Touch.up(60, 60);
        Touch.down(340, 150);
        Touch.up(340, 150);
        sleep(2500);
        System.setOut(real);
        StringBuilder seen = new StringBuilder();
        for (String line : log.toString().split("\n")) {
            if (line.startsWith("phim -5 xuong")) seen.append(line.substring(line.indexOf('@') + 1)).append(' ');
        }
        // ô = (x/22, (y-22)/16)
        check("phim 5 dung thu tu hai o: " + seen, seen.toString().trim().equals("2,2 15,8"));
    }

    // ------------------------------------------------------------------ lưu

    static File slot() { return new File(save, "t1.rms"); }

    static byte[] bytes(File f) {
        try { return f.isFile() ? Files.readAllBytes(f.toPath()) : new byte[0]; }
        catch (java.io.IOException e) { throw new RuntimeException(e); }
    }

    static void background() {
        Runtime2d.pause();
        sleep(600);
        Runtime2d.resume();
        sleep(1200);
        if (v() != 1) tapWait(213, 120, 1200);
    }

    /** Lưu hỏng một lần thì bản cũ còn nguyên và lần sau vẫn lưu được. */
    static void saveFailure() {
        newCampaign();
        background();
        byte[] first = bytes(slot());
        check("co ban luu dau tien", first.length > 100);
        File block = new File(save, "t1.rms.tmp");
        block.mkdir();                          // làm cho lần ghi sau thất bại
        sleep(1000);
        background();
        check("ban cu con nguyen khi ghi hong", Arrays.equals(first, bytes(slot())));
        block.delete();
        sleep(1000);
        background();
        check("lan sau lai luu duoc", !Arrays.equals(first, bytes(slot())) && bytes(slot()).length > 100);
    }

    // Hai tiến trình dùng chung thư mục lưu: lưu khi đang ở chế độ khác thường, rồi "mở lại app".
    static void placing_save() {
        newCampaign();
        short[][] a = GameState.getShortTable("a");
        for (int i = 1; i <= 4; i++) a[0][i] = 500;
        sleep(500);
        tapWait(15, 104, 1500);                 // búa
        Runtime2d.key(-5, true);
        sleep(100);
        Runtime2d.key(-5, false);
        sleep(1500);
        check("dang dat cong trinh", w() == 3);
        Runtime2d.pause();                      // app xuống nền rồi bị tắt
        sleep(800);
        check("co ban luu", bytes(slot()).length > 100);
    }

    static void placing_load() {
        continueCampaign();
        check("vao lai tran, che do thuong", playing() && w() == 0);
        check("tai nguyen con nguyen", resource(1) == 500 && resource(2) == 500
                && resource(3) == 500 && resource(4) == 500);
        check("game chay tiep", advancing());
        tapWait(15, 104, 1500);
        check("bang xay van mo duoc", w() == 2);
    }

    static void menu_save() {
        newCampaign();
        background();
        sleep(2000);
        tapWait(411, 110, 1500);                 // bánh răng
        check("dang o menu tam dung (Q=" + q() + ")", v() == 0 && (q() == 10 || q() == 11));
        byte[] before = bytes(slot());
        int at = ticks();
        Runtime2d.pause();
        sleep(800);
        check("rời app o menu tam dung thi co luu", !Arrays.equals(before, bytes(slot())));
        System.out.println("  dat  nhip luc luu " + at);
    }

    static void menu_load() {
        continueCampaign();
        check("vao lai tran", playing() && advancing());
    }

    // ------------------------------------------------------------------ các nút và thao tác chạm

    static boolean flag(String name) { return GameState.getBoolean(name, false); }

    static String flags() {
        return "L=" + flag("L") + " M=" + flag("M") + " N=" + flag("N") + " O=" + flag("O");
    }

    /** Tâm của nút đang hiện theo tên hình, null nếu không có. */
    static int[] button(String art) {
        for (String each : Hud.describe().trim().split("[\\s;]+")) {
            int at = each.indexOf('@');
            if (at > 0 && each.substring(0, at).equals(art)) {
                String[] xy = each.substring(at + 1).split("[,x:]");
                return new int[] {Integer.parseInt(xy[0]), Integer.parseInt(xy[1].replaceAll("\\D.*", ""))};
            }
        }
        return null;
    }

    static void ui() {
        newCampaign();
        short[][] a = GameState.getShortTable("a");
        for (int i = 1; i <= 4; i++) a[0][i] = 500;
        sleep(500);

        // quét chọn rồi bỏ chọn
        Touch.down(90, 50);
        sleep(600);
        for (int i = 1; i <= 10; i++) {
            Touch.move(90 + 25 * i, 50 + 15 * i);
            sleep(60);
        }
        sleep(300);
        Touch.up(340, 200);
        sleep(1200);
        check("quet chon duoc quan", w() == 1);
        tapWait(200, 130, 1500);
        check("cham dat de ra lenh khong hong gi (w=" + w() + ")", playing() && advancing());
        if (w() != 0) {
            Touch.back();
            sleep(1200);
        }
        check("ve lai che do thuong", w() == 0);

        // kéo bản đồ không sinh lệnh
        int camera = GameState.getByte("I", -1) * 22;
        Touch.down(300, 100);
        for (int i = 1; i <= 10; i++) {
            Touch.move(300 - 12 * i, 100);
            sleep(30);
        }
        Touch.up(180, 100);
        sleep(1200);
        check("keo ban do thi camera doi, khong chon gi",
                GameState.getByte("I", -1) * 22 != camera && w() == 0);

        // xây rồi hủy
        tapWait(15, 104, 1500);
        check("bua mo bang xay (" + Hud.describe() + ")", w() == 2 && button("pick0") != null);
        int[] third = button("pick2");
        tapWait(third[0], third[1], 800);
        check("cham o thu ba thi chon cong trinh do", GameState.getByte("as", -1) == 2 && w() == 2);
        int[] back = button("cancel");
        tapWait(back[0], back[1], 2500);
        check("nut X dong bang xay (w=" + w() + ")", w() == 0);
        tapWait(15, 104, 1500);
        Runtime2d.key(-5, true);
        sleep(100);
        Runtime2d.key(-5, false);
        sleep(1500);
        check("chon cong trinh thi vao che do dat", w() == 3);
        int[] cancel = button("place_cancel");
        check("co nut X canh cong trinh (" + Hud.describe() + ")", cancel != null);
        if (cancel != null) tapWait(cancel[0], cancel[1], 2000);
        check("nut X thoat han (w=" + w() + ")", w() == 0);
        check("huy thi khong mat tai nguyen", resource(2) == 500 && resource(3) == 500);

        // báo động, tập hợp: bấm nút -> chọn chỗ -> ✓; bấm lại nút để giải tán
        int[][] spot = {{15, 133}, {15, 162}};
        String[] names = {"bao dong", "tap hop"};
        for (int i = 0; i < 2; i++) {
            String calm = flags();
            tapWait(spot[i][0], spot[i][1], 2500);
            check(names[i] + ": hoi chon cho (w=" + w() + ")", w() == 3);
            int[] ok = button("place_ok");
            if (ok != null) tapWait(ok[0], ok[1], 2500);
            String on = flags();
            check(names[i] + ": bat sau khi bam \u2713 (" + calm + " -> " + on + ")", !on.equals(calm) && w() == 0);
            tapWait(spot[i][0], spot[i][1], 2500);
            check(names[i] + ": bam lai thi tat, dong thanh lenh (" + flags() + " w=" + w() + ")",
                    !flags().equals(on) && w() == 0);
        }
        int info = GameState.getByte("aq", -1);
        tapWait(15, 191, 1200);
        check("nut thong tin doi che do", GameState.getByte("aq", -1) == (info + 1) % 3);

        // tốc độ, bản đồ nhỏ, cài đặt
        int speed = GameState.modSpeed();
        tapWait(383, 110, 800);
        check("nut toc do: x" + speed + " -> x" + GameState.modSpeed(), GameState.modSpeed() != speed);
        for (int i = 0; i < 3; i++) tapWait(383, 110, 500);
        check("quay het vong ve x" + speed, GameState.modSpeed() == speed);
        for (int i = 0; i < 3; i++) tapWait(411, 168, 600);     // to -> nho -> an -> to
        check("nut ban do chi doi co ban do nho, van dang choi", playing() && v() == 1);
        tapWait(411, 110, 1500);
        check("banh rang mo menu tam dung", v() == 0 && (q() == 10 || q() == 11));
        Touch.back();
        sleep(1500);
        check("dong menu, choi tiep", playing() && advancing());
    }

    // ------------------------------------------------------------------ đặt móng, giao dân, lưu, mở lại
    // Công trình dở dang trên bản đồ được đối chiếu bằng ảnh (đặt SHOTS=<thư mục> khi chạy).

    static String stock() {
        return resource(1) + "," + resource(2) + "," + resource(3) + "," + resource(4)
                + " dan=" + resource(11) + "/" + resource(16);
    }

    private static DesktopRunner screen;

    static void snap(String name) {
        String dir = System.getProperty("tribes.shots");
        if (dir == null) return;
        try {
            screen.shot(new File(dir, name + ".png"));
        } catch (java.io.IOException e) {
            throw new RuntimeException(e);
        }
    }

    static void pressKey(int code, long ms) {
        Runtime2d.key(code, true);
        sleep(100);
        Runtime2d.key(code, false);
        sleep(ms);
    }

    static int age(int id) { return GameState.getWords("e")[m(1414) + id]; }

    /** Chụp ảnh và kiểm tra: phóng to/thu nhỏ, lò rèn, menu hack, tuổi theo năm. */
    /**
     * Đo từ lúc nhấc ngón tay tới lúc (1) game đạt trạng thái mong đợi và (2) khung hình đầu tiên
     * ở trạng thái đó được đưa ra màn hình. Trả về {ms trạng thái, ms hiện hình}, -1 nếu quá 3 giây.
     */
    static long[] measure(String what, int x, int y, BooleanSupplier done) {
        Touch.down(x, y);
        sleep(40);
        long start = System.nanoTime();
        Touch.up(x, y);
        return measureFrom(what, start, done);
    }

    static long[] measureFrom(String what, long start, BooleanSupplier done) {
        long state = -1, shown = -1;
        int frames = 0;
        while (System.nanoTime() - start < 3_000_000_000L) {
            if (state < 0 && done.getAsBoolean()) {
                state = (System.nanoTime() - start) / 1_000_000;
                frames = Runtime2d.presents;
            }
            if (state >= 0 && Runtime2d.presents > frames) {
                shown = (System.nanoTime() - start) / 1_000_000;
                break;
            }
            sleep(1);
        }
        System.out.println(String.format("  DO  %-28s trang thai %5d ms, hien hinh %5d ms", what, state, shown));
        return new long[] {state, shown};
    }

    static int[] lastDelays = new int[0];

    /** Đo một lượt các thao tác mở / đóng chức năng; trả về thời gian hiện hình dài nhất. */
    static long latencyRound(String tag) {
        long worst = 0;
        java.util.List<long[]> all = new java.util.ArrayList<>();
        all.add(measure(tag + " mo bang xay", 15, 104, BuildPanel::shown));
        sleep(400);
        int[] cancel = button("cancel");
        all.add(measure(tag + " dong bang xay (X)", cancel[0], cancel[1], () -> w() == 0));
        sleep(400);
        all.add(measure(tag + " mo tap hop", 15, 162, () -> w() == 3));
        sleep(400);
        int[] no = button("place_cancel");
        if (no == null) no = button("cancel");
        all.add(measure(tag + " huy tap hop", no[0], no[1], () -> w() == 0));
        sleep(400);
        all.add(measure(tag + " mo bao dong", 15, 133, () -> w() == 3));
        sleep(400);
        no = button("place_cancel");
        if (no == null) no = button("cancel");
        all.add(measure(tag + " huy bao dong", no[0], no[1], () -> w() == 0));
        sleep(400);
        all.add(measure(tag + " mo bang xay lan 2", 15, 104, BuildPanel::shown));
        sleep(400);
        int[] ok = button("ok");
        all.add(measure(tag + " chon cong trinh", ok[0], ok[1], () -> w() == 3));
        sleep(400);
        no = button("place_cancel");
        if (no == null) no = button("cancel");
        all.add(measure(tag + " huy dat mong", no[0], no[1], () -> w() == 0 && !BuildPanel.shown()));
        sleep(400);
        long start = System.nanoTime();
        Touch.down(30, 10);
        all.add(measureFrom(tag + " mo menu hack (giu 1,5s)", start, GameState::modOpen));
        Touch.up(30, 10);
        sleep(400);
        start = System.nanoTime();
        Touch.back();
        all.add(measureFrom(tag + " dong menu hack", start, () -> !GameState.modOpen()));
        sleep(400);
        all.add(measure(tag + " mo cai dat", 411, 110, () -> v() == 0));
        sleep(600);
        start = System.nanoTime();
        Touch.back();
        all.add(measureFrom(tag + " dong cai dat", start, () -> v() == 1));
        sleep(600);
        for (long[] each : all) if (each[1] < 0 || each[1] > worst) worst = each[1] < 0 ? 9999 : each[1];
        return worst;
    }

    /** Kéo bóng công trình / cờ một ô sang phải: đo tới lúc bóng đổi ô và hiện ra màn hình. */
    static long[] dragGhost(String what) {
        int[] box = Hud.ghostBox();
        int x = box[0] + box[2] / 2, y = box[1] + box[3] / 2;
        int col = GameState.getByte("y", 0);
        Touch.down(x, y);
        sleep(30);
        Touch.move(x + 8, y);
        sleep(30);
        long start = System.nanoTime();
        Touch.move(x + 8 + 22, y);
        long[] r = measureFrom(what, start, () -> GameState.getByte("y", 0) != col);
        Touch.up(x + 30, y);
        return r;
    }

    /** Khung hình mỗi giây đưa ra màn hình trong "ms" mili giây. */
    static double fps(long ms, Runnable during) {
        int before = Runtime2d.presents;
        long start = System.nanoTime();
        while (System.nanoTime() - start < ms * 1_000_000L) {
            if (during != null) during.run();
            sleep(16);
        }
        return (Runtime2d.presents - before) * 1000.0 / ((System.nanoTime() - start) / 1e6);
    }

    static void latency() {
        newCampaign();
        sleep(1500);
        short[][] a = GameState.getShortTable("a");
        for (int i = 1; i <= 4; i++) a[0][i] = 500;
        long worst = latencyRound("it quan");

        // kéo móng nhà và cờ
        tapWait(15, 104, 600);
        tapWait(button("ok")[0], button("ok")[1], 600);
        long[] g1 = dragGhost("keo mong nha 1 o");
        tapWait(15, 162, 600);
        if (w() != 3) tapWait(15, 162, 600);
        long[] g2 = dragGhost("keo co tap hop 1 o");
        Touch.back();
        sleep(500);

        // nhiều quân (+20 mỗi bên bằng menu hack), phóng to x2
        int before = countAlive();
        spawnMany(20);
        System.out.println("  DO  so nguoi tren ban do: " + before + " -> " + countAlive());
        long worst2 = latencyRound("nhieu quan");
        for (int i = 0; i < 20; i++) {
            Touch.zoom(1.1f, 213, 120);
            sleep(20);
        }
        sleep(500);
        long worst3 = latencyRound("phong to x" + vn.bolac.host.Camera.zoom());
        Touch.zoom(0.5f, 213, 120);
        sleep(500);
        check("tro ve x1 de do khung hinh: " + vn.bolac.host.Camera.zoom(),
                Math.abs(vn.bolac.host.Camera.zoom() - 1f) < 0.01f);

        double idle = fps(3000, null);
        final float[] dx = {0};
        Touch.down(300, 120);
        double drag = fps(2000, () -> {
            dx[0] += 3;
            Touch.move(300 - (dx[0] % 120), 120);
        });
        Touch.up(200, 120);
        System.out.println(String.format("  DO  khung hinh/giay: dung yen %.1f, dang keo ban do %.1f", idle, drag));
        System.out.println("  DO  cham nhat: it quan " + worst + " ms, nhieu quan " + worst2
                + " ms, phong to " + worst3 + " ms");
        check("moi thao tac hien hinh trong 3 giay", Math.max(worst, Math.max(worst2, worst3)) < 3000);
        check("keo mong / co hien hinh duoi 200 ms", g1[1] >= 0 && g1[1] < 200 && g2[1] >= 0 && g2[1] < 200);
    }


    static int buildings() {
        short[] e = GameState.getWords("e");
        int n = 0;
        for (int q = 1; q <= 30; q++) if (e[m(8383) + q] > 0 && e[m(8566) + q] > 0) n++;
        return n;
    }

    /** Ảnh bảng xây khi có đủ 12 loại công trình (để xem chữ có tràn không). */
    static void panel12() {
        newCampaign();
        sleep(800);
        tapWait(15, 104, 800);
        short[] r = GameState.getWords("r");
        for (int i = 0; i < 12; i++) r[i] = (byte) i;
        GameState.setByte("ar", 12);
        for (int i : new int[] {0, 3, 9, 5}) {
            GameState.setByte("as", i);
            sleep(400);
            snap("panel" + i);
        }
    }

    static int countAlive() {
        short[] e = GameState.getWords("e");
        int n = 0;
        for (int id = 1; id <= 100; id++) if (e[m(1919) + id] > 0) n++;
        return n;
    }

    static void spawnMany(int each) {
        pressKey(48, 600);                               // mở menu hack
        for (int i = 0; i < each / 5; i++) {
            tapWait(213, 3 + 19 * 5 + 9, 400);           // thêm 5 dân ta
            tapWait(213, 3 + 19 * 6 + 9, 400);           // thêm 5 dân địch
        }
        pressKey(48, 600);
    }

    /** Sau khi đặt móng thành công: tự đóng bảng xây, về màn chơi; chỗ sai: vẫn ở chế độ đặt. */
    static void placeFlow() {
        newCampaign();
        sleep(1000);
        short[][] a = GameState.getShortTable("a");
        for (int i = 1; i <= 4; i++) a[0][i] = 500;
        int wood = a[0][GameState.table(146, 2)];
        tapWait(15, 104, 600);
        tapWait(button("ok")[0], button("ok")[1], 600);
        check("dang dat mong (w=3)", w() == 3);
        // chỗ không đặt được: kéo bóng lên vùng tối / đá ở góc trên trái
        GameState.setByte("y", 1);
        GameState.setByte("A", 1);
        sleep(300);
        boolean bad = !GameState.getBoolean("r", true);
        int[] ok = button("place_ok");
        if (bad && ok != null) {
            tapWait(ok[0], ok[1], 600);
            check("cho sai: van o che do dat mong (w=" + w() + ")", w() == 3);
        } else {
            System.out.println("  dat  (o goc khong sai, bo qua phan cho sai)");
        }
        // tìm chỗ đặt được
        boolean found = false;
        for (int r = 2; r < 12 && !found; r++) {
            for (int c = 2; c < 18 && !found; c++) {
                GameState.setByte("y", c);
                GameState.setByte("A", r);
                sleep(150);
                found = GameState.getBoolean("r", false);
            }
        }
        check("tim duoc cho dat", found);
        int[] place = button("place_ok");
        long start = System.nanoTime();
        Touch.down(place[0], place[1]);
        Touch.up(place[0], place[1]);
        long[] t = measureFrom("dat mong xong -> ve man choi", start,
                () -> w() == 0 && !BuildPanel.shown());
        sleep(800);
        check("dat xong tu dong dong bang xay, ve man choi (w=" + w() + ")", w() == 0 && !BuildPanel.shown());
        int woodAfter = a[0][GameState.table(146, 2)];
        System.out.println("  dat  go " + wood + " -> " + woodAfter + ", cong trinh " + buildings());
        check("co them mong nha moi", buildings() == 2);
        GameState.setSpeed(10);
        sleep(6000);
        GameState.setSpeed(1);
        woodAfter = a[0][GameState.table(146, 2)];
        System.out.println("  dat  go sau khi xay mot luc: " + woodAfter);
        check("tien xay tru mot lan, khong qua gia (" + (wood - woodAfter) + " <= 15)",
                wood - woodAfter <= 15);
        // hủy giữa chừng
        tapWait(15, 104, 600);
        tapWait(button("ok")[0], button("ok")[1], 600);
        int[] no = button("place_cancel");
        long[] c = measure("huy dat mong", no[0], no[1], () -> w() == 0);
        check("huy nhanh (" + c[1] + " ms)", c[1] >= 0 && c[1] < 200);
        check("huy khong tru tien", a[0][GameState.table(146, 2)] == woodAfter);
    }

    /** Đặt thật nhiều công trình bằng giao diện trên map mới: kiểm tra ô, mã chủ và số lượng vượt 30 (NB=45). */
    static void manyBuild() {
        newCustom(5);
        sleep(1500);
        short[][] a = GameState.getShortTable("a");
        int target = Integer.getInteger("tribes.buildTarget", 40), placed = 0, fails = 0, scan = 0;
        StringBuilder okTypes = new StringBuilder();
        for (int n = 0; n < target * 3 && placed < target && fails < 60; n++) {
            for (int i = 1; i <= 4; i++) a[0][i] = 30000;
            tapWait(15, 104, 400);
            short[] types = GameState.getWords("r");
            for (int i = 0; i < 12; i++) types[i] = (byte) i;
            GameState.setByte("ar", 12);
            GameState.setByte("as", n % Integer.getInteger("tribes.kinds", 12));
            sleep(200);
            tapWait(button("ok")[0], button("ok")[1], 400);
            if (w() != 3) { fails++; try { java.lang.reflect.Method lm = Class.forName("vn.bolac.host.Text").getDeclaredMethod("lines"); lm.setAccessible(true); System.out.println("  dat  #" + n + " khong mo duoc, w=" + w() + " chu: " + java.util.Arrays.toString((String[]) lm.invoke(null))); } catch (Exception ex) { System.out.println("  dat  " + ex); } continue; }
            boolean found = false;
            for (int k = 0; k < 3600 && !found; k++) {
                int idx = (scan + k) % 3600, r = 2 + idx / 60, c = 2 + idx % 60;
                GameState.setByte("y", c);
                GameState.setByte("A", r);
                sleep(12);
                found = GameState.getBoolean("r", false);
                if (found) scan = idx + 7;
            }
            int[] place = button("place_ok");
            if (!found || place == null) { fails++; tapWait(button("place_cancel")[0], button("place_cancel")[1], 300); continue; }
            Touch.down(place[0], place[1]);
            Touch.up(place[0], place[1]);
            sleep(500);
            { short[] ee = GameState.getWords("e"); int used = 0; for (int id = 1; id <= 45; id++) if (ee[m(8505) + id] > 0) used++; System.out.println("  dat  #" + n + " loai " + (n % 12) + " w=" + w() + " o dung " + used + " tai " + GameState.getByte("y", 0) + "," + GameState.getByte("A", 0)); }
            if (w() == 0) { placed++; okTypes.append(n % 12).append(' '); } else { fails++; System.out.println("  dat  chu sau khi dat: " + msgLines()); }
            { short[] ee = GameState.getWords("e"); int used = 0; for (int id = 1; id <= 45; id++) if (ee[m(8505) + id] > 0) used++;
              if (n % 5 == 4) System.out.println("  dat  da dat " + placed + " (o dung " + used + ")"); }
        }
        short[] e = GameState.getWords("e");
        int ours = 0, theirs = 0, maxOurs = 0;
        StringBuilder sb = new StringBuilder();
        for (int id = 1; id <= 90; id++) {
            if (e[m(8505) + id] <= 0) continue;
            if (id <= vn.bolac.host.EntityLayout.NB) { ours++; maxOurs = id; } else theirs++;
        }
        short[][] cells = GameState.getWordTable("c");
        int cellOurs = 0, cellBad = 0;
        for (int y = 0; y < 128; y++) for (int x = 0; x < 128; x++) {
            int v = cells[y][x];
            if (v < 0 && v >= -2 * vn.bolac.host.EntityLayout.NB) { if (-v <= vn.bolac.host.EntityLayout.NB) cellOurs++; }
        }
        System.out.println("  dat  loai dat duoc: " + okTypes);
        System.out.println("  dat  dat duoc " + placed + ", that bai " + fails + "; mong cua ta " + ours + " (id cao nhat " + maxOurs + "), dich " + theirs + "; o ta " + cellOurs);
        check("dat duoc it nhat 35 cong trinh (" + placed + ")", placed >= 35);
        check("co cong trinh id > 30 (" + maxOurs + ")", maxOurs > 30);
        GameState.setSpeed(10);
        sleep(8000);
        GameState.setSpeed(1);
        e = GameState.getWords("e");
        int done = 0;
        for (int id = 1; id <= vn.bolac.host.EntityLayout.NB; id++) if (e[m(8505) + id] > 0 && e[m(8749) + id] > 0) done++;
        System.out.println("  dat  sau khi xay mot luc: " + done + " cong trinh dang co cap > 0");
    }

    /** Cho máy xây lâu trên map mới: đếm công trình hai phe (id của địch bắt đầu từ NB+1). */
    static void aiBuild() {
        newCustom(5);
        sleep(1500);
        int nb = vn.bolac.host.EntityLayout.NB;
        for (int round = 0; round < Integer.getInteger("tribes.rounds", 8); round++) {
            short[] a = GameState.getShortTable("a")[0];
            for (int i = 1; i <= 4; i++) a[i] = 30000;
            GameState.setSpeed(20);
            sleep(30000);
            GameState.setSpeed(1);
            short[] e = GameState.getWords("e");
            int ours = 0, theirs = 0, hiOurs = 0, hiTheirs = 0;
            for (int id = 1; id <= 2 * nb; id++) {
                if (e[m(8505) + id] <= 0) continue;
                if (id <= nb) { ours++; hiOurs = id; } else { theirs++; hiTheirs = id; }
            }
            System.out.println("  dat  vong " + round + ": ta " + ours + " (cao nhat " + hiOurs + "), dich " + theirs + " (cao nhat " + hiTheirs + "), nguoi " + countAlive());
        }
    }

    /** Lời thoại trong trận trên map mới, có thu phóng: chụp để xem thanh trên / dưới. */
    static void talkZoom() {
        newCustom(5);
        sleep(2000);
        for (int round = 0; round < 3; round++) {
            if (round == 1) for (int i = 0; i < 10; i++) { Touch.zoom(0.97f, 213, 120); sleep(40); }
            if (round == 2) for (int i = 0; i < 10; i++) { Touch.zoom(1.03f, 213, 120); sleep(40); }
            sleep(500);
            snap("talkz" + round + "_before");
            childTalk();
            boolean shown = waitFor(() -> q() == 20, 4000);
            sleep(400);
            snap("talkz" + round + "_" + String.format("%.2f", vn.bolac.host.Camera.zoom()));
            System.out.println("  dat  vong " + round + " loi thoai=" + shown + " ba=" + GameState.getInt("ba", -1) + " aZ=" + GameState.getInt("aZ", -1));
            tapWait(20, 224, 800);
            tapWait(213, 120, 300);
            sleep(500);
        }
    }

    /** Gây thông báo "Phát hiện địch" khi đang chọn công trình, có / không thu phóng; chụp lại. */
    static void enemyMsg() {
        newCustom(5);
        sleep(2000);
        int np = vn.bolac.host.EntityLayout.NP;
        for (int round = 0; round < 4; round++) {
            if (round == 1 || round == 3) for (int i = 0; i < 10; i++) { Touch.zoom(0.97f, 213, 120); sleep(40); }
            short[] e = GameState.getWords("e");
            int mine = -1;
            for (int id = 1; id <= np; id++) if (e[m(1919) + id] > 0) { mine = id; break; }
            if (round >= 2) {
                for (int q = 1; q <= 30; q++) if (e[m(8383) + q] > 0 && e[m(8505) + q] > 0) {
                    tapTile(e[m(8383) + q] + 1, e[m(8444) + q] + 1); break;
                }
            }
            sleep(400);
            int moved = 0;
            for (int id = np + 1; id <= 2 * np && moved < 3; id++) {
                if (e[m(1919) + id] > 0) { e[id] = (short) (e[mine] + 2 + moved); e[m(101) + id] = (short) (e[m(101) + mine] + 1); moved++; }
            }
            long t0 = System.currentTimeMillis();
            String seen = "";
            while (System.currentTimeMillis() - t0 < 6000) {
                String[] l = vn.bolac.host.Hud.menuLines();
                String all = String.join("|", l);
                if (all.contains("Phát hiện") || all.contains("chết") || all.contains("tấn công") || all.contains("Mất")) { seen = all; break; }
                sleep(20);
            }
            sleep(150);
            snap("enemy" + round + "_" + String.format("%.2f", vn.bolac.host.Camera.zoom()));
            System.out.println("  dat  vong " + round + " chuyen " + moved + " thong bao='" + seen + "' ba=" + GameState.getInt("ba", -1) + " aZ=" + GameState.getInt("aZ", -1) + " w=" + GameState.getByte("w", -1));
            sleep(2500);
        }
    }

    /** Chụp liên tục thanh dưới từ lúc có thông báo địch đến khi hết thông báo. */
    static void enemyMsgSeq() {
        newCustom(5);
        sleep(2000);
        int np = vn.bolac.host.EntityLayout.NP;
        short[] e = GameState.getWords("e");
        int mine = -1;
        for (int id = 1; id <= np; id++) if (e[m(1919) + id] > 0) { mine = id; break; }
        int moved = 0;
        for (int id = np + 1; id <= 2 * np && moved < 3; id++) {
            if (e[m(1919) + id] > 0) { e[id] = (short) (e[mine] + 2 + moved); e[m(101) + id] = (short) (e[m(101) + mine] + 1); moved++; }
        }
        for (int i = 0; i < 40; i++) {
            System.out.println("  dat  t" + i + " aZ=" + GameState.getInt("aZ", -1) + " P=" + GameState.getByte("P", -1) + " O=" + GameState.getByte("O", -1));
            sleep(250);
        }
    }

    /** Thanh tài nguyên gốc lạc vào hàng thông báo dưới thì bị xóa; hàng thông báo thật thì giữ. */
    static void strayBar() throws Exception {
        java.lang.reflect.Method art = vn.bolac.host.Hud.class.getDeclaredMethod("art", String.class);
        art.setAccessible(true);
        java.lang.reflect.Method wipe = vn.bolac.host.Hud.class.getDeclaredMethod("wipeStrayBar", javax.microedition.lcdui.Image.class);
        wipe.setAccessible(true);
        javax.microedition.lcdui.Image icon = (javax.microedition.lcdui.Image) art.invoke(null, "hud_ic0");
        int w = 426, h = 240;
        for (int variant = 0; variant < 2; variant++) {
            javax.microedition.lcdui.Image img = javax.microedition.lcdui.Image.createImage(w, h);
            javax.microedition.lcdui.Graphics g = img.getGraphics();
            g.setColor(0xC8B560);
            g.fillRect(0, 0, w, h);
            if (variant == 0) g.drawImage(icon, 3, h - 36, javax.microedition.lcdui.Graphics.TOP | javax.microedition.lcdui.Graphics.LEFT);
            g.setColor(0xFFFFFF);
            g.fillRect(40, h - 34, 50, 8);
            boolean r = (Boolean) wipe.invoke(null, img);
            int px = img.hostPixels()[(h - 30) * img.hostScale() * w * img.hostScale() + 60 * img.hostScale()] & 0xFFFFFF;
            check("variant " + variant + ": thanh lac " + (variant == 0 ? "bi xoa" : "khong co thi giu"), r == (variant == 0));
            check("variant " + variant + ": chu " + (variant == 0 ? "bi xoa theo" : "van con"), (px == 0xFFFFFF) == (variant == 1));
        }
    }

    /** Thu phóng từng bước, chụp mỗi bước để tìm hàng đen cắt ngang bản đồ. */
    static void zoomGap() {
        newCustom(5);
        sleep(2500);
        for (int i = 0; i < 60; i++) {
            Touch.zoom(0.985f, 213, 120);
            sleep(160);
            snap(String.format("zg%02d_%.3f", i, vn.bolac.host.Camera.zoom()));
        }
    }

    /** Kéo bản đồ ở nhiều mức thu phóng, tìm hàng đen cắt ngang (có sương mù, không xóa sương). */
    static void panBand() throws Exception {
        newCustom(5);
        sleep(1000);
        java.lang.reflect.Method tf = vn.bolac.host.Fog.class.getDeclaredMethod("toggleFull");
        tf.setAccessible(true);
        tf.invoke(null);
        File tmp = File.createTempFile("panband", ".png");
        int found = 0, shots = 0;
        float[] targets = {0.9f, 0.8f, 0.75f, 0.7f};
        for (float tz : targets) {
            for (int i = 0; i < 20 && vn.bolac.host.Camera.zoom() > tz + 0.01f; i++) { Touch.zoom(0.96f, 213, 120); sleep(80); }
            sleep(500);
            long t0 = System.currentTimeMillis();
            int step = 0;
            long next = t0 + 100;
            while (System.currentTimeMillis() - t0 < 6000) {
                float d = (step / 50) % 2 == 0 ? 7f : -7f;
                Touch.pan(d, d * 0.6f);
                step++;
                sleep(8);
                if (System.currentTimeMillis() >= next) {
                    next += 120;
                    screen.shot(tmp);
                    java.awt.image.BufferedImage img = javax.imageio.ImageIO.read(tmp);
                    int hh = img.getHeight(), ww = img.getWidth();
                    boolean[] dark = new boolean[hh];
                    for (int y = 75; y < hh - 60; y++) {
                        int n = 0, t = 0;
                        for (int x = 130; x < ww - 130; x += 3) { t++; if ((img.getRGB(x, y) & 0xFFFFFF) < 0x0A0A0A) n++; }
                        dark[y] = n > t * 0.85;
                    }
                    for (int y = 80; y < hh - 65; y++) {
                        if (!dark[y] || dark[y - 1]) continue;
                        int e = y;
                        while (e < hh - 62 && dark[e]) e++;
                        if (e - y >= 3 && e - y <= 70 && e < hh - 62) {
                            found++;
                            if (found <= 4) { File out = new File("/tmp/q/band" + found + ".png"); javax.imageio.ImageIO.write(img, "png", out); }
                            System.out.println("  hang den y=" + y + ".." + e + " zoom " + vn.bolac.host.Camera.zoom());
                        }
                    }
                    shots++;
                }
            }
        }
        tmp.delete();
        System.out.println("  dat  anh chup " + shots + ", hang den " + found);
    }

    /** Quét camera theo từng bước nhỏ, mỗi bước chờ ảnh ghép dựng xong; gapcheck in hàng ô đen nếu có. */
    static void sweepGap() throws Exception {
        newCustom(5);
        sleep(1000);
        for (int i = 0; i < 30 && vn.bolac.host.Camera.zoom() > 0.74f; i++) { Touch.zoom(0.96f, 213, 120); sleep(100); }
        for (float z : new float[]{0.74f, 0.68f}) {
            while (vn.bolac.host.Camera.zoom() > z + 0.01f) { Touch.zoom(0.97f, 213, 120); sleep(100); }
            for (int dir = 0; dir < 2; dir++) {
                for (int i = 0; i < 60; i++) {
                    for (int k = 0; k < 4; k++) { Touch.pan(0, dir == 0 ? 9f : -9f); sleep(10); }
                    sleep(300);
                }
            }
            for (int i = 0; i < 40; i++) {
                for (int k = 0; k < 4; k++) { Touch.pan(i < 20 ? 9f : -9f, 0); sleep(10); }
                sleep(300);
            }
        }
        System.out.println("  dat  hang o den trong anh ghep: " + vn.bolac.host.Wide.statGapRows);
    }

    /** Chạy với -Dtribes.injectgap=1 -Dtribes.gapcheck=1: ảnh ghép bị cố ý làm đen một hàng phải được dựng lại. */
    static void repairGap() {
        newCustom(5);
        sleep(1000);
        for (int i = 0; i < 30 && vn.bolac.host.Camera.zoom() > 0.74f; i++) { Touch.zoom(0.96f, 213, 120); sleep(100); }
        sleep(4000);
        check("co ghep (zoom " + vn.bolac.host.Camera.zoom() + ")", vn.bolac.host.Camera.zoom() < 0.8f);
        check("da dung lai hang den (" + vn.bolac.host.Wide.statRepairs + " lan)", vn.bolac.host.Wide.statRepairs > 0);
        check("anh ghep hien ra khong con hang den (" + vn.bolac.host.Wide.statGapRows + ")", vn.bolac.host.Wide.statGapRows == 0);
    }

    /** Chọn một người (thanh dưới cao lên, P nhỏ đi) rồi thu nhỏ + kéo: ảnh ghép không được hở hàng. */
    static void selectedGap() {
        newCustom(5);
        sleep(1500);
        int np = vn.bolac.host.EntityLayout.NP;
        for (int i = 0; i < 30 && vn.bolac.host.Camera.zoom() > 0.74f; i++) { Touch.zoom(0.96f, 213, 120); sleep(100); }
        int az38 = 0;
        for (int i = 0; i < 160; i++) {
            if (i % 20 == 0) {                                  // địch lọt vào tầm nhìn: hiện thông báo, thanh dưới cao lên
                short[] e = GameState.getWords("e");
                int moved = 0;
                for (int id = np + 1; id <= 2 * np && moved < 3; id++) {
                    if (e[m(1919) + id] > 0) { e[id] = (short) (e[3] + 2 + moved); e[m(101) + id] = (short) (e[m(101) + 3] + 1); moved++; }
                }
            }
            for (int k = 0; k < 4; k++) { Touch.pan(0, (i / 40) % 2 == 0 ? 9f : -9f); sleep(10); }
            sleep(250);
            if (GameState.getInt("aZ", 22) != 22) az38++;
        }
        sleep(1500);
        System.out.println("  dat  so lan thay thanh dưới cao: " + az38 + "; hang o den trong anh ghep: " + vn.bolac.host.Wide.statGapRows + ", dung lai " + vn.bolac.host.Wide.statRepairs);
        check("co luc thanh duoi cao len (" + az38 + ")", az38 > 5);
        check("khong hang den trong anh ghep khi co thong bao", vn.bolac.host.Wide.statGapRows == 0);
    }

    /** Zoom 1: kéo camera xuống dưới làng, chụp: game gốc có vẽ địa hình dưới hàng 47 không. */
    static void panDown1() {
        newCustom(5);
        sleep(1500);
        for (int i = 0; i < 12; i++) {
            for (int k = 0; k < 6; k++) { Touch.pan(0, -9f); sleep(10); }
            sleep(300);
            System.out.println("  dat  K=" + GameState.getByte("K", -1) + " I=" + GameState.getByte("I", -1));
            if (i % 3 == 2) snap("pd" + i);
        }
    }

    static java.util.Map<String, String> snapFields() {
        java.util.Map<String, String> out = new java.util.TreeMap<>();
        try {
            Object g = Runtime2d.current();
            java.util.List<Object> objs = new java.util.ArrayList<>();
            objs.add(g);
            for (java.lang.reflect.Field f : g.getClass().getDeclaredFields()) { f.setAccessible(true); Object v = java.lang.reflect.Modifier.isStatic(f.getModifiers()) ? null : f.get(g); if (v != null && v.getClass().getName().equals("b")) objs.add(v); }
            int oi = 0;
            for (Object o : objs) {
                for (java.lang.reflect.Field f : o.getClass().getDeclaredFields()) {
                    if (java.lang.reflect.Modifier.isStatic(f.getModifiers())) continue;
                    f.setAccessible(true);
                    Object v = f.get(o);
                    String k = o.getClass().getName() + "." + f.getName() + ":" + f.getType().getSimpleName();
                    if (v == null) continue;
                    if (v instanceof short[]) { short[] a = (short[]) v; long h = 0; for (int i = 0; i < Math.min(a.length, 200); i++) h = h * 31 + a[i]; out.put(k, "h" + h + " len" + a.length); }
                    else if (v instanceof short[][]) { long h = 0; for (short[] r : (short[][]) v) for (int i = 0; i < Math.min(r.length, 60); i++) h = h * 31 + r[i]; out.put(k, "h" + h); }
                    else if (v.getClass().isArray()) continue;
                    else if (v instanceof Number || v instanceof Boolean || v instanceof String) out.put(k, String.valueOf(v));
                }
            }
        } catch (Exception ex) { out.put("ERR", ex.toString()); }
        return out;
    }

    static String msgLines() {
        try { java.lang.reflect.Method lm = Class.forName("vn.bolac.host.Text").getDeclaredMethod("lines"); lm.setAccessible(true); return java.util.Arrays.toString((String[]) lm.invoke(null)); } catch (Exception ex) { return ex.toString(); }
    }

    /** Giả lập N công trình phe ta đã có, rồi đặt một móng thật: tìm ngưỡng báo "Đạt giới hạn công trình". */
    static void limitProbe() {
        newCustom(5);
        sleep(1500);
        if (Integer.getInteger("tribes.pop", 0) > 0) { spawnMany(Integer.getInteger("tribes.pop", 0)); sleep(1500); for (int i = 0; i < 4 && w() != 0; i++) { tapWait(213, 120, 500); } }
        short[][] a = GameState.getShortTable("a");
        for (int i = 1; i <= 4; i++) a[0][i] = 30000;
        short[] e = GameState.getWords("e");
        int scan = 0;
        for (int n : (System.getProperty("tribes.real") != null || System.getProperty("tribes.clone") != null ? (System.getProperty("tribes.clone") != null ? new int[] {1,2,3} : new int[] {1,2,3,4,5,6,7,8,9,10,11,12,13,14,15,16,17,18,19,20,21,22,23,24,25}) : new int[] {3, 8, 11, 12, 13, 14, 16, 20, 30, 44})) {
            if (System.getProperty("tribes.clone") != null && n == 2) {
                int upTo = Integer.getInteger("tribes.cloneTo", 12);
                for (int id = 4; id <= upTo; id++) for (int j = 0; j < 30; j++) { int b = vn.bolac.host.EntityLayout.building(j); if (b + id < e.length) e[b + id] = e[b + 3]; }
            }
            if (System.getProperty("tribes.real") == null && System.getProperty("tribes.clone") == null) for (int id = 3; id <= n; id++) if (e[m(8505) + id] <= 0) { e[m(8505) + id] = 5; e[m(8383) + id] = 5; e[m(8749) + id] = (short) (int) Integer.getInteger("tribes.fakeType", 1); }
            tapWait(15, 104, 400);
            short[] types = GameState.getWords("r");
            for (int i = 0; i < 12; i++) types[i] = (byte) i;
            GameState.setByte("ar", 12);
            GameState.setByte("as", 0);
            sleep(200);
            tapWait(button("ok")[0], button("ok")[1], 500);
            if (w() != 3) { System.out.println("  dat  N=" + n + " khong vao che do dat, w=" + w() + " chu=" + msgLines()); continue; }
            boolean found = false;
            for (int k = 0; k < 900 && !found; k++) {
                int idx = (scan + k) % 900, r = 2 + idx / 30, c = 2 + idx % 30;
                GameState.setByte("y", c);
                GameState.setByte("A", r);
                sleep(12);
                found = GameState.getBoolean("r", false);
                if (found) scan = idx + 5;
            }
            int[] place = button("place_ok");
            if (!found || place == null) { System.out.println("  dat  N=" + n + " khong tim duoc cho"); tapWait(button("place_cancel")[0], button("place_cancel")[1], 300); continue; }
            System.out.println("  dat  dat tai y,A=" + GameState.getByte("y", 0) + "," + GameState.getByte("A", 0) + " I,K=" + GameState.getByte("I", 0) + "," + GameState.getByte("K", 0) + " r=" + GameState.getBoolean("r", false));
            java.util.Map<String, String> before = snapFields();
            Touch.down(place[0], place[1]);
            Touch.up(place[0], place[1]);
            sleep(600);
            if (n == 11 && System.getProperty("tribes.diff") != null) { java.util.Map<String, String> after = snapFields(); for (String k : after.keySet()) if (!after.get(k).equals(before.get(k))) System.out.println("  dat  DIFF " + k + " " + before.get(k) + " -> " + after.get(k)); }
            { StringBuilder ids = new StringBuilder(); for (int id = 1; id <= 90; id++) if (e[m(8505) + id] > 0 || e[m(8383) + id] > 0) ids.append(id).append('/').append(e[m(8749) + id]).append(' '); System.out.println("  dat  slots " + ids); }
            System.out.println("  dat  N=" + n + " sau khi dat w=" + w() + " chu=" + msgLines());
            if (w() == 3) tapWait(button("place_cancel")[0], button("place_cancel")[1], 300);
            sleep(400);
        }
    }

    static void caps() {
        newCustom(5);
        sleep(1500);
        short[] idx = (short[]) field("a", short[].class);
        short[] t = (short[]) field("a_w", short[].class);
        System.out.println("  dat  NB=" + vn.bolac.host.EntityLayout.NB + " NP=" + vn.bolac.host.EntityLayout.NP + " idx92=" + idx[92] + " cap=" + t[idx[92]] + "," + t[idx[92] + 1] + "," + t[idx[92] + 2] + "," + t[idx[92] + 3] + "," + t[idx[92] + 4]);
        for (int j = 85; j < 96; j++) { StringBuilder sb = new StringBuilder("  dat  blk " + j + " @" + idx[j] + ":"); for (int q = 0; q < 14; q++) sb.append(' ').append(t[idx[j] + q]); System.out.println(sb); }
    }

    /** Ô có mã vật thể âm sâu (-111 trở xuống): đếm, và vẽ thật có ném lỗi không. */
    static void deepCodes() throws Exception {
        newCustom(5);
        sleep(1500);
        short[][] bw = (short[][]) field("b_w", short[][].class);
        short[][] cw = (short[][]) field("c", short[][].class);
        int n = 0, lo = 0;
        for (int r = 0; r < cw.length; r++) for (int c = 0; c < cw[r].length; c++) if (cw[r][c] <= -111 && cw[r][c] >= -153) { if (n++ < 12) System.out.println("  dat  deep " + c + "," + r + " b_w=" + (bw[r][c] & 255) + " c=" + cw[r][c]); lo = Math.min(lo, cw[r][c]); }
        Object g = Runtime2d.current();
        java.lang.reflect.Method om = g.getClass().getDeclaredMethod("o");
        om.setAccessible(true);
        for (int[] v : new int[][] {{24, 38}, {10, 38}, {0, 0}}) {
            GameState.setByte("I", v[0]); GameState.setByte("K", v[1]);
            GameState.setInt("ah", 0); GameState.setInt("ai", 0); GameState.setInt("aj", 20); GameState.setInt("ak", 13);
            try { om.invoke(g); System.out.println("  dat  real o() ok at " + v[0] + "," + v[1]); }
            catch (Throwable t) { System.out.println("  dat  real o() THROWS at " + v[0] + "," + v[1] + " : " + t.getCause()); throw new AssertionError("ve dia hinh nem loi: " + t.getCause()); }
        }
        System.out.println("  dat  deep tiles " + n + " min " + lo + " NB=" + vn.bolac.host.EntityLayout.NB);
    }

    /** Liệt kê các hộp thoại (f.b) và id chuỗi gợi ý dòng đầu của từng hộp. */
    static void dialogTable() {
        newCustom(5);
        for (int i = 0; i < 40 && field("a", short[].class) == null; i++) sleep(500);
        sleep(1000);
        System.out.println("  dlg class " + Runtime2d.current().getClass());
        for (java.lang.reflect.Field ff : Runtime2d.current().getClass().getDeclaredFields()) if (ff.getType().isArray()) System.out.println("  dlg fld " + ff.getName() + " " + ff.getType().getSimpleName());
        byte[] a = (byte[]) field("a", byte[].class);
        short[] S = (short[]) field("a", short[].class);
        byte[] p = (byte[]) field("p", byte[].class);
        for (int ai = 0; ai < 120; ai++) {
            int aS = a[S[310] + ai] & 255;
            int n = (a[S[310] + ai + 1] & 255) - aS;
            if (n <= 0 || n > 20) continue;
            StringBuilder sb = new StringBuilder("  dlg ai=" + ai + " lines=" + n + " texts:");
            for (int k = 0; k < n; k++) {
                int an = a[S[311] + 458 + aS + k];
                int ti = an > 100 ? an : an == 99 ? p[0] : an > 0 ? p[an] : an;
                sb.append(' ').append(ti);
            }
            System.out.println(sb);
        }
    }

    /** Chờ hộp thoại (Q==17) hiện ra và in id hộp thoại ai. */
    static void hintProbe() {
        newCustom(5);
        sleep(1500);
        spawnMany(Integer.getInteger("tribes.pop", 30));
        GameState.setSpeed(10);
        long t0 = System.currentTimeMillis();
        int last = -1;
        while (System.currentTimeMillis() - t0 < Integer.getInteger("tribes.probeMs", 120000)) {
            int q = GameState.getByte("Q", -1);
            if (q == 17 && last != 17) {
                System.out.println("  hint Q=17 ai=" + GameState.getByte("ai", -1) + " ao=" + GameState.getByte("ao", -1) + " aj=" + GameState.getByte("aj", -1) + " ak=" + GameState.getByte("ak", -1) + " R=" + GameState.getByte("R", -1) + " t=" + (System.currentTimeMillis() - t0) / 1000);
                System.out.println("  hint text " + msgLines());
                for (StackTraceElement[] st : Thread.getAllStackTraces().values()) for (StackTraceElement e : st) if (e.getClassName().equals("b") || e.getClassName().equals("f")) System.out.println("  hint stk " + e);
                break;
            }
            last = q;
            sleep(50);
        }
        System.out.println("  hint done");
    }

    /** Gọi thẳng hộp thoại f.b(id) cho các id gợi ý và chụp màn hình, để biết id nào là lời thoại gì. */
    static void dlgShot() throws Exception {
        newCustom(5);
        sleep(2500);
        Object g = Runtime2d.current();
        java.lang.reflect.Method bm = g.getClass().getDeclaredMethod("b", int.class);
        bm.setAccessible(true);
        for (int id : new int[] {60, 61, 62}) {
            bm.invoke(g, id);
            sleep(800);
            snap("dlg" + id);
            System.out.println("  dat  dlg " + id + " Q=" + GameState.getByte("Q", -1));
            GameState.setByte("Q", 1);
            sleep(300);
        }
    }

    /** Đo độ đều của khung hình khi kéo bản đồ ở mức thu nhỏ: khoảng cách giữa hai lần present. */
    static void panJitter() throws Exception {
        newCustom(5);
        sleep(1500);
        float target = Float.parseFloat(System.getProperty("tribes.zoom", "0.67"));
        for (int i = 0; i < 12 && Math.abs(vn.bolac.host.Camera.zoom() - target) > 0.04f; i++) {
            float z = vn.bolac.host.Camera.zoom();
            Touch.zoom(target / z > 1 ? Math.min(1.5f, target / z) : Math.max(0.67f, target / z), 213, 120);
            sleep(250);
        }
        sleep(800);
        final java.util.ArrayList<Long> stamps = new java.util.ArrayList<Long>();
        final boolean[] run = {true};
        Thread poll = new Thread(() -> {
            int last = Runtime2d.presents;
            while (run[0]) {
                int n = Runtime2d.presents;
                if (n != last) { stamps.add(System.nanoTime()); last = n; }
                try { Thread.sleep(0, 500000); } catch (InterruptedException e) { return; }
            }
        });
        poll.start();
        long b = System.currentTimeMillis();
        int step = 0;
        while (System.currentTimeMillis() - b < 4000) {
            float d = (step / 40) % 2 == 0 ? 1.2f : -1.2f;
            Touch.pan(d, d * 0.6f);
            step++;
            sleep(16);
        }
        run[0] = false;
        poll.join();
        int n = stamps.size();
        long[] gaps = new long[Math.max(0, n - 1)];
        for (int i = 1; i < n; i++) gaps[i - 1] = (stamps.get(i) - stamps.get(i - 1)) / 1000000;
        java.util.Arrays.sort(gaps);
        System.out.println("  dat  present " + n + " trong 4s; khoang cach ms: p50=" + gaps[gaps.length / 2] + " p90=" + gaps[gaps.length * 9 / 10] + " p99=" + gaps[gaps.length * 99 / 100] + " max=" + gaps[gaps.length - 1]);
        System.out.println("  dat  render " + vn.bolac.host.Wide.statRenders + "x " + vn.bolac.host.Wide.statRenderNs / 1000000 + "ms, blit " + vn.bolac.host.Wide.statBlits + "x " + vn.bolac.host.Wide.statBlitNs / 1000000 + "ms, swaps " + vn.bolac.host.Wide.statSwaps + ", tai cho " + vn.bolac.host.Wide.statInPlace + ", skipped " + vn.bolac.host.Wide.statSkipped + ", uncovered " + vn.bolac.host.Wide.statUncovered);
    }

    /** Quân địch có ở lại gần bộ lạc địch mới (góc dưới phải) hay lại kéo về chỗ cũ (góc trên trái) sau một lúc chạy game. */
    static void ghostScan() {
        newCustom(5);
        sleep(2500);
        GameState.setSpeed(10);
        short[] e = GameState.getWords("e");
        int np = vn.bolac.host.EntityLayout.NP;
        for (int round = 0; round < 4; round++) {
            sleep(15000);
            short[][] cc = GameState.getWordTable("c");
            StringBuilder sb = new StringBuilder();
            int bad = 0, n = 0;
            java.util.TreeMap<Integer, Integer> jobs = new java.util.TreeMap<>();
            for (int id = 1; id <= 2 * np; id++) {
                if (e[m(1919) + id] <= 0) continue;
                n++;
                int x = e[id], y = e[m(101) + id];
                jobs.merge((id > np ? 1000 : 0) + e[m(2828) + id], 1, Integer::sum);
                int c = (y >= 0 && y < 128 && x >= 0 && x < 128) ? cc[y][x] : -1;
                if (c != id) { bad++; if (bad <= 6) sb.append(" ").append(id).append("(").append(x).append(",").append(y).append(" cell ").append(c).append(" job ").append(e[m(2828) + id]).append(")"); }
            }
            System.out.println("  dat  vong " + round + " song " + n + " lech cell " + bad + sb + " jobs " + jobs);
        }
    }

    static void typeShot() throws Exception {
        newCustom(5);
        sleep(2000);
        Object game = vn.bolac.host.Runtime2d.current();
        java.lang.reflect.Method make = null;
        for (java.lang.reflect.Method mm : game.getClass().getDeclaredMethods()) {
            Class<?>[] t = mm.getParameterTypes();
            if (mm.getName().equals("a") && t.length == 5 && t[0] == short.class && t[4] == short.class && mm.getReturnType() == short.class) make = mm;
        }
        make.setAccessible(true);
        short[][] cells = GameState.getWordTable("c");
        int placed = 0;
        for (int ty = 0; ty < 12; ty++) {
            for (int g = 0; g < 2; g++) {
                int x = 6 + ty, y = 28 + g * 2;
                if (cells[y][x] != 0) { System.out.println("  dat  occupied " + x + "," + y); continue; }
                try { int id = (Short) make.invoke(game, (short) 0, (short) x, (short) y, (short) ty, (short) (g * 32)); cells[y][x] = (short) id; placed++; } catch (Exception ex) { System.out.println("  dat  fail type " + ty); }
            }
        }
        System.out.println("  dat  placed " + placed);
        java.lang.reflect.Method jt = Class.forName("vn.bolac.host.Camera").getDeclaredMethod("jumpTo", float.class, float.class); jt.setAccessible(true);
        int RS = vn.bolac.host.Screen16x9.RENDER;
        jt.invoke(null, 12f * 22f * RS, 29.5f * 16f * RS);
        sleep(3000);
        snap("types");
    }

    static void beastShot() throws Exception {
        newCustom(5);
        sleep(2000);
        Object game = vn.bolac.host.Runtime2d.current();
        java.lang.reflect.Method sb = Class.forName("vn.bolac.host.BigMap").getDeclaredMethod("spawnBeast", javax.microedition.lcdui.Canvas.class, int.class, int.class, int.class, int.class);
        sb.setAccessible(true);
        for (int k = 0; k < 3; k++) sb.invoke(null, (javax.microedition.lcdui.Canvas) game, k, 10 + 3 * k, 41, 0);
        java.lang.reflect.Method jt = Class.forName("vn.bolac.host.Camera").getDeclaredMethod("jumpTo", float.class, float.class); jt.setAccessible(true);
        int RS = vn.bolac.host.Screen16x9.RENDER;
        jt.invoke(null, 14f * 22f * RS, 40f * 16f * RS);
        for (int i = 0; i < 3; i++) { sleep(800); snap("beast" + i); }
        short[] e = GameState.getWords("e");
        int ra = vn.bolac.host.EntityLayout.RA;
        for (int n = 0; n < 22; n++) if (e[ra + 7 * 22 + n] != 0) System.out.println("  dat  beast " + n + " (" + e[ra + n] + "," + e[ra + 22 + n] + ") kind " + e[ra + 8 * 22 + n]);
    }

    static void dialogHunt() throws Exception {
        newCustom(5);
        sleep(2000);
        GameState.setSpeed(10);
        final boolean[] run = {true};
        final StringBuilder log = new StringBuilder();
        Thread t = new Thread(() -> {
            int last = -999;
            while (run[0]) {
                int q = GameState.getByte("Q", -1);
                if (q != last) {
                    log.append("Q ").append(last).append("->").append(q).append(" ai=").append(GameState.getByte("ai", -1)).append(" mapq=").append(GameState.getByte("q", -1)).append('\n');
                    if (q == 17 || q == 18) for (java.util.Map.Entry<Thread, StackTraceElement[]> en : Thread.getAllStackTraces().entrySet()) { StackTraceElement[] st = en.getValue(); if (st.length > 0 && st[st.length - 1].getClassName().startsWith("vn.bolac") || en.getKey().getName().toLowerCase().contains("game")) { log.append(" T ").append(en.getKey().getName()).append(": "); for (int i = 0; i < Math.min(6, st.length); i++) log.append(st[i]).append(" | "); log.append('\n'); } }
                    last = q;
                }
                try { Thread.sleep(1); } catch (Exception ex) { }
            }
        });
        t.start();
        java.lang.reflect.Method m2 = Class.forName("vn.bolac.host.ModMenu").getDeclaredMethod("spawn", javax.microedition.lcdui.Canvas.class, short[].class, int.class);
        m2.setAccessible(true);
        short[] e = GameState.getWords("e");
        for (int i = 0; i < 6; i++) { m2.invoke(null, (javax.microedition.lcdui.Canvas) vn.bolac.host.Runtime2d.current(), e, 0); m2.invoke(null, (javax.microedition.lcdui.Canvas) vn.bolac.host.Runtime2d.current(), e, 1); sleep(500); }
        sleep(Integer.getInteger("tribes.ms", 60000));
        run[0] = false;
        System.out.println("  dat  log:\n" + log);
    }

    static void skipDlg() {
        newCustom(5);
        sleep(2500);
        System.out.println("  dat  Q truoc " + GameState.getByte("Q", -1));
        GameState.setByte("Q", 17);
        sleep(1500);
        System.out.println("  dat  Q sau " + GameState.getByte("Q", -1) + " skipped " + vn.bolac.host.BigMap.dialogsSkipped);
    }

    static void needCols() {
        newCustom(5);
        sleep(2500);
        short[] e = GameState.getWords("e");
        int[] cols = {1010, 1111, 1212, 1313, 1414, 1515, 1616, 1717, 1818, 1919, 2020, 2121, 2222, 2323, 2424, 2525, 2626, 2727, 6666, 7272, 7373, 7575};
        for (int round = 0; round < 3; round++) {
            for (int id = 1; id <= 4; id++) {
                StringBuilder sb = new StringBuilder("  dat  id " + id + ":");
                for (int c : cols) sb.append(' ').append(c).append('=').append(e[m(c) + id]);
                System.out.println(sb);
            }
            GameState.setSpeed(10);
            sleep(20000);
        }
    }

    static void storeDump() {
        newCustom(5);
        sleep(2500);
        short[][] st = GameState.getShortTable("a");
        for (int t = 0; t < 2; t++) { StringBuilder sb = new StringBuilder("  dat  store " + t + ":"); for (int i = 0; i < 24; i++) sb.append(' ').append(i).append('=').append(st[t][i]); System.out.println(sb); }
    }

    static void buildMany() throws Exception {
        newCustom(5);
        sleep(2500);
        Object game = vn.bolac.host.Runtime2d.current();
        java.lang.reflect.Method mk = null;
        for (java.lang.reflect.Method mm : game.getClass().getDeclaredMethods()) {
            Class<?>[] t = mm.getParameterTypes();
            if (mm.getName().equals("a") && t.length == 7 && t[0] == short.class && t[5] == boolean.class && mm.getReturnType() == short.class) mk = mm;
        }
        mk.setAccessible(true);
        int[] type = {Integer.getInteger("tribes.type", 2)};
        int ok = 0, fail = 0;
        StringBuilder rc = new StringBuilder();
        for (int y = 4; y < 124 && ok < 60; y += 3) for (int x = 3; x < 124 && ok < 60; x += 3) {
            short r = (Short) mk.invoke(game, (short) 0, type[0], x, y, 0, false, -1);
            if (r >= 0) ok++; else { fail++; if (rc.length() < 80) rc.append(r).append(' '); }
        }
        short[][] stq = GameState.getShortTable("a"); System.out.println("  dat  housing " + stq[0][16] + " pop " + stq[0][11]); System.out.println("  dat  built " + ok + " fail " + fail + " codes " + rc);
        GameState.setSpeed(10);
        for (int i = 0; i < 6; i++) {
            int c0 = GameState.getInt("c", -1);
            sleep(5000);
            int c1 = GameState.getInt("c", -1);
            System.out.println("  dat  tick " + c0 + " -> " + c1 + " Q=" + GameState.getByte("Q", -1));
        }
    }

    static void enemyDrift() {
        newCustom(5);
        sleep(2500);
        GameState.setSpeed(10);
        short[] e = GameState.getWords("e");
        int np = vn.bolac.host.EntityLayout.NP;
        for (int round = 0; round < Integer.getInteger("tribes.rounds", 6); round++) {
            int alive = 0, old = 0, sx = 0, sy = 0;
            StringBuilder sb = new StringBuilder();
            for (int id = np + 1; id <= 2 * np; id++) {
                if (e[m(1919) + id] <= 0) continue;
                alive++;
                int x = e[id], y = e[m(101) + id];
                sx += x; sy += y;
                if (x < 64 && y < 64) { old++; if (old <= 8) { short[][] cc = GameState.getWordTable("c"); int tx = e[m(3131) + id], ty = e[m(3232) + id]; sb.append(" ").append(id).append("(").append(x).append(",").append(y).append(" tg ").append(tx).append(",").append(ty).append(" cell ").append(ty >= 0 && ty < 128 && tx >= 0 && tx < 128 ? cc[ty][tx] : 9999).append(")"); } }
            }
            System.out.println("  dat  vong " + round + " dich song " + alive + " tb (" + (alive > 0 ? sx / alive : -1) + "," + (alive > 0 ? sy / alive : -1) + ") o goc cu " + old + sb);
            sleep(Integer.getInteger("tribes.gapMs", 12000));
        }
    }

    /** Bắt khoảnh khắc một người địch được giao đích xa (> 30 ô): in ngăn xếp luồng game để biết hàm nào chọn đích. */
    static void enemyGoal() throws Exception {
        newCustom(5);
        final short[] e = GameState.getWords("e");
        final int np = vn.bolac.host.EntityLayout.NP;
        final int[] seen = new int[2 * np + 1];
        final boolean[] run = {true};
        final int[] hits = {0};
        final StringBuilder out = new StringBuilder();
        Thread t = new Thread(() -> {
            while (run[0] && hits[0] < 6) {
                for (int id = np + 1; id <= 2 * np; id++) {
                    int tx = e[m(3131) + id], ty = e[m(3232) + id];
                    if (tx == seen[id]) continue;
                    seen[id] = tx;
                    if (tx > 0 && tx < 64 && ty < 64 && e[m(1919) + id] > 0 && hits[0] < 6) {
                        hits[0]++;
                        StringBuilder sb = new StringBuilder("  dat  goal id " + id + " pos (" + e[id] + "," + e[m(101) + id] + ") tg (" + tx + "," + ty + ") job " + e[m(2828) + id]);
                        for (java.util.Map.Entry<Thread, StackTraceElement[]> en : Thread.getAllStackTraces().entrySet()) {
                            boolean has = false;
                            for (StackTraceElement el : en.getValue()) if (el.getClassName().equals("b") || el.getClassName().equals("f")) has = true;
                            if (!has) continue;
                            sb.append("\n     ").append(en.getKey().getName()).append(": ");
                            for (StackTraceElement x : en.getValue()) sb.append(x.getClassName()).append('.').append(x.getMethodName()).append(':').append(x.getLineNumber()).append(' ');
                        }
                        out.append(sb).append('\n');
                    }
                }
            }
        });
        t.setPriority(Thread.MAX_PRIORITY);
        t.start();
        long b = System.currentTimeMillis();
        while (System.currentTimeMillis() - b < 60000 && hits[0] < 6) sleep(200);
        run[0] = false;
        t.join();
        System.out.print(out);
        System.out.println("  dat  goal hits " + hits[0]);
    }

    /** Tìm trong mảng thực thể mọi cặp (x, y) = (41, 25) cách nhau 101 phần tử: nơi game cất đích tập kết của quân địch. */
    static void findPoint() {
        newCustom(5);
        sleep(Integer.getInteger("tribes.waitMs", 1500));
        short[] e = GameState.getWords("e");
        int x = Integer.getInteger("tribes.px", 41), y = Integer.getInteger("tribes.py", 25);
        StringBuilder sb = new StringBuilder();
        int n = 0;
        for (int k = 0; k + 141 < e.length && n < 40; k++) if (e[k] == x && e[k + vn.bolac.host.EntityLayout.P_STRIDE] == y) { sb.append(" ").append(k).append("(col ").append(k / vn.bolac.host.EntityLayout.P_STRIDE).append(" id ").append(k % vn.bolac.host.EntityLayout.P_STRIDE).append(")"); n++; }
        System.out.println("  dat  cap (" + x + "," + y + ") tai:" + sb + " ; len " + e.length);
        for (int k = 0; k < e.length && n < 80; k++) if (e[k] == x && k % 101 < 100) {}
    }

    /** Liệt kê các bảng byte nhiều chiều của game (đích công việc theo bản đồ) để biết tọa độ địch nằm ở đâu. */
    static void aiTables() throws Exception {
        newCustom(5);
        sleep(1500);
        Object g = vn.bolac.host.Runtime2d.current();
        for (java.lang.reflect.Field f : g.getClass().getDeclaredFields()) {
            f.setAccessible(true);
            Object v = f.get(g);
            if (v instanceof short[][][]) {
                short[][][] t = (short[][][]) v;
                System.out.println("  dat  tbl3 " + f.getName() + " n=" + t.length);
                for (int u = 0; u < Math.min(t.length, 2); u++) if (t[u] != null) for (int r = 0; r < t[u].length && r < 14; r++) if (t[u][r] != null) System.out.println("  dat    [" + u + "][" + r + "] " + java.util.Arrays.toString(java.util.Arrays.copyOf(t[u][r], Math.min(20, t[u][r].length))));
            } else if (v instanceof short[][]) {
                short[][] t = (short[][]) v;
                if (t.length <= 8) { System.out.println("  dat  tbl2 " + f.getName() + " n=" + t.length); for (int r = 0; r < t.length; r++) if (t[r] != null) System.out.println("  dat    row " + r + " " + java.util.Arrays.toString(java.util.Arrays.copyOf(t[r], Math.min(30, t[r].length)))); }
            }
        }
    }

    static void scalarScan() throws Exception {
        newCustom(5);
        sleep(Integer.getInteger("tribes.waitMs", 1500));
        Object f = vn.bolac.host.Runtime2d.current();
        Object b = null;
        for (java.lang.reflect.Field fl : f.getClass().getDeclaredFields()) { fl.setAccessible(true); if (fl.getType().getName().equals("b")) b = fl.get(f); }
        for (Object o : new Object[]{f, b}) {
            for (java.lang.reflect.Field fl : o.getClass().getDeclaredFields()) {
                fl.setAccessible(true);
                if (java.lang.reflect.Modifier.isStatic(fl.getModifiers())) continue;
                Class<?> t = fl.getType();
                if (t.isPrimitive() && t != boolean.class) { long v = ((Number) (t == char.class ? (Object) (int) fl.getChar(o) : fl.get(o))).longValue(); if (v >= 0 && v < 128 && v != 0) System.out.println("  dat  " + o.getClass().getName() + "." + fl.getName() + "=" + v); }
                else if (t == short[].class || t == int[].class || t == byte[].class) {
                    Object a = fl.get(o);
                    int n = java.lang.reflect.Array.getLength(a);
                    if (n > 300) continue;
                    StringBuilder sb = new StringBuilder();
                    for (int i = 0; i < n; i++) sb.append(java.lang.reflect.Array.getInt(a, i)).append(' ');
                    System.out.println("  dat  " + o.getClass().getName() + "." + fl.getName() + "[" + n + "]= " + sb);
                }
            }
        }
    }

    static void resDensity() {
        newCustom(5);
        sleep(1500);
        short[][] c = GameState.getWordTable("c");
        int[][] cnt = new int[4][4];
        for (int y = 0; y < 128; y++) for (int x = 0; x < 128; x++) if (c[y][x] <= -69 && c[y][x] >= -200 || c[y][x] > 140) cnt[y / 32][x / 32]++;
        for (int r = 0; r < 4; r++) System.out.println("  dat  res row " + r + " " + java.util.Arrays.toString(cnt[r]));
        java.util.TreeMap<Integer, Integer> hist = new java.util.TreeMap<>();
        for (int y = 0; y < 128; y++) for (int x = 0; x < 128; x++) if (c[y][x] < -140 || c[y][x] > 140) hist.merge((int) c[y][x], 1, Integer::sum);
        System.out.println("  dat  codes " + hist);
    }

    static void slots() {
        newCustom(5);
        sleep(1500);
        short[] e = GameState.getWords("e");
        short[][] c = GameState.getWordTable("c");
        StringBuilder sb = new StringBuilder();
        for (int k = 0; k < 50; k++) { int x = e[m(9733) + k], y = e[m(9783) + k]; sb.append(k).append("(").append(x).append(",").append(y).append(" c=").append(y >= 0 && y < 128 && x >= 0 && x < 128 ? c[y][x] : 9999).append(") "); }
        System.out.println("  dat  slots " + sb);
    }

    static void lastTg() {
        newCustom(5);
        for (int w = 0; w < 4; w++) {
            sleep(w == 0 ? 300 : 1500);
            short[] e = GameState.getWords("e");
            StringBuilder sb = new StringBuilder();
            for (int id = 71; id <= 80; id++) sb.append(id).append(" pos(").append(e[id]).append(",").append(e[m(101) + id]).append(") tg(").append(e[m(3131) + id]).append(",").append(e[m(3232) + id]).append(") last(").append(e[m(6262) + id]).append(",").append(e[m(6363) + id]).append(") job ").append(e[m(2828) + id]).append(" m64 ").append(e[m(6464) + id]).append(" | ");
            try { Object f = vn.bolac.host.Runtime2d.current(); java.lang.reflect.Field q = null; for (java.lang.reflect.Field fl : f.getClass().getDeclaredFields()) if (fl.getName().equals("q") && fl.getType().isArray()) q = fl; q.setAccessible(true); short[] qq = (short[]) q.get(f); sb.append(" Q=" + qq[0] + "," + qq[1] + " flags71=" + e[m(7979) + 71] + " flags1=" + e[m(7979) + 1]); } catch (Exception ex) { sb.append(ex); }
            System.out.println("  dat  t" + w + " " + sb);
        }
    }

    static void blds() {
        newCustom(5);
        sleep(1500);
        short[] e = GameState.getWords("e");
        StringBuilder sb = new StringBuilder();
        for (int id = 1; id <= 100; id++) { int hp = e[m(8505) + id]; if (hp > 0) sb.append(id).append("(").append(e[m(8383) + id]).append(",").append(e[m(8444) + id]).append(" t").append(e[m(8749) + id]).append(") "); }
        System.out.println("  dat  bld " + sb);
        sb = new StringBuilder();
        for (int id = 71; id <= 140; id++) sb.append(e[m(2828) + id]).append(":").append(e[m(3434) + id]).append(":").append(e[m(4444) + id]).append(" ");
        System.out.println("  dat  job:tbld:dwell " + sb);
    }

    static void findXY() {
        newCustom(5);
        sleep(300);
        short[] e = GameState.getWords("e");
        StringBuilder a = new StringBuilder(), b = new StringBuilder();
        for (int k = 0; k < e.length; k++) { int col = k / 141, id = k % 141; if (col == 31 || col == 32) continue; if (e[k] == 41 && id < 100) a.append(col).append(":").append(id).append(' '); if (e[k] == 25 && id < 100) b.append(col).append(":").append(id).append(' '); }
        System.out.println("  dat  x41 " + a);
        System.out.println("  dat  y25 " + b);
    }

    static void diffAt() throws Exception {
        newCustom(5);
        final short[] e = GameState.getWords("e");
        short[] prev = e.clone();
        long b = System.nanoTime();
        int shots = 0;
        while (System.nanoTime() - b < 20_000_000_000L && shots < 3) {
            short[] cur = e.clone();
            if (cur[m(3131) + 71] == 41 && cur[m(3232) + 71] == 25 && prev[m(3131) + 71] != 41) {
                shots++;
                StringBuilder sb = new StringBuilder("  dat  diff");
                for (int k = 0; k < cur.length; k++) if (cur[k] != prev[k]) sb.append(' ').append(k / 141).append(':').append(k % 141).append('=').append(prev[k]).append(">").append(cur[k]);
                System.out.println(sb.length() > 1500 ? sb.substring(0, 1500) : sb);
            }
            prev = cur;
        }
        System.out.println("  dat  diff shots " + shots);
    }

    static void findXY2() {
        newCustom(5);
        sleep(300);
        short[] e = GameState.getWords("e");
        int rb = vn.bolac.host.EntityLayout.RB;
        StringBuilder a = new StringBuilder();
        for (int k = rb; k < e.length; k++) if (e[k] == 41 || e[k] == 25) { int d = k - rb; a.append(d / 91).append(":").append(d % 91).append("=").append(e[k]).append(' '); }
        System.out.println("  dat  rb " + rb + " vals " + a);
    }

    static void smallWater() {
        newCustom(5);
        sleep(1500);
        short[][] t = (short[][]) field("b", short[][].class);
        int H = t.length, W = t[0].length; boolean[][] seen = new boolean[H][W];
        for (int y = 0; y < H; y++) for (int x = 0; x < W; x++) {
            int id = t[y][x] & 255;
            if (seen[y][x] || !(id >= 6 && id <= 8)) continue;
            java.util.ArrayDeque<int[]> q = new java.util.ArrayDeque<>(); q.add(new int[]{x, y}); seen[y][x] = true; int n = 0; StringBuilder sb = new StringBuilder();
            while (!q.isEmpty()) { int[] c = q.poll(); n++; if (n <= 8) sb.append("(").append(c[0]).append(",").append(c[1]).append(":").append(t[c[1]][c[0]] & 255).append(") ");
                for (int[] d : new int[][]{{1,0},{-1,0},{0,1},{0,-1}}) { int nx = c[0] + d[0], ny = c[1] + d[1]; if (nx < 0 || ny < 0 || nx >= W || ny >= H || seen[ny][nx]) continue; int i2 = t[ny][nx] & 255; if (i2 >= 6 && i2 <= 8) { seen[ny][nx] = true; q.add(new int[]{nx, ny}); } } }
            if (n <= 12) System.out.println("  dat  nuoc nho " + n + " o: " + sb);
        }
        StringBuilder h = new StringBuilder(); int[] cnt = new int[256]; for (short[] r : t) for (short v : r) cnt[v & 255]++;
        for (int i = 0; i < 256; i++) if (cnt[i] > 0 && i < 50) h.append(i).append("=").append(cnt[i]).append(" ");
        System.out.println("  dat  hist " + h);
    }

    static void objTypes() {
        newCustom(5);
        sleep(1500);
        short[] e = GameState.getWords("e");
        short[][] t = (short[][]) field("b", short[][].class);
        int ty = vn.bolac.host.EntityLayout.map(9833), ox = vn.bolac.host.EntityLayout.map(9733), oy = vn.bolac.host.EntityLayout.map(9783);
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < 50; i++) if (e[ty + i] != 0) sb.append(i).append(": t").append(e[ty + i]).append(" (").append(e[ox + i]).append(",").append(e[oy + i]).append(") tile ").append(e[oy + i] < t.length && e[ox + i] < t[0].length ? t[e[oy + i]][e[ox + i]] & 255 : -1).append("\n");
        System.out.println("  dat  objs thingsPlaced=" + vn.bolac.host.BigMap.thingsPlaced + "\n" + sb);
    }

    static short[][] tiles128() throws Exception {
        Object g = vn.bolac.host.Runtime2d.current();
        for (java.lang.reflect.Field fl : g.getClass().getDeclaredFields()) {
            if (fl.getType() != short[][].class) continue;
            fl.setAccessible(true);
            short[][] a = (short[][]) fl.get(g);
            if (a != null && a.length >= 128 && a[0].length >= 128) { System.out.println("  dat  tiles field " + fl.getName() + " " + a.length + "x" + a[0].length); if (fl.getName().startsWith("b")) return a; }
        }
        return null;
    }

    /** Ô nền chạm sa mạc / nước nhỏ: in vùng quanh các ô nước nhỏ lẻ trong bản đồ 128. */
    static void waterIslands() throws Exception {
        newCustom(5);
        sleep(1500);
        short[][] t = tiles128();
        int[] pal = vn.bolac.host.MinimapPaletteAccess.colors();
        int H = 128, W = 128;
        boolean[][] seen = new boolean[H][W];
        int found = 0;
        for (int y = 0; y < H; y++) for (int x = 0; x < W; x++) {
            int id = t[y][x] & 255;
            int c = pal[id];
            boolean water = (c & 255) > 0x90 && ((c >> 16) & 255) < 0x40;
            if (seen[y][x] || !water) continue;
            java.util.ArrayDeque<int[]> q = new java.util.ArrayDeque<>(); q.add(new int[]{x, y}); seen[y][x] = true; int n = 0, minx = x, maxx = x, miny = y, maxy = y;
            while (!q.isEmpty()) { int[] cc = q.poll(); n++; minx = Math.min(minx, cc[0]); maxx = Math.max(maxx, cc[0]); miny = Math.min(miny, cc[1]); maxy = Math.max(maxy, cc[1]);
                for (int[] d : new int[][]{{1,0},{-1,0},{0,1},{0,-1}}) { int nx = cc[0] + d[0], ny = cc[1] + d[1]; if (nx < 0 || ny < 0 || nx >= W || ny >= H || seen[ny][nx]) continue; int c2 = pal[t[ny][nx] & 255]; if ((c2 & 255) > 0x90 && ((c2 >> 16) & 255) < 0x40) { seen[ny][nx] = true; q.add(new int[]{nx, ny}); } } }
            if (n <= 12 && found++ < 30) { StringBuilder sb = new StringBuilder(); for (int yy = miny; yy <= maxy; yy++) { for (int xx = minx; xx <= maxx; xx++) sb.append(t[yy][xx] & 255).append(' '); sb.append("/ "); }
                System.out.println("  dat  nuoc nho " + n + " o tai (" + minx + "," + miny + ")-(" + maxx + "," + maxy + ") ids " + sb); }
        }
        System.out.println("  dat  tong nuoc nho " + found);
    }

    static void around177() throws Exception {
        newCustom(5);
        sleep(1500);
        short[][] t = tiles128(); short[][] c = GameState.getWordTable("c");
        int[] pal = vn.bolac.host.MinimapPaletteAccess.colors();
        for (int[] p : new int[][]{{22, 117}, {44, 117}, {2, 89}}) {
            for (int y = p[1] - 2; y <= p[1] + 2; y++) { StringBuilder sb = new StringBuilder("  dat  r" + y + ": "); for (int x = p[0] - 3; x <= p[0] + 3; x++) sb.append(t[y][x] & 255).append('/').append(c[y][x]).append(' '); System.out.println(sb); }
            System.out.println("  dat  --- colors " + Integer.toHexString(pal[t[p[1]][p[0] - 1] & 255]) + " " + Integer.toHexString(pal[t[p[1] - 1][p[0]] & 255]));
        }
    }

    static void animals() {
        newCustom(Integer.getInteger("tribes.row", 5));
        sleep(1500);
        short[] e = GameState.getWords("e");
        int ra = vn.bolac.host.EntityLayout.RA;
        for (int n = 0; n < 22; n++) { StringBuilder sb = new StringBuilder("  dat  an " + n + ":"); for (int a = 0; a < 17; a++) sb.append(' ').append(e[ra + a * 22 + n]); System.out.println(sb); }
    }

    static void spawnTables() throws Exception {
        newCustom(Integer.getInteger("tribes.row", 5));
        sleep(1500);
        Object f = vn.bolac.host.Runtime2d.current();
        Object b = null;
        for (java.lang.reflect.Field fl : f.getClass().getDeclaredFields()) { fl.setAccessible(true); if (fl.getType().getName().equals("b")) b = fl.get(f); }
        short[] S = null; short[] T = null;
        for (java.lang.reflect.Field fl : b.getClass().getDeclaredFields()) { fl.setAccessible(true); if (fl.getType() == short[].class) { short[] v = (short[]) fl.get(b); System.out.println("  dat  b." + fl.getName() + " short[" + v.length + "]"); if (fl.getName().equals("a") && v.length > 200) S = v; if (fl.getName().equals("b_w")) T = v; } }
        int q = GameState.getByte("q", -1);
        System.out.println("  dat  q=" + q + " S=" + (S == null) + " T=" + (T == null));
        if (S != null && T != null) {
            int off = T[S[201] + q];
            int n = T[S[202] + q];
            System.out.println("  dat  off=" + off + " n=" + n + " S199=" + S[199] + " S200=" + S[200] + " S204 T=" + T[S[204] + q] + " S205 T=" + T[S[205] + q] + " S185=" + S[185]);
            StringBuilder sb = new StringBuilder();
            for (int u = 0; u < n + 3; u++) sb.append("g").append(u).append("(").append(T[S[199] + off + u]).append(",").append(T[S[200] + off + u]).append(") ");
            System.out.println("  dat  zones " + sb);
            StringBuilder pr = new StringBuilder();
            for (int w = 0; w < 3; w++) for (int uu = 0; uu < n; uu++) pr.append(T[S[185] + (off + uu) * 3 + w]).append(' ');
            System.out.println("  dat  prob " + pr);
        }
    }

    static void enemyBuild() {
        newCustom(5);
        sleep(2500);
        GameState.setSpeed(10);
        short[] e = GameState.getWords("e");
        int nb = vn.bolac.host.EntityLayout.NB;
        for (int round = 0; round < Integer.getInteger("tribes.rounds", 6); round++) {
            int alive = 0, old = 0; StringBuilder sb = new StringBuilder();
            for (int id = nb + 1; id <= 2 * nb; id++) { if (e[m(8505) + id] <= 0) continue; alive++; int x = e[m(8383) + id], y = e[m(8444) + id]; if (x < 64 && y < 64) { old++; sb.append(" ").append(id).append("(").append(x).append(",").append(y).append(")"); } }
            System.out.println("  dat  nha dich vong " + round + " song " + alive + " o goc cu " + old + sb);
            sleep(Integer.getInteger("tribes.gapMs", 12000));
        }
    }

    static void selShot() {
        newCustom(5);
        sleep(1500);
        tapWait(209, 113, 1200);
        System.out.println("  dat  w=" + w() + " ba=" + GameState.getInt("ba", -1));
        snap("selpanel");
    }

    static void hackSpawn() throws Exception {
        newCustom(5);
        sleep(2000);
        short[] e = GameState.getWords("e");
        java.lang.reflect.Method m = Class.forName("vn.bolac.host.ModMenu").getDeclaredMethod("spawn", javax.microedition.lcdui.Canvas.class, short[].class, int.class);
        m.setAccessible(true);
        for (int team = 0; team < 2; team++) {
            int[] before = new int[1];
            java.util.HashSet<Integer> had = new java.util.HashSet<>();
            int np = vn.bolac.host.EntityLayout.NP;
            for (int id = 1 + team * np; id <= (team + 1) * np; id++) if (e[m(1919) + id] != 0) had.add(id);
            m.invoke(null, (javax.microedition.lcdui.Canvas) vn.bolac.host.Runtime2d.current(), e, team);
            StringBuilder sb = new StringBuilder();
            for (int id = 1 + team * np; id <= (team + 1) * np; id++) if (e[m(1919) + id] != 0 && !had.contains(id)) sb.append(id).append("(").append(e[id]).append(",").append(e[m(101) + id]).append(") ");
            System.out.println("  dat  spawn team " + team + " moi: " + sb);
        }
    }

    static void enemyShot() throws Exception {
        newCustom(5);
        sleep(2000);
        try { java.lang.reflect.Method tf = Class.forName("vn.bolac.host.Fog").getDeclaredMethod("toggleFull"); tf.setAccessible(true); tf.invoke(null); } catch (Exception ex) { ex.printStackTrace(); }
        short[] e = GameState.getWords("e");
        int np = vn.bolac.host.EntityLayout.NP;
        int id = 0;
        for (int i = np + 1; i <= 2 * np; i++) if (e[m(1919) + i] != 0) { id = i; break; }
        int x = e[id], y = e[m(101) + id];
        System.out.println("  dat  enemy " + id + " (" + x + "," + y + ")");
        if (System.getProperty("tribes.tele") != null) {
            for (int k = 0; k < 4; k++) { int j = id + k; e[j] = (short) (13 + k); e[m(101) + j] = (short) 39; }
            try { java.lang.reflect.Method tf2 = Class.forName("vn.bolac.host.Fog").getDeclaredMethod("toggleFull"); tf2.setAccessible(true); tf2.invoke(null); } catch (Exception ex) { }
            x = 14; y = 39;
        }
        java.lang.reflect.Method jt = Class.forName("vn.bolac.host.Camera").getDeclaredMethod("jumpTo", float.class, float.class); jt.setAccessible(true);
        int RS = vn.bolac.host.Screen16x9.RENDER;
        jt.invoke(null, (x + 0.5f) * 22f * RS, (y + 0.5f) * 16f * RS);
        sleep(3000);
        snap("enemy0");
    }

    static void animalShot() {
        newCustom(5);
        sleep(1500);
        try { java.lang.reflect.Method tf = Class.forName("vn.bolac.host.Fog").getDeclaredMethod("toggleFull"); tf.setAccessible(true); tf.invoke(null); } catch (Exception ex) { ex.printStackTrace(); }
        short[] e = GameState.getWords("e");
        int ra = vn.bolac.host.EntityLayout.RA;
        int shot = 0;
        try {
            java.lang.reflect.Method sb = Class.forName("vn.bolac.host.BigMap").getDeclaredMethod("spawnBeast", javax.microedition.lcdui.Canvas.class, int.class, int.class, int.class, int.class);
            sb.setAccessible(true);
            for (int k = 1; k <= 3; k++) sb.invoke(null, (javax.microedition.lcdui.Canvas) vn.bolac.host.Runtime2d.current(), k, 10 + 3 * k, 33, 0);
        } catch (Exception ex) { ex.printStackTrace(); }
        sleep(500);
        for (int n = 0; n < 22 && shot < 3; n++) {
            if (e[ra + 7 * 22 + n] == 0 || e[ra + n] > 25) continue;
            int x = e[ra + n], y = e[ra + 22 + n];
            try { java.lang.reflect.Method jt = Class.forName("vn.bolac.host.Camera").getDeclaredMethod("jumpTo", float.class, float.class); jt.setAccessible(true); int RS = vn.bolac.host.Screen16x9.RENDER; jt.invoke(null, (x + 0.5f) * 22f * RS, (y + 0.5f) * 16f * RS); } catch (Exception ex) { ex.printStackTrace(); }
            sleep(2500);
            System.out.println("  dat  animal " + n + " (" + x + "," + y + ") kind7=" + e[ra + 7 * 22 + n] + " col8=" + e[ra + 8 * 22 + n] + " col9=" + e[ra + 9 * 22 + n]);
            snap("animal" + n);
            shot++;
        }
    }

    /** In dữ liệu địa hình quanh hàng 47 của map mới. */
    static void terrainRows() {
        newCustom(5);
        sleep(1500);
        short[][] bw = (short[][]) field("b_w", short[][].class);
        short[][] cw = (short[][]) field("c", short[][].class);
        System.out.println("  dat  b_w " + bw.length + " hang, hang 0 dai " + bw[0].length + "; c " + cw.length + " hang, dai " + cw[0].length + "; d=" + GameState.getShort("d", 0) + " c=" + GameState.getShort("c", 0));
        for (int r = 40; r < 56; r++) {
            StringBuilder sb = new StringBuilder("  dat  hang " + r + ": ");
            for (int c = 8; c < 22; c++) sb.append(bw[r][c] & 255).append('/').append(cw[r][c]).append(' ');
            System.out.println(sb);
        }
    }

    /** Dò trạng thái thanh HUD khi game hiện thông báo (dân chết, phát hiện địch). */
    static void msgProbe() {
        newCustom(5);
        sleep(1500);
        String last = "";
        int shots = 0;
        long t0 = System.currentTimeMillis();
        GameState.setSpeed(8);
        while (System.currentTimeMillis() - t0 < Integer.getInteger("tribes.probeMs", 90000)) {
            String st = "v=" + GameState.getByte("v", -1) + " w=" + GameState.getByte("w", -1) + " Q=" + GameState.getByte("Q", -1)
                    + " ba=" + GameState.getInt("ba", -1) + " aZ=" + GameState.getInt("aZ", -1);
            if (!st.equals(last)) {
                System.out.println("  " + (System.currentTimeMillis() - t0) / 1000 + "s " + st);
                last = st;
                if (!st.contains("ba=22 aZ=22") && shots < 6) { sleep(120); snap("msg" + shots++); }
            }
            sleep(25);
        }
        GameState.setSpeed(1);
    }

    /** Thu nhỏ chia luồng phải cho đúng từng điểm ảnh như chạy một luồng. */
    static void blitThreads() {
        newCustom(5);
        sleep(2500);
        for (int round = 0; round < 5; round++) {
            for (int i = 0; i < 8; i++) { Touch.zoom(0.97f, 213, 120); sleep(60); Touch.pan(4f, 2f); sleep(40); }
            sleep(500);
        }
        check("anh thu nho chia luong giong het mot luong (" + vn.bolac.host.Wide.statBlitMismatch + " khung khac, " + vn.bolac.host.Wide.statBlits + " khung)",
                vn.bolac.host.Wide.statBlitMismatch == 0 && vn.bolac.host.Wide.statBlits > 20);
    }

    /** Ảnh chụp ở nhiều mức thu phóng trên map mới (xem lỗi hình khi thu nhỏ). */
    static void zoomShots() {
        newCustom(5);
        sleep(2500);
        for (int round = 0; round < 6; round++) {
            for (int i = 0; i < 12; i++) { Touch.zoom(0.97f, 213, 120); sleep(40); }
            sleep(700);
            snap("zoom" + round + "_" + String.format("%.2f", vn.bolac.host.Camera.zoom()));
        }
    }

    /** Chọn một công trình rồi thu phóng: tìm lỗi hình (thanh tài nguyên bị lẫn). */
    static void zoomSelect() {
        newCustom(5);
        sleep(2500);
        short[] e = GameState.getWords("e");
        for (int round = 0; round < 4; round++) {
            for (int i = 0; i < (round == 0 ? 0 : 10); i++) { Touch.zoom(0.97f, 213, 120); sleep(40); }
            sleep(600);
            for (int id = 1; id <= 3; id++) {
                if (e[m(8505) + id] <= 0) continue;
                tapTile(e[m(8383) + id], e[m(8444) + id]);
                sleep(700);
                snap("sel" + round + "_b" + id + "_z" + String.format("%.2f", vn.bolac.host.Camera.zoom()));
            }
        }
    }

    /** Thu phóng, kéo, chọn công trình liên tục và so biểu tượng thanh tài nguyên với khung chuẩn: bắt lỗi hình lẫn. */
    static void hudGlitch() throws Exception {
        newCustom(5);
        sleep(2500);
        int[] size = new int[2];
        int[] ref = screen.frame(size);
        int w = size[0], h = size[1];
        int sc = Math.max(1, w / 426);
        int[][] boxes = {{2, 12}, {142, 13}, {195, 15}, {248, 15}, {301, 13}};
        long[] refSum = new long[boxes.length];
        for (int i = 0; i < boxes.length; i++) refSum[i] = region(ref, w, boxes[i][0] * sc, 2 * sc, boxes[i][1] * sc, 13 * sc);
        short[] e = GameState.getWords("e");
        int bad = 0, frames = 0, saved = 0;
        long t0 = System.currentTimeMillis();
        int step = 0;
        while (System.currentTimeMillis() - t0 < Integer.getInteger("tribes.glitchMs", 40000)) {
            step++;
            float z = (step / 40) % 2 == 0 ? 0.98f : 1.02f;
            Touch.zoom(z, 213, 120);
            if (step % 7 == 0) Touch.pan(((step / 30) % 2 == 0) ? 5f : -5f, 3f);
            if (step % 150 == 0) {
                int id = 1 + (step / 150) % 3;
                if (e[m(8505) + id] > 0) tapTile(e[m(8383) + id], e[m(8444) + id]);
            }
            sleep(6);
            int[] fr = screen.frame(size);
            if (fr == null || size[0] != w) continue;
            frames++;
            int diff = 0;
            for (int i = 1; i < boxes.length; i++) {
                long s2 = region(fr, w, boxes[i][0] * sc, 2 * sc, boxes[i][1] * sc, 13 * sc);
                if (Math.abs(s2 - refSum[i]) > 3000) diff++;
            }
            if (diff >= 2) {
                bad++;
                if (saved < 4) { snap("glitch" + saved++ + "_z" + String.format("%.2f", vn.bolac.host.Camera.zoom())); }
            }
        }
        System.out.println("  dat  khung " + frames + ", khung loi bieu tuong " + bad);
        check("khong co khung loi bieu tuong thanh tai nguyen (" + bad + ")", bad == 0);
    }

    static long region(int[] px, int stride, int x, int y, int w, int h) {
        long sum = 0;
        for (int yy = y; yy < y + h; yy++) for (int xx = x; xx < x + w; xx++) sum += (px[yy * stride + xx] & 255) + (px[yy * stride + xx] >> 8 & 255) * 3 + (px[yy * stride + xx] >> 16 & 255) * 7;
        return sum;
    }

    /** Chạm vào ô bản đồ (cột, hàng tuyệt đối). */
    static void tapTile(int col, int row) {
        int top = GameState.getInt("ba", 22) - GameState.getByte("ax", 0);
        int x = (col - GameState.getByte("I", 0)) * 22 + 11 - vn.bolac.host.Camera.offsetX();
        int y = top + (row - GameState.getByte("K", 0)) * 16 + 8 - vn.bolac.host.Camera.offsetY();
        tapWait(x, y, 700);
    }

    /** Gây ra một lời thoại trong trận: sai một đứa trẻ đi làm. */
    static boolean childTalk() {
        short[] e = GameState.getWords("e");
        int child = -1, building = -1;
        for (int id = 1; id <= 50; id++) {
            if (e[m(1919) + id] > 0 && child < 0) child = id;
        }
        if (child > 0) e[m(1414) + child] = 6;              // biến thành trẻ con
        StringBuilder all = new StringBuilder();
        for (int q = 1; q <= 30; q++) {
            if (e[m(8383) + q] > 0 && e[m(8505) + q] > 0) {
                all.append(q).append(':').append(e[m(8749) + q]).append(' ');
                if (building < 0) building = q;
            }
        }
        System.out.println("  dat  cong trinh " + all);
        System.out.println("  dat  tre " + child + " bep " + building);
        if (child < 0 || building < 0) return false;
        tapTile(e[child], e[m(101) + child]);
        tapTile(e[m(8383) + building] + 1, e[m(8444) + building] + 1);
        return true;
    }

    /** Gỡ lỗi: ghi các bộ đệm hình của game ra file. */
    static void dumpBuffers(String tag) {
        try {
            for (java.lang.reflect.Field f : Runtime2d.current().getClass().getDeclaredFields()) {
                if (f.getName().equals("a")
                        && f.getType() == javax.microedition.lcdui.Image[].class) {
                    f.setAccessible(true);
                    javax.microedition.lcdui.Image[] all =
                            (javax.microedition.lcdui.Image[]) f.get(null);
                    for (int i = 0; i < all.length; i++) {
                        javax.microedition.lcdui.Image im = all[i];
                        if (im == null) continue;
                        int w = im.getWidth() * im.hostScale(), h = im.getHeight() * im.hostScale();
                        java.awt.image.BufferedImage out = new java.awt.image.BufferedImage(w, h,
                                java.awt.image.BufferedImage.TYPE_INT_RGB);
                        out.setRGB(0, 0, w, h, im.hostPixels(), 0, w);
                        javax.imageio.ImageIO.write(out, "png", new File(
                                System.getProperty("tribes.shots"), "buf-" + tag + i + ".png"));
                    }
                }
            }
        } catch (Exception ex) {
            throw new IllegalStateException(ex);
        }
    }

    static short[] snapshot(int id) {
        short[] e = GameState.getWords("e");
        short[] out = new short[99];
        for (int k = 0; k < 99; k++) out[k] = e[k * 101 + id];
        return out;
    }

    static String diff(byte[] a, byte[] b) {
        StringBuilder o = new StringBuilder();
        for (int k = 0; k < a.length; k++) {
            if (a[k] != b[k]) o.append(k * 101).append(':').append(a[k]).append("->").append(b[k]).append(' ');
        }
        return o.toString();
    }

    static int makeForge() { return makeBuilding(0); }

    static int makeBuilding(int type) {
        short[] e = GameState.getWords("e");
        int hut = -1;
        for (int q = 1; q <= 30 && hut < 0; q++) {
            if (e[m(8383) + q] > 0 && e[m(8505) + q] > 0) hut = q;
        }
        e[m(8749) + hut] = (byte) type;
        e[m(9115) + hut] = 1;
        return hut;
    }


    /** Tìm một ô có tài nguyên (cây, đá...) gần (x, y) mà giao việc được: trả về {x, y}. */
    static int[] findWork(int id) {
        short[][] map = GameState.getWordTable("c");
        short[] e = GameState.getWords("e");
        int x0 = e[id], y0 = e[m(101) + id];
        for (int r = 1; r < 12; r++) {
            for (int y = y0 - r; y <= y0 + r; y++) {
                for (int x = x0 - r; x <= x0 + r; x++) {
                    if (y < 0 || x < 0 || y >= map.length || x >= map[y].length) continue;
                    int cell = map[y][x];
                    if (cell < -61 && cell > -120) return new int[] {x, y, cell};   // vật thể (cây, đá...)
                }
            }
        }
        return null;
    }

    static void arms() {
        newCampaign();
        sleep(800);
        short[][] a = GameState.getShortTable("a");
        a[0][9] = 0;
        a[0][10] = 2;                                    // 2 rìu tomahawk
        a[0][8] = 0;
        a[0][7] = 0;
        a[0][5] = 0;
        int store = makeBuilding(6);
        short[] e = GameState.getWords("e");
        StringBuilder who = new StringBuilder();
        for (int id = 1; id <= 50; id++) {
            if (e[m(1919) + id] > 0) {
                who.append(id).append(":tuoi").append(e[m(1414) + id]).append(",vk").append(e[m(6565) + id])
                        .append(",hd").append(e[m(2828) + id]).append(' ');
            }
        }
        System.out.println("  dat  dan " + who);
        // người 4 đã có rìu đá: không được gọi đi; 1, 2 có gậy: cũng không
        e[m(6565) + 4] = 3;
        e[m(6565) + 1] = 0;
        e[m(6565) + 2] = 0;
        // người 3: giao một việc trước (khai thác ô gần nhất)
        int[] work = findWork(3);
        System.out.println("  dat  viec cho nguoi 3: " + Arrays.toString(work));
        tapTile(e[3], e[m(101) + 3]);
        GameState.setByte("y", work[0] - GameState.getByte("I", 0));
        GameState.setByte("A", work[1] - GameState.getByte("K", 0));
        pressKey(-5, 900);
        pressKey(-7, 600);
        GameState.setSpeed(5);
        sleep(3000);
        GameState.setSpeed(1);
        int job = e[m(2828) + 3], jobTarget = e[m(4747) + 3];
        System.out.println("  dat  nguoi 3 truoc: hanh dong " + job + " dich " + e[m(3131) + 3] + ","
                + e[m(3232) + 3] + " o " + jobTarget + " w=" + w());
        check("nguoi 3 dang lam viec", job != 69 && jobTarget != 0);

        long start = System.nanoTime();
        tap(411, 139);
        sleep(300);
        System.out.println("  dat  bam nut sau " + (System.nanoTime() - start) / 1000000 + " ms: "
                + vn.bolac.host.Hud.lastToast() + " | " + vn.bolac.host.Arms.lastChoices + " | "
                + vn.bolac.host.Arms.lastSkipped);
        int going = 0;
        StringBuilder list = new StringBuilder();
        for (int id = 1; id <= 50; id++) {
            if (e[m(1919) + id] > 0 && e[m(2828) + id] == 49) {
                going++;
                list.append(id).append(' ');
            }
        }
        check("chi 2 nguoi di lay (kho co 2 riu): " + list, going == 2);
        check("nguoi da co riu da / gay khong bi goi",
                e[m(2828) + 4] != 49 && e[m(2828) + 1] != 49 && e[m(2828) + 2] != 49);
        check("nguoi 3 (dang lam viec) duoc goi di", e[m(2828) + 3] == 49);
        check("nguoi lon tay khong duoc goi truoc", going > 0);
        snap("arms-go");
        GameState.setSpeed(5);
        boolean ok = waitFor(() -> GameState.getWords("e")[m(6565) + 3] == 5
                && GameState.getWords("e")[m(2828) + 3] != 49, 60000);
        sleep(2500);
        GameState.setSpeed(1);
        System.out.println("  dat  nguoi 3 sau: vk " + e[m(6565) + 3] + " hanh dong " + e[m(2828) + 3]
                + " dich " + e[m(3131) + 3] + "," + e[m(3232) + 3] + " o " + e[m(4747) + 3]
                + "; kho riu " + a[0][10]);
        check("nguoi 3 lay duoc riu tomahawk", ok && e[m(6565) + 3] == 5);
        check("kho con 0 riu (moi nguoi lay 1)", a[0][10] == 0);
        check("nguoi 3 quay lai dung viec cu (dich " + work[0] + "," + work[1] + ")",
                e[m(3131) + 3] == work[0] && e[m(3232) + 3] == work[1] && e[m(2828) + 3] != 69);
        snap("arms-back");
        tap(411, 139);
        sleep(300);
        check("bam lai khi kho het: khong goi them (" + vn.bolac.host.Hud.lastToast() + ")",
                countAction(49) == 0);
    }

    /** Đặt một người đứng thẳng ở ô (x, y) (chỉ để dựng tình huống thử). */
    static void teleport(int id, int x, int y) {
        short[] e = GameState.getWords("e");
        short[][] c = GameState.getWordTable("c");
        if (c[e[m(101) + id]][e[id]] == id) c[e[m(101) + id]][e[id]] = 0;
        e[id] = (byte) x;
        e[m(101) + id] = (byte) y;
        e[m(202) + id] = 0;
        e[m(303) + id] = 0;
        e[m(3131) + id] = (byte) x;
        e[m(3232) + id] = (byte) y;
        e[m(4747) + id] = 0;
        c[y][x] = (byte) id;
    }

    /** Đặt móng một Kho ở chỗ đặt được gần cột "col" của màn hình, rồi cho xây xong ngay. */
    static int placeStore(int col) {
        tapWait(15, 104, 700);
        short[] r = GameState.getWords("r");
        for (int i = 0; i < GameState.getByte("ar", 0); i++) if (r[i] == 6) GameState.setByte("as", i);
        sleep(300);
        tapWait(button("ok")[0], button("ok")[1], 700);
        boolean ok = false;
        for (int dc = 0; dc < 8 && !ok; dc++) {
            for (int row = 3; row < 11 && !ok; row++) {
                for (int sign : new int[] {1, -1}) {
                    GameState.setByte("y", Math.max(2, Math.min(18, col + sign * dc)));
                    GameState.setByte("A", row);
                    sleep(130);
                    if (GameState.getBoolean("r", false)) {
                        ok = true;
                        break;
                    }
                }
            }
        }
        int before = buildings();
        int[] place = button("place_ok");
        System.out.println("  dat  dat kho: tim duoc " + ok + " w=" + w());
        tapWait(place[0], place[1], 800);
        short[] e = GameState.getWords("e");
        int made = -1;
        for (int q = 1; q <= 30; q++) {
            if (e[m(8566) + q] > 0) System.out.println("  dat    ct " + q + " loai " + e[m(8749) + q] + " cap " + e[m(9115) + q]
                    + " mau " + e[m(8505) + q] + "/" + e[m(8566) + q] + " tt " + e[m(8627) + q]);
            if (e[m(8566) + q] > 0 && e[m(8749) + q] == 16) made = q;     // móng Kho: loại 6 + 10
        }
        if (made > 0) {
            e[m(8749) + made] = 6;
            e[m(9115) + made] = 1;
            e[m(8505) + made] = e[m(8566) + made];
            e[m(8627) + made] = 0;
        }
        System.out.println("  dat  kho moi " + made + " o " + (made > 0 ? e[m(8383) + made] + "," + e[m(8444) + made] : "-")
                + " (" + before + " -> " + buildings() + " cong trinh)");
        return made;
    }

    /** Ô cây / đá gần người "id" (khai thác không cần vũ khí). */
    static int[] findTree(int id) {
        short[][] map = GameState.getWordTable("c");
        short[] e = GameState.getWords("e");
        for (int r = 1; r < 12; r++) {
            for (int y = e[m(101) + id] - r; y <= e[m(101) + id] + r; y++) {
                for (int x = e[id] - r; x <= e[id] + r; x++) {
                    if (y > 0 && x > 0 && y < map.length && x < map[y].length && map[y][x] == -124) {
                        return new int[] {x, y, -124};
                    }
                }
            }
        }
        return null;
    }

    /**
     * Chọn kho gần nhất theo đường đi thật (không cần game): bản đồ dựng tay có hai kho, kho gần
     * theo đường chim bay bị tường chắn, kho rỗng-không-tới-được, kho mới xây (số lớn) ở xa.
     */
    static void armsStores() {
        short[] e = new short[9983];
        short[][] map = new short[30][40];
        // kho 1 (cũ) ở bên trái (2..4, 10..12), kho 2 (mới) bên phải (30..32, 10..12)
        java.util.ArrayList<Integer> stores = new java.util.ArrayList<>(Arrays.asList(1, 2));
        for (int y = 10; y <= 12; y++) for (int x = 2; x <= 4; x++) map[y][x] = -1;
        for (int y = 10; y <= 12; y++) for (int x = 30; x <= 32; x++) map[y][x] = -2;
        // người 1 đứng gần kho trái, người 2 gần kho phải
        e[1] = 6; e[m(101) + 1] = 11;
        e[2] = 27; e[m(101) + 2] = 11;
        check("nguoi gan kho trai -> kho 1", vn.bolac.host.Arms.nearestReachable(e, map, stores, 1) == 1);
        check("nguoi gan kho phai -> kho 2 (khong mac dinh kho moi/cu)",
                vn.bolac.host.Arms.nearestReachable(e, map, stores, 2) == 2);
        // người 3 ở giữa, nhưng lệch về kho trái 2 ô; tường chắn bao quanh kho trái chỉ chừa lối xa
        e[3] = 15; e[m(101) + 3] = 11;
        check("o giua lech trai -> kho 1", vn.bolac.host.Arms.nearestReachable(e, map, stores, 3) == 1);
        for (int y = 5; y <= 25; y++) map[y][9] = -126;      // tường dọc x = 9 từ y 5 tới 25
        check("tuong chan duong toi kho trai: di vong xa hon -> kho 2",
                vn.bolac.host.Arms.nearestReachable(e, map, stores, 3) == 2);
        for (int y = 0; y < 30; y++) map[y][9] = -126;       // chắn hẳn
        check("kho trai khong toi duoc: van chon kho 2", vn.bolac.host.Arms.nearestReachable(e, map, stores, 3) == 2);
        for (int y = 0; y < 30; y++) map[y][25] = -126;      // chắn cả kho phải
        check("khong toi duoc kho nao: khong chon (0)", vn.bolac.host.Arms.nearestReachable(e, map, stores, 3) == 0);
    }

    /** Chọn đúng một người rồi mở menu hack bằng cách giữ góc trên trái, tăng máu và sức mạnh. */
    static void dbgSel() {
        newCampaign();
        sleep(800);
        short[] e = GameState.getWords("e");
        short[][] c = GameState.getWordTable("c");
        for (int id = 1; id <= 9; id++) {
            int x = e[id], y = e[m(101) + id];
            System.out.println("  dat  id " + id + " x,y=" + x + "," + y + " c[y][x]=" + c[y][x] + " c[x][y]=" + c[x][y]);
        }
        System.out.println("  dat  c dims " + c.length + "x" + c[0].length);
        for (int q = 1; q <= 6; q++) {
            System.out.println("  dat  cong trinh " + q + " @" + e[m(8383) + q] + "," + e[m(8505) + q] + " loai " + e[m(8749) + q]);
        }
        int id = 3;
        System.out.println("  dat  truoc: I,K=" + GameState.getByte("I", -9) + "," + GameState.getByte("K", -9)
                + " y,A=" + GameState.getByte("y", -9) + "," + GameState.getByte("A", -9) + " w=" + w());
        System.out.println("  dat  O,P=" + GameState.getByte("O", -9) + "," + GameState.getByte("P", -9) + " mapWH="
                + GameState.getShort("c", -9) + "," + GameState.getShort("d", -9) + " ba=" + GameState.getInt("ba", -9)
                + " ax=" + GameState.getByte("ax", -9) + " zoom=" + vn.bolac.host.Camera.zoom()
                + " origin=" + vn.bolac.host.Camera.originX() + "," + vn.bolac.host.Camera.originY());
        {
            int top = GameState.getInt("ba", 22) - GameState.getByte("ax", 0);
            int px = (e[id] - GameState.getByte("I", 0)) * 22 + 11 - vn.bolac.host.Camera.offsetX();
            int py = top + (e[m(101) + id] - GameState.getByte("K", 0)) * 16 + 8 - vn.bolac.host.Camera.offsetY();
            Touch.down(px, py);
            sleep(150);
            System.out.println("  dat  dang cham (" + px + "," + py + "): y,A=" + GameState.getByte("y", -9) + "," + GameState.getByte("A", -9) + " w=" + w());
            Touch.up(px, py);
            sleep(30);
            System.out.println("  dat  vua nha: y,A=" + GameState.getByte("y", -9) + "," + GameState.getByte("A", -9) + " w=" + w());
            sleep(300);
        }
        System.out.println("  dat  sau tap: I,K=" + GameState.getByte("I", -9) + "," + GameState.getByte("K", -9)
                + " y,A=" + GameState.getByte("y", -9) + "," + GameState.getByte("A", -9) + " w=" + w()
                + " k=" + GameState.getByte("k", -9) + " unit@" + e[id] + "," + e[m(101) + id]);
    }

    static void dumpBigTiles() throws Exception {
        newCustom(5);
        System.out.println("  dat  blend band " + vn.bolac.host.BigMap.blendBand);
        short[][] t = GameState.getWordTable("b"), c = GameState.getWordTable("c");
        StringBuilder sb = new StringBuilder();
        for (int y = 0; y < 128; y++) { for (int x = 0; x < 128; x++) sb.append(t[y][x] & 255).append(x < 127 ? "," : ""); sb.append('\n'); }
        Files.write(new File("/tmp/q/bigtiles.csv").toPath(), sb.toString().getBytes("utf-8"));
        sb = new StringBuilder();
        for (int y = 0; y < 128; y++) { for (int x = 0; x < 128; x++) sb.append(c[y][x]).append(x < 127 ? "," : ""); sb.append('\n'); }
        Files.write(new File("/tmp/q/bigcells.csv").toPath(), sb.toString().getBytes("utf-8"));
    }

    static void shotsBig() throws Exception {
        int RENDERS = vn.bolac.host.Screen16x9.RENDER;
        newCustom(5);
        sleep(1000);
        short[][] a0 = GameState.getShortTable("a");
        for (int i = 0; i < 30; i++) { Touch.zoom(0.9f, 213, 120); sleep(30); }
        sleep(1500);
        java.lang.reflect.Method tg = vn.bolac.host.Fog.class.getDeclaredMethod("toggleClear");
        tg.setAccessible(true);
        tg.invoke(null);
        java.lang.reflect.Method mv = vn.bolac.host.Camera.class.getDeclaredMethod("moveGame", int.class, int.class);
        mv.setAccessible(true);
        int[][] cs = {{64, 32}, {64, 64}, {64, 96}, {32, 64}, {96, 64}, {32, 32}, {96, 96}};
        for (int[] c : cs) {
            java.lang.reflect.Field fx = vn.bolac.host.Camera.class.getDeclaredField("wx"), fy = vn.bolac.host.Camera.class.getDeclaredField("wy");
            fx.setAccessible(true); fy.setAccessible(true);
            synchronized (vn.bolac.host.Camera.class) { fx.setInt(null, Math.max(0, (c[0] - 19) * 22 * RENDERS)); fy.setInt(null, Math.max(0, (c[1] - 15) * 16 * RENDERS)); }
            { java.lang.reflect.Method rd = vn.bolac.host.Camera.class.getDeclaredMethod("redraw"); rd.setAccessible(true); rd.invoke(null); }
            sleep(1500);
            snap("big-" + c[0] + "-" + c[1]);
        }
    }

    static void dumpState() {
        newCampaign();
        sleep(Integer.getInteger("dumpwait", 800));
        try { Dump.dump(Runtime2d.current()); } catch (Exception ex) { throw new RuntimeException(ex); }
    }

    static void hackOne() {
        newCampaign();
        sleep(800);
        short[] e = GameState.getWords("e");
        int id = 3;
        tapTile(e[id], e[m(101) + id]);
        sleep(500);
        check("chon dung mot nguoi (w=" + w() + ", k=" + GameState.getByte("k", -1) + ", F=" + GameState.getByte("F", -9) + ")",
                w() == 1 && GameState.getByte("k", -1) == id && GameState.getByte("F", -9) == -1);
        snap("hp-0-chon");
        int hp0 = e[m(1919) + id], max0 = e[m(6767) + id];
        Touch.down(20, 12);
        sleep(1100);
        Touch.up(20, 12);
        sleep(500);
        check("chon mot nguoi van mo duoc menu hack", GameState.modOpen());
        tapWait(213, 3 + 19 * 4 + 9, 800);
        System.out.println("  dat  mau " + hp0 + "/" + max0 + " -> " + e[m(1919) + id] + "/" + e[m(6767) + id]
                + ", danh " + e[m(1616) + id] + "/" + e[m(1717) + id]);
        check("tang dung nguoi dang chon (ky nang toi da cua game la 9)",
                e[m(1616) + id] == 9 && e[m(1717) + id] == 9 && e[m(1919) + id] == e[m(6767) + id]);
        int others = 0;
        for (int i = 1; i <= 50; i++) if (i != id && e[m(1919) + i] > 0 && (e[m(1616) + i] == 9 && e[m(1717) + i] == 9)) others++;
        check("khong ap dung nham nguoi khac (" + others + ")", others == 0);
        pressKey(48, 700);
        check("van dang chon nguoi do sau khi dong menu", w() == 1 && GameState.getByte("k", -1) == id);
        // bỏ chọn để thấy thanh máu nhỏ trên đầu người đó (game vẽ khi người đó bị thương)
        pressKey(-7, 500);
        e[m(1919) + id] = (byte) (e[m(6767) + id] / 2);
        GameState.setByte("I", Math.max(0, e[id] - 8));
        GameState.setByte("K", Math.max(0, e[m(101) + id] - 5));
        GameState.setBoolean("A", true);
        sleep(800);
        snap("hp-1-sau-hack");
        int x = (e[id] - GameState.getByte("I", 0)) * 22 + 11, y = 22 + (e[m(101) + id] - GameState.getByte("K", 0)) * 16;
        System.out.println("  dat  nguoi o man hinh " + x + "," + y);
        System.out.println("  dat  " + Hud.describe());
    }

    /** Thắng màn chiến dịch bằng cách bật bộ đếm kết thúc thắng của game (f.u = 1), rồi chạm qua. */
    static void winMission(String tag) {
        int mission = GameState.getByte("q", -1);
        GameState.setByte("u", 1);
        check(tag + ": tran ket thuc", waitFor(() -> v() == 0, 20000));
        String last = "";
        int same = 0;
        for (int i = 0; i < 80; i++) {
            sleep(600);
            String now = "v=" + v() + " Q=" + q() + " q=" + GameState.getByte("q", -1) + " " + String.join("|", Hud.menuLines());
            if (!now.equals(last)) {
                if (q() == 15) {
                    short[] st = GameState.getShortTable("a")[0];
                    System.out.println("  dat  so lieu a[0][19..24] = " + st[19] + " " + st[20] + " " + st[21] + " "
                            + st[22] + " " + st[23] + " " + st[24]);
                }
                System.out.println("  dat  " + tag + " " + i + ": " + now + " nut " + Hud.describe());
                snap(tag + "-" + i);
                same = 0;
            } else {
                same++;
            }
            last = now;
            if (playing() && GameState.getByte("q", -1) != mission) break;
            // chạm như người chơi: nút ✓ nếu có, không thì giữa màn hình
            int[] ok = button("ok");
            if (ok == null) ok = button("next");
            if (ok != null && same % 2 == 0) tapWait(ok[0], ok[1], 300);
            else tapWait(213, 120, 300);
        }
    }

    static void campaignWin() {
        newCampaign();
        sleep(1000);
        winMission("m1");
        check("sang man 2 (q=" + GameState.getByte("q", -1) + ")", playing() && GameState.getByte("q", -1) != 0);
        sleep(1500);
        winMission("m2");
        check("thang man 2 xong sang man 3 (v=" + v() + " Q=" + q() + ")", playing());
        sleep(1500);
        winMission("m3");
        check("thang man 3 xong sang man 4 (v=" + v() + " Q=" + q() + " q=" + GameState.getByte("q", -1) + ")",
                playing() && GameState.getByte("q", -1) == 3);
    }

    static void Arms_call() {
        System.out.println("  dat  nut: " + vn.bolac.host.Arms.call());
    }

    /** Chạy một việc trên luồng game (giữa hai nhịp) và chờ xong. */
    static void runOnGame(Runnable work) {
        vn.bolac.host.Touch.onGame(work);
        waitFor(vn.bolac.host.Touch::idle, 3000);
    }

    /** Lấy vũ khí theo sở trường từng người và kho gần từng người. */
    static void armsSkill() {
        newCampaign();
        sleep(800);
        short[][] a = GameState.getShortTable("a");
        for (int i = 1; i <= 4; i++) a[0][i] = 900;
        short[] e = GameState.getWords("e");
        int left = makeBuilding(6);                       // lều có sẵn thành Kho
        int right = left;
        // mọi người có gậy (không bị gọi), trừ 5 và 6
        for (int id = 1; id <= 50; id++) if (e[m(1919) + id] > 0) e[m(6565) + id] = 0;
        int A = 5, B = 6;
        e[m(6565) + A] = 9;
        e[m(6565) + B] = 9;
        e[m(1717) + A] = 2;   // cận chiến 2
        e[m(1616) + A] = 1;   // ném 1
        e[m(1717) + B] = 1;
        e[m(1616) + B] = 2;
        // A đứng sát kho bên trái, B sát kho bên phải
        // đứng cách kho vài ô (sát kho thì game tự trang bị luôn)
        int[] spotA = walkable(e[m(8383) + left] + 1, e[m(8444) + left] + 6);
        int[] spotB = walkable(e[m(8383) + right] + 1, e[m(8444) + right] + 6);
        teleport(A, spotA[0], spotA[1]);
        teleport(B, spotB[0], spotB[1]);
        a[0][5] = a[0][7] = a[0][8] = 0;
        a[0][3] = 0;                                     // không có đá
        // A, B đứng xa kho. Tay không và vũ khí trong kho được đặt cùng một bước với lần bấm (ai
        // tay không đi ngang kho thì game tự trang bị, đặt sớm hơn thì không còn gì để thử)
        int[] fa = walkable(e[m(8383) + left] + 2, e[m(8444) + left] + 9);
        int[] fb = walkable(e[m(8383) + left] + 8, e[m(8444) + left] + 9);
        runOnGame(() -> {
            teleport(A, fa[0], fa[1]);
            teleport(B, fb[0], fb[1]);
        });
        System.out.println("  dat  kho " + left + " o " + e[m(8383) + left] + "," + e[m(8444) + left] + "; A o " + e[A] + ","
                + e[m(101) + A] + ", B o " + e[B] + "," + e[m(101) + B]);
        runOnGame(() -> {
            a[0][9] = 3;                                 // 3 chùy xương
            a[0][10] = 3;                                // 3 rìu tomahawk
            e[m(6565) + A] = 9;
            e[m(6565) + B] = 9;
            Arms_call();
        });
        sleep(300);
        String choice = vn.bolac.host.Arms.lastChoices;
        System.out.println("  dat  lua chon: " + choice + " (" + Hud.lastToast() + "), bo qua: "
                + vn.bolac.host.Arms.lastSkipped);
        check("A (can chien 2 > nem 1) lay chuy xuong", choice.contains(A + ":4@"));
        check("B (nem 2 > can chien 1) lay riu tomahawk", choice.contains(B + ":5@"));
        check("chi 2 nguoi khong co vu khi bi goi", choice.split(" ").length == 2);
        tap(411, 139);
        sleep(400);
        check("bam lan nua khong tao lenh trung (" + vn.bolac.host.Arms.lastChoices + ")",
                vn.bolac.host.Arms.lastChoices.isEmpty());
        GameState.setSpeed(10);
        boolean done = waitFor(() -> e[m(6565) + A] == 4 && e[m(6565) + B] == 5, 40000);
        GameState.setSpeed(1);
        check("A cam chuy xuong, B cam riu tomahawk (" + e[m(6565) + A] + ", " + e[m(6565) + B] + ")", done);
        check("A lay 1 chuy xuong khi toi kho (3 -> " + a[0][9] + ")", a[0][9] == 2);

        // hết loại ưu tiên: người cận chiến lấy loại dự phòng theo thứ tự của game
        int C = 7;
        e[m(6565) + C] = 9;
        e[m(1717) + C] = 4;
        e[m(1616) + C] = 1;
        a[0][9] = 0;                                     // hết chùy xương
        runOnGame(() -> {
            e[m(6565) + C] = 9;
            a[0][5] = a[0][8] = 0;                       // không gậy, không rìu đá
            a[0][10] = 2;
            Arms_call();
        });
        sleep(400);
        check("het chuy xuong (va rieu da, gay): nguoi can chien lay du phong rieu tomahawk theo thu tu cua game ("
                + vn.bolac.host.Arms.lastChoices + ")", vn.bolac.host.Arms.lastChoices.startsWith(C + ":5@"));
        // người chơi giao lệnh khác giữa đường: không bị ghi đè
        int[] elsewhere = walkable(e[C] - 4, e[m(101) + C] + 2);
        call("e", new Class<?>[] {int.class, int.class, int.class}, elsewhere[0], elsewhere[1], C);
        GameState.setSpeed(10);
        sleep(4000);
        GameState.setSpeed(1);
        check("nguoi chơi doi lenh giua duong: giu lenh moi (dich " + e[m(3131) + C] + "," + e[m(3232) + C] + ")",
                e[m(3131) + C] == elsewhere[0] && e[m(3232) + C] == elsewhere[1]);

        // không còn vũ khí nào: không ai chạy đi
        int D = 8;
        e[m(6565) + D] = 9;
        a[0][9] = a[0][10] = a[0][5] = a[0][7] = a[0][8] = 0;
        a[0][3] = 0;
        tap(411, 139);
        sleep(400);
        check("kho het vu khi: khong cu ai (" + Hud.lastToast() + ")",
                vn.bolac.host.Arms.lastChoices.isEmpty() && e[m(2828) + D] != 49);

        // kho bị phá khi đang đi: không kẹt
        a[0][10] = 1;
        tap(411, 139);
        sleep(300);
        boolean going = e[m(2828) + D] == 49;
        for (int q : new int[] {left, right}) e[m(8505) + q] = 0;
        GameState.setSpeed(10);
        sleep(5000);
        GameState.setSpeed(1);
        check("kho bi pha khi dang di: khong ket o trang thai di lay (di " + going + ", hd " + e[m(2828) + D] + ")",
                e[m(2828) + D] != 49 || e[m(6565) + D] == 5);
    }

    static int countAction(int action) {
        short[] e = GameState.getWords("e");
        int n = 0;
        for (int id = 1; id <= 50; id++) if (e[m(1919) + id] > 0 && e[m(2828) + id] == action) n++;
        return n;
    }


    static void dialogue() {
        newCampaign();
        sleep(1000);
        childTalk();
        boolean shown = waitFor(() -> q() == 20, 3000);
        sleep(300);
        snap("talk");
        check("loi thoai trong tran hien ra (man 20)", shown);
        check("khung loi thoai nam duoi thanh tren (y >= " + vn.bolac.host.Sprites.lastMessageY + ")",
                vn.bolac.host.Sprites.lastMessageY >= 22);
        tapWait(20, 224, 800);
        check("bam OK thi dong loi thoai", q() != 20);
    }

    static void features() {
        newCampaign();
        sleep(1000);
        snap("1-hud");
        short[][] a = GameState.getShortTable("a");
        for (int i = 1; i <= 4; i++) a[0][i] = 500;

        for (int i = 0; i < 30; i++) {
            Touch.zoom(0.9f, 213, 120);
            sleep(30);
        }
        sleep(1500);
        check("thu nho toi muc nho nhat, khong qua: " + vn.bolac.host.Camera.zoom(),
                Math.abs(vn.bolac.host.Camera.zoom() - vn.bolac.host.Camera.MIN_ZOOM) < 0.01f);
        sleep(500);
        check("thu nho: game dung nhieu luot ve (" + vn.bolac.host.Wide.lastPasses + ")",
                vn.bolac.host.Wide.lastPasses >= 4);
        snap("2-zoomout");
        // chạm lúc đang thu nhỏ: ô chạm là ô trên toàn bản đồ ở đúng chỗ ngón tay, kể cả ngoài vùng 21 x 14
        for (int[] at : new int[][] {{300, 120}, {60, 60}, {400, 200}}) {
            int top = GameState.getInt("ba", 22) - GameState.getByte("ax", 0);
            float z = vn.bolac.host.Camera.zoom();
            int gx0 = 0, gy0 = 0;
            int wantX = (int) ((vn.bolac.host.Camera.originX() + at[0] / z) / 22);
            int wantY = (int) ((vn.bolac.host.Camera.originY() + (at[1] - top) / z) / 16);
            Touch.down(at[0], at[1]);
            sleep(80);
            Touch.up(at[0], at[1]);
            sleep(500);
            if (false) System.out.println("  DO  cham: truoc I,K=" + gx0 + "," + gy0 + " sau I,K=" + GameState.getByte("I", 0) + ","
                    + GameState.getByte("K", 0) + " y,A=" + GameState.getByte("y", 0) + "," + GameState.getByte("A", 0)
                    + " goc " + vn.bolac.host.Camera.originX() + "," + vn.bolac.host.Camera.originY());
            int gotX, gotY;
            synchronized (vn.bolac.host.Camera.class) {      // Wide đổi tạm camera game khi dựng lượt
                gotX = GameState.getByte("I", 0) + GameState.getByte("y", 0);
                gotY = GameState.getByte("K", 0) + GameState.getByte("A", 0);
            }
            check("cham o (" + at[0] + "," + at[1] + ") luc thu nho -> o " + wantX + "," + wantY + " (co "
                    + gotX + "," + gotY + ")", Math.abs(gotX - wantX) <= 1 && Math.abs(gotY - wantY) <= 1);
        }
        for (int i = 0; i < 30; i++) {
            Touch.zoom(1.1f, 213, 120);
            sleep(30);
        }
        sleep(1500);
        check("phong to toi x2: " + vn.bolac.host.Camera.zoom(),
                Math.abs(vn.bolac.host.Camera.zoom() - 2f) < 0.01f);
        snap("3-zoomin");
        Touch.zoom(0.5f, 213, 120);
        sleep(1000);

        tapWait(15, 104, 1500);
        snap("4-build");
        int[] back = button("cancel");
        tapWait(back[0], back[1], 2000);

        // dựng thử lò rèn: đổi loại một công trình có sẵn của ta
        short[] e = GameState.getWords("e");
        int hut = -1;
        for (int q = 1; q <= 30 && hut < 0; q++) {
            if (e[m(8383) + q] > 0 && e[m(8505) + q] > 0) hut = q;
        }
        check("co cong trinh de thu (" + hut + ")", hut > 0);
        e[m(8749) + hut] = 0;
        e[m(9115) + hut] = 1;
        short[][][] orders = orders();
        orders[0][0][11] = (short) hut;
        sleep(500);
        GameState.setByte("y", e[m(8383) + hut] - GameState.getByte("I", 0));
        GameState.setByte("A", e[m(8444) + hut] - GameState.getByte("K", 0));
        pressKey(-5, 1500);
        snap("5-forge");
        System.out.println("  nut lo ren: " + Hud.describe() + " " + GameState.describe());
        int[] plus = button("plus");
        check("lo ren co nut +", plus != null);
        if (plus != null) {
            for (int i = 0; i < 3; i++) tapWait(plus[0], plus[1], 500);
            check("bam + ba lan thi dat 3 (" + GameState.getWords("s")[0] + ")",
                    GameState.getWords("s")[0] == 3 && orders[0][0][0] == 3);
            int[] minus = button("minus");
            tapWait(minus[0], minus[1], 500);
            check("bam - thi con 2", GameState.getWords("s")[0] == 2);
            tapWait(213 + 0, 224, 800);          // chạm biểu tượng ở giữa thanh
            snap("6-forge2");
        }
        for (int i = 0; i < 3 && w() != 0; i++) {
            Touch.back();
            sleep(1200);
        }

        pressKey(48, 800);
        snap("7-hack");
        short[] kho = GameState.getShortTable("a")[0].clone();
        tapWait(213, 3 + 19 * 3 + 9, 800);     // thêm vũ khí (menu nằm giữa màn hình)
        short[] sau = GameState.getShortTable("a")[0];
        boolean khac = true;
        for (int i = 5; i <= 8; i++) {                 // các vũ khí khác (đá ở ô 6 game tự tính lại)
            if (i != 6 && kho[i] != sau[i]) khac = false;
        }
        check("them 10 chuy xuong (" + kho[9] + "->" + sau[9] + ") va 10 riu tomahawk ("
                + kho[10] + "->" + sau[10] + "), cac loai khac giu nguyen",
                sau[9] == kho[9] + 10 && sau[10] == kho[10] + 10 && khac
                        && sau[5] == kho[5] && sau[7] == kho[7] && sau[8] == kho[8]);
        GameState.setByte("k", 3);
        tapWait(213, 3 + 19 * 4 + 9, 800);     // max máu, sức mạnh
        e = GameState.getWords("e");
        check("nguoi chon duoc max (mau " + e[m(6767) + 3] + ", danh " + e[m(1616) + 3] + ")",
                e[m(1616) + 3] == 9 && e[m(1919) + 3] == e[m(6767) + 3] && e[m(6767) + 3] >= 90);
        snap("8-hack2");
        pressKey(48, 800);
        GameState.setByte("k", 0);

        int old = age(3), start = ticks();
        GameState.setSpeed(20);
        waitFor(() -> ticks() - start >= 2000, 60000);
        GameState.setSpeed(1);
        System.out.println("  nhip " + (ticks() - start) + ", tuoi them " + (age(3) - old));
        sleep(500);
        snap("9-later");
    }

    static short[][][] orders() {
        try {
            for (java.lang.reflect.Field f : Runtime2d.current().getClass().getDeclaredFields()) {
                if (f.getName().equals("a") && f.getType() == short[][][].class) {
                    f.setAccessible(true);
                    return (short[][][]) f.get(Runtime2d.current());
                }
            }
        } catch (IllegalAccessException ex) {
            throw new IllegalStateException(ex);
        }
        return null;
    }

    // ------------------------------------------------------------------ bản đồ mở rộng

    static int[] walkable(int cx, int cy) {
        short[][] c = GameState.getWordTable("c");
        for (int r = 0; r < 20; r++) {
            for (int y = cy - r; y <= cy + r; y++) {
                for (int x = cx - r; x <= cx + r; x++) {
                    if (x > 1 && y > 1 && x < 126 && y < 126 && c[y][x] == 0 && c[y][x + 1] == 0
                            && c[y + 1][x] == 0) return new int[] {x, y};
                }
            }
        }
        return null;
    }

    static int fogBeyond96() {
        int[][][] fog = (int[][][]) field("a", int[][][].class);
        int n = 0;
        for (int y = 0; y < fog[0][0].length; y++) {
            for (int x = 0; x < 32 * fog[0].length; x++) {
                if ((x >= 96 || y >= 96) && ((fog[0][x >> 5][y] >> (x & 31)) & 1) != 0) n++;
            }
        }
        return n;
    }

    /** Số ô đã khám phá của từng hàng, cách nhau dấu phẩy. */
    static String fogRows() {
        int[][][] fog = (int[][][]) field("a", int[][][].class);
        StringBuilder sb = new StringBuilder();
        for (int y = 0; y < fog[0][0].length; y++) {
            int n = 0;
            for (int x = 0; x < 32 * fog[0].length; x++) if (((fog[0][x >> 5][y] >> (x & 31)) & 1) != 0) n++;
            sb.append(n).append(',');
        }
        return sb.toString();
    }

    static Object field(String name, Class<?> type) {
        try {
            for (java.lang.reflect.Field f : Runtime2d.current().getClass().getDeclaredFields()) {
                if (f.getName().equals(name) && f.getType() == type) {
                    f.setAccessible(true);
                    return f.get(Runtime2d.current());
                }
            }
        } catch (IllegalAccessException e) {
            throw new RuntimeException(e);
        }
        return null;
    }

    static void call(String name, Class<?>[] types, Object... args) {
        try {
            java.lang.reflect.Method m = Runtime2d.current().getClass().getDeclaredMethod(name, types);
            m.setAccessible(true);
            m.invoke(Runtime2d.current(), args);
        } catch (ReflectiveOperationException e) {
            throw new RuntimeException(e);
        }
    }

    /** Ảnh ô chiếm chỗ: trắng = đi được, đen = chặn, xanh = cây/đá, đỏ = người, vàng = công trình. */
    static void dumpCells(String name) {
        short[][] c = GameState.getWordTable("c");
        int w = GameState.getShort("c", 0), h = GameState.getShort("d", 0);
        java.awt.image.BufferedImage img = new java.awt.image.BufferedImage(w * 4, h * 4,
                java.awt.image.BufferedImage.TYPE_INT_RGB);
        for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) {
            int v = c[y][x];
            int rgb = v == 0 ? 0xFFFFFF : v > 0 ? 0xFF0000 : v >= -60 ? 0xFFD000 : v == -124 ? 0x30A030
                    : v <= -61 && v >= -110 ? 0x3060FF : 0x000000;
            for (int k = 0; k < 16; k++) img.setRGB(x * 4 + k % 4, y * 4 + k / 4, rgb);
        }
        try {
            javax.imageio.ImageIO.write(img, "png", new File(System.getProperty("tribes.shots"), name + ".png"));
        } catch (java.io.IOException e) {
            throw new RuntimeException(e);
        }
    }

    /** Đường đi ngắn nhất (BFS qua ô trống) từ (x0,y0) tới (x1,y1), lấy mỗi 8 ô một điểm dừng. */
    static java.util.List<int[]> route(int x0, int y0, int x1, int y1) {
        short[][] c = GameState.getWordTable("c");
        int[][] prev = new int[128 * 128][];
        java.util.ArrayDeque<int[]> q = new java.util.ArrayDeque<>();
        q.add(new int[] {x0, y0});
        prev[y0 * 128 + x0] = new int[] {x0, y0};
        while (!q.isEmpty()) {
            int[] p = q.poll();
            if (p[0] == x1 && p[1] == y1) break;
            for (int[] d : new int[][] {{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
                int x = p[0] + d[0], y = p[1] + d[1];
                if (x < 0 || y < 0 || x > 127 || y > 127 || prev[y * 128 + x] != null) continue;
                if (c[y][x] != 0) continue;             // tránh cả người đang đứng
                prev[y * 128 + x] = p;
                q.add(new int[] {x, y});
            }
        }
        java.util.LinkedList<int[]> path = new java.util.LinkedList<>();
        int[] at = {x1, y1};
        if (prev[y1 * 128 + x1] == null) return path;
        while (at != null && (at[0] != x0 || at[1] != y0)) {
            path.addFirst(at);
            at = prev[at[1] * 128 + at[0]];
        }
        java.util.List<int[]> stops = new java.util.ArrayList<>();
        for (int i = 7; i < path.size(); i += 8) stops.add(path.get(i));
        stops.add(path.getLast());
        return stops;
    }

    /** Số ô đi được (ô trống) tới được từ (x, y), đếm theo 4 góc 64 x 64. */
    static int[] reachable(int x0, int y0) {
        short[][] c = GameState.getWordTable("c");
        boolean[][] seen = new boolean[128][128];
        java.util.ArrayDeque<int[]> q = new java.util.ArrayDeque<>();
        q.add(new int[] {x0, y0});
        seen[y0][x0] = true;
        int[] count = new int[4];
        while (!q.isEmpty()) {
            int[] p = q.poll();
            count[(p[1] >= 64 ? 2 : 0) + (p[0] >= 64 ? 1 : 0)]++;
            for (int[] d : new int[][] {{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
                int x = p[0] + d[0], y = p[1] + d[1];
                if (x < 0 || y < 0 || x > 127 || y > 127 || seen[y][x]) continue;
                int v = c[y][x];
                if (v != 0 && v <= 0) continue;          // chỉ ô trống và ô có người
                seen[y][x] = true;
                q.add(new int[] {x, y});
            }
        }
        return count;
    }

    static String mapSummary() {
        short[][] tiles = GameState.getWordTable("b");
        long hash = 7;
        for (int y = 0; y < 128; y++) for (int x = 0; x < 128; x++) {
            int t = tiles[y][x] & 255;
            hash = hash * 31 + (t <= 10 ? 0 : t);
        }
        short[] e = GameState.getWords("e");
        StringBuilder b = new StringBuilder();
        for (int q = 1; q <= 30; q++) {
            if (e[m(8566) + q] > 0) b.append(e[m(8749) + q]).append('@').append(e[m(8383) + q]).append(',').append(e[m(8444) + q]).append(' ');
        }
        return GameState.getShort("c", 0) + "x" + GameState.getShort("d", 0) + "|" + hash + "|" + b;
    }

    /** Bản đồ mở rộng: kích thước thật, ghép đúng địa hình gốc, đi xa, xây sát biên, lưu. */
    static void bigMap_save() {
        newCustom(5);
        check("ban do rong 128 x 128 (" + GameState.getShort("c", 0) + " x " + GameState.getShort("d", 0) + ")",
                GameState.getShort("c", 0) == 128 && GameState.getShort("d", 0) == 128);
        check("dang choi ban do rong", vn.bolac.host.BigMap.active());
        int[][] base = sourceTiles(9), lake = sourceTiles(5), pass = sourceTiles(6), home = sourceTiles(4);
        int d0 = tileDiff(base, 0, 0, 64, 64), d1 = tileDiff(lake, 64, 0, 64, 64),
                d2 = tileDiff(pass, 0, 64, 64, 64), d3 = tileDiff(home, 64, 64, 64, 64);
        int carved = vn.bolac.host.BigMap.carved;
        check("4 goc dung dia hinh goc ngoai dai ghep, chi khac o cac loi di (khac " + d0 + "+" + d1
                + "+" + d2 + "+" + d3 + " o, mo " + carved + " o, " + vn.bolac.host.BigMap.passes + " loi)",
                d0 + d1 + d2 + d3 <= carved && vn.bolac.host.BigMap.passes == 8);
        check("duong ghep da duoc lam lien mach (dai " + vn.bolac.host.BigMap.blendBand + ")", vn.bolac.host.BigMap.blendBand > 0);
        System.out.println("  dat  vat the dat them o 3 goc moi: " + vn.bolac.host.BigMap.thingsPlaced);
        dumpCells("big-cells");
        int[] reach = reachable(GameState.getWords("e")[3], GameState.getWords("e")[m(101) + 3]);
        System.out.println("  dat  o di duoc tu cho dan ta, theo goc: " + Arrays.toString(reach));
        check("tu cho dan ta di bo toi ca 4 goc (moi goc > 500 o)",
                reach[0] > 500 && reach[1] > 500 && reach[2] > 500 && reach[3] > 500);
        if (System.getProperty("tribes.quick") != null) return;
        short[][] a = GameState.getShortTable("a");
        for (int i = 1; i <= 4; i++) a[0][i] = 900;

        // camera tới góc dưới phải
        GameState.setByte("I", 128 - GameState.getByte("O", 21));
        GameState.setByte("K", 127 - GameState.getByte("P", 14));
        GameState.setBoolean("A", true);
        sleep(1200);
        snap("big-corner");
        check("camera toi goc duoi phai (" + GameState.getByte("I", 0) + "," + GameState.getByte("K", 0) + ")",
                GameState.getByte("I", 0) >= 100 && GameState.getByte("K", 0) >= 100);

        // một người đi tới vùng xa (100, 100), qua lối mở ở đường ghép: ra lệnh từng chặng
        // như người chơi chạm lần lượt (đường đi của game chỉ tránh vật cản gần)
        short[] e = GameState.getWords("e");
        int who = 3;
        int[] far = walkable(116, 116);
        System.out.println("  dat  nguoi " + who + " tu " + e[who] + "," + e[m(101) + who] + " di toi " + far[0]
                + "," + far[1]);
        GameState.setSpeed(20);
        int legs = 0, replans = 0;
        // đi vòng xuống góc dưới trái trước (tránh làng địch ở giữa bản đồ nền), rồi sang phải
        int[] mid = walkable(30, 100);
        for (int[] goal : new int[][] {mid, far})
        while (legs < 60 && replans < 8 && Math.abs(e[who] - goal[0]) + Math.abs(e[m(101) + who] - goal[1]) > 2) {
            java.util.List<int[]> route = route(e[who], e[m(101) + who], goal[0], goal[1]);
            if (route.isEmpty()) break;
            int[] stop = route.get(0);
            call("e", new Class<?>[] {int.class, int.class, int.class}, stop[0], stop[1], who);
            legs++;
            if (!waitFor(() -> Math.abs(e[who] - stop[0]) + Math.abs(e[m(101) + who] - stop[1]) <= 1, 10000)) {
                replans++;                              // bị người khác chắn: tìm đường lại
                System.out.println("  dat    ket o " + e[who] + "," + e[m(101) + who] + " -> " + stop[0] + "," + stop[1] + " hd" + e[m(2828) + who]);
            }
        }
        System.out.println("  dat  " + legs + " chang, " + replans + " lan tim lai duong");
        GameState.setSpeed(1);
        System.out.println("  dat  nguoi " + who + " o " + e[who] + "," + e[m(101) + who] + " (nhip " + ticks() + ")");
        check("nguoi 3 toi vung xa sat bien " + far[0] + "," + far[1] + " cua ban do rong",
                Math.abs(e[who] - far[0]) + Math.abs(e[m(101) + who] - far[1]) <= 2);
        GameState.setByte("I", Math.max(0, e[who] - 10));
        GameState.setByte("K", Math.max(0, e[m(101) + who] - 7));
        GameState.setBoolean("A", true);
        sleep(800);
        snap("big-far");
        check("mo suong mu ngoai 96 o (" + fogBeyond96() + " o)", fogBeyond96() > 20);
        for (int i = 0; i < 3 && w() != 0; i++) {
            Touch.back();
            sleep(600);
        }

        // xây sát biên dưới phải
        int before = buildings();
        tapWait(15, 104, 800);
        tapWait(button("ok")[0], button("ok")[1], 800);
        check("dang dat mong", w() == 3);
        GameState.setByte("I", 128 - GameState.getByte("O", 21));
        GameState.setByte("K", 127 - GameState.getByte("P", 14));
        GameState.setBoolean("A", true);
        sleep(600);
        boolean ok = false;
        int cols = GameState.getByte("O", 21), rows = GameState.getByte("P", 14);
        for (int r = rows - 3; r > 1 && !ok; r--) {
            for (int c = cols - 3; c > 1 && !ok; c--) {
                GameState.setByte("y", c);
                GameState.setByte("A", r);
                sleep(130);
                ok = GameState.getBoolean("r", false);
            }
        }
        int bx = GameState.getByte("I", 0) + GameState.getByte("y", 0), by = GameState.getByte("K", 0) + GameState.getByte("A", 0);
        check("tim duoc cho xay sat bien (" + bx + "," + by + ")", ok && bx >= 110 && by >= 110);
        int[] place = button("place_ok");
        tapWait(place[0], place[1], 1000);
        check("co them cong trinh o vung bien (" + before + " -> " + buildings() + ")", buildings() == before + 1);
        snap("big-edge");
        check("game chay tiep", advancing());
        String sum = mapSummary();
        int fog = fogBeyond96();
        Runtime2d.pause();
        sleep(800);
        try {
            Files.write(new File(save, "fogrows").toPath(), fogRows().getBytes("utf-8"));
            Files.write(new File(save, "big").toPath(), (sum + "#" + fog + "#" + e[who] + "," + e[m(101) + who]).getBytes("utf-8"));
        } catch (java.io.IOException ex) {
            throw new RuntimeException(ex);
        }
    }

    /** Tiếp tục ván tùy chỉnh đã lưu: Chơi -> Tùy Chỉnh -> Tiếp Tục. */
    static void continueCustom() {
        toTitle();
        tapWait(213, 88, 900);
        tapWait(213, 139, 1500);
        System.out.println("  dat  man sau Tuy Chinh: Q=" + q() + " " + String.join(" | ", vn.bolac.host.Hud.menuLines()));
        snap("custom-continue");
        tapWait(213, 119, 4000);
        for (int i = 0; i < 10 && !playing(); i++) tapWait(213, 120, 500);
    }

    static void bigMap_load() throws Exception {
        String[] want = new String(Files.readAllBytes(new File(save, "big").toPath()), "utf-8").split("#");
        continueCustom();
        check("vao lai tran", playing());
        check("tai lai van la ban do rong", vn.bolac.host.BigMap.active());
        sleep(1000);
        String sum = mapSummary();
        if (!sum.equals(want[0])) System.out.println("  dat  luu=" + want[0] + "\n  dat  nay=" + sum);
        check("ban do, cong trinh giong luc luu", sum.equals(want[0]));
        if (!sum.equals(want[0])) System.out.println("  " + sum + "\n  " + want[0]);
        short[] e = GameState.getWords("e");
        check("nguoi 3 van o cho cu (" + e[3] + "," + e[m(101) + 3] + " / " + want[2] + ")",
                (e[3] + "," + e[m(101) + 3]).equals(want[2]));
        check("suong mu ngoai 96 o duoc giu (" + fogBeyond96() + " >= " + want[1] + ")",
                fogBeyond96() >= Integer.parseInt(want[1]));
        String[] was = new String(Files.readAllBytes(new File(save, "fogrows").toPath()), "utf-8").split(",");
        String[] now = fogRows().split(",");
        int lost = 0;
        for (int y = 0; y < was.length; y++) {
            if (Integer.parseInt(now[y]) < Integer.parseInt(was[y])) { lost++; System.out.println("  hang " + y + " mat suong: " + was[y] + " -> " + now[y]); }
        }
        check("khong hang nao bi mat o da kham pha sau khi tai (" + lost + " hang)", lost == 0);
        check("game chay tiep", advancing());
        snap("big-load");
        { short[] idx = (short[]) field("a", short[].class); short[] t = (short[]) field("a_w", short[].class);
          System.out.println("  dat  sau tai: NB=" + vn.bolac.host.EntityLayout.NB + " NP=" + vn.bolac.host.EntityLayout.NP + " cap=" + t[idx[92] + 1] + "," + t[idx[92] + 2]); }
    }

    /** Các bản đồ gốc không đổi: kích thước và từng ô giống file gốc. */
    static void oldMaps() {
        newCustom(4);                            // "Vùng Đất" thường
        check("Vung Dat goc van 64 x 64", GameState.getShort("c", 0) == 64 && GameState.getShort("d", 0) == 64);
        check("khong phai ban do rong", !vn.bolac.host.BigMap.active());
        check("tung o giong file goc", tileDiff(sourceTiles(9), 0, 0, 64, 64) == 0);
        short[][] c = GameState.getWordTable("c");
        check("vien ban do goc giu nguyen (hang 63 chan)", c[63][10] == -126 && c[10][63] == -126);
        snap("old-vungdat");
    }

    static void build_save() {
        newCampaign();
        short[][] a = GameState.getShortTable("a");
        for (int i = 1; i <= 4; i++) a[0][i] = 500;
        sleep(500);
        tapWait(15, 104, 1500);
        Runtime2d.key(-5, true);
        sleep(100);
        Runtime2d.key(-5, false);
        sleep(1500);
        check("dang dat cong trinh", w() == 3);
        int[][] places = {{150, 90}, {120, 130}, {190, 140}, {240, 120}, {90, 100}, {200, 80}};
        int[] site = null;
        for (int[] at : places) {
            if (w() != 3) break;
            site = at;
            tapWait(at[0], at[1], 900);
            int[] ok = button("place_ok");
            if (ok != null) tapWait(ok[0], ok[1], 2000);   // chỗ không hợp lệ thì game giữ nguyên
        }
        check("dat duoc mong cong trinh (w=" + w() + ")", w() != 3);
        for (int i = 0; i < 3 && w() != 0; i++) {
            Touch.back();
            sleep(1200);
        }
        check("dong bang xay", w() == 0);
        Touch.down(20, 40);                     // quét chọn dân rồi giao việc xây
        sleep(600);
        for (int i = 1; i <= 10; i++) {
            Touch.move(20 + 30 * i, 40 + 17 * i);
            sleep(60);
        }
        sleep(300);
        Touch.up(320, 210);
        sleep(1500);
        check("chon duoc dan", w() == 1);
        tapWait(site[0], site[1], 1500);
        snap("giao");
        for (int i = 0; i < 3 && w() != 0; i++) {
            Touch.back();
            sleep(1200);
        }
        sleep(4000);                            // để dân làm một lúc
        snap("xong");
        check("game chay tiep sau khi giao viec", advancing());
        Runtime2d.pause();
        sleep(800);
        try {
            Files.write(new File(save, "mong-doi").toPath(), (stock() + "|" + ticks()).getBytes("utf-8"));
        } catch (java.io.IOException e) {
            throw new RuntimeException(e);
        }
    }

    static void build_load() throws Exception {
        String[] want = new String(Files.readAllBytes(new File(save, "mong-doi").toPath()), "utf-8").split("\\|");
        continueCampaign();
        check("vao lai tran", playing());
        check("tai nguyen, dan so giu nguyen: " + stock(), stock().equals(want[0]));
        int saved = Integer.parseInt(want[1]), now = ticks();
        check("thoi gian trong game noi tiep (" + saved + " -> " + now + ")", now >= saved - 5 && now < saved + 200);
        check("game chay tiep", advancing());
        snap("molai");
    }

    // ------------------------------------------------------------------ nhiều ngón


    /** Tỉ lệ điểm giống hệt nhau giữa hai khung hình trong dải bản đồ, khi khung sau dịch xuống "dy" điểm thật. */
    static double sameRatio(int[] a, int[] b, int w, int h, int dy) {
        int y0 = h * 40 / 100, y1 = h * 75 / 100, same = 0, total = 0;
        for (int y = y0; y < y1; y += 2) {
            for (int x = 0; x < w; x += 3) {
                total++;
                if (a[y * w + x] == b[(y + dy) * w + x]) same++;
            }
        }
        return same / (double) total;
    }

    /** Chọn một người dân thì bản đồ trên màn hình phải đứng yên (không dịch chỗ) ở mọi mức zoom. */
    /** Đo màu trung bình của từng loại ô nền (ô trống) bằng cách quét cả bản đồ rộng; in bảng để dán vào Minimap. */
    static void tilePalette() throws Exception {
        if (System.getProperty("tribes.camp") != null) newCampaign(); else newCustom(5);
        sleep(1000);
        java.lang.reflect.Method tg = vn.bolac.host.Fog.class.getDeclaredMethod("toggleClear");
        tg.setAccessible(true);
        tg.invoke(null);
        sleep(500);
        long[][] sum = new long[256][3];
        int[] cnt = new int[256];
        long[][] sumAny = new long[256][3];
        int[] cntAny = new int[256];
        Touch.pan(5000, 5000);
        sleep(800);
        int[] size = new int[2];
        int rows = System.getProperty("tribes.camp") != null ? 14 : 24;
        for (int row = 0; row < rows; row++) {
            for (int col = 0; col < rows; col++) {
                sleep(260);
                int[] fr = screen.frame(size);
                short[][] tiles = GameState.getWordTable("b"), cells = GameState.getWordTable("c");
                float ox = vn.bolac.host.Camera.originX(), oy = vn.bolac.host.Camera.originY();
                float z = vn.bolac.host.Camera.zoom();
                for (int y = 0; y < tiles.length; y++) {
                    for (int x = 0; x < tiles[y].length; x++) {
                        float lx = (x * 22 - ox) * z, ly = vn.bolac.host.Camera.MAP_TOP + (y * 16 - oy) * z;
                        if (lx < 50 || lx + 22 * z > 376 || ly < 40 || ly + 16 * z > 200) continue;
                        int x0 = Math.round(lx * 3), y0 = Math.round(ly * 3), wpx = Math.round(22 * z * 3), hpx = Math.round(16 * z * 3);
                        long r = 0, g = 0, b = 0;
                        for (int yy = y0 + 4; yy < y0 + hpx - 4; yy += 2) for (int xx = x0 + 4; xx < x0 + wpx - 4; xx += 2) {
                            int c = fr[yy * size[0] + xx]; r += c >> 16 & 255; g += c >> 8 & 255; b += c & 255;
                        }
                        int n = ((hpx - 8) / 2) * ((wpx - 8) / 2);
                        if (n <= 0) continue;
                        int id = tiles[y][x] & 255;
                        boolean free = cells[y][x] == 0 || cells[y][x] == -126;
                        sumAny[id][0] += r / n; sumAny[id][1] += g / n; sumAny[id][2] += b / n; cntAny[id]++;
                        if (free) { sum[id][0] += r / n; sum[id][1] += g / n; sum[id][2] += b / n; cnt[id]++; }
                    }
                }
                Touch.pan(-140, 0);
            }
            Touch.pan(5000, 0);
            sleep(300);
            Touch.pan(0, -100);
        }
        StringBuilder sb = new StringBuilder("PALETTE:");
        for (int id = 0; id < 256; id++) {
            int n = cnt[id] > 0 ? cnt[id] : cntAny[id];
            long[] t = cnt[id] > 0 ? sum[id] : sumAny[id];
            if (n == 0) continue;
            sb.append(String.format(" %d:%02x%02x%02x(%d%s)", id, t[0] / n, t[1] / n, t[2] / n, n, cnt[id] > 0 ? "" : "*"));
        }
        System.out.println(sb);
    }

    /** Theo dõi phe địch theo thời gian (tốc độ x10): có tự xây thêm công trình / sinh thêm dân không. */
    static void aiWatch() {
        newCustom(5);
        sleep(1500);
        GameState.setSpeed(10);
        long end = System.currentTimeMillis() + 240000;
        while (System.currentTimeMillis() < end) {
            short[] e = GameState.getWords("e");
            int people = 0, buildings = 0, ours = 0, ourB = 0;
            for (int id = 1; id <= 50; id++) if (e[m(1919) + id] > 0) ours++;
            for (int id = 51; id <= 100; id++) if (e[m(1919) + id] > 0) people++;
            for (int id = 1; id <= 30; id++) if (e[m(8505) + id] > 0) ourB++;
            for (int id = 31; id <= 60; id++) if (e[m(8505) + id] > 0) buildings++;
            System.out.println("  dat  t=" + (System.currentTimeMillis() % 1000000) / 1000 + "s ta: " + ours + " dan " + ourB + " ct | dich: " + people + " dan " + buildings + " ct");
            sleep(20000);
        }
    }

    /**
     * Vết mô phỏng để so sánh bản gốc với bản đã mở rộng: mỗi 50 nhịp (tính từ lúc có người) in mã băm của bảng
     * thực thể, ô bản đồ và kho. Chạy với -Dtribes.ticks=N (mặc định 1500) và -Dtribes.map=M (mặc định 5).
     * Dòng "TRACE <nhịp> <băm e> <băm ô> <băm kho> <ta> <địch>" so sánh được giữa hai lần chạy.
     */
    /** Liệt kê các mảng short / byte của lớp mô phỏng b (và f) có giá trị trông như chỉ số của bảng thực thể. */
    /** In bảng phân loại mã ô (nạp từ tệp dữ liệu) của lớp b: khoảng mã, hệ số... theo danh mục. */
    static void cellTables() throws Exception {
        newCustom(5);
        sleep(1500);
        Object g = Runtime2d.current();
        Object b = null;
        for (java.lang.reflect.Field cf : g.getClass().getDeclaredFields())
            if (cf.getType() == Class.forName("b")) { cf.setAccessible(true); b = cf.get(g); }
        short[] idx = null, data = null;
        for (java.lang.reflect.Field f : b.getClass().getDeclaredFields()) {
            f.setAccessible(true);
            if (f.getName().equals("a") && f.getType() == short[].class) idx = (short[]) f.get(b);
            if ((f.getName().equals("b_w") || f.getName().equals("b")) && f.getType() == short[].class) data = (short[]) f.get(b);
        }
        byte[] bd = null;
        for (java.lang.reflect.Field f : b.getClass().getDeclaredFields()) { f.setAccessible(true); if (f.getType() == byte[].class && ((byte[]) f.get(b)).length > 10000) bd = (byte[]) f.get(b); if (f.getType() == short[].class && ((short[]) f.get(b)).length == 17638) { short[] w = (short[]) f.get(b); bd = new byte[w.length]; for (int i = 0; i < w.length; i++) bd[i] = (byte) w[i]; System.out.println("short table " + f.getName()); } }
        System.out.println("idx=" + idx.length + " bd=" + (bd == null ? null : bd.length));
        for (int t : new int[] {89, 90, 91, 92, 78}) {
            StringBuilder sb = new StringBuilder("S[" + t + "]=" + idx[t] + ":");
            for (int i = 0; i < 16 && idx[t] + i < bd.length; i++) sb.append(' ').append(bd[idx[t] + i]);
            System.out.println(sb);
        }
    }

    static void dumpTables() throws Exception {
        newCustom(5);
        sleep(1500);
        Object canvas = Runtime2d.current();
        Object world = null;
        for (java.lang.reflect.Field cf : canvas.getClass().getDeclaredFields())
            if (cf.getType() == Class.forName("b")) { cf.setAccessible(true); world = cf.get(canvas); }
        try {
            short[] tw = null, ix = null;
            for (java.lang.reflect.Field f : canvas.getClass().getDeclaredFields()) {
                if (f.getType() != short[].class || java.lang.reflect.Modifier.isStatic(f.getModifiers())) continue;
                f.setAccessible(true);
                if (f.getName().equals("a_w")) tw = (short[]) f.get(canvas); else if (f.getName().equals("a")) ix = (short[]) f.get(canvas);
            }
            for (int k : new int[] {89, 90, 91, 92, 93}) {
                StringBuilder sb = new StringBuilder();
                for (int i = 0; i < 40; i++) sb.append(tw[ix[k] + i]).append(' ');
                System.out.println("SEC " + k + " @" + ix[k] + ": " + sb);
            }
        } catch (Exception e) { System.out.println("SEC err " + e); }
        for (Object[] pair : new Object[][] {{world, "b"}, {canvas, "f"}}) {
            Object o = pair[0];
            for (java.lang.reflect.Field f : o.getClass().getDeclaredFields()) {
                f.setAccessible(true);
                Object v = f.get(o);
                if (v instanceof short[]) {
                    short[] a = (short[]) v;
                    if (a.length == 9983) continue;
                    StringBuilder sb = new StringBuilder();
                    for (int i = 0; i < Math.min(a.length, 600); i++) sb.append(a[i]).append(' ');
                    System.out.println("TBL " + pair[1] + "." + f.getName() + " S len=" + a.length + ": " + sb);
                } else if (v instanceof byte[]) {
                    byte[] a = (byte[]) v;
                    StringBuilder sb = new StringBuilder();
                    for (int i = 0; i < Math.min(a.length, 100); i++) sb.append(a[i]).append(' ');
                    System.out.println("TBL " + pair[1] + "." + f.getName() + " B len=" + a.length + ": " + sb);
                }
            }
        }
    }

    /** Mã băm của bảng thực thể theo ý nghĩa (thuộc tính, mã), không phụ thuộc bước của bố cục. -Dtribes.layout=old cho bản gốc. */
    static int physId(int logical) { int np = vn.bolac.host.EntityLayout.NP; return logical <= 50 ? logical : logical + (np - 50); }

    /** Mã băm từng thuộc tính của người (theo mã logic 1..100, tức 1..50 ta, 51..100 địch) và ô bản đồ đã chuẩn hóa mã. */
    static String attrHashes(short[] e) {
        int ps = vn.bolac.host.EntityLayout.P_STRIDE;
        StringBuilder sb = new StringBuilder();
        for (int k = 0; k < 83; k++) {
            long h = 17;
            for (int id = 1; id <= 100; id++) h = h * 31 + e[k * ps + physId(id)];
            sb.append(k).append(':').append(h).append(' ');
        }
        return sb.toString();
    }

    static long logicalHash(short[] e) {
        boolean old = "old".equals(System.getProperty("tribes.layout"));
        int ps = old ? 101 : vn.bolac.host.EntityLayout.P_STRIDE, bs = old ? 61 : vn.bolac.host.EntityLayout.B_STRIDE;
        int rb = old ? 8383 : vn.bolac.host.EntityLayout.RB, ra = rb + 16 * bs, rc = ra + 17 * 22;
        long h = 17;
        for (int k = 0; k < 83; k++) for (int id = 0; id <= 100; id++) h = h * 31 + e[k * ps + id];
        for (int j = 0; j < 16; j++) for (int id = 0; id <= 60; id++) h = h * 31 + e[rb + j * bs + id];
        for (int i = ra; i < rc + 250; i++) h = h * 31 + e[i];
        return h;
    }

    /** Hằng chỉ số của bảng thực thể: bản gốc dùng nguyên, bản đã đổi bố cục thì ánh xạ. */
    static int m(int c) { return vn.bolac.host.EntityLayout.map(c); }

    /** Ghi từng lần gọi số ngẫu nhiên (nhịp, nơi gọi) để so hai lần chạy khi tìm chỗ lệch. */
    static class LogRandom extends java.util.Random {
        static final StringBuilder log = new StringBuilder();
        static volatile int tickNo;
        @Override protected int next(int bits) {
            int v = super.next(bits);
            StackTraceElement[] st = new Throwable().getStackTrace();
            StringBuilder c = new StringBuilder();
            for (int i = 1; i < st.length && c.length() < 80; i++) {
                String cn = st[i].getClassName();
                if (cn.startsWith("java.")) continue;
                c.append(cn).append('.').append(st[i].getMethodName()).append(st[i].getLineNumber()).append('<');
            }
            synchronized (log) { log.append("RL ").append(tickNo).append(' ').append(v).append(' ').append(c).append('\n'); }
            return v;
        }
    }

    static void reseed() {
        try {
            Object g = Runtime2d.current();
            if (g == null) return;
            for (java.lang.reflect.Field f : g.getClass().getDeclaredFields()) {
                if (f.getType() == java.util.Random.class) {
                    f.setAccessible(true);
                    java.util.Random r = (java.util.Random) f.get(g);
                    if (Boolean.getBoolean("tribes.rlog") && !(r instanceof LogRandom)) { r = new LogRandom(); f.set(g, r); }
                    r.setSeed(1);
                }
            }
        } catch (Exception ex) { }
    }

    static void trace() throws Exception {
        final int total = Integer.getInteger("tribes.ticks", 1500);
        final int[] n = {-1};
        final StringBuilder out = new StringBuilder();
        final short[][][] storeRef = new short[1][][];
        final int[] pre = {0};
        vn.bolac.host.Touch.tickHook = new Runnable() {
            public void run() {
                short[] e = GameState.getWords("e");
                if (e == null) return;
                if (n[0] < 0) {
                    if (e[m(1920)] <= 0) { reseed(); pre[0]++; return; }
                    n[0] = 0;
                    System.out.println("  dat  nhip truoc khi co nguoi: " + pre[0]);
                    reseed();
                    if (false) try {                                   // dòng số ngẫu nhiên của game bắt đầu lại từ cùng một chỗ
                        Object g = Runtime2d.current();
                        for (java.lang.reflect.Field f : g.getClass().getDeclaredFields()) {
                            if (f.getType() == java.util.Random.class) { f.setAccessible(true); ((java.util.Random) f.get(g)).setSeed(1); }
                        }
                    } catch (Exception ex) { }
                }
                LogRandom.tickNo = n[0];
                vn.bolac.host.Dbg.tick = n[0];
                if (n[0] == 0 && Integer.getInteger("tribes.dbgPerson", -1) >= 0) vn.bolac.host.Dbg.person = Integer.getInteger("tribes.dbgPerson");
                if (Integer.getInteger("tribes.fogAt", -1) == n[0]) try {
                    Object g = Runtime2d.current();
                    for (java.lang.reflect.Field f : g.getClass().getDeclaredFields()) {
                        if (f.getType() != int[][][].class) continue;
                        f.setAccessible(true);
                        int[][][] fg = (int[][][]) f.get(g);
                        if (fg == null || fg.length != 2) continue;
                        for (int l = 0; l < 2; l++) for (int w = 0; w < fg[l].length; w++) {
                            StringBuilder q = new StringBuilder("FOG " + l + " " + w + ":");
                            for (int r = 0; r < fg[l][w].length; r++) q.append(' ').append(Integer.toHexString(fg[l][w][r]));
                            System.out.println(q);
                        }
                    }
                } catch (Exception ex) { ex.printStackTrace(); }
                if (Integer.getInteger("tribes.cellsAt", -1) == n[0]) try {
                    Object g = Runtime2d.current(), wb = null;
                    for (java.lang.reflect.Field cf : g.getClass().getDeclaredFields())
                        if (cf.getType() == Class.forName("b")) { cf.setAccessible(true); wb = cf.get(g); }
                    for (java.lang.reflect.Field f : wb.getClass().getDeclaredFields()) { f.setAccessible(true);
                        if (f.getType() == short[][].class && f.getName().equals("b") && ((short[][]) f.get(wb)).length > 60) {
                            f.setAccessible(true);
                            short[][] grid = (short[][]) f.get(wb);
                            int np = vn.bolac.host.EntityLayout.NP;
                            StringBuilder q = new StringBuilder();
                            for (int y = 0; y < grid.length; y++) for (int x = 0; x < grid[y].length; x++) {
                                int c = grid[y][x];
                                if (c == 0) continue;
                                if (c > np && c <= 2 * np) c -= np - 50; else if (c > 2 * np && c < 200) c -= 2 * (np - 50);
                                q.append("CELL ").append(x).append(' ').append(y).append(' ').append(c).append('\n');
                            }
                            System.out.print(q);
                        } }
                } catch (Exception ex) { ex.printStackTrace(); }
                if (n[0] == 0 && System.getProperty("tribes.dbgField") != null) try {
                    Object g = Runtime2d.current(), wb = null;
                    for (java.lang.reflect.Field cf : g.getClass().getDeclaredFields())
                        if (cf.getType() == Class.forName("b")) { cf.setAccessible(true); wb = cf.get(g); }
                    for (java.lang.reflect.Field f : wb.getClass().getDeclaredFields())
                        if (f.getName().equals(System.getProperty("tribes.dbgField")) && f.getType() == short[].class) {
                            f.setAccessible(true);
                            vn.bolac.host.Dbg.arr = (short[]) f.get(wb);
                            vn.bolac.host.Dbg.idx = Integer.getInteger("tribes.dbgIdx", 0);
                        }
                } catch (Exception ex) { ex.printStackTrace(); }
                if (n[0] == 0 && Integer.getInteger("tribes.dbgK", -1) >= 0) {
                    vn.bolac.host.Dbg.idx = Integer.getInteger("tribes.dbgK") * vn.bolac.host.EntityLayout.P_STRIDE + physId(Integer.getInteger("tribes.dbgId"));
                    vn.bolac.host.Dbg.arr = e;
                }
                if (n[0] == 0 && Integer.getInteger("tribes.watchK", -1) >= 0) {
                    final int idx = Integer.getInteger("tribes.watchK") * vn.bolac.host.EntityLayout.P_STRIDE + physId(Integer.getInteger("tribes.watchId"));
                    final Thread gt = Thread.currentThread();
                    final short[] ee = e;
                    Thread w = new Thread() { public void run() {
                        short last = ee[idx];
                        while (true) { short v = ee[idx]; if (v != last) { StringBuilder q = new StringBuilder("WATCH " + last + "->" + v + " tick " + LogRandom.tickNo + "\n"); for (StackTraceElement st : gt.getStackTrace()) q.append("   ").append(st).append('\n'); System.out.print(q); last = v; } } } };
                    w.setDaemon(true); w.start();
                }
                if (n[0]++ % Integer.getInteger("tribes.stride", 50) != 0 || n[0] > total + 50) return;
                if (storeRef[0] == null) {
                    try {
                        java.lang.reflect.Method m = Class.forName("vn.bolac.host.Difficulty").getDeclaredMethod("tribeStore");
                        m.setAccessible(true);
                        short[][] st = (short[][]) m.invoke(null);
                        if (st != null) storeRef[0] = st;
                    } catch (Exception ex) { }
                }
                if (Integer.getInteger("tribes.attrsAt", -1) == n[0] - 1 || (Integer.getInteger("tribes.attrsEvery", 0) > 0 && (n[0] - 1) % Integer.getInteger("tribes.attrsEvery", 0) == 0)) { out.append("ATTRS ").append(attrHashes(e)).append('\n'); if (Boolean.getBoolean("tribes.ph")) { StringBuilder q = new StringBuilder("PH"); for (int id = 1; id <= 100; id++) { long h = 7; int pi = physId(id); for (int k = 0; k < 83; k++) { if (k == 38 || k == 44 || k == 47) continue; h = h * 31 + e[k * vn.bolac.host.EntityLayout.P_STRIDE + pi]; } q.append(' ').append(h); } out.append(q).append('\n'); }
                    if (Integer.getInteger("tribes.person", 0) > 0) { StringBuilder q = new StringBuilder("PERS"); int pi = physId(Integer.getInteger("tribes.person", 0)); for (int k = 0; k < 83; k++) q.append(' ').append(k).append('=').append(e[k * vn.bolac.host.EntityLayout.P_STRIDE + pi]); out.append(q).append('\n'); }
                    if (Boolean.getBoolean("tribes.xy")) { StringBuilder q = new StringBuilder("XY"); for (int id = 1; id <= 100; id++) { int pi = physId(id); if (e[m(1919) + pi] > 0 || e[pi] != 0) q.append(' ').append(id).append('=').append(e[pi]).append(',').append(e[m(101) + pi]).append(',').append(e[m(1919) + pi]); } out.append(q).append('\n'); } }
                if (Integer.getInteger("tribes.dumpAt", -1) == n[0] - 1) {
                    StringBuilder sb = new StringBuilder("SNAP e");
                    for (int i = 0; i < e.length; i++) sb.append(' ').append(e[i]);
                    sb.append("\nSNAP store");
                    if (storeRef[0] != null) for (short[] r : storeRef[0]) for (short v : r) sb.append(' ').append(v);
                    out.append(sb).append('\n');
                }
                long he = logicalHash(e), hc = Dump.h(GameState.getWordTable("c"));
                long hs = storeRef[0] == null ? 0 : Dump.h(storeRef[0]);
                int us = 0, them = 0;
                for (int id = 1; id <= 50; id++) if (e[m(1919) + physId(id)] > 0) us++;
                for (int id = 51; id <= 100; id++) if (e[m(1919) + physId(id)] > 0) them++;
                out.append("TRACE ").append(n[0] - 1).append(' ').append(he).append(' ').append(hc).append(' ')
                   .append(hs).append(' ').append(us).append(' ').append(them).append('\n');
            }
        };
        newCustom(Integer.getInteger("tribes.map", 5));
        if (Boolean.getBoolean("tribes.fast")) GameState.setSpeed(10);
        long end = System.currentTimeMillis() + 600000;
        while (n[0] <= total + 50 && System.currentTimeMillis() < end) { sleep(500); if (Boolean.getBoolean("tribes.progress")) System.err.println("tick " + n[0]); }
        vn.bolac.host.Touch.tickHook = null;
        System.out.print(out);
        if (Boolean.getBoolean("tribes.rlog")) synchronized (LogRandom.log) { System.out.print(LogRandom.log); }
        check("vet mo phong du " + total + " nhip", n[0] > total);
    }

    /** Kho địch theo độ khó: Dễ giữ thấp, Siêu khó tăng đều. */
    static void difficulty() throws Exception {
        newCustom(5);
        sleep(1500);
        java.lang.reflect.Method cycle = Class.forName("vn.bolac.host.Difficulty").getDeclaredMethod("cycle");
        cycle.setAccessible(true);
        short[][] store = null;
        for (java.lang.reflect.Field f : Class.forName("b").getDeclaredFields()) {
            if (f.getName().equals("a") && f.getType() == short[][].class) {
                f.setAccessible(true);
                for (java.lang.reflect.Field cf : Runtime2d.current().getClass().getDeclaredFields()) {
                    if (cf.getType() == Class.forName("b")) { cf.setAccessible(true); store = (short[][]) f.get(cf.get(Runtime2d.current())); }
                }
            }
        }
        check("co kho hai phe", store != null && store.length >= 2);
        GameState.setSpeed(10);
        int base = store[1][2];
        sleep(8000);
        System.out.println("  dat  Kho (muc Kho): " + base + " -> " + store[1][2]);
        cycle.invoke(null);                       // Siêu khó
        int a = store[1][2];
        sleep(8000);
        check("sieu kho: kho dich tang deu (" + a + " -> " + store[1][2] + ")", store[1][2] > a + 100);
        cycle.invoke(null);                       // Dễ
        sleep(8000);
        check("de: kho dich bi giu thap (" + store[1][2] + ")", store[1][2] <= 130);
    }

    static void dumpSides() {
        newCustom(5);
        sleep(1500);
        short[] e = GameState.getWords("e");
        StringBuilder sb = new StringBuilder();
        for (int id = 1; id <= 100; id++) {
            if (e[m(1919) + id] <= 0) continue;
            sb.append(id <= 50 ? " P" : " E").append(id).append("(").append(e[id]).append(",").append(e[m(101) + id]).append(")");
        }
        System.out.println("  dat  nguoi:" + sb);
        sb = new StringBuilder();
        for (int id = 1; id <= 60; id++) {
            if (e[m(8505) + id] <= 0) continue;
            sb.append(id <= 30 ? " B" : " EB").append(id).append("(").append(e[m(8383) + id]).append(",").append(e[m(8444) + id]).append(" t").append(e[m(8749) + id]).append(")");
        }
        System.out.println("  dat  cong trinh:" + sb);
        System.out.println("  dat  dich doi: " + vn.bolac.host.BigMap.enemyMoved + " duoc, " + vn.bolac.host.BigMap.enemyStayed + " o yen");
        short[][] cells = GameState.getWordTable("c");
        for (int id : new int[] {31, 32, 36, 45}) {
            StringBuilder cs = new StringBuilder();
            for (int y = 0; y < 128; y++) for (int x = 0; x < 128; x++) if (cells[y][x] == -id || cells[y][x] == id) cs.append(" (").append(x).append(",").append(y).append(")=").append(cells[y][x]);
            System.out.println("  dat  o chiem " + id + ":" + cs);
        }
        int pc = 0; for (int y = 0; y < 64; y++) for (int x = 0; x < 64; x++) if (cells[y][x] == 51) System.out.println("  dat  nguoi 51 o (" + x + "," + y + ")");
    }

    static void shotMini() {
        newCampaign();
        sleep(2500);
        snap("g0");
    }

    static void shotMap() {
        newCampaign();
        sleep(2000);
        snap("map1");
        for (int i = 0; i < 6; i++) { Touch.zoom(1.2f, 213, 120); sleep(200); }
        sleep(1000);
        snap("map2");
    }

    static void selectStill() {
        newCampaign();
        sleep(1500);
        float[] zooms = {1f, 2f, 0.8f};
        for (float want : zooms) {
            for (int i = 0; i < 12 && Math.abs(vn.bolac.host.Camera.zoom() - want) > 0.04f; i++) {
                float z0 = vn.bolac.host.Camera.zoom();
                Touch.zoom(want / z0 > 1 ? Math.min(1.5f, want / z0) : Math.max(0.67f, want / z0), 213, 120);
                sleep(300);
            }
            Touch.pan(7, 5);
            sleep(900);
            short[][] cells = GameState.getWordTable("c");
            float ox = vn.bolac.host.Camera.originX(), oy = vn.bolac.host.Camera.originY();
            int fx = -1, fy = -1;
            int top = vn.bolac.host.Camera.MAP_TOP;
            for (int y = 0; y < cells.length && fx < 0; y++) {
                for (int x = 0; x < cells[y].length; x++) {
                    if (cells[y][x] <= 0) continue;
                    float zz = vn.bolac.host.Camera.zoom(), sx = (x * 22 + 11 - ox) * zz, sy = top + (y * 16 + 8 - oy) * zz;
                    if (sx > 60 && sx < 366 && sy > top + 40 && sy < 190) { fx = (int) sx; fy = (int) sy; break; }
                }
            }
            if (fx < 0) { System.out.println("  dat  khong thay nguoi o zoom " + want); continue; }
            int[] size = new int[2];
            int[] before = screen.frame(size);
            Touch.down(fx, fy);
            sleep(60);
            Touch.up(fx, fy);
            sleep(900);
            int[] w2 = new int[2];
            int[] after = screen.frame(w2);
            double r0 = sameRatio(before, after, size[0], size[1] - 130, 0);
            double best = 0;
            int bestDy = 0;
            for (int dy = -96; dy <= 96; dy++) {
                if (dy == 0) continue;
                double r = sameRatio(before, after, size[0], size[1] - 130, dy);
                if (r > best) { best = r; bestDy = dy; }
            }
            check("zoom " + want + ": chon dan khong dich ban do (giong " + String.format("%.2f", r0) + " khi khong dich, tot nhat " + String.format("%.2f", best) + " khi dich " + bestDy + ")",
                    r0 >= best);
            tapWait(213, 60, 600);
        }
    }

    /** Chẩn đoán: chạm vào một người dân thì khung nhìn có nhảy không (ghi vị trí khung nhìn theo từng 15 ms). */
    static void tapJump() {
        newCampaign();
        sleep(1500);
        float want = Float.parseFloat(System.getProperty("tribes.zoom", "1"));
        for (int i = 0; i < 12 && Math.abs(vn.bolac.host.Camera.zoom() - want) > 0.04f; i++) {
            float z0 = vn.bolac.host.Camera.zoom();
            Touch.zoom(want / z0 > 1 ? Math.min(1.5f, want / z0) : Math.max(0.67f, want / z0), 213, 120);
            sleep(300);
        }
        Touch.pan(7, 5);                                   // lệch phần lẻ trong ô như khi người chơi vừa kéo
        sleep(800);
        short[][] cells = GameState.getWordTable("c");
        int top = GameState.getInt("ba", 22) - GameState.getByte("ax", 0);
        int tries = 0;
        for (int round = 0; round < 6; round++) {
            int found = -1, fx = 0, fy = 0;
            float ox = vn.bolac.host.Camera.originX(), oy = vn.bolac.host.Camera.originY();
            for (int y = 0; y < cells.length && found < 0; y++) {
                for (int x = 0; x < cells[y].length; x++) {
                    if (cells[y][x] <= 0) continue;
                    float zz = vn.bolac.host.Camera.zoom(), sx = (x * 22 + 11 - ox) * zz, sy = top + (y * 16 + 8 - oy) * zz;
                    if (sx > 60 && sx < 366 && sy > top + 20 && sy < 200) { found = cells[y][x]; fx = (int) sx; fy = (int) sy; break; }
                }
            }
            if (found < 0) { System.out.println("  dat  khong thay nguoi tren man hinh"); break; }
            StringBuilder log = new StringBuilder("[truoc " + ox + "," + oy + " cam " + GameState.getByte("I", 0) + "," + GameState.getByte("K", 0) + " ba=" + GameState.getInt("ba", 0) + " aZ=" + GameState.getInt("aZ", 0) + " ax=" + GameState.getByte("ax", 0) + "]");
            float lx = ox, ly = oy;
            int col = GameState.getByte("I", 0), row = GameState.getByte("K", 0);
            Touch.down(fx, fy);
            sleep(60);
            Touch.up(fx, fy);
            long t0 = System.currentTimeMillis();
            float maxJump = 0;
            while (System.currentTimeMillis() - t0 < 1500) {
                float cx = vn.bolac.host.Camera.originX(), cy = vn.bolac.host.Camera.originY();
                int c2 = GameState.getByte("I", 0), r2 = GameState.getByte("K", 0);
                if (cx != lx || cy != ly || c2 != col || r2 != row) {
                    log.append(String.format(" [+%dms P=%d aZ=%d ba=%d view %.1f,%.1f cam %d,%d cur %d,%d w=%d]", System.currentTimeMillis() - t0, GameState.getByte("P", 0), GameState.getInt("aZ", 0), GameState.getInt("ba", 0), cx, cy, c2, r2, GameState.getByte("y", -1), GameState.getByte("A", -1), w()));
                    maxJump = Math.max(maxJump, Math.max(Math.abs(cx - lx), Math.abs(cy - ly)));
                    lx = cx; ly = cy; col = c2; row = r2;
                }
                sleep(5);
            }
            check("cham nguoi " + found + " tai " + fx + "," + fy + " khong lam khung nhin nhay (nhay toi da " + maxJump + ", w=" + w() + ")"
                    + (maxJump > 0 ? log.toString() : ""), maxJump == 0);
            if (++tries >= 4) break;
            tapWait(213, 60, 600);                         // chạm chỗ trống để bỏ chọn
        }
    }


    /** Đo số khung hình mỗi giây khi kéo liên tục ở các mức zoom (máy tính, chỉ để so sánh trước / sau). */
    static void fpsPan() {
        if (System.getProperty("tribes.big") != null) newCustom(5); else newCampaign();
        sleep(1500);
        for (float target : new float[] {1f, 2f, 2f / 3, 0.85f}) {
            for (int i = 0; i < 12 && Math.abs(vn.bolac.host.Camera.zoom() - target) > 0.04f; i++) {
                float z = vn.bolac.host.Camera.zoom();
                Touch.zoom(target / z > 1 ? Math.min(1.5f, target / z) : Math.max(0.67f, target / z), 213, 120);
                sleep(250);
            }
            sleep(500);
            int f0 = vn.bolac.host.Camera.extraFrames();
            long t0 = System.currentTimeMillis();
            Runnable work = () -> {
                int step = 0;
                long b = System.currentTimeMillis();
                while (System.currentTimeMillis() - b < 3000) {
                    float d = (step / 30) % 2 == 0 ? 2.5f : -2.5f;
                    Touch.pan(d, d * 0.6f);
                    step++;
                    sleep(8);
                }
                System.out.println("  dat  so lan keo " + step);
            };
            if (System.getProperty("tribes.prof") != null) profile("zoom " + target, work); else work.run();
            long ms = System.currentTimeMillis() - t0;
            int frames = vn.bolac.host.Camera.extraFrames() - f0;
            System.out.println("  dat  render " + vn.bolac.host.Wide.statRenders + "x " + vn.bolac.host.Wide.statRenderNs / 1000000 + "ms, blit " + vn.bolac.host.Wide.statBlits + "x " + vn.bolac.host.Wide.statBlitNs / 1000000 + "ms");
            System.out.println("  dat  luong game: ngoai Camera.sleep " + vn.bolac.host.Camera.statOutsideNs / 1000000 + "ms, trong sleep " + vn.bolac.host.Camera.statSleepNs / 1000000 + "ms (khung phu " + vn.bolac.host.Camera.statExtraNs / 1000000 + "ms)");
            vn.bolac.host.Camera.statOutsideNs = vn.bolac.host.Camera.statSleepNs = vn.bolac.host.Camera.statExtraNs = 0;
            System.out.println("  dat  paint " + Runtime2d.presents + "x: game " + Runtime2d.statPaintNs / 1000000 + "ms, hud+layout " + Runtime2d.statAfterNs / 1000000 + "ms, present " + Runtime2d.statPresentNs / 1000000 + "ms");
            Runtime2d.statPaintNs = Runtime2d.statAfterNs = Runtime2d.statPresentNs = 0; Runtime2d.presents = 0;
            vn.bolac.host.Wide.statRenders = vn.bolac.host.Wide.statBlits = 0; vn.bolac.host.Wide.statRenderNs = vn.bolac.host.Wide.statBlitNs = 0;
            if (target == 0.85f) {
                // chụm / xòe liên tục giữa 50% và 100%
                int zf0 = vn.bolac.host.Camera.extraFrames();
                long zt0 = System.currentTimeMillis();
                int zs = 0;
                while (System.currentTimeMillis() - zt0 < 3000) {
                    float phase = (zs / 25) % 2 == 0 ? 0.985f : 1.015f;
                    Touch.zoom(phase, 213, 120);
                    zs++;
                    sleep(16);
                }
                long zms = System.currentTimeMillis() - zt0;
                int zframes = vn.bolac.host.Camera.extraFrames() - zf0;
                System.out.println("  dat  chum/xoe " + zs + " lan, zoom cuoi " + String.format("%.2f", vn.bolac.host.Camera.zoom()) + ": " + zframes + " khung / " + zms + " ms = " + (zframes * 1000 / zms) + " fps");
            }
            System.out.println("  dat  zoom " + String.format("%.2f", vn.bolac.host.Camera.zoom()) + ": " + frames + " khung / " + ms + " ms = " + (frames * 1000 / ms) + " fps");
        }
    }


    /** Lấy mẫu ngăn xếp các luồng trong khi chạy "work" rồi in các hàm tốn nhiều thời gian nhất. */
    static void profile(String label, Runnable work) {
        final java.util.concurrent.ConcurrentHashMap<String, Integer> top = new java.util.concurrent.ConcurrentHashMap<>();
        final java.util.concurrent.ConcurrentHashMap<String, Integer> incl = new java.util.concurrent.ConcurrentHashMap<>();
        final boolean[] stop = {false};
        Thread t = new Thread(() -> {
            while (!stop[0]) {
                for (java.util.Map.Entry<Thread, StackTraceElement[]> e : Thread.getAllStackTraces().entrySet()) {
                    String n = e.getKey().getName();
                    if (!(n.equals("midp-events") || n.startsWith("Thread-") || n.contains("game"))) continue;
                    StackTraceElement[] st = e.getValue();
                    if (st.length == 0 || st[0].getMethodName().equals("sleep") || st[0].getMethodName().equals("wait")) continue;
                    String k = n + " " + st[0].getClassName() + "." + st[0].getMethodName() + ":" + st[0].getLineNumber();
                    top.merge(k, 1, Integer::sum);
                    java.util.HashSet<String> seen = new java.util.HashSet<>();
                    for (StackTraceElement f : st) {
                        String c = f.getClassName();
                        if (c.startsWith("vn.bolac") || c.length() <= 2) {
                            String m = n + " " + c + "." + f.getMethodName();
                            if (seen.add(m)) incl.merge(m, 1, Integer::sum);
                        }
                    }
                }
                try { Thread.sleep(4); } catch (InterruptedException ex) { return; }
            }
        });
        t.setDaemon(true);
        t.start();
        work.run();
        stop[0] = true;
        System.out.println("  dat  == " + label + " (tong mau, tung hang)");
        top.entrySet().stream().sorted((a, b) -> b.getValue() - a.getValue()).limit(8).forEach(en -> System.out.println("  dat  top " + en.getValue() + " " + en.getKey()));
        incl.entrySet().stream().sorted((a, b) -> b.getValue() - a.getValue()).limit(10).forEach(en -> System.out.println("  dat  incl " + en.getValue() + " " + en.getKey()));
    }


    /** Kéo liên tục khi thu nhỏ trên bản đồ rộng: ảnh chụp giữa chừng không được có vùng đen (ảnh ghép không phủ hết khung nhìn). */
    static void panCover() throws Exception {
        newCustom(5);
        sleep(1000);
        java.lang.reflect.Method tg = vn.bolac.host.Fog.class.getDeclaredMethod("toggleClear");
        tg.setAccessible(true);
        tg.invoke(null);
        for (int i = 0; i < 12 && vn.bolac.host.Camera.zoom() > 0.68f; i++) { Touch.zoom(0.7f, 213, 120); sleep(300); }
        sleep(800);
        vn.bolac.host.Wide.statUncovered = 0;
        File tmp = File.createTempFile("pancover", ".png");
        int bad = 0, shots = 0;
        float worst = 0;
        long t0 = System.currentTimeMillis();
        int step = 0;
        long nextShot = t0 + 150;
        while (System.currentTimeMillis() - t0 < 5000) {
            float d = (step / 60) % 2 == 0 ? 6f : -6f;
            Touch.pan(d, d * 0.5f);
            step++;
            sleep(8);
            if (System.currentTimeMillis() >= nextShot) {
                nextShot += 160;
                screen.shot(tmp);
                java.awt.image.BufferedImage img = javax.imageio.ImageIO.read(tmp);
                int black = 0, total = 0;
                for (int y = 80; y < img.getHeight() - 90; y += 2) {
                    for (int x = 120; x < img.getWidth() - 160; x += 2) {
                        total++;
                        if ((img.getRGB(x, y) & 0xFFFFFF) == 0) black++;
                    }
                }
                float frac = black / (float) total;
                worst = Math.max(worst, frac);
                if (frac > 0.002f) bad++;
                shots++;
            }
        }
        tmp.delete();
        int uncovered = vn.bolac.host.Wide.statUncovered;
        check("moi khung hinh khi keo deu co anh ghep phu het khung nhin (" + uncovered + " khung thieu)", uncovered <= 10);
        System.out.println("  dat  anh chup " + shots + ", co vung den " + bad + ", ty le den lon nhat " + worst + ", zoom " + vn.bolac.host.Camera.zoom());
        check("keo khi thu nho khong lo vung den (" + bad + "/" + shots + ")", bad == 0);
    }


    /** Khung hình dài nhất (khoảng cách giữa hai lần vẽ) khi chụm / xòe liên tục qua mức 100%. */
    static void zoomHitch() {
        if (System.getProperty("tribes.big") != null) newCustom(5); else newCampaign();
        sleep(1500);
        float[][] phases = {{0.985f, 30}, {1.015f, 30}, {1.02f, 40}, {0.98f, 40}};
        for (float[] ph : phases) {
            int last = Runtime2d.presents;
            long lastAt = System.currentTimeMillis(), worst = 0, over50 = 0;
            long end = System.currentTimeMillis() + 100;
            int steps = 0;
            long nextStep = System.currentTimeMillis();
            while (steps < ph[1] || System.currentTimeMillis() < end) {
                long now = System.currentTimeMillis();
                if (steps < ph[1] && now >= nextStep) {
                    Touch.zoom(ph[0], 213, 120);
                    steps++;
                    nextStep += 16;
                    end = now + 200;
                }
                int p = Runtime2d.presents;
                if (p != last) {
                    long gap = now - lastAt;
                    worst = Math.max(worst, gap);
                    if (gap > 50) { over50++; System.out.println("  dat    gap " + gap + "ms tai buoc " + steps + " zoom " + String.format("%.2f", vn.bolac.host.Camera.zoom())); }
                    last = p;
                    lastAt = now;
                }
                try { Thread.sleep(1); } catch (InterruptedException e) { return; }
            }
            System.out.println("  dat  chum x" + ph[0] + " (" + (int) ph[1] + " buoc) -> zoom " + String.format("%.2f", vn.bolac.host.Camera.zoom())
                    + ": khung dai nhat " + worst + " ms, so khung > 50 ms: " + over50);
            sleep(600);
        }
    }

    static void gestures() {
        final StringBuilder log = new StringBuilder();
        Gestures g = new Gestures(new Gestures.Sink() {
            @Override public void down(float x, float y) { log.append("xuong "); }
            @Override public void move(float x, float y) { log.append("keo "); }
            @Override public void up(float x, float y) { log.append("nhac "); }
            @Override public void cancel() { log.append("huy "); }
            @Override public void pan(float dx, float dy) { log.append("pan" + (int) dx + "," + (int) dy + " "); }
        });
        g.down(10, 10);
        g.move(f(20), f(10));
        g.up(20, 10);
        check("mot ngon: " + log, log.toString().equals("xuong keo nhac "));

        log.setLength(0);
        g.down(100, 100);
        g.pointerDown(f(100, 200), f(100, 100));
        g.move(f(110, 210), f(100, 100));
        g.pointerUp(f(110, 210), f(100, 100), 0);       // nhấc một ngón, còn một
        g.move(f(260), f(130));                          // ngón còn lại không được kéo hay chạm
        g.up(260, 130);
        check("hai ngon roi con mot: " + log, log.toString().equals("xuong huy pan10,0 "));

        log.setLength(0);
        g.down(0, 0);
        g.pointerDown(f(0, 100), f(0, 0));
        g.pointerDown(f(0, 100, 300), f(0, 0, 0));
        g.pointerUp(f(0, 100, 300), f(0, 0, 0), 0);     // nhấc ngón đầu, còn 100 và 300
        g.move(f(100, 300), f(0, 0));                    // đứng yên thì bản đồ không được nhảy
        g.up(100, 0);
        check("ba ngon nhac ngon dau: " + log, log.toString().equals("xuong huy pan0,0 "));

        log.setLength(0);
        g.down(5, 5);
        g.cancel();
        g.down(6, 6);
        g.up(6, 6);
        check("huy roi cham lai: " + log, log.toString().equals("xuong huy xuong nhac "));
    }

    private static float[] f(float... v) {
        return v;
    }

    // ------------------------------------------------------------------ nhạc

    static final class FakeVoice implements Clips.Voice {
        volatile boolean playing, released;
        @Override public void start() { playing = true; }
        @Override public void pause() { playing = false; }
        @Override public boolean isPlaying() { return playing; }
        @Override public void rewind() {}
        @Override public void volume(float level) {}
        @Override public void release() { released = true; playing = false; }
    }

    static void audio() throws Exception {
        Clips clips = new Clips();
        FakeVoice a = new FakeVoice();
        Clips.Clip ca = clips.add(a);
        ca.start(null);
        clips.pauseAll();
        check("xuong nen thi im", !a.playing);
        clips.resumeAll();
        check("quay lai thi phat tiep", a.playing);
        clips.pauseAll();
        ca.stop();
        clips.resumeAll();
        check("da dung luc o nen thi khong tu keu lai", !a.playing);
        clips.pauseAll();
        ca.start(null);
        check("bat nhac luc o nen thi chua keu", !a.playing);
        FakeVoice b = new FakeVoice();
        clips.add(b).start(null);
        check("doan moi tao luc o nen cung chua keu", !b.playing);
        clips.resumeAll();
        check("quay lai thi ca hai moi keu", a.playing && b.playing);

        final Clips many = new Clips();
        Thread closer = new Thread(() -> {
            for (int i = 0; i < 20000; i++) {
                Clips.Clip c = many.add(new FakeVoice());
                c.start(null);
                c.close();
            }
        });
        Thread toggler = new Thread(() -> {
            for (int i = 0; i < 20000; i++) {
                many.pauseAll();
                many.resumeAll();
            }
        });
        closer.setDaemon(true);
        toggler.setDaemon(true);
        closer.start();
        toggler.start();
        closer.join(20000);
        toggler.join(20000);
        check("dong nhac cung luc tam dung khong treo", !closer.isAlive() && !toggler.isAlive());
        check("dong het thi khong con doan nao", many.count() == 0);
    }

    /** Chạm kho lưu trực tiếp: xóa rồi không ghi, ghi hỏng, file hỏng. */
    static void store() throws Exception {
        write("kho", new byte[] {1, 2, 3});
        RecordStore.deleteRecordStore("kho");
        RecordStore.openRecordStore("kho", true).closeRecordStore();     // không ghi gì
        check("xoa roi khong ghi thi ban cu van con", read("kho").length == 3);
        File block = new File(save, "kho.rms.tmp");
        block.mkdir();
        boolean threw = false;
        try {
            write("kho", new byte[] {9});
        } catch (Exception e) {
            threw = true;
        }
        check("ghi hong thi bao loi", threw);
        check("ghi hong thi ban cu van con", read("kho").length == 3);
        block.delete();
        write("kho", new byte[] {7, 7});
        check("lan sau ghi lai duoc", read("kho").length == 2);
        Files.write(new File(save, "xau.rms").toPath(), new byte[] {127, -1, -1, -1, 0});
        boolean handled = false;
        try {
            RecordStore.openRecordStore("xau", true);
        } catch (javax.microedition.rms.RecordStoreException e) {
            handled = true;
        } catch (Throwable t) {
            System.out.println("  " + t);
        }
        check("file luu hong bao RecordStoreException", handled);
        for (byte[] bad : new byte[][] {{0, 0, 0, 1, -1, -1, -1, -1}, {0, 0, 0, 1, 127, -1, -1, -1}}) {
            Files.write(new File(save, "xau.rms").toPath(), bad);
            String got = "mo duoc";
            try {
                RecordStore.openRecordStore("xau", true);
            } catch (javax.microedition.rms.RecordStoreException e) {
                got = "loi dung kieu";
            } catch (Throwable t) {
                got = t.getClass().getName();
            }
            check("do dai ban ghi sai: " + got, got.equals("loi dung kieu"));
        }
    }

    private static void write(String name, byte[] data) throws Exception {
        try {
            RecordStore.deleteRecordStore(name);
        } catch (javax.microedition.rms.RecordStoreNotFoundException ignored) {
            // chưa có kho
        }
        RecordStore rs = RecordStore.openRecordStore(name, true);
        try {
            rs.addRecord(data, 0, data.length);
        } finally {
            rs.closeRecordStore();
        }
    }

    private static byte[] read(String name) throws Exception {
        RecordStore rs = RecordStore.openRecordStore(name, true);
        try {
            return rs.getNumRecords() == 0 ? new byte[0] : rs.getRecord(1);
        } finally {
            rs.closeRecordStore();
        }
    }

    /** Chọn từng ngôn ngữ trong danh sách không được làm hỏng game. */
    static void languageFrench() {
        toLanguage();
        tapWait(213, 117, 2000);                // français
        check("qua duoc man chon ngon ngu", q() != 14);
        tapWait(20, 224, 1500);
        check("toi menu chinh", q() == 0);
    }
}
