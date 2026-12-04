import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.PrintStream;
import java.nio.file.Files;
import java.util.Arrays;
import java.util.function.BooleanSupplier;
import javax.microedition.rms.RecordStore;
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
        tapWait(411, 38, 1500);                 // bánh răng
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
        tapWait(383, 38, 800);
        check("nut toc do: x" + speed + " -> x" + GameState.modSpeed(), GameState.modSpeed() != speed);
        for (int i = 0; i < 3; i++) tapWait(383, 38, 500);
        check("quay het vong ve x" + speed, GameState.modSpeed() == speed);
        tapWait(411, 104, 1500);
        check("nut ban do mo man ban do (v=" + v() + " Q=" + q() + ")", playing() == false || v() != 1);
        Touch.back();
        sleep(1500);
        check("quay lai tran", playing());
        tapWait(411, 38, 1500);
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
        int before = resource(5);
        tapWait(120, 4 + 19 * 3 + 9, 800);      // thêm vũ khí
        check("them 10 vu khi: " + before + " -> " + resource(5), resource(5) == before + 10);
        GameState.setByte("k", 3);
        tapWait(120, 4 + 19 * 4 + 9, 800);      // max máu, sức mạnh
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
