import org.jetbrains.org.objectweb.asm.util.Printer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.jetbrains.org.objectweb.asm.ClassReader;
import org.jetbrains.org.objectweb.asm.ClassWriter;
import org.jetbrains.org.objectweb.asm.Opcodes;
import org.jetbrains.org.objectweb.asm.tree.*;
import org.jetbrains.org.objectweb.asm.tree.analysis.*;
import vn.bolac.host.EntityLayout;

/**
 * Đổi bố cục bảng thực thể của mã game (sau Widen): mọi hằng chỉ số cộng với mã người / công trình khi truy cập
 * bảng được ánh xạ bằng {@link EntityLayout#map}. Bảng là f.e_w và bản sao b.a_w. Công cụ theo dõi giá trị qua biến cục bộ
 * và chỉ đổi hằng khi MỌI nơi dùng hằng đó đều là chỉ số của bảng; trường hợp còn lại được liệt kê để xử lý tay.
 * Dùng: java -cp tools/lib/asm-jb.jar:<Layout>:tools/widen Restride <thư mục lớp vào> <ra>
 */
public final class Restride implements Opcodes {
    static final class Interp extends SourceInterpreter {
        final Map<AbstractInsnNode, List<AbstractInsnNode>> consumers = new IdentityHashMap<>();
        Interp() { super(ASM9); }
        @Override public SourceValue copyOperation(AbstractInsnNode insn, SourceValue v) { return v; }
        void use(AbstractInsnNode by, SourceValue... vs) {
            for (SourceValue v : vs) for (AbstractInsnNode p : v.insns) {
                List<AbstractInsnNode> l = consumers.computeIfAbsent(p, k -> new ArrayList<>());
                if (!l.contains(by)) l.add(by);
            }
        }
        @Override public SourceValue unaryOperation(AbstractInsnNode insn, SourceValue v) { use(insn, v); return super.unaryOperation(insn, v); }
        @Override public SourceValue binaryOperation(AbstractInsnNode insn, SourceValue a, SourceValue b) { use(insn, a, b); return super.binaryOperation(insn, a, b); }
        @Override public SourceValue ternaryOperation(AbstractInsnNode insn, SourceValue a, SourceValue b, SourceValue c) { use(insn, a, b, c); return super.ternaryOperation(insn, a, b, c); }
        @Override public SourceValue naryOperation(AbstractInsnNode insn, List<? extends SourceValue> vs) { use(insn, vs.toArray(new SourceValue[0])); return super.naryOperation(insn, vs); }
        @Override public void returnOperation(AbstractInsnNode insn, SourceValue v, SourceValue e) { use(insn, v); super.returnOperation(insn, v, e); }
    }

    static boolean isTable(AbstractInsnNode s) {
        return s instanceof FieldInsnNode fi && fi.getOpcode() == GETFIELD
                && ((fi.owner.equals("f") && fi.name.equals("e_w")) || (fi.owner.equals("b") && fi.name.equals("a_w")));
    }

    static Integer constant(AbstractInsnNode n) {
        int op = n.getOpcode();
        if (op >= ICONST_M1 && op <= ICONST_5) return op - ICONST_0;
        if (n instanceof IntInsnNode in && (op == BIPUSH || op == SIPUSH)) return in.operand;
        if (n instanceof LdcInsnNode l && l.cst instanceof Integer i) return i;
        return null;
    }

    static final Set<AbstractInsnNode> crit = java.util.Collections.newSetFromMap(new IdentityHashMap<>());

    static boolean isBase(int c) {
        if (c < 202 || c > 9983) return false;
        if (c < 8383) return c % 101 == 0;
        if (c < 9359) return (c - 8383) % 61 == 0;
        if (c < 9733) return (c - 9359) % 22 == 0;
        return (c - 9733) % 50 == 0;
    }

    /** Luật đổi hằng giới hạn số người (idrules.txt): "lớp.hàm@vị_trí giá_trị_gốc biểu_thức". */
    static final Map<String, String[]> idRules = new HashMap<>();
    static int rulesApplied;

