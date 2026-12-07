import vn.bolac.host.Runtime2d;
import vn.bolac.host.Touch;

/**
 * Lệnh kịch bản cảm ứng: tap:<x>:<y>  drag:<x0>:<y0>:<x1>:<y1>  pan:<dx>:<dy>  back
 * smooth:<x0>:<y0>:<x1>:<y1> (đo số khung khi kéo)  select:<x0>:<y0>:<x1>:<y1> (giữ rồi kéo)  hold:...  longtap:<x>:<y>:<ms>  buttons (in các nút)
 * pause / resume: giả lập app bị đưa xuống nền rồi mở lại.
 * Tọa độ tính trên màn hình logic (426x240).
 */
final class ScriptExtensions {
    static void run(String[] c) throws Exception {
        if (c[0].equals("dump")) {
            Dump.dump(Runtime2d.current());
        } else if (c[0].equals("rows")) {
            Object g = Runtime2d.current();
            for (java.lang.reflect.Field f : g.getClass().getDeclaredFields()) {
                if (f.getType() == short[][].class) {
                    f.setAccessible(true);
                    short[][] t = (short[][]) f.get(g);
                    StringBuilder sb = new StringBuilder("rows " + f.getName() + ":");
                    for (short[] r : t) sb.append(' ').append(r == null ? -1 : r.length);
                    System.out.println(sb);
                }
            }
        } else if (c[0].equals("reveal")) {
            // bỏ sương mù của phe ta (để chụp ảnh kiểm tra vùng ghép khi thu nhỏ)
            Object g = Runtime2d.current();
            for (java.lang.reflect.Field f : g.getClass().getDeclaredFields()) {
                if (f.getName().equals("a") && f.getType() == int[][][].class) {
                    f.setAccessible(true);
                    for (int[] col : ((int[][][]) f.get(g))[0]) java.util.Arrays.fill(col, -1);
                }
            }
            Thread.sleep(500);
        } else if (c[0].equals("zoom")) {
            // zoom:<hệ số * 100>:<x>:<y>  chụm / xòe quanh điểm (x, y)
            Touch.zoom(n(c[1]) / 100f, n(c[2]), n(c[3]));
            Thread.sleep(700);
        } else if (c[0].equals("tap")) {
            int x = n(c[1]), y = n(c[2]);
            Touch.down(x, y);
            Thread.sleep(80);
            Touch.up(x, y);
        } else if (c[0].equals("longtap")) {
            Touch.down(n(c[1]), n(c[2]));
            Thread.sleep(n(c[3]));
            Touch.up(n(c[1]), n(c[2]));
        } else if (c[0].equals("buttons")) {
            System.out.println("nut: " + vn.bolac.host.Hud.describe());
        } else if (c[0].equals("smooth")) {
            // kéo đều trong khoảng 1 giây (60 lần dời), đếm số khung vẽ thêm
            int x0 = n(c[1]), y0 = n(c[2]), x1 = n(c[3]), y1 = n(c[4]);
            int before = vn.bolac.host.Camera.extraFrames();
            long start = System.currentTimeMillis();
            Touch.down(x0, y0);
            for (int i = 1; i <= 60; i++) {
                Thread.sleep(16);
                Touch.move(x0 + (x1 - x0) * i / 60f, y0 + (y1 - y0) * i / 60f);
            }
            long ms = System.currentTimeMillis() - start;
            int frames = vn.bolac.host.Camera.extraFrames() - before;
            Touch.up(x1, y1);
            System.out.println("keo " + ms + " ms: ve them " + frames + " khung, tu luu "
                    + vn.bolac.host.Saver.count() + " lan");
        } else if (c[0].equals("selshot")) {
            // selshot:<x0>:<y0>:<x1>:<y1>:<tên ảnh>  giữ rồi kéo, chụp ảnh khi ngón tay còn đang giữ
            int x0 = n(c[1]), y0 = n(c[2]), x1 = n(c[3]), y1 = n(c[4]);
            Touch.down(x0, y0);
            Thread.sleep(600);
            for (int i = 1; i <= 10; i++) {
                Thread.sleep(60);
                Touch.move(x0 + (x1 - x0) * i / 10, y0 + (y1 - y0) * i / 10);
            }
            Thread.sleep(500);
            System.out.println("selshot " + c[5] + ": u=" + vn.bolac.host.GameState.getBoolean("u", false)
                    + " G,H=" + vn.bolac.host.GameState.getInt("G", -9) + "," + vn.bolac.host.GameState.getInt("H", -9)
                    + " I,K=" + vn.bolac.host.GameState.getByte("I", -9) + "," + vn.bolac.host.GameState.getByte("K", -9)
                    + " y,A=" + vn.bolac.host.GameState.getByte("y", -9) + "," + vn.bolac.host.GameState.getByte("A", -9)
                    + " w=" + vn.bolac.host.GameState.getByte("w", -9) + " F=" + vn.bolac.host.GameState.getByte("F", -9)
                    + " k=" + vn.bolac.host.GameState.getByte("k", -9));
            DesktopRunner.instance.shot(new java.io.File(DesktopRunner.shotsDir, c[5] + ".png"));
            Touch.up(x1, y1);
        } else if (c[0].equals("select")) {
            int x0 = n(c[1]), y0 = n(c[2]), x1 = n(c[3]), y1 = n(c[4]);
            Touch.down(x0, y0);
            Thread.sleep(600);
            for (int i = 1; i <= 10; i++) {
                Thread.sleep(60);
                Touch.move(x0 + (x1 - x0) * i / 10, y0 + (y1 - y0) * i / 10);
            }
            Thread.sleep(300);
            Touch.up(x1, y1);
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
