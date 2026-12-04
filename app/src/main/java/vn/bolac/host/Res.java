package vn.bolac.host;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;

/** Đọc trọn một tài nguyên của game. Mã game gốc được vá để gọi vào đây (xem tools/classfile.py). */
public final class Res {
    private Res() {}

    public static byte[] bytes(String name) {
        String path = name.startsWith("/") ? name.substring(1) : name;
        try {
            InputStream in = Runtime2d.host.openAsset(path);
            if (in == null) return null;
            try {
                ByteArrayOutputStream out = new ByteArrayOutputStream();
                byte[] buf = new byte[8192];
                int n;
                while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
                return out.toByteArray();
            } finally {
                in.close();
            }
        } catch (IOException e) {
            return null;
        }
    }

    public static InputStream open(Class<?> caller, String name) {
        byte[] data = bytes(name);
        return data == null ? null : new ByteArrayInputStream(data);
    }
}
