import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.jetbrains.org.objectweb.asm.ClassReader;
import org.jetbrains.org.objectweb.asm.ClassWriter;
import org.jetbrains.org.objectweb.asm.Opcodes;
import org.jetbrains.org.objectweb.asm.Type;
import org.jetbrains.org.objectweb.asm.tree.AbstractInsnNode;
import org.jetbrains.org.objectweb.asm.tree.ClassNode;
import org.jetbrains.org.objectweb.asm.tree.FieldInsnNode;
import org.jetbrains.org.objectweb.asm.tree.FieldNode;
import org.jetbrains.org.objectweb.asm.tree.InsnNode;
import org.jetbrains.org.objectweb.asm.tree.IntInsnNode;
import org.jetbrains.org.objectweb.asm.tree.MethodInsnNode;
import org.jetbrains.org.objectweb.asm.tree.MethodNode;
import org.jetbrains.org.objectweb.asm.tree.MultiANewArrayInsnNode;
import org.jetbrains.org.objectweb.asm.tree.TypeInsnNode;
import org.jetbrains.org.objectweb.asm.tree.analysis.Analyzer;
import org.jetbrains.org.objectweb.asm.tree.analysis.BasicInterpreter;
import org.jetbrains.org.objectweb.asm.tree.analysis.BasicValue;
import org.jetbrains.org.objectweb.asm.tree.analysis.Frame;

/**
 * Mở rộng kiểu dữ liệu của mã game: mọi byte (trường, tham số, mảng) trong lớp b, f, H thành short,
 * để mã người / công trình / vật thể không còn bị giới hạn ở -128..127 (xem docs/MO_RONG_GIOI_HAN.md).
 * Hành vi giữ nguyên với giá trị cũ. Dùng: java -cp tools/lib/asm-jb.jar:tools/widen Widen <thư mục lớp vào> <ra>
 */
public final class Widen implements Opcodes {
    static final Set<String> CONVERT = new HashSet<String>(java.util.Arrays.asList("b", "f", "H"));
    /** Bảng dữ liệu nạp từ tệp tài nguyên: giữ kiểu byte. */
    static final Set<String> KEEP_FIELDS = new HashSet<String>(java.util.Arrays.asList(
            "f.a:[B", "f.v:[B", "f.w:[B"));
    /** Mảng byte tạm dùng cho đọc tệp ảnh: giữ byte. (lớp, tên, mô tả gốc) */
    static final Set<String> KEEP_ALLOC_METHODS = new HashSet<String>(java.util.Arrays.asList("f.c(B)V"));
    static final String HELPER = "vn/bolac/host/Wide16";

    static final Map<String, String[]> fieldMap = new HashMap<String, String[]>();
    static final Map<String, String[]> methodMap = new HashMap<String, String[]>();
    static int stats[] = new int[8];
    static final List<String> problems = new ArrayList<String>();

    public static void main(String[] args) throws Exception {
        Path in = Paths.get(args[0]), out = Paths.get(args[1]);
        Files.createDirectories(out);
        Map<String, ClassNode> classes = new HashMap<String, ClassNode>();
        try (java.util.stream.Stream<Path> s = Files.list(in)) {
            for (Path p : (Iterable<Path>) s::iterator) {
                if (!p.toString().endsWith(".class")) continue;
                ClassNode cn = new ClassNode();
                new ClassReader(Files.readAllBytes(p)).accept(cn, ClassReader.SKIP_FRAMES);
                classes.put(cn.name, cn);
            }
        }
        propagateKeep(classes);
        for (String c : CONVERT) rewriteDeclarations(classes.get(c));
        for (ClassNode cn : classes.values()) {
            for (Object o : cn.methods) rewriteReferences(cn, (MethodNode) o);
        }
        for (ClassNode cn : classes.values()) {
            for (Object o : cn.methods) rewriteCode(cn, (MethodNode) o);
        }
        if (System.getenv("WIDEN_LINES") != null) {
            for (ClassNode cn : classes.values()) {
                cn.sourceFile = cn.name + ".java";
                for (Object o : cn.methods) addLines((MethodNode) o);
            }
        }
        for (ClassNode cn : classes.values()) {
            ClassWriter cw = new ClassWriter(ClassWriter.COMPUTE_MAXS);
            cn.accept(cw);
            Files.write(out.resolve(cn.name + ".class"), cw.toByteArray());
        }
        System.out.println("truong doi: " + fieldMap.size() + ", method doi: " + methodMap.size()
                + ", baload->saload: " + stats[0] + ", bastore->sastore: " + stats[1] + ", i2b->i2s: " + stats[2]
                + ", cap mang doi: " + stats[3] + ", doc/ghi qua Wide16: " + stats[4]
                + ", writeByte/readByte -> Short: " + stats[5]);
        for (String p : problems) System.out.println("CANH BAO " + p);
        if (!problems.isEmpty()) System.exit(2);
    }

