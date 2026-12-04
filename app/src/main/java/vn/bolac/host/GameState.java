package vn.bolac.host;

import java.lang.reflect.Field;
import javax.microedition.lcdui.Displayable;

/**
 * Đọc/ghi vài biến của lớp game "f" bằng reflection. Tên biến trong game bị làm rối (nhiều biến
 * cùng tên "a", khác kiểu), nên phải tìm theo cả tên lẫn kiểu.
 */
public final class GameState {
    private GameState() {}

    private static Field find(Class<?> owner, String name, Class<?> type) {
        for (Field f : owner.getDeclaredFields()) {
            if (f.getName().equals(name) && f.getType() == type) {
                f.setAccessible(true);
                return f;
            }
        }
        return null;
    }

    private static Object game() {
        Displayable d = Runtime2d.current();
        return d != null && d.getClass().getName().equals("f") ? d : null;
    }

    public static int getByte(String name, int fallback) {
        Object g = game();
        if (g == null) return fallback;
        Field f = find(g.getClass(), name, byte.class);
        try {
            return f == null ? fallback : f.getByte(g);
        } catch (IllegalAccessException e) {
            return fallback;
        }
    }

    public static int getInt(String name, int fallback) {
        Object g = game();
        if (g == null) return fallback;
        Field f = find(g.getClass(), name, int.class);
        try {
            return f == null ? fallback : f.getInt(g);
        } catch (IllegalAccessException e) {
            return fallback;
        }
    }

    public static byte[] getBytes(String name) {
        Object o = getObject(name, byte[].class);
        return o == null ? null : (byte[]) o;
    }

    public static short[] getShorts(String name) {
        Object o = getObject(name, short[].class);
        return o == null ? null : (short[]) o;
    }

    private static Object getObject(String name, Class<?> type) {
        Object g = game();
        if (g == null) return null;
        Field f = find(g.getClass(), name, type);
        try {
            return f == null ? null : f.get(g);
        } catch (IllegalAccessException e) {
            return null;
        }
    }

    public static boolean getBoolean(String name, boolean fallback) {
        Object g = game();
        if (g == null) return fallback;
        Field f = find(g.getClass(), name, boolean.class);
        try {
            return f == null ? fallback : f.getBoolean(g);
        } catch (IllegalAccessException e) {
            return fallback;
        }
    }

    public static void setByte(String name, int value) {
        Object g = game();
        if (g == null) return;
        Field f = find(g.getClass(), name, byte.class);
        try {
            if (f != null) f.setByte(g, (byte) value);
        } catch (IllegalAccessException ignored) {
            // truong da setAccessible nen khong xay ra
        }
    }

    public static int getShort(String name, int fallback) {
        Object g = game();
        if (g == null) return fallback;
        Field f = find(g.getClass(), name, short.class);
        try {
            return f == null ? fallback : f.getShort(g);
        } catch (IllegalAccessException e) {
            return fallback;
        }
    }

    public static void setInt(String name, int value) {
        Object g = game();
        if (g == null) return;
        Field f = find(g.getClass(), name, int.class);
        try {
            if (f != null) f.setInt(g, value);
        } catch (IllegalAccessException ignored) {
            // truong da setAccessible nen khong xay ra
        }
    }

    public static void setBoolean(String name, boolean value) {
        Object g = game();
        if (g == null) return;
        Field f = find(g.getClass(), name, boolean.class);
        try {
            if (f != null) f.setBoolean(g, value);
        } catch (IllegalAccessException ignored) {
            // truong da setAccessible nen khong xay ra
        }
    }

    // ------------------------------------------------------------------ menu của bản mod (lớp H)

    private static Field mod(String name) {
        try {
            Field f = Class.forName("H").getDeclaredField(name);
            f.setAccessible(true);
            return f;
        } catch (ClassNotFoundException e) {
            return null;
        } catch (NoSuchFieldException e) {
            return null;
        }
    }

    public static boolean modOpen() {
        Field f = mod("open");
        try {
            return f != null && f.getBoolean(null);
        } catch (IllegalAccessException e) {
            return false;
        }
    }

    public static int modSpeed() {
        Field f = mod("ff");
        try {
            return f == null ? 1 : f.getInt(null);
        } catch (IllegalAccessException e) {
            return 1;
        }
    }

    public static int modItems() {
        Field f = mod("IT");
        try {
            return f == null ? 0 : ((String[]) f.get(null)).length;
        } catch (IllegalAccessException e) {
            return 0;
        }
    }

    public static void setModSelection(int row) {
        Field f = mod("sel");
        try {
            if (f != null) f.setInt(null, row);
        } catch (IllegalAccessException ignored) {
            // truong da setAccessible nen khong xay ra
        }
    }

    public static int modRowHeight() {
        return javax.microedition.lcdui.Font.getFont(0, 1, 8).getHeight() + 3;
    }

    public static String describe() {
        return "v=" + getByte("v", -99) + " Q=" + getByte("Q", -99) + " w=" + getByte("w", -99)
                + " cursor=" + getByte("y", -99) + "," + getByte("A", -99)
                + " cam=" + getByte("I", -99) + "," + getByte("K", -99)
                + " size=" + getByte("O", -99) + "x" + getByte("P", -99)
                + " bars=" + getInt("ba", -99) + "," + getInt("aZ", -99) + " c=" + getInt("c", -99);
    }
}
