package vn.bolac.host;

/**
 * Bố cục bảng thực thể của game (mảng short dùng chung cho người, công trình, thú / vật, danh sách việc).
 * Bản gốc: thuộc tính K của người id ở e[K * 101 + id], của công trình ở e[8383 + j * 61 + id], của thú / vật ở
 * e[9359 + a * 22 + n], rồi 5 khối 50 ô từ 9733. Bản mở rộng đổi bước 101 -> P_STRIDE và 61 -> B_STRIDE để chứa
 * nhiều người / công trình hơn (xem docs/MO_RONG_GIOI_HAN.md). {@link #map} đổi một hằng chỉ số của bản gốc sang
 * bản mới; công cụ tools/widen/Restride.java dùng đúng hàm này để vá mã game, nên host và mã game luôn khớp nhau.
 */
public final class EntityLayout {
    private EntityLayout() {}

    // Bố cục gốc
    public static final int OLD_P = 101, OLD_B = 61, OLD_A = 22;
    public static final int OLD_RB = 8383, OLD_RA = 9359, OLD_RC = 9733, OLD_SIZE = 9983;
    public static final int P_ATTRS = 83, B_ATTRS = 16, A_ATTRS = 17;

    // Bố cục mới: người id 0..P_STRIDE-1, công trình id 0..B_STRIDE-1
    public static final int P_STRIDE = 141, B_STRIDE = 91;     // (khi chạy kiểm thử bố cục gốc, xem OLD, các hằng này không dùng)
    public static final int RB = P_ATTRS * P_STRIDE;
    public static final int RA = RB + B_ATTRS * B_STRIDE;
    public static final int RC = RA + A_ATTRS * OLD_A;
    public static final int SIZE = RC + (OLD_SIZE - OLD_RC);

    /** Số người tối đa mỗi phe mà bố cục chứa được (mảng theo số người dùng cỡ này); công trình tương tự. */
    public static final int NP_MAX = (P_STRIDE - 1) / 2, NB_MAX = (B_STRIDE - 1) / 2;
    /**
     * Số người / công trình tối đa mỗi phe ĐANG DÙNG (mã game đọc hai trường này thay cho 50 / 30 ở các chỗ là giới hạn
     * số người, xem tools/widen/idrules.txt). Bản gốc 50 / 30; bản đồ mới đặt lớn hơn. Mã người: phe ta 1..NP, phe địch
     * NP+1..2NP.
     */
    public static final int NPM = NP_MAX, NBM = NB_MAX;
    public static volatile int NP = Integer.getInteger("tribes.np", 50), NB = Integer.getInteger("tribes.nb", 30);
    private static final boolean FORCED_NB = Integer.getInteger("tribes.nb") != null;
    /** Số công trình mỗi phe ở bản đồ rộng (đặt 30 để tắt phần mở rộng). */
    /** Độ dời của dải mã vật thể / mã đặc biệt so với bản gốc: 2*(NB-30). */
    public static int shift() { return 2 * (NB - 30); }
    public static volatile int BIG_NB = Integer.getInteger("tribes.bignb", NB_MAX);

    /** Hằng chỉ số của bản gốc (thuộc tính + một mã cụ thể nếu có) sang bản mới. */
    /** Chỉ dùng khi kiểm thử với jar dựng bằng --old-layout (java -Dtribes.layout=old): giữ nguyên bố cục gốc. */
    private static final boolean OLD = "old".equals(System.getProperty("tribes.layout"));

    public static int map(int c) {
        if (c < 0 || OLD) return c;
        if (c < OLD_RB) return (c / OLD_P) * P_STRIDE + c % OLD_P;
        if (c < OLD_RA) {
            int d = c - OLD_RB;
            return RB + (d / OLD_B) * B_STRIDE + d % OLD_B;
        }
        if (c < OLD_RC) return RA + (c - OLD_RA);
        return RC + (c - OLD_RC);
    }

