import java.lang.reflect.*;
import java.util.*;
public class Dump {
    static long h(Object a) {
        long r = 17;
        if (a == null) return -1;
        int n = Array.getLength(a);
        for (int i = 0; i < n; i++) {
            Object v = Array.get(a, i);
            if (v != null && v.getClass().isArray()) r = r * 31 + h(v);
            else if (v instanceof Boolean) r = r * 31 + ((Boolean) v ? 1 : 0);
            else if (v instanceof Number) r = r * 31 + ((Number) v).longValue();
        }
        return r;
    }
    public static void dump(Object g) throws Exception {
        List<String> out = new ArrayList<>();
        System.out.println("DUMP CLASS " + g.getClass().getName());
        for (Field f : g.getClass().getDeclaredFields()) {
            f.setAccessible(true);
            Class<?> t = f.getType();
            if (Modifier.isStatic(f.getModifiers()) && !t.isArray()) continue;
            Object v = f.get(g);
            if (t.isArray()) {
                Class<?> el = t; int d = 0; while (el.isArray()) { el = el.getComponentType(); d++; }
                if (el != byte.class && el != short.class && el != int.class && el != boolean.class) continue;
                if (d == 1 && v != null && Array.getLength(v) == 9983) {
                    StringBuilder sb = new StringBuilder("RAWE");
                    for (int i = 0; i < 9983; i++) sb.append(' ').append(Array.get(v, i));
                    System.out.println(sb);
                }
                if (d == 1 && v != null && Array.getLength(v) == 107 && el == short.class) {
                    StringBuilder sb = new StringBuilder("RAWD");
                    for (int i = 0; i < 107; i++) sb.append(' ').append(Array.get(v, i));
                    System.out.println(sb);
                }
                if (d == 2 && v != null && Array.getLength(v) == 128) {
                    for (int r = 0; r < 128; r++) { Object row = Array.get(v, r); StringBuilder sb = new StringBuilder(); if (row != null) for (int c = 0; c < Math.min(40, Array.getLength(row)); c++) sb.append(Array.get(row, c)).append(' '); System.out.println("ROWS " + f.getName() + ":" + t.getSimpleName() + " r" + r + " " + sb); }
                }
                out.add(String.format("%d %s len=%d hash=%d", d, f.getName() + ":" + t.getSimpleName(), v == null ? -1 : Array.getLength(v), h(v)));
            } else if (t.isPrimitive()) {
                out.add("S " + f.getName() + ":" + t.getSimpleName() + " = " + v);
            }
        }
        Collections.sort(out);
        for (String s : out) System.out.println("DUMP " + s);
    }
}
