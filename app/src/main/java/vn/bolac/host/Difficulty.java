package vn.bolac.host;

import java.lang.reflect.Field;

/**
 * Độ khó của máy ở Map 1 (bản đồ rộng): Dễ, Khó (như game gốc) hoặc Siêu khó. Chỉ đổi kho tài nguyên của
 * phe địch theo thời gian, không đụng tới AI của game:
 *  - Dễ: kho địch bị giữ ở mức thấp nên khó xây và rèn vũ khí;
 *  - Khó: để nguyên;
 *  - Siêu khó: kho địch được cộng đều tài nguyên nên xây, rèn, nuôi quân rất nhanh.
 * Chọn trong menu hack ("Độ Khó Địch").
 */
final class Difficulty {
    static final int EASY = 0, HARD = 1, SUPER = 2;
    private static final int PERIOD = 10, EASY_CAP = 120, SUPER_GAIN = 50, MAX_STORE = 30000;
    private static volatile int level = HARD;
    private static int ticks;
    private static Field storeField;

    private Difficulty() {}

    static int level() { return level; }

    static void cycle() { level = (level + 1) % 3; }

    static String name() { return level == EASY ? "Dễ" : level == HARD ? "Khó" : "Siêu Khó"; }

    /** Gọi mỗi nhịp game. */
    static void tick() {
        if (level == HARD || !BigMap.active() || GameState.getByte("v", 0) != 1) return;
        if (++ticks % PERIOD != 0) return;
        short[][] store = tribeStore();
        if (store == null || store.length < 2) return;
        for (int i = 0; i < 5 && i < store[1].length; i++) {
            if (level == EASY) store[1][i] = (short) Math.min(store[1][i], EASY_CAP);
            else store[1][i] = (short) Math.min(MAX_STORE, store[1][i] + SUPER_GAIN);
        }
    }

    /** Kho tài nguyên hai phe của lớp mô phỏng (b.a: short[phe][...]). */
    private static short[][] tribeStore() {
        try {
            Object canvas = Runtime2d.current();
            if (canvas == null) return null;
            Class<?> sim = Class.forName("b");
            Object world = null;
            for (Field f : canvas.getClass().getDeclaredFields()) {
                if (f.getType() == sim) {
                    f.setAccessible(true);
                    world = f.get(canvas);
                    break;
                }
            }
            if (world == null) return null;
            if (storeField == null) {
                for (Field f : sim.getDeclaredFields()) {
                    if (f.getName().equals("a") && f.getType() == short[][].class) {
                        f.setAccessible(true);
                        storeField = f;
                    }
                }
            }
            return storeField == null ? null : (short[][]) storeField.get(world);
        } catch (ReflectiveOperationException e) {
            return null;
        }
    }
}
