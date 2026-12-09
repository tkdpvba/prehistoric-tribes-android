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
}
