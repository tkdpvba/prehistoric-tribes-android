import org.jetbrains.org.objectweb.asm.*;
import org.jetbrains.org.objectweb.asm.tree.*;
import java.io.*;
import java.util.*;
import java.util.zip.*;
public class CandidateLiterals {
    public static void main(String[] a) throws Exception {
        Set<Integer> targets = new HashSet<>(); for (String s : a[1].split(",")) targets.add(Integer.parseInt(s));
        ZipInputStream in = new ZipInputStream(new FileInputStream(a[0]));
        ZipEntry e;
        Map<String,List<Integer>> h = new TreeMap<>();
        while ((e = in.getNextEntry()) != null) {
            byte[] data = in.readAllBytes();
            if (!e.getName().endsWith(".class")) continue;
            ClassNode cn = new ClassNode();
            new ClassReader(data).accept(cn, ClassReader.SKIP_FRAMES);
            for (MethodNode m : cn.methods) {
                AbstractInsnNode[] ins = m.instructions.toArray();
                for (int i = 0; i < ins.length; i++) {
                    AbstractInsnNode n = ins[i]; Integer v = null; int op = n.getOpcode();
                    if (op >= Opcodes.ICONST_M1 && op <= Opcodes.ICONST_5) v = op - Opcodes.ICONST_0;
                    else if (op == Opcodes.BIPUSH || op == Opcodes.SIPUSH) v = ((IntInsnNode) n).operand;
                    if (v == null || !targets.contains(v)) continue;
                    // bỏ hằng chỉ số của e: theo sau là iload/getfield rồi iadd rồi saload ... bỏ qua nếu v>=101 && v%101==0
                    if (v >= 101 && v % 101 == 0) continue;
                    h.computeIfAbsent(cn.name + "." + m.name + m.desc + " (" + ins.length + ")", k -> new ArrayList<>()).add(v);
                }
            }
        }
        for (var en : h.entrySet()) System.out.println(en.getKey() + " " + en.getValue());
    }
}
