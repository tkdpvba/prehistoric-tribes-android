package vn.bolac.host;

import java.util.ArrayList;
import java.util.List;

/**
 * Quản lý các đoạn nhạc đang mở: tạm dừng khi app xuống nền, phát tiếp khi quay lại.
 * Không phụ thuộc Android nên kiểm thử được trên máy tính (phần phát thật nằm sau Voice).
 *
 * Thứ tự khóa luôn là một chiều: không bao giờ vừa giữ khóa của một đoạn vừa đợi khóa danh sách
 * (game đóng nhạc trên luồng sự kiện đúng lúc luồng giao diện đang tạm dừng tất cả).
 */
public final class Clips {
    /** Một trình phát thật. */
    public interface Voice {
        void start();
        void pause();
        boolean isPlaying();
        void rewind();
        void volume(float level);
        void release();
    }

    private final List<Clip> clips = new ArrayList<Clip>();
    private boolean background;

    public Clip add(Voice voice) {
        Clip clip = new Clip(voice);
        synchronized (clips) {
            clip.suspended = background;       // tạo lúc app đang ở nền thì chưa được kêu
            clips.add(clip);
        }
        return clip;
    }

    public void pauseAll() {
        for (Clip c : snapshot(true)) c.suspend();
    }

    public void resumeAll() {
        for (Clip c : snapshot(false)) c.unsuspend();
    }

    public int count() {
        synchronized (clips) {
            return clips.size();
        }
    }

    private Clip[] snapshot(boolean toBackground) {
        synchronized (clips) {
            background = toBackground;
            return clips.toArray(new Clip[0]);
        }
    }

    public final class Clip implements Host.MidiClip {
        private Voice voice;
        private volatile boolean suspended;
        private boolean resumeLater;
        private volatile Runnable onEnd;

        private Clip(Voice voice) {
            this.voice = voice;
        }

        /** Trình phát báo hết bài. */
        public void ended() {
            Runnable r = onEnd;
            if (r != null) r.run();
        }

        @Override public synchronized void start(Runnable end) {
            onEnd = end;
            if (voice == null) return;
            if (suspended) resumeLater = true;
            else voice.start();
        }

        @Override public synchronized void stop() {
            onEnd = null;
            resumeLater = false;                // đã dừng thì quay lại app không được tự kêu
            if (voice != null && voice.isPlaying()) voice.pause();
        }

        @Override public synchronized void rewind() {
            if (voice != null) voice.rewind();
        }

        @Override public synchronized void setVolume(int level) {
            if (voice != null) voice.volume(Math.max(0, Math.min(100, level)) / 100f);
        }

        @Override public void close() {
            synchronized (this) {
                onEnd = null;
                if (voice != null) voice.release();
                voice = null;
            }
            synchronized (clips) {
                clips.remove(this);
            }
        }

        private synchronized void suspend() {
            suspended = true;
            if (voice != null && voice.isPlaying()) {
                resumeLater = true;
                voice.pause();
            }
        }

        private synchronized void unsuspend() {
            suspended = false;
            if (resumeLater && voice != null) voice.start();
            resumeLater = false;
        }
    }
}
