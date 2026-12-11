package vn.bolac.host;

import java.util.ArrayList;
import java.util.concurrent.ConcurrentLinkedDeque;
import javax.microedition.lcdui.Displayable;

/**
 * Đổi thao tác chạm (tọa độ màn hình logic 426x240) thành phím và trạng thái mà game hiểu.
 *  - chạm: đặt con trỏ vào ô đó rồi bấm phím 5; chạm nút trên màn hình: làm việc của nút;
 *  - kéo một ngón trên bản đồ: dời camera (mượt, xem Camera);
 *  - giữ một chút rồi kéo: quét chọn bằng chế độ chọn vùng sẵn có của game;
 *  - giữ lâu ô dân số ở góc trên trái: mở menu hack.
 * Mọi thay đổi trạng thái game chạy trên luồng game qua frame() (vá thay Thread.yield trong f.h()).
 */
public final class Touch {
    private static final int UP = -1, DOWN = -2, LEFT = -3, RIGHT = -4, FIRE = -5, SOFT_OK = -6,
            SOFT_BACK = -7;
    private static final int KEY_ZERO = 48, KEY_MAP = 121;
    // Gợi ý phím ở thanh dưới {x từ, x đến, mã}: phím 7 và 9 (nhóm quân đã lưu).
    private static final int[][] HINTS = {{186, 215, 118}, {215, 246, 110}};
    private static final int[] HINT_ALERT = {115, 150, 114};     // chỉ hiện khi có thông báo

    // mã lệnh của thanh lệnh trong game
    private static final int CMD_BUILD = 10, CMD_RALLY = 11, CMD_ALARM = 12, CMD_RALLY_OFF = 14,
            CMD_ALARM_OFF = 15;

    private static final int TILE_W = 22, TILE_H = 16;
    private static final int SLOP = 6;                 // xê dịch tối đa vẫn tính là chạm
    private static final long HOLD_SELECT = 350;       // giữ lâu hơn rồi kéo = quét chọn
    private static final long HOLD_SECRET = 800;       // giữ ô dân số để mở menu hack
    private static final int ARROW = 0xFFE9F100;       // màu hai mũi tên chỉ mục đang chọn

    /** Một bước chạy trên luồng game; trả về false = chưa xong, thử lại ở nhịp sau. */
    private interface Step {
        boolean run();
    }

    private static final ConcurrentLinkedDeque<Step> steps = new ConcurrentLinkedDeque<Step>();
    private static final ArrayList<Step> followUps = new ArrayList<Step>();   // của bước đang chạy
    private static volatile Thread runner;
    private static int waited;
    private static volatile int tick;                  // số nhịp game đã qua (đếm ở frame())
    private static volatile int[] frame;

    private static int downX, downY;
    private static float lastX, lastY, speedX, speedY;
    private static long downAt, lastAt;
    private static boolean pressed, dragging, selecting, armed, secretDone;
    private static int heldKey, grabX, grabY;
    private static Zone zone = Zone.NONE;
    private static Hud.Button button;
    private static volatile int targetX, targetY;
    private static volatile boolean moveTarget;

    private enum Zone { NONE, MAP, GHOST, MENU, BAR, BUTTON, SECRET }

    private Touch() {}

    /**
     * Cho game xử lý một phím ngay trên luồng game, không chờ nhịp sau.
     *
     * Game gốc chỉ nhận một phím mỗi nhịp (120 ms) và đọc nó ở f.h(): khi đang ở thanh lệnh
     * (w = 2, 4) gọi ae(), còn lại gọi V() rồi k(); sau đó xóa cờ "đang có phím" (o) và, nếu phím
     * đã nhả, xóa trạng thái phím bằng i(). Hàm này làm đúng các bước đó, nên một chuỗi phím
     * (mở thanh lệnh, chọn lệnh, bấm) xong trong một lần thay vì 8-10 nhịp (khoảng 1 giây).
     * Trả về false nếu chưa làm được (không ở trong trận, hoặc đang có phím thật chưa xử lý).
     */
    static boolean keyNow(int code) {
        Displayable d = Runtime2d.current();
        if (!(d instanceof javax.microedition.lcdui.Canvas) || !inGameCanvas()
                || GameState.getByte("v", 0) != 1 || GameState.getBoolean("o", false)
                || GameState.getBoolean("n", false)) {
            return false;
        }
        javax.microedition.lcdui.Canvas canvas = (javax.microedition.lcdui.Canvas) d;
        if (System.getProperty("tribes.keylog") != null) {            // dùng cho kiểm thử
            System.out.println("phim " + code + " xuong @" + GameState.getByte("y", -1) + ","
                    + GameState.getByte("A", -1));
        }
        canvas.hostKey(code, true);
        canvas.hostKey(code, false);
        if (GameState.getByte("v", 0) == 1 && GameState.getByte("i", -1) != 0) {
            int mode = GameState.getByte("w", 0);
            if (mode == 2 || mode == 4) {
                GameState.call("ae");
            } else {
                GameState.call("V");
                GameState.call("k");
            }
        }
        GameState.setBoolean("o", false);
        if (GameState.getBoolean("p", false)) {
            GameState.setBoolean("p", false);
            GameState.call("i");
        }
        Camera.redraw();
        return true;
    }

