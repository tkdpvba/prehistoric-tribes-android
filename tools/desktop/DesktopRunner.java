import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import javax.imageio.ImageIO;
import vn.bolac.host.Host;
import vn.bolac.host.Runtime2d;
import vn.bolac.host.Screen16x9;

/**
 * Chạy game trên máy tính, không cần cửa sổ, theo kịch bản để chụp màn hình kiểm thử.
 * Dùng: DesktopRunner <rộng> <cao> <thư_mục_ảnh> <thư_mục_lưu> <lệnh>...
 * Lệnh: wait:<ms>  key:<mã>  hold:<mã>:<ms>  shot:<tên>  screen:<tên>:<rộng>:<cao>
 *       tap:<x>:<y>  drag:<x0>:<y0>:<x1>:<y1>  pan:<dx>:<dy>  back
 * "shot" lưu khung hình game vẽ (1278x720); "screen" lưu ảnh đúng như trên điện thoại.
 */
public class DesktopRunner implements Host {
    private int[] last;
    private int lastW, lastH;
    File save;
    private final File assets = new File(System.getProperty("tribes.assets", "app/src/main/assets/game"));

    public static void main(String[] args) throws Exception {
        int w = Integer.parseInt(args[0]);
        int h = Integer.parseInt(args[1]);
        File shots = new File(args[2]);
        shots.mkdirs();
        DesktopRunner host = new DesktopRunner();
        instance = host;
        shotsDir = shots;
        host.save = new File(args[3]);
        host.save.mkdirs();
        Runtime2d.start(host, "tribes", w, h);
        for (int i = 4; i < args.length; i++) {
            String[] c = args[i].split(":");
            if (c[0].equals("wait")) {
                Thread.sleep(Long.parseLong(c[1]));
            } else if (c[0].equals("key")) {
                press(Integer.parseInt(c[1]), 90);
            } else if (c[0].equals("hold")) {
                press(Integer.parseInt(c[1]), Integer.parseInt(c[2]));
            } else if (c[0].equals("shot")) {
                host.shot(new File(shots, c[1] + ".png"));
                System.out.println(c[1] + ": " + vn.bolac.host.GameState.describe());
            } else if (c[0].equals("screen")) {
                host.screen(new File(shots, c[1] + ".png"), Integer.parseInt(c[2]),
                        Integer.parseInt(c[3]));
            } else {
                ScriptExtensions.run(c);
            }
        }
        Throwable err = Runtime2d.lastError();
        System.out.println(err == null ? "khong co loi" : "loi cuoi: " + err);
        System.exit(err == null ? 0 : 1);
    }

    static DesktopRunner instance;
    static File shotsDir;

    private static void press(int code, int ms) throws InterruptedException {
        Runtime2d.key(code, true);
        Thread.sleep(ms);
        Runtime2d.key(code, false);
        Thread.sleep(250);
    }

    synchronized void shot(File f) throws IOException {
        if (last == null) return;
        BufferedImage img = new BufferedImage(lastW, lastH, BufferedImage.TYPE_INT_RGB);
        img.setRGB(0, 0, lastW, lastH, last, 0, lastW);
        ImageIO.write(img, "png", f);
    }

    /** Giống GameView trên Android: nhân điểm ảnh nguyên, co mịn về đúng cỡ rồi chỉnh màu. */
    private synchronized void screen(File f, int width, int height) throws IOException {
        if (last == null) return;
        float scale = Screen16x9.scale(width, height);
        BufferedImage source = new BufferedImage(lastW, lastH, BufferedImage.TYPE_INT_RGB);
        source.setRGB(0, 0, lastW, lastH, last, 0, lastW);
        BufferedImage out = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        int w = Math.round(Screen16x9.WIDTH * scale), h = Math.round(Screen16x9.HEIGHT * scale);
        Graphics2D g = out.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION,
                RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        g.drawImage(source, (width - w) / 2, (height - h) / 2, w, h, null);
        g.dispose();
        float[] m = Screen16x9.colorMatrix();
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                int c = out.getRGB(x, y);
                int r = c >> 16 & 255, gr = c >> 8 & 255, b = c & 255;
                int rgb = 0;
                for (int row = 0; row < 3; row++) {
                    float v = m[row * 5] * r + m[row * 5 + 1] * gr + m[row * 5 + 2] * b
                            + m[row * 5 + 4];
                    rgb = rgb << 8 | Math.max(0, Math.min(255, Math.round(v)));
                }
                out.setRGB(x, y, rgb);
            }
        }
        ImageIO.write(out, "png", f);
    }

    @Override public int[] decodeImage(byte[] data, int offset, int length, int[] size) {
        try {
            BufferedImage img = ImageIO.read(new ByteArrayInputStream(data, offset, length));
            if (img == null) return null;
            size[0] = img.getWidth();
            size[1] = img.getHeight();
            return img.getRGB(0, 0, size[0], size[1], null, 0, size[0]);
        } catch (IOException e) {
            return null;
        }
    }

    /** Khung hình vừa vẽ: {rộng, cao} ở phần tử 0 của mảng trả về thứ hai; null nếu chưa có. */
    synchronized int[] frame(int[] size) {
        if (last == null) return null;
        size[0] = lastW;
        size[1] = lastH;
        return last.clone();
    }

    @Override public synchronized void present(int[] argb, int width, int height) {
        last = argb.clone();
        lastW = width;
        lastH = height;
    }

    @Override public MidiClip createMidi(byte[] data) {
        return new MidiClip() {
            @Override public void start(Runnable onEnd) {}
            @Override public void stop() {}
            @Override public void rewind() {}
            @Override public void setVolume(int level) {}
            @Override public void close() {}
        };
    }

    @Override public InputStream openAsset(String name) throws IOException {
        File f = new File(assets, name);
        return f.isFile() ? new FileInputStream(f) : null;
    }

    @Override public File storageDir() { return save; }

    @Override public String appProperty(String key) {
        if (key.equals("MIDlet-Version")) return "0.1.30";
        if (key.equals("GameLinkEnabled")) return "false";
        if (key.equals("Cheat-Support")) return "off";
        return "";
    }

    @Override public boolean openUrl(String url) { return false; }

    @Override public void exit() { System.out.println("game yeu cau thoat"); }
}