    static void loadRules(Path file) throws java.io.IOException {
        for (String line : Files.readAllLines(file)) {
            line = line.trim();
            if (line.isEmpty() || line.startsWith("#")) continue;
            String[] p = line.split("\\s+");
            if (p[0].startsWith("!")) { noShift.add(p[0].substring(1)); continue; }
            idRules.put(p[0], new String[] {p[1], p[2]});
        }
    }

    static InsnList exprInsns(String expr) {
        InsnList l = new InsnList();
        if (expr.startsWith("SP")) { // hằng dương đi cặp với mã ô: c + 2*(NB-30)
            l.add(new LdcInsnNode(Integer.parseInt(expr.substring(2))));
            l.add(new FieldInsnNode(GETSTATIC, "vn/bolac/host/EntityLayout", "NB", "I"));
            l.add(new LdcInsnNode(30)); l.add(new InsnNode(ISUB));
            l.add(new InsnNode(ICONST_2)); l.add(new InsnNode(IMUL));
            l.add(new InsnNode(IADD));
            return l;
        }
        if (expr.startsWith("SH")) { // hằng mã ô dời theo số công trình: c - 2*(NB-30)
            l.add(new LdcInsnNode(Integer.parseInt(expr.substring(2))));
            l.add(new FieldInsnNode(GETSTATIC, "vn/bolac/host/EntityLayout", "NB", "I"));
            l.add(new LdcInsnNode(30)); l.add(new InsnNode(ISUB));
            l.add(new InsnNode(ICONST_2)); l.add(new InsnNode(IMUL));
            l.add(new InsnNode(ISUB));
            return l;
        }
        java.util.regex.Matcher mt = java.util.regex.Pattern.compile("(-?)(\\d*)(NPM|NBM|NP|NB)([+-]\\d+)?").matcher(expr);
        if (!mt.matches()) throw new IllegalArgumentException("bieu thuc " + expr);
        boolean neg = !mt.group(1).isEmpty();
        int mul = mt.group(2).isEmpty() ? 1 : Integer.parseInt(mt.group(2));
        l.add(new FieldInsnNode(GETSTATIC, "vn/bolac/host/EntityLayout", mt.group(3), "I"));
        if (mul != 1) { l.add(new LdcInsnNode(mul)); l.add(new InsnNode(IMUL)); }
        if (neg) l.add(new InsnNode(INEG));
        if (mt.group(4) != null) { l.add(new LdcInsnNode(Integer.parseInt(mt.group(4)))); l.add(new InsnNode(IADD)); }
        return l;
    }

    static int arraysGrown;

    /** Phóng to các mảng cấp phát theo cỡ phe (50, 100, 101 người; 30 công trình) trong lớp b, f: mảng lớn hơn không hại. */
    static void growArrays(ClassNode cn, MethodNode m) {
        if (!cn.name.equals("b") && !cn.name.equals("f")) return;
        for (AbstractInsnNode n : m.instructions.toArray()) {
            int op = n.getOpcode(), dims;
            if (op == NEWARRAY || op == ANEWARRAY) dims = 1;
            else if (n instanceof MultiANewArrayInsnNode ma) dims = ma.dims;
            else continue;
            AbstractInsnNode q = n.getPrevious();
            for (int d = 0; d < dims && q != null; d++, q = q.getPrevious()) {
                Integer c = constant(q);
                if (c == null) break;
                String e = c == 50 ? "NPM" : c == 100 ? "2NPM" : c == 101 ? "2NPM+1" : c == 30 ? "NBM" : null;
                if (e == null) continue;
                m.instructions.insert(q, exprInsns(e));
                AbstractInsnNode first = q.getNext();
                m.instructions.remove(q);
                q = first; // vòng lặp lùi về lệnh trước biểu thức vừa chèn
                arraysGrown++;
                if (System.getProperty("restride.arrays") != null) System.out.println("  mang " + cn.name + "." + m.name + m.desc + " " + e + " (" + c + ")");
            }
        }
    }