    static void presented(int[] pixels) {
        frame = pixels;
    }

    // ------------------------------------------------------------------ luồng game

    /** Được game gọi một lần mỗi nhịp (thay cho Thread.yield). */
    /** Chỉ dùng khi kiểm thử: chạy trên luồng game ở mỗi nhịp (null khi chơi thật). */
    public static volatile Runnable tickHook;

    public static void frame() {
        Thread.yield();
        tick++;
        Runnable hook = tickHook;
        if (hook != null) hook.run();
        Arms.tick();
        BigMap.tick();
        Difficulty.tick();
        poll();
        applyDrag();
        Camera.apply();
        Saver.tick();
        if (!runSteps() && ++waited > 25) {           // game không phản hồi như mong đợi
            steps.clear();
            waited = 0;
        }
    }

    /**
     * Chạy các bước đang chờ cho tới khi gặp bước phải đợi game. Gọi ở đầu mỗi nhịp và cả lúc
     * game nghỉ giữa hai nhịp (Camera.sleep), nên chạm được xử lý sau vài mili giây.
     * Trả về false nếu còn bước đang đợi.
     */
    static boolean runSteps() {
        for (int guard = 0; guard < 32; guard++) {
            Step step = steps.peek();
            if (step == null) return true;
            runner = Thread.currentThread();
            boolean done = step.run();
            runner = null;
            if (!done) return false;
            steps.poll();
            // việc do bước này sinh ra (bấm phím...) chạy ngay, không xếp sau lần chạm kế tiếp
            for (int i = followUps.size() - 1; i >= 0; i--) steps.addFirst(followUps.get(i));
            followUps.clear();
            waited = 0;
        }
        return false;
    }

    /** Theo dõi thời gian giữ ngón tay. */
    static synchronized void poll() {
        if (!pressed || dragging) return;
        long held = System.currentTimeMillis() - downAt;
        if (zone == Zone.MAP && !armed && held >= HOLD_SELECT && GameState.getByte("w", 0) <= 1) {
            armed = true;
            Hud.ring(downX, downY);
        } else if (zone == Zone.SECRET && !secretDone && held >= HOLD_SECRET) {
            secretDone = true;
            press(KEY_ZERO);
        }
    }

    /**
     * Dời con trỏ / bóng công trình / cờ theo ngón tay. Gọi cả lúc game nghỉ giữa hai nhịp
     * (Camera.sleep), và vẽ lại ngay khi đổi ô, nên bóng bám theo ngón tay thay vì nhảy theo nhịp
     * 120 ms của game. Vị trí vẫn theo từng ô bản đồ, đúng như chỗ sẽ xây.
     */
    static void applyDrag() {
        if (!moveTarget) return;
        moveTarget = false;
        int oldX = GameState.getByte("y", 0), oldY = GameState.getByte("A", 0);
        setCursor(targetX, targetY);
        if (GameState.getByte("y", 0) != oldX || GameState.getByte("A", 0) != oldY) Camera.redraw();
    }

    private static void setCursor(int x, int y) {
        // khóa Camera: Wide đổi tạm camera của game khi dựng các lượt thu nhỏ, không đọc / ghi xen vào đó
        synchronized (Camera.class) {
            setCursorLocked(x, y);
        }
    }