    /**
     * Bảng "cơ sở thuộc tính" của game (f.b, đọc từ tệp tài nguyên): các giá trị tăng dần 0 ... 9983 là cơ sở của từng
     * thuộc tính trong bảng thực thể. Mã game gọi hàm này ngay sau khi đọc xong để đổi sang bố cục mới.
     */
    public static void fixBases(short[] table) {
        for (int i = 0; i < table.length; i++) {
            int old = table[i];
            table[i] = (short) map(old);
            if (old == OLD_SIZE) break;
        }
    }

    /** Chỉ số thuộc tính K của người (K = hằng gốc / 101): ví dụ person(19) là máu. */
    public static int person(int k) { return k * P_STRIDE; }

    /** Chỉ số thuộc tính j của công trình (j = (hằng gốc - 8383) / 61). */
    public static int building(int j) { return RB + j * B_STRIDE; }

    /**
     * Bảng phân loại mã ô của game (tệp dữ liệu "/a", mục 89 / 90 / 92): khoảng mã người, khoảng mã thú, độ lệch chỉ số thú và
     * sức chứa mỗi phe. Dữ liệu gốc ứng với 50 người / 30 công trình; ghi đè theo NP, NB hiện tại. Gọi sau khi nạp bảng.
     * Mã người phe ta 1..NP, phe địch NP+1..2NP, thú 2NP+1..2NP+22.
     */
    public static void applyTables(Object canvas) {
        if (canvas == null) return;
        try {
            short[] t = null, idx = null;
            for (java.lang.reflect.Field f : canvas.getClass().getDeclaredFields()) {
                if (java.lang.reflect.Modifier.isStatic(f.getModifiers()) || f.getType() != short[].class) continue;
                f.setAccessible(true);
                if (f.getName().equals("a_w")) t = (short[]) f.get(canvas);
                else if (f.getName().equals("a")) idx = (short[]) f.get(canvas);
            }
            if (t == null || idx == null) return;
            int np = NP;
            int b89 = idx[89], b90 = idx[90], b92 = idx[92];
            t[b89 + 1] = 1;                     // danh mục 1 = người: thấp nhất
            t[b89 + 8] = (short) (2 * np);      //                      cao nhất
            t[b89 + 5] = (short) (2 * np + 1);  // danh mục 5 = thú
            t[b89 + 12] = (short) (2 * np + 22);
            t[b90 + 7 + 5] = (short) -(2 * np + 1);
            t[b92 + 1] = (short) np;            // sức chứa mỗi phe: người
            int nb = NB, sh = 2 * (nb - 30);    // công trình: ta -1..-nb, địch -(nb+1)..-2nb; dải vật thể và mã đặc biệt dời xuống sh
            t[b89 + 2] = (short) -(2 * nb);     // danh mục 2 = công trình
            t[b89 + 3] = (short) (-110 - sh);   // danh mục 3 = vật thể
            t[b89 + 10] = (short) -(2 * nb + 1);
            t[b89 + 4] = (short) (-125 - sh);   // danh mục 4
            t[b89 + 11] = (short) (-124 - sh);
            t[b89 + 6] = (short) (-128 - sh);   // danh mục 6 (mọi mã)
            t[b90 + 7 + 3] = (short) -(2 * nb + 1);
            t[b90 + 7 + 4] = (short) (-124 - sh);
            t[b92 + 2] = (short) nb;            // sức chứa mỗi phe: công trình
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Số người mỗi phe ở bản đồ rộng; các bản đồ cũ giữ 50. (Kiểm thử có thể ép số khác bằng -Dtribes.np.) */
    public static final int BIG_NP = NP_MAX;
    private static final boolean FORCED = Integer.getInteger("tribes.np") != null;

    /** Chọn giới hạn theo bản đồ sắp nạp (gọi trước khi game dựng màn / nạp bản lưu). */
    public static void selectMap(Object canvas, boolean big, int nb) {
        if (!FORCED) NP = big ? BIG_NP : 50;
        if (!FORCED_NB) NB = big ? nb : 30;
        applyTables(canvas);
    }
}