    /**
     * Bảng dữ liệu f.a (17638 byte nạp từ tài nguyên "/a") giờ là short (Widen): sửa bộ nạp trong lớp e để cấp mảng short,
     * đọc từng byte có dấu vào mảng đó, rồi gọi EntityLayout.applyTables để đặt khoảng mã người / thú theo NP.
     */
    static void tableLoader(ClassNode cn) {
        if (!cn.name.equals("e")) return;
        for (MethodNode m : cn.methods) {
            if (!m.name.equals("f") || !m.desc.equals("()V")) continue;
            for (AbstractInsnNode n : m.instructions.toArray()) {
                if (n instanceof FieldInsnNode fi && fi.owner.equals("f") && fi.name.equals("a") && fi.desc.equals("[B")) {
                    fi.name = "a_w";
                    fi.desc = "[S";
                } else if (n.getOpcode() == NEWARRAY && ((IntInsnNode) n).operand == T_BYTE) {
                    Integer c = n.getPrevious() == null ? null : constant(n.getPrevious());
                    if (c != null && c == 17638) ((IntInsnNode) n).operand = T_SHORT;
                } else if (n instanceof MethodInsnNode mi && mi.getOpcode() == INVOKEVIRTUAL && mi.name.equals("read") && mi.desc.equals("([BII)I")) {
                    m.instructions.set(n, new MethodInsnNode(INVOKESTATIC, "vn/bolac/host/Wide16", "readBytes",
                            "(Ljava/io/InputStream;Ljava/lang/Object;II)I", false));
                    // đối số thứ hai là mảng (Object): đã là tham chiếu mảng nên không cần ép kiểu
                } else if (n.getOpcode() == RETURN) {
                    InsnList h = new InsnList();
                    h.add(new VarInsnNode(ALOAD, 0));
                    h.add(new FieldInsnNode(GETFIELD, "e", "a", "Lf;"));
                    h.add(new MethodInsnNode(INVOKESTATIC, "vn/bolac/host/EntityLayout", "applyTables", "(Ljava/lang/Object;)V", false));
                    m.instructions.insertBefore(n, h);
                    tableLoaderHooks++;
                }
            }
        }
    }

    static int tableLoaderHooks;
    static int teamSites;

    /** Mọi "x * 50" / "x / 50" (x là phe hoặc mã người, không phải phần tử mảng) là cỡ phe: đổi thành NP. */
    static void teamRange(ClassNode cn, MethodNode m) {
        if (!cn.name.equals("b") && !cn.name.equals("f") && !cn.name.equals("H")) return;
        if (cn.name.equals("b") && m.name.equals("ai")) return; // x / 50 là toạ độ, không phải phe
        for (AbstractInsnNode n : m.instructions.toArray()) {
            Integer c = constant(n);
            if (c == null || c != 50) continue;
            AbstractInsnNode nx = n.getNext(), pv = n.getPrevious();
            if (nx == null || (nx.getOpcode() != IMUL && nx.getOpcode() != IDIV) || pv == null) continue;
            int po = pv.getOpcode();
            if (po == IALOAD || po == SALOAD || po == BALOAD) continue;
            m.instructions.insert(n, exprInsns("NP"));
            m.instructions.remove(n);
            teamSites++;
        }
    }

    static String txt(AbstractInsnNode n) {
        if (n == null) return "-";
        if (n instanceof FieldInsnNode f) return Printer.OPCODES[f.getOpcode()].toLowerCase() + " " + f.name + ":" + f.desc;
        if (n instanceof MethodInsnNode mi) return "call " + mi.name + mi.desc;
        if (n instanceof VarInsnNode v) return Printer.OPCODES[v.getOpcode()].toLowerCase() + " " + v.var;
        Integer c = constant(n);
        if (c != null) return (c >= 0 && c < EntityLayout.RB && c % EntityLayout.P_STRIDE == 0 ? "K" + c / EntityLayout.P_STRIDE : "#" + c);
        int o = n.getOpcode();
        return o >= 0 ? Printer.OPCODES[o].toLowerCase() : "?";
    }

