package javax.microedition.lcdui;

import javax.microedition.midlet.MIDlet;
import vn.bolac.host.Runtime2d;

public class Display {
    private static final Display INSTANCE = new Display();

    public static Display getDisplay(MIDlet m) { return INSTANCE; }

    public void setCurrent(Displayable d) { Runtime2d.setCurrent(d); }
}