    /** Trường nào được gán thẳng từ một trường giữ byte thì cũng giữ byte (bản sao tham chiếu bảng dữ liệu). */
    @SuppressWarnings("unchecked")
    static void propagateKeep(Map<String, ClassNode> classes) {
        boolean changed = true;
        while (changed) {
            changed = false;
            for (ClassNode cn : classes.values()) {
                for (Object o : cn.methods) {
                    MethodNode mn = (MethodNode) o;
                    for (AbstractInsnNode n = mn.instructions.getFirst(); n != null; n = n.getNext()) {
                        if (!(n instanceof FieldInsnNode) || (n.getOpcode() != GETFIELD && n.getOpcode() != GETSTATIC)) continue;
                        FieldInsnNode src = (FieldInsnNode) n;
                        if (!KEEP_FIELDS.contains(src.owner + "." + src.name + ":" + src.desc)) continue;
                        AbstractInsnNode d = next(n);
                        if (d instanceof FieldInsnNode && (d.getOpcode() == PUTFIELD || d.getOpcode() == PUTSTATIC)) {
                            FieldInsnNode dst = (FieldInsnNode) d;
                            if (KEEP_FIELDS.add(dst.owner + "." + dst.name + ":" + dst.desc)) {
                                System.out.println("GIU BYTE (ban sao) " + dst.owner + "." + dst.name + ":" + dst.desc);
                                changed = true;
                            }
                        }
                    }
                }
            }
        }
    }

    // ------------------------------------------------------------------ mô tả kiểu

    static final boolean SCALARS = !"arrays".equals(System.getenv("WIDEN_ONLY"));
    static final boolean ARRAYS = !"scalars".equals(System.getenv("WIDEN_ONLY"));

