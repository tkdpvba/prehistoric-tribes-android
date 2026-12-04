package javax.microedition.media;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import javax.microedition.media.control.VolumeControl;
import vn.bolac.host.Host;
import vn.bolac.host.Runtime2d;

public final class Manager {
    private Manager() {}

    public static Player createPlayer(InputStream stream, String type) throws IOException, MediaException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buf = new byte[4096];
        int n;
        while ((n = stream.read(buf)) > 0) out.write(buf, 0, n);
        return new ClipPlayer(Runtime2d.host.createMidi(out.toByteArray()));
    }

    private static final class ClipPlayer implements Player, VolumeControl {
        private final Host.MidiClip clip;
        private final ArrayList<PlayerListener> listeners = new ArrayList<PlayerListener>();
        private volatile int state = UNREALIZED;
        private int level = 100;

        ClipPlayer(Host.MidiClip clip) { this.clip = clip; }

        @Override public void realize() { if (state == UNREALIZED) state = REALIZED; }

        @Override public void prefetch() { if (state != STARTED && state != CLOSED) state = PREFETCHED; }

        @Override public void start() {
            if (state == CLOSED) throw new IllegalStateException();
            if (state == STARTED) return;
            state = STARTED;
            clip.start(new Runnable() {
                @Override public void run() {
                    Runtime2d.post(new Runnable() {
                        @Override public void run() {
                            if (state != STARTED) return;
                            state = PREFETCHED;
                            for (PlayerListener l : listeners) {
                                l.playerUpdate(ClipPlayer.this, PlayerListener.END_OF_MEDIA, null);
                            }
                        }
                    });
                }
            });
        }

        @Override public void stop() {
            if (state == STARTED) {
                state = PREFETCHED;
                clip.stop();
            }
        }

        @Override public void close() {
            state = CLOSED;
            clip.close();
        }

        @Override public int getState() { return state; }

        @Override public long setMediaTime(long now) {
            clip.rewind();
            return 0;
        }

        @Override public void addPlayerListener(PlayerListener l) { if (l != null) listeners.add(l); }

        @Override public Control getControl(String type) {
            return type != null && type.endsWith("VolumeControl") ? this : null;
        }

        @Override public Control[] getControls() { return new Control[] { this }; }

        @Override public int setLevel(int v) {
            level = Math.max(0, Math.min(100, v));
            clip.setVolume(level);
            return level;
        }

        @Override public int getLevel() { return level; }
    }
}