    /** In mọi hằng nghi là mã người / giới hạn (để phân loại thủ công): lớp.hàm@vị_trí giá_trị || ngữ cảnh. */
    static void listSites(ClassNode cn, MethodNode m) {
        final int W = Integer.getInteger("restride.win", 6);
        AbstractInsnNode[] ins = m.instructions.toArray();
        for (int i = 0; i < ins.length; i++) {
            Integer c = constant(ins[i]);
            boolean bl = "b".equals(System.getProperty("restride.list")), pos = "p".equals(System.getProperty("restride.list"));
            if (pos && c != null) { if (c < 61 || c > 140) continue; boolean ng = false; for (int j = Math.max(0, i - 5); j <= Math.min(ins.length - 1, i + 5); j++) if (ins[j].getOpcode() == INEG) ng = true; if (!ng) continue; }
            if (c == null || (!pos && !(bl ? ((c <= -61 && c >= -130) || c == 29 || c == 30 || c == 31 || c == 60 || c == 61 || c == 62 || c == -29 || c == -30 || c == -31 || c == -32 || c == -60 || c == -61 || c == -62) : (c == 49 || c == 50 || c == 51 || c == 52 || c == 99 || c == 100 || c == 101 || c == 102 || c == 122)))) continue;
            StringBuilder sb = new StringBuilder();
            for (int j = Math.max(0, i - W); j <= Math.min(ins.length - 1, i + W / 2); j++) { if (j == i) sb.append("[#").append(c).append("] "); else sb.append(txt(ins[j])).append(" ; "); }
            System.out.println("SITE " + cn.name + "." + m.name + m.desc + "@" + i + " " + c + " || " + sb);
        }
    }

    static int shifted;
    static int dialogsOff;
    static final java.util.Set<String> noShift = new java.util.HashSet<>();

    /** Hằng mã ô trong [-130,-61] (vật thể, mã đặc biệt) của lớp b, f, H: dời xuống 2*(NB-30) trừ chỗ có luật riêng. */
    static boolean shiftEligible(ClassNode cn, AbstractInsnNode n) {
        if (!(cn.name.equals("b") || cn.name.equals("f") || cn.name.equals("H"))) return false;
        Integer c = constant(n);
        return c != null && c <= -61 && c >= -130;
    }

