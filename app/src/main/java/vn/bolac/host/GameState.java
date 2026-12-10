package vn.bolac.host;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.HashMap;
import java.util.concurrent.ConcurrentHashMap;
import javax.microedition.lcdui.Displayable;

/**
 * Đọc/ghi vài biến của lớp game "f" bằng reflection. Tên biến trong game bị làm rối (nhiều biến
 * cùng tên "a", khác kiểu), nên phải tìm theo cả tên lẫn kiểu.
 */
public final class GameState {
    private GameState() {}

    // Nhớ biến đã tìm: mỗi khung hình đọc hàng chục lần, từ ba luồng khác nhau.
    private static final ConcurrentHashMap<String, Field> FIELDS = new ConcurrentHashMap<String, Field>();

    private static Field find(Class<?> owner, String name, Class<?> type) {
        String key = owner.getName() + '.' + name + ':' + type.getName();
        Field cached = FIELDS.get(key);
        if (cached != null) return cached;
        for (Field f : owner.getDeclaredFields()) {
            if (f.getName().equals(name) && f.getType() == type) {
                f.setAccessible(true);
                FIELDS.put(key, f);
                return f;
            }
        }
        return null;
    }

    private static Object game() {
        Displayable d = Runtime2d.current();
        return d != null && d.getClass().getName().equals("f") ? d : null;
    }

    /**
     * Trường kiểu byte của game gốc nay là short (Widen.java), đổi tên thành "<tên>_w" khi trùng với
     * một trường short có sẵn. Thứ tự tìm: tên_w (short), tên (byte), tên (short).
     */
    private static Field findNumber(Class<?> owner, String name) {
        Field f = find(owner, name + "_w", short.class);
        if (f == null) f = find(owner, name, byte.class);
        if (f == null) f = find(owner, name, short.class);
        return f;
    }

