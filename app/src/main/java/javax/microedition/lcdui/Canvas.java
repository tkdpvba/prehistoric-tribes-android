package javax.microedition.lcdui;

import vn.bolac.host.Runtime2d;

public abstract class Canvas extends Displayable {
    public static final int UP = 1, LEFT = 2, RIGHT = 5, DOWN = 6, FIRE = 8;
    public static final int GAME_A = 9, GAME_B = 10, GAME_C = 11, GAME_D = 12;

    protected Canvas() {}

    protected abstract void paint(Graphics g);
    protected void keyPressed(int keyCode) {}
    protected void keyReleased(int keyCode) {}

    public void setFullScreenMode(boolean mode) {}

    public final void repaint() { Runtime2d.requestRepaint(this); }

    /** Mã phím kiểu Nokia: -1..-4 là lên/xuống/trái/phải, -5 là chọn. */
    public int getGameAction(int keyCode) {
        switch (keyCode) {
            case -1: case '2': return UP;
            case -2: case '8': return DOWN;
            case -3: case '4': return LEFT;
            case -4: case '6': return RIGHT;
            case -5: case '5': return FIRE;
            case '1': return GAME_A;
            case '3': return GAME_B;
            case '7': return GAME_C;
            case '9': return GAME_D;
            default: return 0;
        }
    }

    public final void hostPaint(Graphics g) { paint(g); }

    public final void hostKey(int code, boolean down) {
        if (down) keyPressed(code); else keyReleased(code);
    }
}