    static void applyRules(ClassNode cn, MethodNode m) {
        if (System.getProperty("restride.list") != null) listSites(cn, m);
        growArrays(cn, m);
        AbstractInsnNode[] ins = m.instructions.toArray();
        for (int i = 0; i < ins.length; i++) {
            String key = cn.name + "." + m.name + m.desc + "@" + i;
            // "iinc v, -61": đổi mã vật thể (dương) thành chỉ số bảng vật thể; mã đã dời 2*(NB-30) nên phải trừ thêm phần dời,
            // không thì vật thể có mã sâu hơn -110 làm tràn bảng e_w (cắt cụt vòng vẽ địa hình)
            if (ins[i] instanceof IincInsnNode && ins[i].getOpcode() == IINC && ((IincInsnNode) ins[i]).incr == -61
                    && (cn.name.equals("b") || cn.name.equals("f") || cn.name.equals("H"))) {
                int v = ((IincInsnNode) ins[i]).var;
                InsnList l = new InsnList();
                l.add(new VarInsnNode(ILOAD, v));
                l.add(new LdcInsnNode(61));
                l.add(new FieldInsnNode(GETSTATIC, "vn/bolac/host/EntityLayout", "NB", "I"));
                l.add(new LdcInsnNode(30)); l.add(new InsnNode(ISUB));
                l.add(new InsnNode(ICONST_2)); l.add(new InsnNode(IMUL));
                l.add(new InsnNode(IADD));
                l.add(new InsnNode(ISUB));
                l.add(new VarInsnNode(ISTORE, v));
                m.instructions.insert(ins[i], l);
                m.instructions.remove(ins[i]);
                shifted++;
                continue;
            }
            // bỏ hộp thoại nhân vật khi gặp địch / bị ăn thịt / bị bắt trẻ (f.b(I)V trong b.x() và b.i(I)):
            // thông báo "Phát hiện địch!" ở dải dưới (b.b(III)V gọi ngay trước đó) vẫn còn
            if (ins[i] instanceof MethodInsnNode && cn.name.equals("b")
                    && ((m.name.equals("x") && m.desc.equals("()V")) || (m.name.equals("i") && m.desc.equals("(I)V")))
                    && ((MethodInsnNode) ins[i]).owner.equals("f") && ((MethodInsnNode) ins[i]).name.equals("b")
                    && ((MethodInsnNode) ins[i]).desc.equals("(I)V")) {
                m.instructions.insert(ins[i], new InsnNode(POP2));
                m.instructions.remove(ins[i]);
                dialogsOff++;
                continue;
            }
            String[] r = idRules.get(key);
            if (r == null) {
                if (shiftEligible(cn, ins[i]) && !noShift.contains(key)) {
                    Integer sc = constant(ins[i]);
                    m.instructions.insert(ins[i], exprInsns("SH" + sc));
                    m.instructions.remove(ins[i]);
                    shifted++;
                }
                continue;
            }
            Integer c = constant(ins[i]);
            if (c == null || c != Integer.parseInt(r[0])) {
                problems.add("luat " + cn.name + "." + m.name + m.desc + "@" + i + ": hang so " + c + " khong phai " + r[0]);
                conflicts++;
                continue;
            }
            m.instructions.insert(ins[i], exprInsns(r[1]));
            m.instructions.remove(ins[i]);
            rulesApplied++;
        }
        teamRange(cn, m);
        if (System.getProperty("restride.trace") != null && cn.name.equals("b") && m.name.equals("c") && m.desc.equals("(IIII)V")) {
            InsnList h = new InsnList();
            for (int i = 1; i <= 4; i++) h.add(new VarInsnNode(ILOAD, i));
            h.add(new VarInsnNode(ALOAD, 0));
            h.add(new FieldInsnNode(GETFIELD, "b", "v", "I"));
            h.add(new MethodInsnNode(INVOKESTATIC, "vn/bolac/host/Dbg", "c", "(IIIII)V", false));
            m.instructions.insert(h);
        }
        if (System.getProperty("restride.trace") != null && (cn.name.equals("b") || cn.name.equals("f") || cn.name.equals("H"))) {
            for (AbstractInsnNode n : m.instructions.toArray()) {
                if (n.getOpcode() == SASTORE)
                    m.instructions.set(n, new MethodInsnNode(INVOKESTATIC, "vn/bolac/host/Dbg", "sastore", "([SII)V", false));
            }
        }
        // f.b(I)V mở hộp thoại nhân vật: ở trận tùy chỉnh (q >= 7) bỏ hẳn, chỉ chiến dịch mới có hội thoại
        if (cn.name.equals("f") && m.name.equals("b") && m.desc.equals("(I)V")) {
            InsnList pre = new InsnList();
            LabelNode keep = new LabelNode();
            pre.add(new VarInsnNode(ALOAD, 0));
            pre.add(new FieldInsnNode(GETFIELD, "f", "q", "B"));
            pre.add(new IntInsnNode(BIPUSH, 7));
            pre.add(new JumpInsnNode(IF_ICMPLT, keep));
            pre.add(new VarInsnNode(ILOAD, 1));
            pre.add(new JumpInsnNode(IFLT, keep));
            pre.add(new InsnNode(RETURN));
            pre.add(keep);
            m.instructions.insert(pre);
            dialogsOff++;
        }
    }

    static int conflicts0, changed, conflicts, skipped, sites;
    static final List<String> problems = new ArrayList<>();

    public static void main(String[] args) throws Exception {
        Path in = Paths.get(args[0]), out = Paths.get(args[1]);
        Files.createDirectories(out);
        if (args.length > 2) loadRules(Paths.get(args[2]));
        try (java.util.stream.Stream<Path> s = Files.list(in)) {
            for (Path p : (Iterable<Path>) s::iterator) {
                byte[] data = Files.readAllBytes(p);
                if (!p.toString().endsWith(".class")) { Files.write(out.resolve(p.getFileName()), data); continue; }
                ClassNode cn = new ClassNode();
                new ClassReader(data).accept(cn, 0);
                tableLoader(cn);
                for (MethodNode m : cn.methods) if (m.instructions.size() > 0) { method(cn, m); applyRules(cn, m); }
                if (cn.name.equals("e")) allocation(cn);
                ClassWriter cw = new ClassWriter(ClassWriter.COMPUTE_MAXS);
                cn.accept(cw);
                Files.write(out.resolve(p.getFileName()), cw.toByteArray());
            }
        }
        System.out.println("Restride: " + dialogsOff + " hop thoai gap dich da bo, " + teamSites + " cho x*50 theo phe, " + arraysGrown + " mang phong to, " + rulesApplied + " luat gioi han nguoi da ap dung, " + shifted + " hang so ma o doi, " + sites + " cho truy cap bang, " + changed + " hang so doi, "
                + skipped + " cho theo bang co so, " + conflicts + " xung dot");
        for (String s : problems) System.out.println("  ! " + s);
        if (conflicts > 0) System.exit(1);
    }

