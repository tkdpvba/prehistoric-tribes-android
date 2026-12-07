import org.jetbrains.org.objectweb.asm.*;
import org.jetbrains.org.objectweb.asm.tree.*;
import org.jetbrains.org.objectweb.asm.tree.analysis.*;
import java.io.*;
import java.util.*;
import java.util.zip.*;
public class EntityIndexes {
    static String ex(AbstractInsnNode n, Frame<SourceValue> fr, Analyzer<SourceValue> an, MethodNode m, int depth) { return "?"; }
    static Map<String,Integer> hist = new TreeMap<>();
    public static void main(String[] a) throws Exception {
        ZipInputStream in = new ZipInputStream(new FileInputStream(a[0]));
        ZipEntry e;
        String field = a[1];
        PrintStream out = new PrintStream(new FileOutputStream(a[2]));
        while ((e = in.getNextEntry()) != null) {
            byte[] data = in.readAllBytes();
            if (!e.getName().endsWith(".class")) continue;
            ClassNode cn = new ClassNode();
            new ClassReader(data).accept(cn, ClassReader.SKIP_FRAMES);
            for (MethodNode m : cn.methods) {
                if (m.instructions.size() == 0) continue;
                Analyzer<SourceValue> an = new Analyzer<>(new SourceInterpreter());
                Frame<SourceValue>[] fr;
                try { fr = an.analyze(cn.name, m); } catch (Exception ex) { continue; }
                AbstractInsnNode[] ins = m.instructions.toArray();
                for (int i = 0; i < ins.length; i++) {
                    int op = ins[i].getOpcode();
                    if (op != Opcodes.SALOAD && op != Opcodes.SASTORE && op != Opcodes.BALOAD && op != Opcodes.BASTORE) continue;
                    Frame<SourceValue> f = fr[i];
                    if (f == null) continue;
                    int sp = f.getStackSize();
                    boolean store = op == Opcodes.SASTORE || op == Opcodes.BASTORE;
                    SourceValue arr = f.getStack(store ? sp - 3 : sp - 2), idx = f.getStack(store ? sp - 2 : sp - 1);
                    boolean isE = false;
                    for (AbstractInsnNode s : arr.insns) if (s instanceof FieldInsnNode fi && fi.name.equals(field)) isE = true;
                    if (!isE) continue;
                    String ex = expr(idx, fr, ins, m, 0);
                    out.println(cn.name + "." + m.name + m.desc + " @" + i + " " + (store ? "ST " : "LD ") + ex);
                }
            }
        }
        out.close();
    }
    static String expr(SourceValue v, Frame<SourceValue>[] fr, AbstractInsnNode[] ins, MethodNode m, int d) {
        if (v.insns.size() != 1 || d > 12) return v.insns.size() > 1 ? "{multi}" : "?";
        AbstractInsnNode n = v.insns.iterator().next();
        int idx = m.instructions.indexOf(n);
        Frame<SourceValue> f = fr[idx];
        int op = n.getOpcode();
        if (f == null) return "?";
        int sp = f.getStackSize();
        switch (op) {
            case Opcodes.ICONST_M1: return "-1";
            case Opcodes.ICONST_0: return "0"; case Opcodes.ICONST_1: return "1"; case Opcodes.ICONST_2: return "2";
            case Opcodes.ICONST_3: return "3"; case Opcodes.ICONST_4: return "4"; case Opcodes.ICONST_5: return "5";
            case Opcodes.BIPUSH: case Opcodes.SIPUSH: return "" + ((IntInsnNode) n).operand;
            case Opcodes.LDC: return "" + ((LdcInsnNode) n).cst;
            case Opcodes.IADD: return "(" + expr(f.getStack(sp - 2), fr, ins, m, d + 1) + "+" + expr(f.getStack(sp - 1), fr, ins, m, d + 1) + ")";
            case Opcodes.ISUB: return "(" + expr(f.getStack(sp - 2), fr, ins, m, d + 1) + "-" + expr(f.getStack(sp - 1), fr, ins, m, d + 1) + ")";
            case Opcodes.IMUL: return "(" + expr(f.getStack(sp - 2), fr, ins, m, d + 1) + "*" + expr(f.getStack(sp - 1), fr, ins, m, d + 1) + ")";
            case Opcodes.ILOAD: return "v" + ((VarInsnNode) n).var;
            case Opcodes.GETFIELD: return "f." + ((FieldInsnNode) n).name;
            case Opcodes.GETSTATIC: return "s." + ((FieldInsnNode) n).name;
            case Opcodes.SALOAD: case Opcodes.BALOAD: return "arr[" + expr(f.getStack(sp - 1), fr, ins, m, d + 1) + "]";
            case Opcodes.I2S: case Opcodes.I2B: return expr(f.getStack(sp - 1), fr, ins, m, d + 1);
            case Opcodes.INVOKEVIRTUAL: case Opcodes.INVOKESTATIC: case Opcodes.INVOKESPECIAL: return "call:" + ((MethodInsnNode) n).name;
            default: return "op" + op;
        }
    }
}