    public static int getByte(String name, int fallback) {
        Object g = game();
        if (g == null) return fallback;
        Field f = findNumber(g.getClass(), name);
        try {
            return f == null ? fallback : (f.getType() == byte.class ? f.getByte(g) : f.getShort(g));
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

    /** Mảng đã đổi từ byte sang short: "<tên>_w" nếu bị đổi tên, không thì "<tên>". */
    public static short[] getWords(String name) {
        Object o = getObject(name + "_w", short[].class);
        if (o == null) o = getObject(name, short[].class);
        return o == null ? null : (short[]) o;
    }

    /** Bảng hai chiều đã đổi từ byte sang short. */
    public static short[][] getWordTable(String name) {
        Object o = getObject(name + "_w", short[][].class);
        if (o == null) o = getObject(name, short[][].class);
        return o == null ? null : (short[][]) o;
    }

    public static byte[] getBytes(String name) {
        Object o = getObject(name, byte[].class);
        return o == null ? null : (byte[]) o;
    }

    public static int[] getInts(String name) {
        Object o = getObject(name, int[].class);
        return o == null ? null : (int[]) o;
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
        Field f = findNumber(g.getClass(), name);
        try {
            if (f != null && f.getType() == byte.class) f.setByte(g, (byte) value);
            else if (f != null) f.setShort(g, (short) value);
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

    public static boolean[] getBooleans(String name) {
        Object o = getObject(name, boolean[].class);
        return o == null ? null : (boolean[]) o;
    }

    /** Bảng byte hai chiều (a: danh sách thành viên các nhóm đang chọn). */
    public static byte[][] getByteTable(String name) {
        Object o = getObject(name, byte[][].class);
        return o == null ? null : (byte[][]) o;
    }

    /** Bảng short hai chiều (ví dụ a[0] là kho của bộ lạc mình), null nếu không đọc được. */
    public static short[][] getShortTable(String name) {
        Object o = getObject(name, short[][].class);
        return o == null ? null : (short[][]) o;
    }

    /** Một ô của bảng dữ liệu game: bảng số "table", vị trí "at". */
    public static int table(int table, int at) {
        short[] offsets = getShorts("a");
        short[] data = getWords("a");       // bảng dữ liệu của game (nạp từ tệp "/a") đã nới sang short
        if (offsets == null || data == null || table < 0 || table >= offsets.length) return 0;
        int i = offsets[table] + at;
        return i >= 0 && i < data.length ? data[i] : 0;
    }

    // ------------------------------------------------------------------ gọi hàm của game

    private static final HashMap<String, Method> METHODS = new HashMap<String, Method>();

    private static Method method(Class<?> owner, String name, Class<?> result, Class<?>... params) {
        String key = name + result.getName() + Arrays.toString(params);
        Method m = METHODS.get(key);
        if (m != null) return m;
        for (Method each : owner.getDeclaredMethods()) {
            if (each.getName().equals(name) && each.getReturnType() == result
                    && Arrays.equals(each.getParameterTypes(), params)) {
                each.setAccessible(true);
                METHODS.put(key, each);
                return each;
            }
        }
        return null;
    }

    public static void setShort(String name, int value) {
        Object g = game();
        if (g == null) return;
        Field f = find(g.getClass(), name, short.class);
        try {
            if (f != null) f.setShort(g, (short) value);
        } catch (IllegalAccessException e) {
            // bỏ qua
        }
    }

    /** Đặt một vật thể (bụi quả, cá...) bằng hàm của game f.a(loại, x, y, giá trị). */
    public static void addObject(int type, int x, int y, int value) {
        Object g = game();
        if (g == null) return;
        Method m = method(g.getClass(), "a", void.class, int.class, int.class, int.class, short.class);
        try {
            if (m != null) m.invoke(g, type, x, y, (short) value);
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    /** Gọi hàm a(byte người, byte ô đích) của game: ra lệnh cho một dân làng. Chỉ gọi trên luồng game. */
    public static boolean order(int villager, int cell) {
        Object g = game();
        if (g == null) return false;
        Method m = method(g.getClass(), "a", void.class, short.class, short.class);
        try {
            if (m == null) return false;
            m.invoke(g, (short) villager, (short) cell);
            return true;
        } catch (Exception e) {
            e.printStackTrace();
            return false;
        }
    }

    /** Gọi hàm không tham số, không trả về. Chỉ gọi trên luồng game. */
    public static boolean call(String name) {
        Object g = game();
        if (g == null) return false;
        Method m = method(g.getClass(), name, void.class);
        try {
            if (m == null) return false;
            m.invoke(g);
            return true;
        } catch (Exception e) {
            e.printStackTrace();
            return false;
        }
    }

    /** Hàm lưu của game: boolean e(int kho). Trả về true nếu ghi được. */
    public static boolean save(int slot) {
        Object g = game();
        if (g == null) return false;
        Method m = method(g.getClass(), "e", boolean.class, int.class);
        try {
            boolean ok = m != null && (Boolean) m.invoke(g, slot);
            return !javax.microedition.rms.RecordStore.takeFailure() && ok;
        } catch (Exception e) {
            e.printStackTrace();
            return false;
        }
    }

    // ------------------------------------------------------------------ menu của bản mod (lớp H)

    private static Field mod(String name) {
        Field cached = FIELDS.get("H." + name);
        if (cached != null) return cached;
        try {
            Field f = Class.forName("H").getDeclaredField(name);
            f.setAccessible(true);
            FIELDS.put("H." + name, f);
            return f;
        } catch (ClassNotFoundException e) {
            return null;
        } catch (NoSuchFieldException e) {
            return null;
        }
    }

    public static boolean modOpen() {
        return ModMenu.isOpen();
    }

    static boolean modAuto() {
        Field f = mod("auto");
        try {
            return f != null && f.getBoolean(null);
        } catch (IllegalAccessException e) {
            return false;
        }
    }

    static void setModAuto(boolean on) {
        Field f = mod("auto");
        try {
            if (f != null) f.setBoolean(null, on);
        } catch (IllegalAccessException ignored) {
            // truong da setAccessible nen khong xay ra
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

    public static void setSpeed(int speed) {
        Field f = mod("ff");
        try {
            if (f != null) f.setInt(null, speed);
        } catch (IllegalAccessException ignored) {
            // truong da setAccessible nen khong xay ra
        }
    }

    public static String describe() {
        return "v=" + getByte("v", -99) + " Q=" + getByte("Q", -99) + " w=" + getByte("w", -99)
                + " cursor=" + getByte("y", -99) + "," + getByte("A", -99)
                + " cam=" + getByte("I", -99) + "," + getByte("K", -99)
                + " size=" + getByte("O", -99) + "x" + getByte("P", -99)
                + " bars=" + getInt("ba", -99) + "," + getInt("aZ", -99) + " c=" + getInt("c", -99)
                + " ms=" + modSpeed() + extra();
    }

    /** Thông tin thêm cho kiểm thử: thanh lệnh và kho. */
    private static String extra() {
        if (System.getProperty("tribes.debug") == null) return "";
        StringBuilder out = new StringBuilder(" as=" + getByte("as", -99) + "/" + getByte("ar", -99)
                + " cmd=");
        short[] r = getWords("r");
        for (int i = 0; r != null && i < getByte("ar", 0); i++) out.append(r[i]).append(',');
        short[][] store = getShortTable("a");
        out.append(" kho=");
        for (int i = 0; store != null && i < 26; i++) out.append(i).append(':').append(store[0][i]).append(' ');
        out.append(" t146=");
        for (int i = 0; i < 5; i++) out.append(table(146, i)).append(',');
        out.append(" s=").append(getInt("s", -99)).append(" S=").append(getBoolean("S", false))
                .append(" u=").append(getByte("u", -99)).append(" q=").append(getByte("q", -99))
                .append(" Z=").append(getInt("Z", -99)).append("/").append(getInt("ab", -99));
        short[] e = getWords("e");
        out.append(" dan=");
        for (int i = 1; e != null && i <= 12; i++) {
            if (e[EntityLayout.map(1919) + i] != 0) {
                out.append(i).append(':').append(e[EntityLayout.map(1515) + i]).append('/').append(e[EntityLayout.map(6868) + i])
                        .append('/').append(e[EntityLayout.map(1414) + i]).append(' ');
            }
        }
        return out.toString();
    }
}
