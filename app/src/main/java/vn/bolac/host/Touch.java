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
    private static final long HOLD_SECRET = 1500;      // giữ ô dân số để mở menu hack
    private static final int ARROW = 0xFFE9F100;       // màu hai mũi tên chỉ mục đang chọn

    /** Một bước chạy trên luồng game; trả về false = chưa xong, thử lại ở nhịp sau. */
    private interface Step {
        boolean run();
    }

    private static final ConcurrentLinkedDeque<Step> steps = new ConcurrentLinkedDeque<Step>();
    private static final ArrayList<Step> followUps = new ArrayList<Step>();   // của bước đang chạy
    private static volatile Thread runner;
    private static int waited;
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

    static void presented(int[] pixels) {
        frame = pixels;
    }

    // ------------------------------------------------------------------ luồng game

    /** Được game gọi một lần mỗi nhịp (thay cho Thread.yield). */
    public static void frame() {
        Thread.yield();
        poll();
        applyDrag();
        Camera.apply();
        Saver.tick();
        Step step = steps.peek();
        if (step != null) {
            runner = Thread.currentThread();
            boolean done = step.run();
            runner = null;
            if (done) {
                steps.poll();
                // việc do bước này sinh ra (bấm phím...) chạy ngay, không xếp sau lần chạm kế tiếp
                for (int i = followUps.size() - 1; i >= 0; i--) steps.addFirst(followUps.get(i));
                followUps.clear();
                waited = 0;
            } else if (++waited > 25) {                // game không phản hồi như mong đợi
                steps.clear();
                waited = 0;
            }
        }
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

    private static void applyDrag() {
        if (!moveTarget) return;
        moveTarget = false;
        setCursor(targetX, targetY);
    }

    private static void setCursor(int x, int y) {
        int visW = GameState.getByte("O", 21), visH = GameState.getByte("P", 14);
        int mapW = GameState.getShort("c", 0), mapH = GameState.getShort("d", 0);
        int top = GameState.getInt("ba", 22) - GameState.getByte("ax", 0);
        int col = clamp((x + Camera.offsetX()) / TILE_W, 0,
                Math.min(visW - 1, mapW - 1 - GameState.getByte("I", 0)));
        int row = clamp((y - top + Camera.offsetY()) / TILE_H, 0,
                Math.min(visH - 1, mapH - 2 - GameState.getByte("K", 0)));
        GameState.setByte("y", col);
        GameState.setByte("A", row);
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
        if (Thread.currentThread() == runner) followUps.add(step);
        else steps.add(step);
    }

    private static void tapKey(final int code) {
        once(new Runnable() {
            @Override public void run() { Runtime2d.key(code, true); }
        });
        once(new Runnable() {
            @Override public void run() { Runtime2d.key(code, false); }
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
        press(GameState.modOpen() ? KEY_ZERO : SOFT_BACK);
    }

    // ------------------------------------------------------------------ một ngón

    public static synchronized void down(float fx, float fy) {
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
        if (GameState.getByte("v", 0) != 1) return;

        int top = GameState.getInt("ba", 22), bottom = Math.max(22, GameState.getInt("aZ", 22));
        int mode = GameState.getByte("w", 0);
        if (y < top && x < 52 && top == 22) {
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
        switch (id) {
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
                press(FIRE);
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
            case Hud.MAP:
                press(KEY_MAP);
                break;
            default:
                break;
        }
    }

    /** Hủy đặt công trình / chọn vị trí: thoát hẳn, không quay lại thanh lệnh. */
    private static void cancelPlacement() {
        tapKey(SOFT_BACK);
        add(new Step() {
            @Override public boolean run() { return GameState.getByte("w", 0) != 3; }
        });
        once(new Runnable() {
            @Override public void run() {
                if (GameState.getByte("w", 0) == 2) tapKey(SOFT_BACK);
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
        Hud.toast(next == 0 ? "Tin: tất cả" : next == 1 ? "Tin: đã chọn" : "Tin: không có");
    }

    /** Đang chọn quân thì bỏ chọn và chờ game về trạng thái thường. */
    private static void clearSelection() {
        if (GameState.getByte("w", 0) != 1) return;
        tapKey(SOFT_BACK);
        add(new Step() {
            @Override public boolean run() { return GameState.getByte("w", 0) == 0; }
        });
    }

    /** Làm một lệnh của thanh lệnh chỉ bằng một lần chạm: mở thanh, chọn đúng lệnh, bấm. */
    private static void command(final int code, final int other) {
        if (!steps.isEmpty()) return;
        clearSelection();
        tapKey(SOFT_OK);
        add(new Step() {
            @Override public boolean run() { return GameState.getByte("w", 0) == 2; }
        });
        once(new Runnable() {
            @Override public void run() {
                byte[] commands = GameState.getBytes("r");
                int count = GameState.getByte("ar", 0);
                for (int i = 0; commands != null && i < count; i++) {
                    if (commands[i] == code || commands[i] == other) {
                        choose(i);
                        if (code != CMD_BUILD) closeCommandBar();
                        return;
                    }
                }
                Hud.toast("Lệnh này chưa dùng được");
                tapKey(SOFT_BACK);
            }
        });
    }

    /** Giải tán tập hợp / báo động xong game vẫn để thanh lệnh mở: đóng nó lại. */
    private static void closeCommandBar() {
        for (int i = 0; i < 2; i++) {
            once(new Runnable() {
                @Override public void run() {}
            });
        }
        once(new Runnable() {
            @Override public void run() {
                if (GameState.getByte("w", 0) == 2 && !GameState.getBoolean("S", false)) {
                    tapKey(SOFT_BACK);
                }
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
        int mode = GameState.getByte("w", 0), bottom = GameState.getInt("aZ", 22);
        if (mode != 2) return;
        if (GameState.getBoolean("S", false)) {             // bảng mô tả công trình
            if (x >= 40 && x < 70) press(LEFT);
            else if (x >= 70 && x < 115) press(FIRE);
            else if (x >= 115 && x < 140) press(RIGHT);
            else if (x >= 350) press(y < Runtime2d.height() - bottom / 2 ? UP : DOWN);
        } else {
            tapCommand(x);
        }
    }

    /** Thanh lệnh: các biểu tượng canh giữa, cách nhau 34 điểm; chạm là chọn luôn. */
    private static void tapCommand(int x) {
        int count = GameState.getByte("ar", 0);
        if (count <= 0) return;
        double first = Runtime2d.width() / 2.0 - (count - 1) * 34.25 / 2;
        final int index = (int) Math.round((x - first) / 34.25);
        if (index < 0 || index >= count) return;
        once(new Runnable() {
            @Override public void run() { choose(index); }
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
        int arrow = arrowRow();
        if (arrow < 0) return;
        if (x < 130 || x >= w - 130) return;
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

    /** Menu của bản mod (lớp H): mỗi dòng cao bằng chữ + 3. */
    private static void tapMod(int x, int y) {
        int row = (y - 14) / GameState.modRowHeight() - 1;
        if (x <= 210 && row >= 0 && row < GameState.modItems()) {
            GameState.setModSelection(row);
            press(FIRE);
        } else {
            press(KEY_ZERO);
        }
    }

    private static int clamp(int v, int lo, int hi) {
        return Math.max(lo, Math.min(hi, v));
    }

    /** Dùng cho kiểm thử: còn bước nào chờ luồng game xử lý không. */
    static boolean idle() {
        return steps.isEmpty();
    }
}