    static Type widen(Type t) {
        if (t.getSort() == Type.BYTE) return SCALARS ? Type.SHORT_TYPE : t;
        if (ARRAYS && t.getSort() == Type.ARRAY && t.getElementType().getSort() == Type.BYTE) {
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < t.getDimensions(); i++) sb.append('[');
            return Type.getType(sb.append('S').toString());
        }
        return t;
    }

    static String widenField(String desc) {
        return widen(Type.getType(desc)).getDescriptor();
    }

    static String widenMethod(String desc) {
        Type[] args = Type.getArgumentTypes(desc);
        for (int i = 0; i < args.length; i++) args[i] = widen(args[i]);
        return Type.getMethodDescriptor(widen(Type.getReturnType(desc)), args);
    }

    static String widenInternal(String internal) {
        // tên kiểu trong anewarray / checkcast: lớp thường hoặc mô tả mảng
        if (internal.startsWith("[")) return widenField(internal);
        return internal;
    }

    // ------------------------------------------------------------------ bước 1: khai báo

    @SuppressWarnings("unchecked")
    static void rewriteDeclarations(ClassNode cn) {
        Set<String> taken = new HashSet<String>();
        for (Object o : cn.fields) taken.add(((FieldNode) o).name + ":" + ((FieldNode) o).desc);
        for (Object o : cn.fields) {
            FieldNode f = (FieldNode) o;
            String key = cn.name + "." + f.name + ":" + f.desc;
            if (KEEP_FIELDS.contains(key)) continue;
            String nd = widenField(f.desc);
            if (nd.equals(f.desc)) continue;
            String name = f.name;
            if (taken.contains(name + ":" + nd)) {
                name = name + "_w";
                System.out.println("DOI TEN truong " + key + " -> " + name + ":" + nd);
            }
            taken.add(name + ":" + nd);
            fieldMap.put(key, new String[] {name, nd});
            f.name = name;
            f.desc = nd;
            f.signature = null;
        }
        Set<String> methods = new HashSet<String>();
        for (Object o : cn.methods) methods.add(((MethodNode) o).name + ((MethodNode) o).desc);
        for (Object o : cn.methods) {
            MethodNode m = (MethodNode) o;
            String nd = widenMethod(m.desc);
            if (nd.equals(m.desc)) continue;
            String name = m.name;
            if (methods.contains(name + nd)) {
                name = name + "_w";
                System.out.println("DOI TEN method " + cn.name + "." + m.name + m.desc + " -> " + name + nd);
            }
            methods.add(name + nd);
            methodMap.put(cn.name + "." + m.name + m.desc, new String[] {name, nd});
        }
    }

    // ------------------------------------------------------------------ bước 2: tham chiếu

    static void rewriteReferences(ClassNode cn, MethodNode mn) {
        String origKey = cn.name + "." + mn.name + mn.desc;
        mn.localVariables = null;
        mn.visibleLocalVariableAnnotations = null;
        mn.invisibleLocalVariableAnnotations = null;
        for (AbstractInsnNode n = mn.instructions.getFirst(); n != null; n = n.getNext()) {
            if (n instanceof FieldInsnNode) {
                FieldInsnNode fi = (FieldInsnNode) n;
                String[] to = fieldMap.get(fi.owner + "." + fi.name + ":" + fi.desc);
                if (to != null) {
                    fi.name = to[0];
                    fi.desc = to[1];
                }
            } else if (n instanceof MethodInsnNode) {
                MethodInsnNode mi = (MethodInsnNode) n;
                String[] to = methodMap.get(mi.owner + "." + mi.name + mi.desc);
                if (to != null) {
                    mi.name = to[0];
                    mi.desc = to[1];
                }
            }
        }
        String[] self = methodMap.get(origKey);
        if (self != null) {
            mn.name = self[0];
            mn.desc = self[1];
            mn.signature = null;
        }
    }

    // ------------------------------------------------------------------ bước 3: mã lệnh

    /** Giữ kiểu mảng / đối tượng khi phân tích (BasicInterpreter gộp hết về Object). */
    static final class Types extends BasicInterpreter {
        Types() { super(ASM9); }

        @Override public BasicValue newValue(Type type) {
            if (type != null && (type.getSort() == Type.ARRAY || type.getSort() == Type.OBJECT)) {
                return new BasicValue(type);
            }
            return super.newValue(type);
        }

        @Override public BasicValue binaryOperation(AbstractInsnNode insn, BasicValue a, BasicValue b)
                throws org.jetbrains.org.objectweb.asm.tree.analysis.AnalyzerException {
            if (insn.getOpcode() == AALOAD) {
                Type t = a.getType();
                if (t != null && t.getSort() == Type.ARRAY) {
                    return newValue(Type.getType(t.getDescriptor().substring(1)));
                }
                return newValue(Type.getObjectType("java/lang/Object"));
            }
            return super.binaryOperation(insn, a, b);
        }

        @Override public BasicValue merge(BasicValue a, BasicValue b) {
            if (a.equals(b)) return a;
            if (a.getType() != null && b.getType() != null && a.isReference() && b.isReference()) {
                Type ta = a.getType(), tb = b.getType();
                // null (Lnull;) hợp với mọi kiểu tham chiếu
                if ("Lnull;".equals(ta.getDescriptor())) return b;
                if ("Lnull;".equals(tb.getDescriptor())) return a;
            }
            return super.merge(a, b);
        }
    }

    /** Chế độ gỡ lỗi: số dòng = số thứ tự lệnh, để dấu vết lỗi chỉ ra đúng lệnh. */
    static void addLines(MethodNode mn) {
        int line = 0;
        for (AbstractInsnNode n = mn.instructions.getFirst(), nx; n != null; n = nx) {
            nx = n.getNext();
            if (n.getOpcode() < 0) continue;
            org.jetbrains.org.objectweb.asm.tree.LabelNode l = new org.jetbrains.org.objectweb.asm.tree.LabelNode();
            mn.instructions.insertBefore(n, l);
            mn.instructions.insertBefore(n, new org.jetbrains.org.objectweb.asm.tree.LineNumberNode(++line, l));
        }
    }

    static AbstractInsnNode prev(AbstractInsnNode n) {
        n = n.getPrevious();
        while (n != null && n.getOpcode() < 0) n = n.getPrevious();
        return n;
    }

    static AbstractInsnNode next(AbstractInsnNode n) {
        n = n.getNext();
        while (n != null && n.getOpcode() < 0) n = n.getNext();
        return n;
    }

    /** Lời gọi nằm trong phương thức lưu / nạp (dùng RecordStore hoặc luồng byte trong bộ nhớ)? */
    static boolean isSaveLoad(MethodNode mn) {
        for (AbstractInsnNode n = mn.instructions.getFirst(); n != null; n = n.getNext()) {
            if (n instanceof MethodInsnNode) {
                MethodInsnNode mi = (MethodInsnNode) n;
                if (mi.owner.startsWith("javax/microedition/rms/")) return true;
            }
        }
        return false;
    }

    static void rewriteCode(ClassNode cn, MethodNode mn) {
        boolean inConvert = CONVERT.contains(cn.name);
        String where = cn.name + "." + mn.name + mn.desc;
        String origName = null;
        for (Map.Entry<String, String[]> e : methodMap.entrySet()) {
            if (e.getValue()[0].equals(mn.name) && e.getValue()[1].equals(mn.desc) && e.getKey().startsWith(cn.name + ".")) {
                origName = e.getKey();
            }
        }
        if (origName == null) origName = cn.name + "." + mn.name + mn.desc;
        boolean keepAlloc = KEEP_ALLOC_METHODS.contains(origName);
        boolean saveLoad = isSaveLoad(mn);

        // (a) cấp phát mảng byte -> short
        for (AbstractInsnNode n = mn.instructions.getFirst(); n != null; n = n.getNext()) {
            if (n instanceof IntInsnNode && n.getOpcode() == NEWARRAY && ((IntInsnNode) n).operand == T_BYTE) {
                if (flipAlloc(inConvert && !keepAlloc, n)) {
                    ((IntInsnNode) n).operand = T_SHORT;
                    stats[3]++;
                }
            } else if (n instanceof TypeInsnNode && n.getOpcode() == ANEWARRAY) {
                TypeInsnNode t = (TypeInsnNode) n;
                String w = widenInternal(t.desc);
                if (!w.equals(t.desc) && flipAlloc(inConvert && !keepAlloc, n)) {
                    t.desc = w;
                    stats[3]++;
                }
            } else if (n instanceof MultiANewArrayInsnNode) {
                MultiANewArrayInsnNode t = (MultiANewArrayInsnNode) n;
                String w = widenField(t.desc);
                if (!w.equals(t.desc) && flipAlloc(inConvert && !keepAlloc, n)) {
                    t.desc = w;
                    stats[3]++;
                }
            } else if (n instanceof TypeInsnNode && (n.getOpcode() == CHECKCAST || n.getOpcode() == INSTANCEOF)) {
                TypeInsnNode t = (TypeInsnNode) n;
                if (inConvert) t.desc = widenInternal(t.desc);
            }
        }

        // (b) luồng: lời gọi đọc / ghi mảng và byte đơn
        for (AbstractInsnNode n = mn.instructions.getFirst(), nx; n != null; n = nx) {
            nx = n.getNext();
            if (!(n instanceof MethodInsnNode)) continue;
            MethodInsnNode mi = (MethodInsnNode) n;
            if (mi.owner.equals("java/lang/System") && mi.name.equals("arraycopy")) {
                // sao chép giữa mảng byte (bảng tài nguyên) và mảng short: Wide16.arraycopy tự đổi kiểu
                redirect(mn, mi, "arraycopy", "(Ljava/lang/Object;ILjava/lang/Object;II)V");
            } else if (mi.owner.startsWith("java/io/") && mi.owner.endsWith("Stream")) {
                String id = mi.name + mi.desc;
                // bản lưu (phương thức dùng RecordStore): mỗi phần tử short ghi 2 byte; còn lại (tệp tài
                // nguyên): mỗi byte của tệp thành một phần tử short, như bản gốc
                String sfx = saveLoad ? "" : "8";
                if (id.equals("read([B)I")) {
                    redirect(mn, mi, "read" + sfx, "(Ljava/io/InputStream;Ljava/lang/Object;)I");
                } else if (id.equals("read([BII)I")) {
                    redirect(mn, mi, "read" + sfx, "(Ljava/io/InputStream;Ljava/lang/Object;II)I");
                } else if (id.equals("write([B)V")) {
                    redirect(mn, mi, "write" + sfx, "(Ljava/io/OutputStream;Ljava/lang/Object;)V");
                } else if (id.equals("write([BII)V")) {
                    redirect(mn, mi, "write" + sfx, "(Ljava/io/OutputStream;Ljava/lang/Object;II)V");
                } else if (saveLoad && id.equals("writeByte(I)V")) {
                    mi.name = "writeShort";
                    stats[5]++;
                } else if (saveLoad && id.equals("readByte()B")) {
                    mi.name = "readShort";
                    mi.desc = "()S";
                    stats[5]++;
                }
            }
        }

        // (c) baload / bastore / aastore theo kiểu mảng thực
        Analyzer<BasicValue> analyzer = new Analyzer<BasicValue>(new Types());
        Frame<BasicValue>[] frames;
        try {
            frames = analyzer.analyze(cn.name, mn);
        } catch (Exception e) {
            problems.add(where + ": phan tich loi " + e);
            return;
        }
        List<AbstractInsnNode> loads = new ArrayList<AbstractInsnNode>();
        List<AbstractInsnNode> stores = new ArrayList<AbstractInsnNode>();
        List<AbstractInsnNode> rowStores = new ArrayList<AbstractInsnNode>();
        for (AbstractInsnNode n = mn.instructions.getFirst(); n != null; n = n.getNext()) {
            int op = n.getOpcode();
            if (op != BALOAD && op != BASTORE && op != AASTORE) continue;
            Frame<BasicValue> f = frames[mn.instructions.indexOf(n)];
            if (f == null) continue;
            int depth = op == BALOAD ? 2 : 3;
            BasicValue arr = f.getStack(f.getStackSize() - depth);
            Type t = arr.getType();
            if (t == null || t.getSort() != Type.ARRAY) {
                if (op != AASTORE) problems.add(where + ": mang khong ro kieu tai lenh " + mn.instructions.indexOf(n));
                continue;
            }
            Type elem = t.getElementType();
            if (op == AASTORE) {
                // mảng các mảng short: giá trị đưa vào phải là mảng short
                if (t.getDimensions() >= 2 && elem.getSort() == Type.SHORT) rowStores.add(n);
            } else if (elem.getSort() == Type.SHORT && t.getDimensions() == 1) {
                (op == BALOAD ? loads : stores).add(n);
            }
        }
        for (AbstractInsnNode n : loads) {
            mn.instructions.set(n, new InsnNode(SALOAD));
            stats[0]++;
        }
        for (AbstractInsnNode n : stores) {
            mn.instructions.set(n, new InsnNode(SASTORE));
            stats[1]++;
        }
        for (AbstractInsnNode n : rowStores) {
            AbstractInsnNode p = prev(n);
            if (p instanceof IntInsnNode && p.getOpcode() == NEWARRAY && ((IntInsnNode) p).operand == T_BYTE) {
                ((IntInsnNode) p).operand = T_SHORT;
                stats[3]++;
            } else if (p instanceof TypeInsnNode && p.getOpcode() == ANEWARRAY) {
                TypeInsnNode t = (TypeInsnNode) p;
                String w = widenInternal(t.desc);
                if (!w.equals(t.desc)) {
                    t.desc = w;
                    stats[3]++;
                }
            } else if (p instanceof MultiANewArrayInsnNode) {
                MultiANewArrayInsnNode t = (MultiANewArrayInsnNode) p;
                String w = widenField(t.desc);
                if (!w.equals(t.desc)) {
                    t.desc = w;
                    stats[3]++;
                }
            }
        }
        if (inConvert && System.getenv("WIDEN_KEEP_I2B") == null) {
            for (AbstractInsnNode n = mn.instructions.getFirst(), nx; n != null; n = nx) {
                nx = n.getNext();
                if (n.getOpcode() == I2B) {
                    mn.instructions.set(n, new InsnNode(I2S));
                    stats[2]++;
                }
            }
        }
    }

    static void redirect(MethodNode mn, MethodInsnNode mi, String name, String desc) {
        MethodInsnNode r = new MethodInsnNode(INVOKESTATIC, HELPER, name, desc, false);
        mn.instructions.set(mi, r);
        stats[4]++;
    }

    /**
     * Có đổi lệnh cấp phát mảng byte này sang short không? Lớp b, f, H: có (trừ bộ đệm đọc ảnh).
     * Lớp khác (e: dựng các mảng của f): chỉ khi mảng được gán thẳng vào trường đã đổi sang short.
     */
    static boolean flipAlloc(boolean inConvert, AbstractInsnNode alloc) {
        if (!ARRAYS) return false;
        if (inConvert) return true;
        AbstractInsnNode c = next(alloc);
        // bỏ qua phần gán giá trị đầu: dup, hằng, xastore
        while (c != null && (c.getOpcode() == DUP || (c.getOpcode() >= ICONST_M1 && c.getOpcode() <= ICONST_5)
                || c.getOpcode() == BIPUSH || c.getOpcode() == SIPUSH || c.getOpcode() == LDC
                || c.getOpcode() == BASTORE || c.getOpcode() == SASTORE || c.getOpcode() == IASTORE)) {
            c = next(c);
        }
        if (c instanceof FieldInsnNode && (c.getOpcode() == PUTFIELD || c.getOpcode() == PUTSTATIC)) {
            FieldInsnNode fi = (FieldInsnNode) c;
            Type t = Type.getType(fi.desc);
            return t.getSort() == Type.ARRAY && t.getElementType().getSort() == Type.SHORT
                    && CONVERT.contains(fi.owner);
        }
        return false;
    }
}
