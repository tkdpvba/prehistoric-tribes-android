package javax.microedition.lcdui;

import vn.bolac.host.Runtime2d;

public abstract class Displayable {
    public int getWidth() { return Runtime2d.width(); }
    public int getHeight() { return Runtime2d.height(); }
}
