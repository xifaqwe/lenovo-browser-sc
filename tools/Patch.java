import java.io.*;
import java.util.*;
import org.jf.dexlib2.*;
import org.jf.dexlib2.iface.*;
import org.jf.dexlib2.iface.instruction.*;
import org.jf.dexlib2.immutable.*;
import org.jf.dexlib2.immutable.instruction.*;
import org.jf.dexlib2.immutable.reference.*;
import org.jf.dexlib2.writer.io.FileDataStore;
import org.jf.dexlib2.writer.pool.DexPool;

public class Patch {
  static int changes;

  static Method update(Method m) {
    String name = m.getName();
    String handler;
    List<String> params;
    switch (name) {
      case "onPress":
        handler = "press";
        params = Arrays.asList("I", "Ljava/lang/String;");
        break;
      case "onKey":
        handler = "code";
        params = Arrays.asList("I");
        break;
      case "onNewKey":
        handler = "codeLabel";
        params = Arrays.asList("I", "[I", "Z", "I", "I", "Ljava/lang/String;");
        break;
      case "onText":
        handler = "symbol";
        params = Arrays.asList("Ljava/lang/CharSequence;");
        break;
      case "recycle":
        handler = "reset";
        params = Collections.emptyList();
        break;
      default:
        return m;
    }

    MethodImplementation impl = m.getImplementation();
    if (!impl.getTryBlocks().isEmpty() || (m.getAccessFlags() & 8) != 0) {
      throw new IllegalStateException("cannot hook method: " + name);
    }

    int reg = impl.getRegisterCount();
    int first = reg - m.getParameters().size();
    for (int j = 0; j < params.size(); j++) {
      if (!params.get(j).equals(m.getParameterTypes().get(j).toString())) {
        throw new IllegalStateException("param mismatch on " + name + " index " + j);
      }
    }

    List<Instruction> body = new ArrayList<>();
    body.add(new ImmutableInstruction3rc(
        Opcode.INVOKE_STATIC_RANGE,
        params.isEmpty() ? 0 : first,
        params.size(),
        new ImmutableMethodReference("Lcom/sohu/inputmethod/sogou/BangTap;", handler, params, "V")));
    body.add(new ImmutableInstruction10x(Opcode.NOP));
    for (Instruction i : impl.getInstructions()) {
      body.add(i);
    }

    changes++;
    System.out.println(name + " -> " + handler + " (first param reg v" + first + ")");

    return new ImmutableMethod(
        m.getDefiningClass(),
        name,
        m.getParameters(),
        m.getReturnType(),
        m.getAccessFlags(),
        m.getAnnotations(),
        m.getHiddenApiRestrictions(),
        new ImmutableMethodImplementation(reg, body, impl.getTryBlocks(), null));
  }

  public static void main(String[] args) throws Exception {
    Opcodes ops = Opcodes.forApi(23);
    DexFile src = DexFileFactory.loadDexFile(new File("classes7.dex"), ops);
    DexPool pool = new DexPool(ops);
    int n = 0;

    for (ClassDef c : src.getClasses()) {
      if ("Leya;".equals(c.getType())) {
        List<Method> all = new ArrayList<>();
        for (Method m : c.getMethods()) {
          all.add(update(m));
        }
        c = new ImmutableClassDef(
            c.getType(),
            c.getAccessFlags(),
            c.getSuperclass(),
            c.getInterfaces(),
            c.getSourceFile(),
            c.getAnnotations(),
            c.getFields(),
            all);
      }
      pool.internClass(c);
      n++;
    }

    if (changes != 5) {
      throw new IllegalStateException("expected to hook 5 methods, got " + changes);
    }

    System.out.println(n + " classes processed");
    FileDataStore dest = new FileDataStore(new File("out7.dex"));
    pool.writeTo(dest);
    dest.close();
    System.out.println("Wrote out7.dex");
  }
}