    private static void setCursorLocked(int x, int y) {
        int visW = GameState.getByte("O", 21), visH = GameState.getByte("P", 14);
        int mapW = GameState.getShort("c", 0), mapH = GameState.getShort("d", 0);
        int top = Camera.MAP_TOP;
        float z = Camera.zoom();
        // ô trên toàn bản đồ ở chỗ ngón tay chạm
        int gx = clamp((int) ((Camera.originX() + x / z) / TILE_W), 0, Math.max(0, mapW - 1));
        int gy = clamp((int) ((Camera.originY() + (y - top) / z) / TILE_H), 0, Math.max(0, mapH - 2));
        int camX = GameState.getByte("I", 0), camY = GameState.getByte("K", 0);
        int newX = camX, newY = camY;
        if (gx < camX || gx >= camX + visW) newX = clamp(gx - visW / 2, 0, Math.max(0, mapW - visW));
        if (gy < camY || gy >= camY + visH) newY = clamp(gy - visH / 2, 0, Math.max(0, mapH - 1 - visH));
        if (newX != camX || newY != camY) {
            // đang thu nhỏ: ô chạm nằm ngoài vùng 21 x 14 của game, dời vùng đó tới chỗ chạm
            Camera.moveGame(newX, newY);
        }
        GameState.setByte("y", gx - newX);
        GameState.setByte("A", gy - newY);
    }

    // ------------------------------------------------------------------ gửi phím

    private static void once(final Runnable action) {
        add(new Step() {
            @Override public boolean run() {
                action.run();
                return true;
            }
        });
    }

    private static void add(Step step) {
        Camera.wake();
        if (Thread.currentThread() == runner) followUps.add(step);
        else steps.add(step);
    }

    /** Chờ game chạy qua một nhịp (cho các thao tác cần game xử lý ở giữa). */
    private static void nextTick() {
        add(new Step() {
            int start = -1;
            @Override public boolean run() {
                if (start < 0) start = tick;
                return tick != start;
            }
        });
    }

    /**
     * Bấm và nhả một phím. Trong trận: game xử lý ngay (keyNow). Ở menu: nhấn ở nhịp này, nhả ở
     * nhịp sau, như phím thật.
     */
    private static void tapKey(final int code) {
        add(new Step() {
            @Override public boolean run() {
                if (inGameCanvas() && GameState.getByte("v", 0) == 1) {
                    if (keyNow(code)) return true;
                    if (GameState.getBoolean("o", false)) return false;   // phím thật chưa xử lý
                }
                Runtime2d.key(code, true);
                nextTick();
                once(new Runnable() {
                    @Override public void run() { Runtime2d.key(code, false); }
                });
                return true;
            }
        });
    }

    private static boolean inGameCanvas() {
        Displayable d = Runtime2d.current();
        return d != null && d.getClass().getName().equals("f");
    }

    /** Gửi một phím; trên màn logo (chưa có vòng lặp game) thì gửi thẳng. */
    public static void press(int code) {
        if (inGameCanvas()) {
            tapKey(code);
        } else {
            Runtime2d.key(code, true);
            Runtime2d.key(code, false);
        }
    }

    /** Nút Back của Android: giống phím mềm phải (đóng / quay lại / mở menu). */
    public static void back() {
        if (GameState.modOpen()) press(KEY_ZERO);
        else if (BuildPanel.shown()) closeCommands();
        else press(SOFT_BACK);
    }

    // ------------------------------------------------------------------ một ngón

    private static volatile long touchedAt;

    /** Người chơi vừa chạm / nhấc tay trong "ms" mili giây qua. */
    static boolean touchedWithin(long ms) {
        return System.currentTimeMillis() - touchedAt < ms;
    }

