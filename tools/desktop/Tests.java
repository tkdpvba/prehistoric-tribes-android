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
        if (name.equals("store") || name.equals("gestures") || name.equals("audio")) {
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
        tapWait(411, 64, 1500);                 // bánh răng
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
        tapWait(383, 64, 800);
        check("nut toc do: x" + speed + " -> x" + GameState.modSpeed(), GameState.modSpeed() != speed);
        for (int i = 0; i < 3; i++) tapWait(383, 64, 500);
        check("quay het vong ve x" + speed, GameState.modSpeed() == speed);
        tapWait(411, 133, 1500);
        check("nut ban do mo man ban do (v=" + v() + " Q=" + q() + ")", playing() == false || v() != 1);
        Touch.back();
        sleep(1500);
        check("quay lai tran", playing());
        tapWait(411, 64, 1500);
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

    static int age(int id) { return GameState.getBytes("e")[1414 + id]; }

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
        all.add(measure(tag + " mo cai dat", 411, 64, () -> v() == 0));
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
        Touch.zoom(0.1f, 213, 120);
        sleep(500);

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
        byte[] e = GameState.getBytes("e");
        int n = 0;
        for (int q = 1; q <= 30; q++) if (e[8383 + q] > 0 && e[8566 + q] > 0) n++;
        return n;
    }

    /** Ảnh bảng xây khi có đủ 12 loại công trình (để xem chữ có tràn không). */
    static void panel12() {
        newCampaign();
        sleep(800);
        tapWait(15, 104, 800);
        byte[] r = GameState.getBytes("r");
        for (int i = 0; i < 12; i++) r[i] = (byte) i;
        GameState.setByte("ar", 12);
        for (int i : new int[] {0, 3, 9, 5}) {
            GameState.setByte("as", i);
            sleep(400);
            snap("panel" + i);
        }
    }

    static int countAlive() {
        byte[] e = GameState.getBytes("e");
        int n = 0;
        for (int id = 1; id <= 100; id++) if (e[1919 + id] > 0) n++;
        return n;
    }

    static void spawnMany(int each) {
        pressKey(48, 600);                               // mở menu hack
        for (int i = 0; i < each / 5; i++) {
            tapWait(213, 22 + 19 * 5 + 9, 400);          // thêm 5 dân ta
            tapWait(213, 22 + 19 * 6 + 9, 400);          // thêm 5 dân địch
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

    /** Chạm vào ô bản đồ (cột, hàng tuyệt đối). */
    static void tapTile(int col, int row) {
        int top = GameState.getInt("ba", 22) - GameState.getByte("ax", 0);
        int x = (col - GameState.getByte("I", 0)) * 22 + 11 - vn.bolac.host.Camera.offsetX();
        int y = top + (row - GameState.getByte("K", 0)) * 16 + 8 - vn.bolac.host.Camera.offsetY();
        tapWait(x, y, 700);
    }

    /** Gây ra một lời thoại trong trận: sai một đứa trẻ đi làm. */
    static boolean childTalk() {
        byte[] e = GameState.getBytes("e");
        int child = -1, building = -1;
        for (int id = 1; id <= 50; id++) {
            if (e[1919 + id] > 0 && child < 0) child = id;
        }
        if (child > 0) e[1414 + child] = 6;              // biến thành trẻ con
        StringBuilder all = new StringBuilder();
        for (int q = 1; q <= 30; q++) {
            if (e[8383 + q] > 0 && e[8505 + q] > 0) {
                all.append(q).append(':').append(e[8749 + q]).append(' ');
                if (building < 0) building = q;
            }
        }
        System.out.println("  dat  cong trinh " + all);
        System.out.println("  dat  tre " + child + " bep " + building);
        if (child < 0 || building < 0) return false;
        tapTile(e[child], e[101 + child]);
        tapTile(e[8383 + building] + 1, e[8444 + building] + 1);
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

    static byte[] snapshot(int id) {
        byte[] e = GameState.getBytes("e");
        byte[] out = new byte[99];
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
        byte[] e = GameState.getBytes("e");
        int hut = -1;
        for (int q = 1; q <= 30 && hut < 0; q++) {
            if (e[8383 + q] > 0 && e[8505 + q] > 0) hut = q;
        }
        e[8749 + hut] = (byte) type;
        e[9115 + hut] = 1;
        return hut;
    }


    /** Tìm một ô có tài nguyên (cây, đá...) gần (x, y) mà giao việc được: trả về {x, y}. */
    static int[] findWork(int id) {
        byte[][] map = GameState.getByteTable("c");
        byte[] e = GameState.getBytes("e");
        int x0 = e[id], y0 = e[101 + id];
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
        byte[] e = GameState.getBytes("e");
        StringBuilder who = new StringBuilder();
        for (int id = 1; id <= 50; id++) {
            if (e[1919 + id] > 0) {
                who.append(id).append(":tuoi").append(e[1414 + id]).append(",vk").append(e[6565 + id])
                        .append(",hd").append(e[2828 + id]).append(' ');
            }
        }
        System.out.println("  dat  dan " + who);
        // người 4 đã có rìu đá: không được gọi đi; 1, 2 có gậy: cũng không
        e[6565 + 4] = 3;
        e[6565 + 1] = 0;
        e[6565 + 2] = 0;
        // người 3: giao một việc trước (khai thác ô gần nhất)
        int[] work = findWork(3);
        System.out.println("  dat  viec cho nguoi 3: " + Arrays.toString(work));
        tapTile(e[3], e[101 + 3]);
        GameState.setByte("y", work[0] - GameState.getByte("I", 0));
        GameState.setByte("A", work[1] - GameState.getByte("K", 0));
        pressKey(-5, 900);
        pressKey(-7, 600);
        GameState.setSpeed(5);
        sleep(3000);
        GameState.setSpeed(1);
        int job = e[2828 + 3], jobTarget = e[4747 + 3];
        System.out.println("  dat  nguoi 3 truoc: hanh dong " + job + " dich " + e[3131 + 3] + ","
                + e[3232 + 3] + " o " + jobTarget + " w=" + w());
        check("nguoi 3 dang lam viec", job != 69 && jobTarget != 0);

        long start = System.nanoTime();
        tap(411, 104);
        sleep(300);
        System.out.println("  dat  bam nut sau " + (System.nanoTime() - start) / 1000000 + " ms: "
                + vn.bolac.host.Hud.lastToast());
        int going = 0;
        StringBuilder list = new StringBuilder();
        for (int id = 1; id <= 50; id++) {
            if (e[1919 + id] > 0 && e[2828 + id] == 49) {
                going++;
                list.append(id).append(' ');
            }
        }
        check("chi 2 nguoi di lay (kho co 2 riu): " + list, going == 2);
        check("nguoi da co riu da / gay khong bi goi",
                e[2828 + 4] != 49 && e[2828 + 1] != 49 && e[2828 + 2] != 49);
        check("nguoi 3 (dang lam viec) duoc goi di", e[2828 + 3] == 49);
        check("nguoi lon tay khong duoc goi truoc", going > 0);
        snap("arms-go");
        GameState.setSpeed(5);
        boolean ok = waitFor(() -> GameState.getBytes("e")[6565 + 3] == 5
                && GameState.getBytes("e")[2828 + 3] != 49, 60000);
        sleep(2500);
        GameState.setSpeed(1);
        System.out.println("  dat  nguoi 3 sau: vk " + e[6565 + 3] + " hanh dong " + e[2828 + 3]
                + " dich " + e[3131 + 3] + "," + e[3232 + 3] + " o " + e[4747 + 3]
                + "; kho riu " + a[0][10]);
        check("nguoi 3 lay duoc riu tomahawk", ok && e[6565 + 3] == 5);
        check("kho con 0 riu (moi nguoi lay 1)", a[0][10] == 0);
        check("nguoi 3 quay lai dung viec cu (dich " + work[0] + "," + work[1] + ")",
                e[3131 + 3] == work[0] && e[3232 + 3] == work[1] && e[2828 + 3] != 69);
        snap("arms-back");
        tap(411, 104);
        sleep(300);
        check("bam lai khi kho het: khong goi them (" + vn.bolac.host.Hud.lastToast() + ")",
                countAction(49) == 0);
    }

    static int countAction(int action) {
        byte[] e = GameState.getBytes("e");
        int n = 0;
        for (int id = 1; id <= 50; id++) if (e[1919 + id] > 0 && e[2828 + id] == action) n++;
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
        check("khong thu nho qua x1: " + vn.bolac.host.Camera.zoom(),
                Math.abs(vn.bolac.host.Camera.zoom() - 1f) < 0.01f);
        snap("2-zoomout");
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
        byte[] e = GameState.getBytes("e");
        int hut = -1;
        for (int q = 1; q <= 30 && hut < 0; q++) {
            if (e[8383 + q] > 0 && e[8505 + q] > 0) hut = q;
        }
        check("co cong trinh de thu (" + hut + ")", hut > 0);
        e[8749 + hut] = 0;
        e[9115 + hut] = 1;
        byte[][][] orders = orders();
        orders[0][0][11] = (byte) hut;
        sleep(500);
        GameState.setByte("y", e[8383 + hut] - GameState.getByte("I", 0));
        GameState.setByte("A", e[8444 + hut] - GameState.getByte("K", 0));
        pressKey(-5, 1500);
        snap("5-forge");
        System.out.println("  nut lo ren: " + Hud.describe() + " " + GameState.describe());
        int[] plus = button("plus");
        check("lo ren co nut +", plus != null);
        if (plus != null) {
            for (int i = 0; i < 3; i++) tapWait(plus[0], plus[1], 500);
            check("bam + ba lan thi dat 3 (" + GameState.getBytes("s")[0] + ")",
                    GameState.getBytes("s")[0] == 3 && orders[0][0][0] == 3);
            int[] minus = button("minus");
            tapWait(minus[0], minus[1], 500);
            check("bam - thi con 2", GameState.getBytes("s")[0] == 2);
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
        tapWait(213, 22 + 19 * 3 + 9, 800);     // thêm vũ khí (menu nằm giữa màn hình)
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
        tapWait(213, 22 + 19 * 4 + 9, 800);     // max máu, sức mạnh
        e = GameState.getBytes("e");
        check("nguoi chon duoc max (mau " + e[6767 + 3] + ", danh " + e[1616 + 3] + ")",
                e[1616 + 3] == 15 && e[1919 + 3] == e[6767 + 3] && e[6767 + 3] >= 90);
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

    static byte[][][] orders() {
        try {
            for (java.lang.reflect.Field f : Runtime2d.current().getClass().getDeclaredFields()) {
                if (f.getName().equals("a") && f.getType() == byte[][][].class) {
                    f.setAccessible(true);
                    return (byte[][][]) f.get(Runtime2d.current());
                }
            }
        } catch (IllegalAccessException ex) {
            throw new IllegalStateException(ex);
        }
        return null;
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
