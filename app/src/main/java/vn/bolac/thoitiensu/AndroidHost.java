package vn.bolac.thoitiensu;

import android.app.Activity;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.media.AudioAttributes;
import android.media.MediaPlayer;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileNotFoundException;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import vn.bolac.host.Host;
import vn.bolac.host.Png;
import vn.bolac.host.Runtime2d;

/** Phần phụ thuộc Android của lớp tương thích: giải mã PNG, nhạc MIDI, tài nguyên, lưu game. */
class AndroidHost implements Host {
    private final Context context;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final List<Clip> clips = new ArrayList<Clip>();
    private volatile GameView view;
    private Activity activity;
    private int[] last;
    private int lastW, lastH;
    private int clipCount;

    AndroidHost(Context context) {
        this.context = context;
    }

    void attach(Activity a, GameView v) {
        activity = a;
        view = v;
    }

    void detach(Activity a) {
        if (activity == a) {
            activity = null;
            view = null;
        }
    }

    /** Vẽ lại khung gần nhất (khi bề mặt vừa được tạo lại). */
    synchronized void redraw() {
        GameView v = view;
        if (v != null && last != null) v.draw(last, lastW, lastH);
    }

    @Override
    public synchronized void present(int[] argb, int width, int height) {
        if (last == null || last.length != argb.length) last = new int[argb.length];
        System.arraycopy(argb, 0, last, 0, argb.length);
        lastW = width;
        lastH = height;
        redraw();
    }

    @Override
    public int[] decodeImage(byte[] data, int offset, int length, int[] size) {
        BitmapFactory.Options options = new BitmapFactory.Options();
        options.inPreferredConfig = Bitmap.Config.ARGB_8888;
        options.inScaled = false;
        options.inPremultiplied = false;
        byte[] png = Png.withoutColourChunks(data, offset, length);
        Bitmap b = BitmapFactory.decodeByteArray(png, 0, png.length, options);
        if (b == null) return null;
        size[0] = b.getWidth();
        size[1] = b.getHeight();
        int[] pixels = new int[size[0] * size[1]];
        b.getPixels(pixels, 0, size[0], 0, 0, size[0], size[1]);
        b.recycle();
        return pixels;
    }

    @Override
    public InputStream openAsset(String name) throws IOException {
        try {
            return context.getAssets().open("game/" + name);
        } catch (FileNotFoundException e) {
            return null;
        }
    }

    @Override
    public File storageDir() {
        File dir = new File(context.getFilesDir(), "rms");
        if (!dir.isDirectory() && !dir.mkdirs()) {
            throw new IllegalStateException("Không tạo được thư mục lưu game");
        }
        return dir;
    }

    @Override
    public String appProperty(String key) {
        if ("MIDlet-Version".equals(key)) return "0.1.30";
        if ("GameLinkEnabled".equals(key)) return "false";
        if ("Cheat-Support".equals(key)) return "off";
        return "";
    }

    /** Game gốc có đường dẫn quảng cáo đã chết; không mở gì cả. */
    @Override
    public boolean openUrl(String url) {
        return false;
    }

    /** Game chọn "thoát": đóng app và kết thúc tiến trình để lần sau khởi động sạch. */
    @Override
    public void exit() {
        main.post(new Runnable() {
            @Override public void run() {
                Runtime2d.stop();
                pauseAudio();
                if (activity != null) {
                    if (Build.VERSION.SDK_INT >= 21) activity.finishAndRemoveTask();
                    else activity.finish();
                }
                main.postDelayed(new Runnable() {
                    @Override public void run() {
                        android.os.Process.killProcess(android.os.Process.myPid());
                    }
                }, 300);
            }
        });
    }

    // ------------------------------------------------------------------ nhạc

    @Override
    public MidiClip createMidi(byte[] data) {
        try {
            File file;
            synchronized (clips) {
                file = new File(context.getCacheDir(), "clip" + (clipCount++) + ".mid");
            }
            FileOutputStream out = new FileOutputStream(file);
            try {
                out.write(data);
            } finally {
                out.close();
            }
            Clip clip = new Clip(file);
            synchronized (clips) {
                clips.add(clip);
            }
            return clip;
        } catch (IOException e) {
            return new Clip(null);          // thiết bị không phát được thì chơi không nhạc
        }
    }

    void pauseAudio() {
        synchronized (clips) {
            for (Clip c : clips) c.suspend();
        }
    }

    void resumeAudio() {
        synchronized (clips) {
            for (Clip c : clips) c.unsuspend();
        }
    }

    private final class Clip implements MidiClip {
        private MediaPlayer player;
        private boolean suspended;
        private boolean resumeLater;
        private Runnable onEnd;

        Clip(File file) {
            if (file == null) return;
            MediaPlayer p = new MediaPlayer();
            try {
                if (Build.VERSION.SDK_INT >= 21) {
                    p.setAudioAttributes(new AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_GAME)
                            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                            .build());
                }
                FileInputStream in = new FileInputStream(file);
                try {
                    p.setDataSource(in.getFD());
                } finally {
                    in.close();
                }
                p.prepare();
                p.setOnCompletionListener(new MediaPlayer.OnCompletionListener() {
                    @Override public void onCompletion(MediaPlayer mp) {
                        Runnable r = onEnd;
                        if (r != null) r.run();
                    }
                });
                player = p;
            } catch (IOException e) {
                p.release();
            } catch (IllegalStateException e) {
                p.release();
            }
        }

        @Override public synchronized void start(Runnable end) {
            onEnd = end;
            if (player != null && !suspended) player.start();
        }

        @Override public synchronized void stop() {
            onEnd = null;
            if (player != null && player.isPlaying()) player.pause();
        }

        @Override public synchronized void rewind() {
            if (player != null) player.seekTo(0);
        }

        @Override public synchronized void setVolume(int level) {
            float v = Math.max(0, Math.min(100, level)) / 100f;
            if (player != null) player.setVolume(v, v);
        }

        @Override public synchronized void close() {
            onEnd = null;
            if (player != null) player.release();
            player = null;
            synchronized (clips) {
                clips.remove(this);
            }
        }

        synchronized void suspend() {
            suspended = true;
            resumeLater = player != null && player.isPlaying();
            if (resumeLater) player.pause();
        }

        synchronized void unsuspend() {
            suspended = false;
            if (resumeLater && player != null) player.start();
            resumeLater = false;
        }
    }
}
