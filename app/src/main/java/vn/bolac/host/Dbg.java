package vn.bolac.host;

/** Chỉ dùng khi dò lỗi (jar dựng với -Drestride.trace=1): báo nơi ghi vào một ô của bảng thực thể. */
public final class Dbg {
    public static volatile short[] arr;
    public static volatile int idx = -1;

    public static volatile int person = -1, tick;

    public static void c(int p1, int p2, int p3, int p4, int v) {
        if (person < 0) return;
        int logical = v <= 50 ? v : v - (EntityLayout.NP - 50);
        if (logical == person) System.out.println("CALLC tick " + tick + " x=" + p1 + " y=" + p2 + " p3=" + p3 + " p4=" + p4);
    }

    public static void sastore(short[] a, int i, int v) {
        if (a == arr && i == idx) {
            StringBuilder q = new StringBuilder("WRITE [" + i + "] " + a[i] + "->" + (short) v + "\n");
            for (StackTraceElement st : new Throwable().getStackTrace()) q.append("   ").append(st).append('\n');
            System.out.print(q);
        }
        a[i] = (short) v;
    }
}
