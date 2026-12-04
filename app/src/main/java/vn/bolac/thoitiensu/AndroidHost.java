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
import vn.bolac.host.Clips;
import vn.bolac.host.Host;
import vn.bolac.host.Png;
import vn.bolac.host.Runtime2d;

/** Phần phụ thuộc Android của lớp tương thích: giải mã PNG, nhạc MIDI, tài nguyên, lưu game. */
class AndroidHost implements Host {
    private final Context context;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final Clips clips = new Clips();
    private volatile GameView view;
    private Activity activity;
    private int[] last;
    private int lastW, lastH;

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
        MidiVoice voice = null;
        try {
            File file = File.createTempFile("clip", ".mid", context.getCacheDir());
            try {
                FileOutputStream out = new FileOutputStream(file);
                try {
                    out.write(data);
                } finally {
                    out.close();
                }
                voice = MidiVoice.open(file);
            } finally {
                file.delete();              // MediaPlayer đã giữ file đang mở, khỏi để rác lại
            }
        } catch (IOException e) {
            // thiết bị không phát được thì chơi không nhạc
        }
        Clips.Clip clip = clips.add(voice);
        if (voice != null) voice.notify(clip);
        return clip;
    }

    void pauseAudio() {
        clips.pauseAll();
    }

    void resumeAudio() {
        clips.resumeAll();
    }

    private static final class MidiVoice implements Clips.Voice {
        private final MediaPlayer player;

        private MidiVoice(MediaPlayer player) {
            this.player = player;
        }

        static MidiVoice open(File file) throws IOException {
            MediaPlayer p = new MediaPlayer();
            boolean ready = false;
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
                ready = true;
                return new MidiVoice(p);
            } catch (IllegalStateException e) {
                throw new IOException(e);
            } finally {
                if (!ready) p.release();
            }
        }

        void notify(final Clips.Clip clip) {
            player.setOnCompletionListener(new MediaPlayer.OnCompletionListener() {
                @Override public void onCompletion(MediaPlayer mp) {
                    clip.ended();
                }
            });
        }

        @Override public void start() { player.start(); }
        @Override public void pause() { player.pause(); }
        @Override public boolean isPlaying() { return player.isPlaying(); }
        @Override public void rewind() { player.seekTo(0); }
        @Override public void volume(float v) { player.setVolume(v, v); }
        @Override public void release() { player.release(); }
    }
}
