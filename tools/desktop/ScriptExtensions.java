import vn.bolac.host.Touch;

/**
 * Lệnh kịch bản cảm ứng: tap:<x>:<y>  drag:<x0>:<y0>:<x1>:<y1>  pan:<dx>:<dy>  back
 * pause / resume: giả lập app bị đưa xuống nền rồi mở lại.
 * Tọa độ tính trên màn hình logic (426x240).
 */
final class ScriptExtensions {
    static void run(String[] c) throws Exception {
        if (c[0].equals("tap")) {
            int x = n(c[1]), y = n(c[2]);
            Touch.down(x, y);
            Thread.sleep(80);
            Touch.up(x, y);
        } else if (c[0].equals("drag")) {
            int x0 = n(c[1]), y0 = n(c[2]), x1 = n(c[3]), y1 = n(c[4]);
            Touch.down(x0, y0);
            for (int i = 1; i <= 10; i++) {
                Thread.sleep(60);
                Touch.move(x0 + (x1 - x0) * i / 10, y0 + (y1 - y0) * i / 10);
            }
            Thread.sleep(300);
            Touch.up(x1, y1);
        } else if (c[0].equals("pan")) {
            for (int i = 0; i < 10; i++) {
                Touch.pan(n(c[1]) / 10, n(c[2]) / 10);
                Thread.sleep(60);
            }
        } else if (c[0].equals("pause")) {
            vn.bolac.host.Runtime2d.pause();
        } else if (c[0].equals("resume")) {
            vn.bolac.host.Runtime2d.resume();
        } else if (c[0].equals("back")) {
            Touch.back();
        } else {
            throw new IllegalArgumentException("lenh la: " + c[0]);
        }
        Thread.sleep(500);
    }

    private static int n(String s) {
        return Integer.parseInt(s);
    }
}
