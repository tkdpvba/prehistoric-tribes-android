package vn.bolac.host;

import java.util.ArrayDeque;
import javax.microedition.lcdui.Canvas;
import javax.microedition.lcdui.Displayable;
import javax.microedition.lcdui.Graphics;
import javax.microedition.lcdui.Image;
import javax.microedition.midlet.MIDlet;

/**
 * Trạng thái chung của lớp tương thích: kích thước màn hình logic, màn hình đang hiển thị
 * và một luồng sự kiện duy nhất (vẽ + phím), giống mô hình luồng của MIDP.
 */
public final class Runtime2d {
    public static volatile Host host;
    private static volatile int width = 320;
    private static volatile int height = 240;

    private static final Object lock = new Object();
    private static final ArrayDeque<Runnable> queue = new ArrayDeque<Runnable>();
    private static volatile Displayable current;
    private static boolean repaintPending;
    private static volatile boolean running;
    private static volatile boolean paused;
    private static boolean midletPaused;           // chỉ dùng trên luồng sự kiện
    private static Thread eventThread;
    private static Image screen;
    private static MIDlet midlet;
    private static volatile Throwable lastError;
    /** Số khung hình đã đưa ra màn hình (để đo độ trễ khi kiểm thử). */
    public static volatile int presents;
    public static volatile long statPaintNs, statAfterNs, statPresentNs;

    private Runtime2d() {}

    public static void start(Host h, String midletClass, int w, int h2) throws Exception {
        host = h;
        width = w;
        height = h2;
        screen = Image.createImage(w, h2);
        running = true;
        paused = false;
        eventThread = new Thread(new Runnable() {
            @Override public void run() { eventLoop(); }
        }, "midp-events");
        eventThread.start();
        midlet = (MIDlet) Class.forName(midletClass).getDeclaredConstructor().newInstance();
        post(new Runnable() {
            @Override public void run() { midlet.hostStart(); }
        });
    }

    public static int width() { return width; }
    public static int height() { return height; }
    public static Displayable current() { return current; }
    public static MIDlet midlet() { return midlet; }
    public static Throwable lastError() { return lastError; }

    public static void setCurrent(Displayable d) {
        current = d;
        requestRepaint(d);
    }

    public static void requestRepaint(Displayable d) {
        synchronized (lock) {
            if (d != current) return;
            repaintPending = true;
            lock.notifyAll();
        }
    }

    public static void post(Runnable r) {
        synchronized (lock) {
            queue.add(r);
            lock.notifyAll();
        }
    }

    public static void key(final int code, final boolean down) {
        post(new Runnable() {
            @Override public void run() {
                Displayable d = current;
                if (System.getProperty("tribes.keylog") != null) {        // dùng cho kiểm thử
                    System.out.println("phim " + code + (down ? " xuong" : " len") + " @"
                            + GameState.getByte("y", -1) + "," + GameState.getByte("A", -1));
                }
                if (d instanceof Canvas) ((Canvas) d).hostKey(code, down);
            }
        });
    }

    /**
     * pause() và resume() đổi cờ ngay trên luồng gọi rồi mới xếp việc vào hàng đợi, nên gọi sát nhau
     * (khóa / mở màn hình liên tục) vẫn chạy đúng thứ tự và không kẹt ở trạng thái tạm dừng.
     */
    public static void pause() {
        Saver.saveNow();
        synchronized (lock) {
            if (paused) return;
            paused = true;
        }
        post(new Runnable() {
            @Override public void run() {
                // Chỉ báo cho game khi màn chơi đã dựng xong. Lúc còn ở màn logo, startApp() gọi lại
                // sẽ tạo thêm một luồng game thứ hai.
                if (midlet != null && gameReady()) {
                    midlet.hostPause();
                    midletPaused = true;
                }
            }
        });
    }

    public static void resume() {
        synchronized (lock) {
            if (!paused) return;
            paused = false;
            lock.notifyAll();
        }
        post(new Runnable() {
            @Override public void run() {
                if (midletPaused) {
                    midletPaused = false;
                    midlet.hostStart();
                }
                requestRepaint(current);
            }
        });
    }

    private static boolean gameReady() {
        Displayable d = current;
        return d != null && d.getClass().getName().equals("f");
    }

    public static void stop() {
        running = false;
        synchronized (lock) { lock.notifyAll(); }
    }

    private static void eventLoop() {
        while (running) {
            Runnable task;
            boolean paint = false;
            synchronized (lock) {
                while (running && queue.isEmpty() && !(repaintPending && !paused)) {
                    try { lock.wait(); } catch (InterruptedException e) { return; }
                }
                task = queue.poll();
                if (task == null && repaintPending && !paused) {
                    repaintPending = false;
                    paint = true;
                }
            }
            try {
                if (task != null) task.run();
                else if (paint) paintNow();
            } catch (Throwable t) {
                lastError = t;
                t.printStackTrace();
            }
        }
    }

    private static void paintNow() {
        Displayable d = current;
        if (!(d instanceof Canvas)) return;
        Graphics g = screen.getGraphics();
        long t0 = System.nanoTime();
        ((Canvas) d).hostPaint(g);
        long t1 = System.nanoTime();
        Text.painted();
        Touch.presented(screen.hostPixels());
        Image view = Layout.afterPaint(screen);
        long t2 = System.nanoTime();
        host.present(view.hostPixels(), width * view.hostScale(), height * view.hostScale());
        long t3 = System.nanoTime();
        statPaintNs += t1 - t0;
        statAfterNs += t2 - t1;
        statPresentNs += t3 - t2;
        presents++;
    }
}