    public static synchronized void down(float fx, float fy) {
        touchedAt = System.currentTimeMillis();
        Camera.wake();
        int x = (int) fx, y = (int) fy;
        downX = x;
        downY = y;
        lastX = fx;
        lastY = fy;
        speedX = speedY = 0;
        downAt = lastAt = System.currentTimeMillis();
        pressed = true;
        dragging = selecting = armed = secretDone = false;
        heldKey = 0;
        button = null;
        zone = Zone.MENU;
        Camera.stop();
        if (!inGameCanvas() || GameState.modOpen()) return;

        button = Hud.hit(x, y);
        if (button != null) {
            zone = Zone.BUTTON;
            Hud.press(button);
            return;
        }
        if (GameState.getByte("v", 0) != 1 || BuildPanel.shown()) {
            if (BuildPanel.shown()) zone = Zone.NONE;      // chỉ các nút trên bảng xây nhận chạm
            return;
        }

        int top = GameState.getInt("ba", 22), bottom = Math.max(22, GameState.getInt("aZ", 22));
        int mode = GameState.getByte("w", 0);
        if (y < top && x < 52) {
            // ô dân số, hoặc ảnh người đang chọn (thanh trên đổi thành bảng thông tin khi chọn một
            // người): giữ lâu để mở menu hack, nên chọn một người vẫn mở được
            zone = Zone.SECRET;
        } else if (y >= Runtime2d.height() - bottom) {
            zone = Zone.BAR;
            if (mode <= 1 && y >= Runtime2d.height() - 22) {
                for (int[] hint : HINTS) {
                    if (x >= hint[0] && x < hint[1]) heldKey = hint[2];
                }
                if (bottom > 22 && x >= HINT_ALERT[0] && x < HINT_ALERT[1]) heldKey = HINT_ALERT[2];
                // giữ lâu = gán nhóm, như phím thật
                if (heldKey != 0) Runtime2d.key(heldKey, true);
            }
        } else if (y >= top) {
            zone = Zone.MAP;
            if (mode == 3) {                            // nắm vào bóng công trình để kéo nó đi
                int[] box = Hud.ghost();
                if (x >= box[0] - 8 && x < box[0] + box[2] + 8
                        && y >= box[1] - 8 && y < box[1] + box[3] + 8) {
                    zone = Zone.GHOST;
                    grabX = box[0] + box[2] / 2 - x;
                    grabY = box[1] + box[3] / 2 - y;
                }
            }
        } else {
            zone = Zone.NONE;
        }
    }

    public static synchronized void move(float fx, float fy) {
        if (!pressed) return;
        Camera.wake();
        int x = (int) fx, y = (int) fy;
        if (!dragging) {
            if (Math.abs(x - downX) <= SLOP && Math.abs(y - downY) <= SLOP) return;
            poll();
            dragging = true;
            selecting = zone == Zone.MAP && armed;
            if (selecting) startSelect();
        }
        long now = System.currentTimeMillis();
        if (zone == Zone.MAP && !selecting) {
            float dx = fx - lastX, dy = fy - lastY, dt = Math.max(8, now - lastAt);
            Camera.drag(dx, dy);
            speedX = speedX * 0.4f + dx / dt * 0.6f;
            speedY = speedY * 0.4f + dy / dt * 0.6f;
        } else if (zone == Zone.MAP) {
            targetX = x;
            targetY = y;
            Hud.ring(-1, 0);
            if (steps.isEmpty()) moveTarget = true;
        } else if (zone == Zone.GHOST) {
            targetX = x + grabX;
            targetY = y + grabY;
            moveTarget = true;
        } else if (zone == Zone.MENU) {
            if (!swipeMenu(x, y)) return;              // giữ mốc cũ cho tới khi đủ một nấc
        }
        lastX = fx;
        lastY = fy;
        lastAt = now;
    }

    public static synchronized void up(float fx, float fy) {
        touchedAt = System.currentTimeMillis();
        Camera.wake();
        if (!pressed) return;
        int x = (int) fx, y = (int) fy;
        pressed = false;
        Hud.press(null);
        Hud.ring(-1, 0);
        if (heldKey != 0) {
            Runtime2d.key(heldKey, false);
        } else if (zone == Zone.BUTTON) {
            if (button.contains(x, y)) act(button.id);
        } else if (zone == Zone.SECRET) {
            // chạm ngắn vào ô dân số không làm gì
        } else if (!dragging) {
            tap(x, y);
        } else if (selecting) {
            endSelect(x, y);
        } else if (zone == Zone.MAP && System.currentTimeMillis() - lastAt < 80) {
            Camera.fling(speedX, speedY);
        }
    }

    /** Hủy thao tác đang làm (ví dụ khi đặt thêm ngón thứ hai). */
    public static synchronized void cancel() {
        if (!pressed) return;
        pressed = false;
        Hud.press(null);
        Hud.ring(-1, 0);
        if (heldKey != 0) Runtime2d.key(heldKey, false);
        if (selecting) endSelect((int) lastX, (int) lastY);
    }

    /** Dời camera theo hai ngón (vẫn dùng được như trước); dx, dy là quãng ngón tay đi. */
    public static void pan(float dx, float dy) {
        if (!inGameCanvas() || GameState.getByte("v", 0) != 1) return;
        Camera.drag(dx, dy);
    }

