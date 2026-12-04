package vn.bolac.host;

/**
 * Đếm ngón tay: một ngón chuyển thẳng cho Touch, từ hai ngón trở lên chỉ kéo bản đồ.
 * Nhận tọa độ màn hình logic; tách khỏi GameView để kiểm thử được trên máy tính.
 */
public final class Gestures {
    /** Nơi nhận thao tác (mặc định là Touch). */
    public interface Sink {
        void down(float x, float y);
        void move(float x, float y);
        void up(float x, float y);
        void cancel();
        void pan(float dx, float dy);
        /** Khoảng cách hai ngón đổi "factor" lần, tâm ở (x, y). */
        default void zoom(float factor, float x, float y) {}
    }

    private final Sink sink;
    private boolean several;           // đã có lúc đặt từ hai ngón: bỏ qua phần một ngón tới khi nhấc hết
    private float panX, panY, spread;

    public Gestures() {
        this(new Sink() {
            @Override public void down(float x, float y) { Touch.down(x, y); }
            @Override public void move(float x, float y) { Touch.move(x, y); }
            @Override public void up(float x, float y) { Touch.up(x, y); }
            @Override public void cancel() { Touch.cancel(); }
            @Override public void pan(float dx, float dy) { Touch.pan(dx, dy); }
            @Override public void zoom(float factor, float x, float y) { Touch.zoom(factor, x, y); }
        });
    }

    public Gestures(Sink sink) {
        this.sink = sink;
    }

    /** Ngón đầu tiên chạm xuống. */
    public void down(float x, float y) {
        several = false;
        sink.down(x, y);
    }

    /** Thêm một ngón; xs/ys là mọi ngón đang chạm. */
    public void pointerDown(float[] xs, float[] ys) {
        if (!several) sink.cancel();
        several = true;
        anchor(xs, ys, -1);
    }

    /** Nhấc một ngón (vẫn còn ngón khác); lifted là vị trí của nó trong xs/ys. */
    public void pointerUp(float[] xs, float[] ys, int lifted) {
        anchor(xs, ys, lifted);        // đổi mốc để bản đồ không nhảy khi đổi cặp ngón
    }

    public void move(float[] xs, float[] ys) {
        if (!several) {
            sink.move(xs[0], ys[0]);
        } else if (xs.length >= 2) {
            float x = (xs[0] + xs[1]) / 2, y = (ys[0] + ys[1]) / 2;
            sink.pan(x - panX, y - panY);
            panX = x;
            panY = y;
            float apart = distance(xs[0], ys[0], xs[1], ys[1]);
            // bỏ qua hai ngón quá sát nhau (tỉ lệ nhảy loạn)
            if (spread > 12 && apart > 12 && apart != spread) sink.zoom(apart / spread, x, y);
            spread = apart;
        }
    }

    /** Ngón cuối cùng nhấc lên. */
    public void up(float x, float y) {
        if (!several) sink.up(x, y);
    }

    public void cancel() {
        sink.cancel();
    }

    private static float distance(float x0, float y0, float x1, float y1) {
        return (float) Math.hypot(x1 - x0, y1 - y0);
    }

    /** Mốc kéo = giữa hai ngón đầu còn lại. */
    private void anchor(float[] xs, float[] ys, int skip) {
        float x = 0, y = 0;
        int n = 0, first = -1, second = -1;
        for (int i = 0; i < xs.length && n < 2; i++) {
            if (i == skip) continue;
            x += xs[i];
            y += ys[i];
            n++;
            if (first < 0) first = i;
            else second = i;
        }
        spread = second < 0 ? 0 : distance(xs[first], ys[first], xs[second], ys[second]);
        if (n == 0) return;
        panX = x / n;
        panY = y / n;
    }
}
