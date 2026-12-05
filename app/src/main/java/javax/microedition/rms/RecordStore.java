package javax.microedition.rms;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashSet;
import vn.bolac.host.Runtime2d;

/** Kho lưu game: mỗi kho là một file; ghi ra file tạm rồi đổi tên để không hỏng khi bị tắt ngang. */
public final class RecordStore {
    /** Kho đã được yêu cầu xóa nhưng file cũ còn giữ tới khi có bản ghi mới thay thế. */
    private static final HashSet<String> DELETED = new HashSet<String>();

    private final File file;
    private String name = "";
    private final ArrayList<byte[]> records = new ArrayList<byte[]>();
    /** Mở lại một kho vừa "xóa": nếu đóng mà chưa ghi được gì thì coi như chưa từng xóa. */
    private boolean replacing;

    private RecordStore(File file) { this.file = file; }

    private static File fileFor(String name) {
        StringBuilder safe = new StringBuilder();
        for (int i = 0; i < name.length(); i++) {
            char c = name.charAt(i);
            if (Character.isLetterOrDigit(c)) safe.append(c);
            else safe.append('_').append(Integer.toHexString(c));
        }
        return new File(Runtime2d.host.storageDir(), safe + ".rms");
    }

    public static synchronized RecordStore openRecordStore(String name, boolean createIfNecessary)
            throws RecordStoreException {
        File f = fileFor(name);
        RecordStore rs = new RecordStore(f);
        rs.name = name;
        vn.bolac.host.BigMap.opened(name);
        if (DELETED.contains(f.getPath())) {
            if (!createIfNecessary) throw new RecordStoreNotFoundException(name);
            rs.replacing = true;
            return rs;                                  // trống, chưa đụng tới file cũ
        }
        if (!f.exists()) {
            if (!createIfNecessary) throw new RecordStoreNotFoundException(name);
            rs.save();
            return rs;
        }
        try {
            DataInputStream in = new DataInputStream(new FileInputStream(f));
            try {
                long left = f.length();                 // file hỏng không được xin bộ nhớ vô lý
                int n = in.readInt();
                for (int i = 0; i < n; i++) {
                    int length = in.readInt();
                    if (length < 0 || length > left) throw new IOException("file luu hong");
                    left -= length;
                    byte[] b = new byte[length];
                    in.readFully(b);
                    rs.records.add(b);
                }
            } finally {
                in.close();
            }
        } catch (IOException e) {
            throw new RecordStoreException(e.toString());
        }
        return rs;
    }

    public static synchronized void deleteRecordStore(String name) throws RecordStoreException {
        File f = fileFor(name);
        if (!f.exists() || DELETED.contains(f.getPath())) {
            throw new RecordStoreNotFoundException(name);
        }
        // Game lưu bằng cách xóa rồi ghi lại. Không xóa ngay: nếu app bị tắt giữa chừng
        // (nay lưu tự động nên dễ gặp hơn) thì bản lưu cũ vẫn còn.
        DELETED.add(f.getPath());
    }

    public synchronized int addRecord(byte[] data, int offset, int numBytes) throws RecordStoreException {
        byte[] b = new byte[numBytes];
        if (numBytes > 0) System.arraycopy(data, offset, b, 0, numBytes);
        records.add(b);
        try {
            save();
        } catch (RecordStoreException e) {
            records.remove(records.size() - 1);
            abandon();
            throw e;
        }
        vn.bolac.host.BigMap.saved(name);               // tệp phụ của bản đồ rộng
        return records.size();
    }

    public byte[] getRecord(int recordId) throws RecordStoreException {
        if (recordId < 1 || recordId > records.size()) throw new RecordStoreException("sai id");
        return records.get(recordId - 1).clone();
    }

    public int getNumRecords() { return records.size(); }

    public void closeRecordStore() {
        abandon();
    }

    /** Bỏ lần ghi đè đang dở: bản cũ trên đĩa vẫn là bản đang dùng. */
    private void abandon() {
        if (!replacing) return;
        replacing = false;
        synchronized (RecordStore.class) {
            DELETED.remove(file.getPath());
        }
    }

    private void save() throws RecordStoreException {
        File tmp = new File(file.getPath() + ".tmp");
        try {
            FileOutputStream stream = new FileOutputStream(tmp);
            DataOutputStream out = new DataOutputStream(stream);
            try {
                out.writeInt(records.size());
                for (byte[] b : records) {
                    out.writeInt(b.length);
                    out.write(b);
                }
                out.flush();
                stream.getFD().sync();          // dữ liệu xuống đĩa rồi mới thay file cũ
            } finally {
                out.close();
            }
        } catch (IOException e) {
            throw new RecordStoreException(e.toString());
        }
        if (!tmp.renameTo(file)) throw new RecordStoreException("khong ghi duoc file luu");
        replacing = false;
        synchronized (RecordStore.class) {
            DELETED.remove(file.getPath());
        }
    }
}