    /** Chụm / xòe hai ngón quanh điểm (x, y): thu nhỏ / phóng to bản đồ. */
    public static void zoom(float factor, float x, float y) {
        if (!inGameCanvas() || GameState.getByte("v", 0) != 1) return;
        Camera.pinch(factor, x, y);
    }

    // ------------------------------------------------------------------ quét chọn

    private static void startSelect() {
        final int sx = downX, sy = downY;
        once(new Runnable() {
            @Override public void run() {
                setCursor(sx, sy);
                GameState.setInt("F", 4);               // bước kế của game sẽ bật chọn vùng
                GameState.setBoolean("t", true);
            }
        });
        nextTick();
        once(new Runnable() {
            @Override public void run() { setCursor(targetX, targetY); }
        });
        targetX = downX;
        targetY = downY;
    }

    private static void endSelect(final int x, final int y) {
        once(new Runnable() {
            @Override public void run() { setCursor(x, y); }
        });
        nextTick();
        once(new Runnable() {
            @Override public void run() {
                if (GameState.getBoolean("u", false)) GameState.setBoolean("i", true);
            }
        });
    }

    // ------------------------------------------------------------------ nút trên màn hình

    private static void act(int id) {
        int screen = GameState.getByte("Q", -1);
        boolean menu = GameState.getByte("v", 0) != 1;
        if (id >= Hud.PICK) {
            pick(id - Hud.PICK);
            return;
        }
        switch (id) {
            case Hud.BUILD_OK:
                press(FIRE);
                break;
            case Hud.BUILD_CANCEL:
                closeCommands();
                break;
            case Hud.PLUS:
                press(UP);
                break;
            case Hud.MINUS:
                press(DOWN);
                break;
            case Hud.OK:
                press(menu && (screen == 17 || screen == 18) ? FIRE : SOFT_OK);
                break;
            case Hud.MENU:
            case Hud.NEXT:
                press(SOFT_OK);
                break;
            case Hud.CANCEL:
            case Hud.PLACE_CANCEL:
                if (!menu && GameState.getByte("w", 0) == 3) cancelPlacement();
                else press(SOFT_BACK);
                break;
            case Hud.LEFT:
                press(LEFT);
                break;
            case Hud.RIGHT:
                press(RIGHT);
                break;
            case Hud.PLACE_OK:
                place();
                break;
            case Hud.GEAR:
                clearSelection();
                tapKey(SOFT_BACK);
                break;
            case Hud.SPEED:
                nextSpeed();
                break;
            case Hud.BUILD:
                command(CMD_BUILD, CMD_BUILD);
                break;
            case Hud.RALLY:
                command(CMD_RALLY, CMD_RALLY_OFF);
                break;
            case Hud.ALARM:
                command(CMD_ALARM, CMD_ALARM_OFF);
                break;
            case Hud.INFO:
                once(new Runnable() {
                    @Override public void run() { nextInfo(); }
                });
                break;
            case Hud.MINI: {
                float[] at = Minimap.toMap(downX, downY, Runtime2d.width(), Minimap.panelTop());
                if (at != null) Camera.jumpTo(at[0], at[1]);
                break;
            }
            case Hud.MAP:
                Minimap.cycle();
                Hud.toast(Minimap.levelName());
                break;
            case Hud.ARMS:
                armAll();
                break;
            default:
                break;
        }
    }

    /** Hủy đặt công trình / chọn vị trí: thoát hẳn, không quay lại thanh lệnh. */
    private static void cancelPlacement() {
        closeCommands();
    }

    /** Lùi (phím mềm phải) cho tới khi game về chế độ thường; làm ngay trong một bước. */
    private static boolean backToNormal() {
        for (int i = 0; i < 5 && GameState.getByte("w", 0) >= 2; i++) {
            if (!keyNow(SOFT_BACK)) return false;
        }
        return GameState.getByte("w", 0) < 2;
    }

    /** Đóng thanh lệnh / bảng xây / chế độ chọn vị trí, không để lộ thanh lệnh cũ. */
    private static void closeCommands() {
        if (!steps.isEmpty()) return;
        add(new Step() {
            @Override public boolean run() {
                if (GameState.getByte("v", 0) != 1) return true;
                return backToNormal();
            }
        });
    }

