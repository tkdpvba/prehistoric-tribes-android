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
    }

    private final Sink sink;
    private boolean several;           // đã có lúc đặt từ hai ngón: bỏ qua phần một ngón tới khi nhấc hết
    private float panX, panY;

    public Gestures() {
        this(new Sink() {
            @Override public void down(float x, float y) { Touch.down(x, y); }
            @Override public void move(float x, float y) { Touch.move(x, y); }
            @Override public void up(float x, float y) { Touch.up(x, y); }
            @Override public void cancel() { Touch.cancel(); }
            @Override public void pan(float dx, float dy) { Touch.pan(dx, dy); }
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
        }
    }

    /** Ngón cuối cùng nhấc lên. */
    public void up(float x, float y) {
        if (!several) sink.up(x, y);
    }

    public void cancel() {
        sink.cancel();
    }

    /** Mốc kéo = giữa hai ngón đầu còn lại. */
    private void anchor(float[] xs, float[] ys, int skip) {
        float x = 0, y = 0;
        int n = 0;
        for (int i = 0; i < xs.length && n < 2; i++) {
            if (i == skip) continue;
            x += xs[i];
            y += ys[i];
            n++;
        }
        if (n == 0) return;
        panX = x / n;
        panY = y / n;
    }
}
