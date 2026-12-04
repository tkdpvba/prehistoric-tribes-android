package vn.bolac.host;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;

/** Phần phụ thuộc nền tảng (Android hoặc máy tính). Mọi thứ còn lại dùng chung. */
public interface Host {
    /** Giải mã PNG thành ARGB (không nhân trước alpha). size[0]=rộng, size[1]=cao. */
    int[] decodeImage(byte[] data, int offset, int length, int[] size);

    /**
     * Khung hình mới đã vẽ xong (kích thước thật, gấp Screen16x9.RENDER lần màn hình logic).
     * Mảng thuộc về lớp tương thích, phải sao chép ngay.
     */
    void present(int[] argb, int width, int height);

    /** Tạo trình phát MIDI từ dữ liệu file. */
    MidiClip createMidi(byte[] data) throws IOException;

    /** Mở một file tài nguyên gốc của game (ví dụ "pi0", "0/s"); trả về null nếu không có. */
    InputStream openAsset(String name) throws IOException;

    /** Thư mục ghi file lưu game. */
    File storageDir();

    String appProperty(String key);

    boolean openUrl(String url);

    void exit();

    interface MidiClip {
        void start(Runnable onEnd);
        void stop();
        void rewind();
        void setVolume(int level);
        void close();
    }
}