    /** Lớp e: cấp phát bảng thực thể (new short[9983]) và đổi bảng cơ sở thuộc tính sau khi đọc xong tài nguyên. */
    static void allocation(ClassNode cn) {
        int allocs = 0, hooks = 0;
        for (MethodNode m : cn.methods) {
            for (AbstractInsnNode n : m.instructions.toArray()) {
                if (n instanceof IntInsnNode in && in.getOpcode() == SIPUSH && in.operand == EntityLayout.OLD_SIZE
                        && n.getNext() instanceof IntInsnNode na && na.getOpcode() == NEWARRAY && na.operand == T_SHORT) {
                    in.operand = EntityLayout.SIZE;
                    allocs++;
                }
            }
            if (m.name.equals("f") && m.desc.equals("()V")) {
                for (AbstractInsnNode n : m.instructions.toArray()) {
                    if (n instanceof MethodInsnNode mi && mi.name.equals("close") && mi.owner.equals("java/io/InputStream") && hooks == 0) {
                        InsnList add = new InsnList();
                        add.add(new VarInsnNode(ALOAD, 0));
                        add.add(new FieldInsnNode(GETFIELD, "e", "a", "Lf;"));
                        add.add(new FieldInsnNode(GETFIELD, "f", "b", "[S"));
                        add.add(new MethodInsnNode(INVOKESTATIC, "vn/bolac/host/EntityLayout", "fixBases", "([S)V", false));
                        m.instructions.insertBefore(n.getPrevious() != null && n.getPrevious() instanceof VarInsnNode ? n.getPrevious() : n, add);
                        hooks++;
                    }
                }
            }
        }
        if (allocs != 1 || hooks != 1) problems.add("lop e: cap phat " + allocs + ", hook bang co so " + hooks + " (can dung 1 va 1)");
        else System.out.println("Restride: bang thuc the " + EntityLayout.SIZE + " o, hook bang co so da gan");
    }

    /** Đọc vào cây biểu thức chỉ số: gom hằng cơ sở (dấu cộng) và các phép tính nằm trong biểu thức. */
    static boolean walk(SourceValue v, boolean positive, int depth, Frame<SourceValue>[] fr,
                     Map<AbstractInsnNode, Integer> pos, Set<AbstractInsnNode> tree, Map<AbstractInsnNode, Integer> toChange) {
        if (v.insns.size() != 1 || depth > 6) return false;
        AbstractInsnNode p = v.insns.iterator().next();
        Integer c = constant(p);
        if (c != null) {
            if (positive && (depth <= 1 || isBase(c) || c == 0 || c == 101)) { toChange.put(p, c); return EntityLayout.map(c) != c; }
            return false;
        }
        int op = p.getOpcode();
        if (op == IADD || op == ISUB) {
            tree.add(p);
            Frame<SourceValue> fa = fr[pos.get(p)];
            int s = fa.getStackSize();
            boolean x = walk(fa.getStack(s - 2), positive, depth + 1, fr, pos, tree, toChange);
            boolean y = walk(fa.getStack(s - 1), op == ISUB ? !positive : positive, depth + 1, fr, pos, tree, toChange);
            if (x || y) crit.add(p);
            return x || y;
        } else if (op == INEG || op == I2S) {
            tree.add(p);
            Frame<SourceValue> fa = fr[pos.get(p)];
            boolean x = walk(fa.getStack(fa.getStackSize() - 1), op == INEG ? !positive : positive, depth + 1, fr, pos, tree, toChange);
            if (x) crit.add(p);
            return x;
        }
        return false;
    }

    static boolean isIndexOf(AbstractInsnNode access, AbstractInsnNode producer, Frame<SourceValue>[] fr, Map<AbstractInsnNode, Integer> pos) {
        Frame<SourceValue> f = fr[pos.get(access)];
        int sp = f.getStackSize();
        SourceValue idx = f.getStack(access.getOpcode() == SASTORE ? sp - 2 : sp - 1);
        return idx.insns.contains(producer);
    }

