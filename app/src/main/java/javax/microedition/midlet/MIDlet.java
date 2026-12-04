package javax.microedition.midlet;

import vn.bolac.host.Runtime2d;

public abstract class MIDlet {
    protected MIDlet() {}

    protected abstract void startApp() throws MIDletStateChangeException;
    protected abstract void pauseApp();
    protected abstract void destroyApp(boolean unconditional) throws MIDletStateChangeException;

    public final String getAppProperty(String key) {
        String v = Runtime2d.host.appProperty(key);
        return v;
    }

    public final void notifyDestroyed() {
        Runtime2d.host.exit();
    }

    public final boolean platformRequest(String url) {
        return Runtime2d.host.openUrl(url);
    }

    public final void hostStart() {
        try { startApp(); } catch (MIDletStateChangeException e) { throw new RuntimeException(e); }
    }

    public final void hostPause() {
        pauseApp();
    }
}
