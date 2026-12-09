import org.jetbrains.org.objectweb.asm.*;
import org.jetbrains.org.objectweb.asm.tree.*;
import org.jetbrains.org.objectweb.asm.tree.analysis.*;
import java.io.*;
import java.util.*;
import java.util.zip.*;
public class EntityAccess {
    static class Interp extends SourceInterpreter {
        Interp() { super(Opcodes.ASM9); }
        @Override public SourceValue copyOperation(AbstractInsnNode insn, SourceValue v) { return v; }
    }
    static boolean isE(SourceValue arr) {
        for (AbstractInsnNode s : arr.insns) if (s instanceof FieldInsnNode fi && fi.owner.equals("f") && fi.name.equals("e_w")) return true;
        return false;
    }
    static String expr(SourceValue v, int d) {
        if (v.insns.size() != 1) return "{" + v.insns.size() + "}";
        AbstractInsnNode n = v.insns.iterator().next();
        int op = n.getOpcode();
        if (op >= Opcodes.ICONST_M1 && op <= Opcodes.ICONST_5) return "" + (op - Opcodes.ICONST_0);
        if (n instanceof IntInsnNode in && (op == Opcodes.BIPUSH || op == Opcodes.SIPUSH)) return "" + in.operand;
        if (n instanceof LdcInsnNode l) return "" + l.cst;
        if (op == Opcodes.ILOAD) return "v";
        return "?" + op;
    }
    public static void main(String[] a) throws Exception {
        ZipInputStream in = new ZipInputStream(new FileInputStream(a[0]));
        ZipEntry ze;
        Map<String,Integer> kinds = new TreeMap<>();
        int total = 0, methods = 0;
        Set<Integer> consts = new TreeSet<>();
        PrintStream out = new PrintStream(new FileOutputStream(a[1]));
        while ((ze = in.getNextEntry()) != null) {
            byte[] data = in.readAllBytes();
            if (!ze.getName().endsWith(".class")) continue;
            ClassNode cn = new ClassNode();
            new ClassReader(data).accept(cn, ClassReader.SKIP_FRAMES);
            for (MethodNode m : cn.methods) {
                if (m.instructions.size() == 0) continue;
                Analyzer<SourceValue> an = new Analyzer<>(new Interp());
                Frame<SourceValue>[] fr;
                try { fr = an.analyze(cn.name, m); } catch (Exception ex) { System.out.println("skip " + cn.name + "." + m.name); continue; }
                AbstractInsnNode[] ins = m.instructions.toArray();
                boolean any = false;
                for (int i = 0; i < ins.length; i++) {
                    int op = ins[i].getOpcode();
                    if (op != Opcodes.SALOAD && op != Opcodes.SASTORE) continue;
                    Frame<SourceValue> f = fr[i];
                    if (f == null) continue;
                    int sp = f.getStackSize();
                    boolean store = op == Opcodes.SASTORE;
                    SourceValue arr = f.getStack(store ? sp - 3 : sp - 2), idx = f.getStack(store ? sp - 2 : sp - 1);
                    if (!isE(arr)) continue;
                    any = true; total++;
                    String k;
                    if (idx.insns.size() == 1 && idx.insns.iterator().next().getOpcode() == Opcodes.IADD) {
                        AbstractInsnNode add = idx.insns.iterator().next();
                        Frame<SourceValue> fa = fr[Arrays.asList(ins).indexOf(add)];
                        int s2 = fa.getStackSize();
                        String x = expr(fa.getStack(s2 - 2), 0), y = expr(fa.getStack(s2 - 1), 0);
                        k = "ADD(" + (x.matches("-?\\d+") ? "C" : x) + "," + (y.matches("-?\\d+") ? "C" : y) + ")";
                        if (x.matches("-?\\d+")) consts.add(Integer.parseInt(x));
                        if (y.matches("-?\\d+")) consts.add(Integer.parseInt(y));
                    } else {
                        k = expr(idx, 0); if (k.matches("-?\\d+")) { consts.add(Integer.parseInt(k)); k = "C"; }
                    }
                    kinds.merge(k, 1, Integer::sum);
                    out.println(cn.name + "." + m.name + m.desc + " @" + i + (store ? " ST " : " LD ") + k);
                }
                if (any) methods++;
            }
        }
        System.out.println("sites=" + total + " methods=" + methods);
        kinds.entrySet().stream().sorted((p, q) -> q.getValue() - p.getValue()).limit(15).forEach(e -> System.out.println(e.getValue() + " " + e.getKey()));
        int mult = 0, non = 0; List<Integer> nm = new ArrayList<>();
        for (int c : consts) if (c % 101 == 0 || (-c) % 101 == 0) mult++; else { non++; nm.add(c); }
        System.out.println("hang so khac nhau: " + consts.size() + " boi cua 101: " + mult + " khac: " + non + " " + nm.subList(0, Math.min(40, nm.size())));
    }
}