    /**
     * Xác nhận đặt công trình / cờ. Đặt được thì game quay về bảng chọn công trình: đóng luôn để
     * về màn chơi. Chỗ không hợp lệ thì game vẫn ở chế độ đặt, để người chơi dời bóng hoặc hủy.
     */
    private static void place() {
        add(new Step() {
            @Override public boolean run() {
                if (GameState.getByte("v", 0) != 1 || GameState.getByte("w", 0) != 3) return true;
                if (!keyNow(FIRE)) return !GameState.getBoolean("o", false);
                if (GameState.getByte("w", 0) == 3) return true;      // chỗ không đặt được
                backToNormal();
                return true;
            }
        });
    }

    /** Chọn một ô trên bảng xây dựng. */
    private static void pick(final int index) {
        once(new Runnable() {
            @Override public void run() {
                GameState.setByte("as", index);
                GameState.call("ai");
            }
        });
    }

    /** Nút "Toàn dân lấy vũ khí" (xem Arms). */
    private static void armAll() {
        if (!steps.isEmpty()) return;
        add(new Step() {
            @Override public boolean run() {
                if (GameState.getByte("v", 0) != 1) return true;
                if (GameState.getBoolean("o", false)) return false;     // phím thật chưa xử lý
                if (GameState.getByte("w", 0) >= 2) backToNormal();
                Hud.toast(Arms.call());
                Camera.redraw();
                return true;
            }
        });
    }

    private static void nextSpeed() {
        int now = GameState.modSpeed();
        GameState.setSpeed(now < 2 ? 2 : now < 5 ? 5 : now < 10 ? 10 : 1);
    }

    private static void nextInfo() {
        int next = (GameState.getByte("aq", 0) + 1) % 3;
        GameState.setByte("aq", next);
        GameState.setBoolean("P", true);
        Hud.toast(next == 0 ? "Tin: Tất Cả" : next == 1 ? "Tin: Đã Chọn" : "Tin: Không Có");
    }

    /** Đang chọn quân thì bỏ chọn và chờ game về trạng thái thường. */
    private static void clearSelection() {
        add(new Step() {
            int tries;
            @Override public boolean run() {
                if (GameState.getByte("w", 0) != 1) return true;
                if (tries++ < 3) keyNow(SOFT_BACK);
                return GameState.getByte("w", 0) != 1;
            }
        });
    }

    /**
     * Làm một lệnh của thanh lệnh chỉ bằng một lần chạm: bỏ chọn, mở thanh lệnh, chọn đúng lệnh,
     * bấm. Tất cả chạy trong một bước trên luồng game (keyNow), nên không thấy thanh lệnh cũ và
     * không phải chờ nhiều nhịp.
     */
    private static void command(final int code, final int other) {
        if (!steps.isEmpty()) return;
        add(new Step() {
            int tries;
            @Override public boolean run() {
                if (GameState.getByte("v", 0) != 1) return true;
                if (GameState.getBoolean("o", false)) return false;     // phím thật chưa xử lý
                if (GameState.getByte("w", 0) == 1) keyNow(SOFT_BACK);
                if (GameState.getByte("w", 0) == 3) backToNormal();
                if (GameState.getByte("w", 0) == 0) keyNow(SOFT_OK);
                if (GameState.getByte("w", 0) != 2 || GameState.getBooleans("a")[6]) {
                    if (tries++ < 3) return false;                    // thử lại ở nhịp sau
                    Hud.toast("Lệnh này chưa dùng được");
                    return true;
                }
                short[] commands = GameState.getWords("r");
                int count = GameState.getByte("ar", 0);
                for (int i = 0; commands != null && i < count; i++) {
                    if (commands[i] == code || commands[i] == other) {
                        GameState.setByte("as", i);
                        GameState.call("ai");
                        keyNow(FIRE);
                        // giải tán tập hợp / báo động xong game vẫn để thanh lệnh mở: đóng lại
                        if (code != CMD_BUILD && GameState.getByte("w", 0) == 2
                                && !GameState.getBoolean("S", false)) {
                            backToNormal();
                        }
                        return true;
                    }
                }
                Hud.toast("Lệnh này chưa dùng được");
                backToNormal();
                return true;
            }
        });
    }

    /** Đặt thẳng mục đang chọn của thanh lệnh rồi bấm chọn (chạy trên luồng game). */
    private static void choose(int index) {
        GameState.setByte("as", index);
        GameState.call("ai");
        tapKey(FIRE);
    }

    // ------------------------------------------------------------------ chạm

