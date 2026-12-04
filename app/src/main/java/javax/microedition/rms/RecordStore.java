package javax.microedition.rms;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import vn.bolac.host.Runtime2d;

/** Kho lưu game: mỗi kho là một file; ghi ra file tạm rồi đổi tên để không hỏng khi bị tắt ngang. */
public final class RecordStore {
    private final File file;
    private final ArrayList<byte[]> records = new ArrayList<byte[]>();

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
        if (!f.exists()) {
            if (!createIfNecessary) throw new RecordStoreNotFoundException(name);
            rs.save();
            return rs;
        }
        try {
            DataInputStream in = new DataInputStream(new FileInputStream(f));
            try {
                int n = in.readInt();
                for (int i = 0; i < n; i++) {
                    byte[] b = new byte[in.readInt()];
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
        if (!f.exists()) throw new RecordStoreNotFoundException(name);
        if (!f.delete()) throw new RecordStoreException("khong xoa duoc " + name);
    }

    public int addRecord(byte[] data, int offset, int numBytes) throws RecordStoreException {
        byte[] b = new byte[numBytes];
        if (numBytes > 0) System.arraycopy(data, offset, b, 0, numBytes);
        records.add(b);
        save();
        return records.size();
    }

    public byte[] getRecord(int recordId) throws RecordStoreException {
        if (recordId < 1 || recordId > records.size()) throw new RecordStoreException("sai id");
        return records.get(recordId - 1).clone();
    }

    public int getNumRecords() { return records.size(); }

    public void closeRecordStore() {}

    private void save() throws RecordStoreException {
        File tmp = new File(file.getPath() + ".tmp");
        try {
            DataOutputStream out = new DataOutputStream(new FileOutputStream(tmp));
            try {
                out.writeInt(records.size());
                for (byte[] b : records) {
                    out.writeInt(b.length);
                    out.write(b);
                }
            } finally {
                out.close();
            }
        } catch (IOException e) {
            throw new RecordStoreException(e.toString());
        }
        if (!tmp.renameTo(file)) throw new RecordStoreException("khong ghi duoc file luu");
    }
}
