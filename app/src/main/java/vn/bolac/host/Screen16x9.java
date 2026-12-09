package vn.bolac.host;

/**
 * Cách đưa khung hình logic 426x240 lên màn hình thật mà vẫn nét và không méo.
 * Dùng chung cho app Android và công cụ chụp ảnh xem trước trên máy tính.
 */
public final class Screen16x9 {
    public static final int WIDTH = 426;
    public static final int HEIGHT = 240;
    /** Game được vẽ vào khung nét gấp RENDER lần (1278x720); phải khớp tools/make_font.py. */
    public static final int RENDER = 3;

    /** Làm mịn hình nhân vật, công trình, bản đồ khi phóng 3x (Scale3x): bớt răng cưa mà vẫn nét. */
    public static final boolean SMOOTH_SPRITES = !"0".equals(System.getProperty("tribes.smooth"));
    /** 1: Scale3x thuần; 2: Scale3x rồi trộn nửa màu ở viền chéo (mượt hơn). */
    public static final int SMOOTH_MODE = "1".equals(System.getProperty("tribes.smooth")) ? 1 : 2;

    /** Chỉnh màu nhẹ: 1.0 = giữ nguyên bản. */
    public static final float SATURATION = 1.10f;
    public static final float CONTRAST = 1.06f;

    private Screen16x9() {}

    /** Hệ số phóng đều hai chiều lớn nhất mà khung hình vẫn nằm trọn trong màn hình. */
    public static float scale(int screenW, int screenH) {
        return Math.min(screenW / (float) WIDTH, screenH / (float) HEIGHT);
    }

    /**
     * Số lần nhân điểm ảnh nguyên trước khi co mịn về đúng kích thước. Nhờ vậy ở hệ số lẻ
     * (1920x1080 = 4,5 lần) các điểm ảnh vẫn đều nhau mà cạnh không bị nhòe.
     */
    public static int prescale(float scale) {
        int nearest = Math.round(scale);
        if (Math.abs(scale - nearest) < 0.02f) return Math.max(1, nearest);
        return Math.max(1, Math.min(5, (int) Math.ceil(scale)));
    }

    /** Nhân mỗi điểm ảnh thành ô n x n; "out" phải đủ w*n*h*n phần tử. */
    public static void enlarge(int[] src, int w, int h, int n, int[] out) {
        int ow = w * n;
        for (int y = 0; y < h; y++) {
            int s = y * w, row = y * n * ow;
            int d = row;
            for (int x = 0; x < w; x++) {
                int c = src[s + x];
                for (int k = 0; k < n; k++) out[d++] = c;
            }
            for (int k = 1; k < n; k++) System.arraycopy(out, row, out, row + k * ow, ow);
        }
    }

    /** Ma trận màu 4x5 (cùng định dạng android.graphics.ColorMatrix) cho độ bão hòa và tương phản. */
    public static float[] colorMatrix() {
        float s = SATURATION, c = CONTRAST;
        float r = 0.213f * (1 - s), g = 0.715f * (1 - s), b = 0.072f * (1 - s);
        float t = 128f * (1 - c);
        return new float[] {
            (r + s) * c, g * c, b * c, 0, t,
            r * c, (g + s) * c, b * c, 0, t,
            r * c, g * c, (b + s) * c, 0, t,
            0, 0, 0, 1, 0};
    }
}