    private static void tap(final int x, final int y) {
        if (!inGameCanvas()) {
            press(FIRE);
        } else if (GameState.modOpen()) {
            tapMod(x, y);
        } else if (GameState.getByte("v", 0) != 1) {
            tapMenu(x, y);
        } else if (zone == Zone.BAR) {
            tapBar(x, y);
        } else if (zone == Zone.MAP) {
            tapMap(x, y);
        }
    }

    private static void tapMap(final int x, final int y) {
        if (GameState.getByte("w", 0) == 2) return;
        once(new Runnable() {
            @Override public void run() {
                setCursor(x, y);
                // đang đặt công trình: chạm chỉ dời bóng, xây hay hủy bằng hai nút ✓ ✗
                if (GameState.getByte("w", 0) != 3) tapKey(FIRE);
            }
        });
    }

    private static void tapBar(int x, int y) {
        if (GameState.getByte("w", 0) == 2) tapCommand(x);
    }

    /** Mục "index" của thanh lệnh là một loại vũ khí ở lò rèn (chỉnh được số lượng). */
    static boolean adjustable(int index) {
        short[] codes = GameState.getWords("r"), entities = GameState.getWords("e");
        int building = GameState.getInt("q", -1);
        boolean[] modes = GameState.getBooleans("a");
        if (codes == null || entities == null || modes == null || !modes[2] || modes[6]) return false;
        if (building <= 0 || EntityLayout.map(8749) + building >= entities.length || entities[EntityLayout.map(8749) + building] != 0) {
            return false;                                     // 0 = lò rèn (kho vũ khí)
        }
        return index >= 0 && index < GameState.getByte("av", 0) && codes[index] >= 0
                && codes[index] < 6;
    }

    /** Thanh lệnh: các biểu tượng canh giữa, cách nhau 34 điểm; chạm là chọn luôn. */
    private static void tapCommand(int x) {
        int count = GameState.getByte("ar", 0);
        int shown = Math.min(count, GameState.getInt("aV", count));
        if (shown <= 0) return;
        double first = Runtime2d.width() / 2.0 - (shown - 1) * 34.25 / 2;
        int slot = (int) Math.round((x - first) / 34.25);
        if (slot < 0 || slot >= shown) return;
        final int index = GameState.getInt("aW", 0) + slot;
        if (index >= count) return;
        once(new Runnable() {
            @Override public void run() {
                // vũ khí ở lò rèn: chỉ chọn, số lượng chỉnh bằng nút + −
                if (adjustable(index)) pick(index);
                else choose(index);
            }
        });
    }

    private static void tapMenu(int x, int y) {
        int screen = GameState.getByte("Q", -1);
        int w = Runtime2d.width();
        if (screen == 27) {                            // "Đã tạm dừng": chạm đâu cũng chơi tiếp
            press(SOFT_OK);
            return;
        }
        if (screen == 17 || screen == 18) {            // cốt truyện, hội thoại: chạm để đi tiếp
            press(FIRE);
            return;
        }
        if (screen == BigMap.MENU_SCREEN && Hud.bigMapRow(y)) {   // hàng "Vùng Đất Rộng" thêm vào
            BigMap.choose(true);
            pickMapRow(BigMap.MENU_BASE_ROW);
            return;
        }
        int arrow = arrowRow();
        if (arrow < 0) return;
        if (x < 130 || x >= w - 130) return;
        if (screen == BigMap.MENU_SCREEN) BigMap.choose(false);
        int delta = Math.round((y - arrow) / 20f);
        if (delta == 0) {
            if (x < 156) press(LEFT);
            else if (x >= w - 156) press(RIGHT);
            else press(FIRE);
        } else if (hasText(arrow + delta * 20)) {
            selectRow(delta);
        }
    }

    /** Nhảy thẳng tới mục được chạm (không đi qua từng mục) rồi chọn. */
    private static void selectRow(final int delta) {
        once(new Runnable() {
            @Override public void run() {
                int count = GameState.getInt("ab", 0);
                int index = GameState.getInt("Z", 0) + delta;
                // màn tùy chọn trong trận: các dòng lẻ là giá trị, dòng chẵn là tên mục
                if (GameState.getByte("Q", -1) == 12) index = index / 2 * 2 + 1;
                if (index < 0 || index >= count) return;
                GameState.setInt("Z", index);
                GameState.setBoolean("H", true);
                tapKey(FIRE);
            }
        });
    }

