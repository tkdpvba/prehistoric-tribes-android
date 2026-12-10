package vn.bolac.host;

/**
 * Tự động lưu: cứ sau INTERVAL giây chơi (không tính lúc ở menu) và mỗi khi app bị đưa xuống nền.
 * Gọi đúng hàm lưu mà mục "lưu" của game dùng, nên ghi đè lên ô lưu đó.
 */
public final class Saver {
    public static final long INTERVAL = 30000;
    private static final long RETRY = 10000;

    private static long played, last;
    private static volatile boolean requested;
    private static volatile int saves;

    private Saver() {}

    /** Gọi trên luồng game ở mỗi nhịp. */
    static void tick() {
        long now = System.currentTimeMillis();
        long step = last == 0 ? 0 : Math.min(500, now - last);
        last = now;
        boolean playing = GameState.getByte("v", 0) == 1;
        if (playing) played += step;
        if (!requested && (!playing || played < INTERVAL)) return;
        boolean asked = requested;
        // đang chọn quân, mở bảng xây hay đặt công trình thì đợi xong rồi mới tự lưu
        if (!asked && GameState.getByte("w", 0) != 0) return;
        boolean failed = false;
        if ((playing || asked && inPauseMenu()) && canSave()) {
            if (!save()) failed = true;
        }
        if (failed) Hud.toast("Chưa lưu được ván chơi");
        played = failed ? INTERVAL - RETRY : 0;          // hỏng thì sớm thử lại
        requested = false;
    }

    /** Đang ở menu tạm dừng mở từ trong trận (chính là chỗ game cho bấm "lưu"). */
    private static boolean inPauseMenu() {
        int screen = GameState.getByte("Q", -1);
        return GameState.getByte("v", -1) == 0 && GameState.getByte("R", -1) == 28
                && (screen == 10 || screen == 11);
    }

    private static boolean canSave() {
        // u > 0: game đang đếm ngược để chuyển sang màn kết thúc, không lưu lúc này
        return GameState.getInt("c", -1) >= 0 && GameState.getByte("u", 0) == 0;
    }

    private static boolean save() {
        int slot = GameState.getByte("q", 0) < 7 ? 1 : 2;    // chiến dịch : tùy chỉnh
        if (!GameState.save(slot)) return false;
        if (!GameState.save(0)) return false;                 // ghi luôn thiết lập đi kèm
        saves++;
        return true;
    }

    public static int count() { return saves; }

    /** Từ luồng giao diện khi app sắp bị đưa xuống nền: nhờ luồng game lưu và chờ một chút. */
    static void saveNow() {
        if (GameState.getByte("v", 0) != 1 && !inPauseMenu()) return;
        requested = true;
        long end = System.currentTimeMillis() + 400;
        while (requested && System.currentTimeMillis() < end) {
            try { Thread.sleep(10); } catch (InterruptedException e) { return; }
        }
        javax.microedition.rms.RecordStore.flush(1500);     // app sắp bị đưa xuống nền: chờ ghi nền xong
    }
}