    static void method(ClassNode cn, MethodNode m) {
        conflicts0 = conflicts;
        crit.clear();
        Interp interp = new Interp();
        Analyzer<SourceValue> an = new Analyzer<>(interp);
        Frame<SourceValue>[] fr;
        try { fr = an.analyze(cn.name, m); } catch (AnalyzerException ex) { return; }
        AbstractInsnNode[] ins = m.instructions.toArray();
        Map<AbstractInsnNode, Integer> pos = new IdentityHashMap<>();
        for (int i = 0; i < ins.length; i++) pos.put(ins[i], i);

        // 1. chỉ số của từng chỗ truy cập bảng; duyệt cây phép cộng / trừ để tìm hằng cơ sở
        Set<AbstractInsnNode> tree = java.util.Collections.newSetFromMap(new IdentityHashMap<>());   // lệnh thuộc biểu thức chỉ số
        Map<AbstractInsnNode, Integer> toChange = new IdentityHashMap<>();
        for (int i = 0; i < ins.length; i++) {
            int op = ins[i].getOpcode();
            if ((op != SALOAD && op != SASTORE) || fr[i] == null) continue;
            Frame<SourceValue> f = fr[i];
            int sp = f.getStackSize();
            boolean store = op == SASTORE;
            SourceValue arr = f.getStack(store ? sp - 3 : sp - 2), idx = f.getStack(store ? sp - 2 : sp - 1);
            boolean table = false;
            for (AbstractInsnNode s : arr.insns) if (isTable(s)) table = true;
            if (!table) continue;
            sites++;
            walk(idx, true, 0, fr, pos, tree, toChange);
        }
        int conflictsBefore = conflicts0;
        // 3. mọi nơi dùng hằng / phép cộng phải nằm trong biểu thức chỉ số của bảng
        Set<AbstractInsnNode> all = java.util.Collections.newSetFromMap(new IdentityHashMap<>());
        all.addAll(crit);
        all.addAll(toChange.keySet());
        for (AbstractInsnNode q : all) {
            if (toChange.containsKey(q) && EntityLayout.map(toChange.get(q)) == toChange.get(q)) continue;
            List<AbstractInsnNode> cons = interp.consumers.get(q);
            boolean ok = cons != null;
            if (cons != null) for (AbstractInsnNode c : cons) {
                if (tree.contains(c)) continue;
                if ((c.getOpcode() == SALOAD || c.getOpcode() == SASTORE) && isIndexOf(c, q, fr, pos)) continue;
                ok = false;
            }
            if (!ok) {
                conflicts++;
                problems.add(cn.name + "." + m.name + m.desc + " @" + pos.get(q) + (toChange.containsKey(q) ? " hang so " + toChange.get(q) : " phep tinh")
                        + " con duoc dung ngoai chi so bang");
            }
        }
        if (System.getProperty("restride.others") != null) {
            for (int i = 0; i < ins.length; i++) {
                Integer c = constant(ins[i]);
                if (c != null && !toChange.containsKey(ins[i]) && isBase(c))
                    System.out.println("  ? " + cn.name + "." + m.name + m.desc + " @" + i + " hang so " + c + " khong phai chi so bang");
            }
        }
        if (conflicts > conflictsBefore) return;
        for (Map.Entry<AbstractInsnNode, Integer> en : toChange.entrySet()) {
            AbstractInsnNode q = en.getKey();
            int nv = EntityLayout.map(en.getValue());
            if (nv == en.getValue()) continue;
            AbstractInsnNode repl = nv >= -1 && nv <= 5 ? new InsnNode(ICONST_0 + nv)
                    : nv >= -128 && nv <= 127 ? new IntInsnNode(BIPUSH, nv)
                    : nv >= -32768 && nv <= 32767 ? new IntInsnNode(SIPUSH, nv) : new LdcInsnNode(nv);
            if (nv == -1) repl = new InsnNode(ICONST_M1);
            m.instructions.set(q, repl);
            changed++;
        }
    }
}