    /** Chọn thẳng mục thứ "index" của menu đang mở rồi bấm chọn. */
    private static void pickMapRow(final int index) {
        once(new Runnable() {
            @Override public void run() {
                if (index >= GameState.getInt("ab", 0)) return;
                GameState.setInt("Z", index);
                GameState.setBoolean("H", true);
                tapKey(FIRE);
            }
        });
    }

    /** Vuốt trên menu; trả về true khi đã đi đủ một nấc. */
    private static boolean swipeMenu(int x, int y) {
        float dx = x - lastX, dy = y - lastY;
        if (Math.abs(dy) >= 20 && Math.abs(dy) >= Math.abs(dx)) {
            press(dy > 0 ? UP : DOWN);                 // vuốt lên = xem tiếp phía dưới
        } else if (Math.abs(dx) >= 30) {
            press(dx > 0 ? LEFT : RIGHT);
        } else {
            return false;
        }
        return true;
    }

    /** Màu của điểm logic trên khung hình vừa vẽ. */
    private static int pixel(int[] px, int x, int y) {
        int s = Screen16x9.RENDER;
        return px[(y * s + 1) * Runtime2d.width() * s + x * s + 1];
    }

    /** Tâm theo chiều dọc của dòng đang chọn (tìm theo màu mũi tên trên khung hình), -1 nếu không có. */
    static int arrowRow() {
        int[] px = frame;
        if (px == null) return -1;
        int w = Runtime2d.width(), top = Integer.MAX_VALUE, bottom = -1;
        for (int y = 40; y < 210; y++) {
            for (int x = 120; x < w - 120; x++) {
                if (near(pixel(px, x, y), ARROW)) {
                    top = Math.min(top, y);
                    bottom = Math.max(bottom, y);
                }
            }
        }
        return bottom < 0 || bottom - top > 12 ? -1 : (top + bottom) / 2 + 4;
    }

    /** So màu có dung sai: bộ giải mã ảnh mỗi máy có thể lệch vài đơn vị. */
    private static boolean near(int a, int b) {
        return Math.abs(((a >> 16) & 0xFF) - ((b >> 16) & 0xFF)) <= 10
                && Math.abs(((a >> 8) & 0xFF) - ((b >> 8) & 0xFF)) <= 10
                && Math.abs((a & 0xFF) - (b & 0xFF)) <= 10;
    }

    private static boolean hasText(int centre) {
        int[] px = frame;
        int w = Runtime2d.width(), count = 0;
        for (int y = Math.max(0, centre - 7); y < Math.min(Runtime2d.height(), centre + 7); y++) {
            for (int x = 160; x < w - 160; x++) if (pixel(px, x, y) == 0xFFFFFFFF) count++;
        }
        return count > 8;
    }

    /** Menu hack: chạm một dòng là làm luôn, chạm ra ngoài là đóng. */
    private static void tapMod(int x, int y) {
        int row = ModMenu.rowAt(x, y);
        if (row >= 0) {
            ModMenu.select(row);
            press(FIRE);
        } else if (ModMenu.outside(x, y)) {
            press(KEY_ZERO);
        }
    }

    private static int clamp(int v, int lo, int hi) {
        return Math.max(lo, Math.min(hi, v));
    }

    /** Lệnh thử của bài chạy trên máy ảo (MainActivity, chỉ bản debug). */
    public static void debugCommand(final String what) {
        once(new Runnable() {
            @Override public void run() {
                if (GameState.getByte("v", 0) != 1) return;
                if (what.equals("win")) {
                    GameState.setByte("u", 1);          // bộ đếm kết thúc thắng của game (f.j)
                } else if (what.equals("talk")) {
                    short[] e = GameState.getWords("e");
                    short[][] tribe = GameState.getShortTable("a");
                    int chief = tribe == null ? 0 : tribe[0][17];
                    if (e != null && chief > 0 && chief <= EntityLayout.NP) e[EntityLayout.map(1414) + chief] = 6;   // trưởng tộc hóa trẻ con
                }
            }
        });
    }

    /** Dùng cho kiểm thử: chạy một việc trên luồng game. */
    public static void onGame(Runnable work) {
        once(work);
    }

    /** Dùng cho kiểm thử: còn bước nào chờ luồng game xử lý không. */
    public static boolean idle() {
        return steps.isEmpty();
    }
}
