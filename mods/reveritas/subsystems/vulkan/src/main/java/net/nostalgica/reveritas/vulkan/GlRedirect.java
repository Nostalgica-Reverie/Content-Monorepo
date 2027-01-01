package net.nostalgica.reveritas.vulkan;

import java.io.IOException;
import java.io.InputStream;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Handle;
import org.objectweb.asm.Label;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;

public final class GlRedirect {
    private static final String GL_PACKAGE = "org/lwjgl/opengl/";
    private static final String RENDERER = "net/nostalgica/reveritas/vulkan/";
    private static final String ADAPTER = "net/nostalgica/reveritas/vulkan/LwjglTwo";
    private static final String STRING = "Ljava/lang/String;";
    private static final String[] IMPLEMENTATIONS = {"GlFixed", "Matrices", "GlImmediate", "GlCurrent", "GlLists", "GlAttribs", "GlGet", "GlTextures",
            "GlFramebuffers", "GlPrograms", "GlBuffers", "GlArrays", "GlDraw", "GlQueries", "GlSync", "PixelTransfer", "GlEvaluators"};
    private static final String[] SUFFIXES = {"ARB", "EXT", "APPLE", "KHR", "OES", "ATI", "NV"};

    private final Map<String, String> targets = new HashMap<>();
    private final boolean queued;

    public GlRedirect(Function<String, InputStream> classes, boolean queued) {
        this.queued = queued;
        for (String name : IMPLEMENTATIONS) collect(RENDERER + "gl/" + name, classes);
        collect(ADAPTER, classes);
    }

    public Map<String, String> targets() {
        return targets;
    }

    private void collect(String owner, Function<String, InputStream> classes) {
        try (InputStream in = classes.apply(owner)) {
            if (in == null) throw new IllegalStateException("Missing " + owner);
            new ClassReader(in).accept(new ClassVisitor(Opcodes.ASM5) {
                @Override
                public MethodVisitor visitMethod(int access, String method, String desc, String signature, String[] exceptions) {
                    int entry = Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC;
                    if ((access & entry) == entry && (method.startsWith("gl") || method.startsWith("ngl"))) targets.put(method + desc, owner);
                    return null;
                }
            }, ClassReader.SKIP_CODE | ClassReader.SKIP_DEBUG);
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    public byte[] transform(byte[] bytes) {
        ClassReader reader = new ClassReader(bytes);
        String owner = reader.getClassName();
        boolean context = owner.equals(GL_PACKAGE + "GLContext"), factory = owner.equals(GL_PACKAGE + "ContextGL");
        if (!context && !factory && !owner.matches(GL_PACKAGE + "(GL\\d\\d|(AMD|APPLE|ARB|ATI|EXT|KHR|NV)[A-Z][A-Za-z0-9]*|INTELMapTexture|GREMEDY\\w+)")) return null;
        Set<String> wrappers = context || factory ? new HashSet<>() : wrappers(reader);
        boolean[] changed = new boolean[1];
        ClassWriter writer = new ClassWriter(reader, 0);
        reader.accept(new ClassVisitor(Opcodes.ASM5, writer) {
            @Override
            public MethodVisitor visitMethod(int access, String name, String desc, String signature, String[] exceptions) {
                boolean isNative = (access & Opcodes.ACC_NATIVE) != 0;
                MethodVisitor method;
                if (factory && name.equals("createImplementation")) {
                    method = super.visitMethod(access, name, desc, signature, exceptions);
                    writeContext(method);
                } else if (context && isNative && (name.equals("ngetFunctionAddress") || name.equals("resetNativeStubs"))) {
                    method = super.visitMethod(access & ~Opcodes.ACC_NATIVE, name, desc, signature, exceptions);
                    if (name.equals("ngetFunctionAddress")) method.visitInsn(Opcodes.LCONST_1);
                    finish(method, desc);
                } else if (isNative && name.startsWith("ngl")) {
                    method = super.visitMethod(access & ~Opcodes.ACC_NATIVE, name, desc, signature, exceptions);
                    writeCall(method, name, desc);
                } else if (wrappers.contains(name + desc)) {
                    method = super.visitMethod(access, name, desc, signature, exceptions);
                    writeCall(method, "n" + name, desc.replace(")", "J)"));
                } else {
                    return super.visitMethod(access, name, desc, signature, exceptions);
                }
                changed[0] = true;
                return null;
            }
        }, 0);
        return changed[0] ? writer.toByteArray() : null;
    }

    private Set<String> wrappers(ClassReader reader) {
        Set<String> found = new HashSet<>();
        reader.accept(new ClassVisitor(Opcodes.ASM5) {
            @Override
            public MethodVisitor visitMethod(int access, String name, String desc, String signature, String[] exceptions) {
                int entry = Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC;
                if ((access & entry) != entry || !name.startsWith("gl")) return null;
                String expected = wrapper(name, desc);
                if (expected == null || find("n" + name, desc) == null) return null;
                Shape shape = new Shape();
                return new MethodVisitor(Opcodes.ASM5, shape) {
                    @Override
                    public void visitEnd() {
                        if (shape.text.toString().equals(expected)) found.add(name + desc);
                    }
                };
            }
        }, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
        return found;
    }

    private static String wrapper(String name, String desc) {
        int capabilities = 0;
        StringBuilder loads = new StringBuilder();
        for (Type type : Type.getArgumentTypes(desc)) {
            if (type.getSort() >= Type.ARRAY) return null;
            loads.append(type.getOpcode(Opcodes.ILOAD)).append(' ').append(capabilities).append(';');
            capabilities += type.getSize();
        }
        int function = capabilities + 1, result = capabilities + 3;
        Type returned = Type.getReturnType(desc);
        if (returned.getSort() >= Type.ARRAY) return null;
        String load = Opcodes.LLOAD + " " + function + ";";
        String end = returned == Type.VOID_TYPE ? "" : returned.getOpcode(Opcodes.ISTORE) + " " + result + ";" + returned.getOpcode(Opcodes.ILOAD) + " " + result + ";";
        return "getCapabilities;" + Opcodes.ASTORE + " " + capabilities + ";" + Opcodes.ALOAD + " " + capabilities + ";" + name + ";" + Opcodes.LSTORE + " " + function + ";" + load
                + "checkFunctionAddress;" + loads + load + "n" + name + ";" + end + returned.getOpcode(Opcodes.IRETURN) + ";";
    }

    private static final class Shape extends MethodVisitor {
        final StringBuilder text = new StringBuilder();

        Shape() {
            super(Opcodes.ASM5);
        }

        private void add(Object part) {
            text.append(part).append(';');
        }

        @Override
        public void visitInsn(int opcode) {
            add(opcode);
        }

        @Override
        public void visitVarInsn(int opcode, int slot) {
            add(opcode + " " + slot);
        }

        @Override
        public void visitFieldInsn(int opcode, String owner, String name, String desc) {
            add(name);
        }

        @Override
        public void visitMethodInsn(int opcode, String owner, String name, String desc, boolean itf) {
            add(name);
        }

        @Override
        public void visitIntInsn(int opcode, int operand) {
            add("?");
        }

        @Override
        public void visitTypeInsn(int opcode, String type) {
            add("?");
        }

        @Override
        public void visitInvokeDynamicInsn(String name, String desc, Handle bootstrap, Object... arguments) {
            add("?");
        }

        @Override
        public void visitJumpInsn(int opcode, Label label) {
            add("?");
        }

        @Override
        public void visitLdcInsn(Object constant) {
            add("?");
        }

        @Override
        public void visitIincInsn(int slot, int increment) {
            add("?");
        }

        @Override
        public void visitTableSwitchInsn(int min, int max, Label fallback, Label... labels) {
            add("?");
        }

        @Override
        public void visitLookupSwitchInsn(Label fallback, int[] keys, Label[] labels) {
            add("?");
        }

        @Override
        public void visitMultiANewArrayInsn(String desc, int dimensions) {
            add("?");
        }
    }

    private static void writeContext(MethodVisitor method) {
        method.visitTypeInsn(Opcodes.NEW, GL_PACKAGE + "VulkanContext");
        method.visitInsn(Opcodes.DUP);
        method.visitMethodInsn(Opcodes.INVOKESPECIAL, GL_PACKAGE + "VulkanContext", "<init>", "()V", false);
        method.visitInsn(Opcodes.ARETURN);
        method.visitMaxs(2, 0);
        method.visitEnd();
    }

    private void writeCall(MethodVisitor method, String name, String desc) {
        String shape = desc.replace("J)", ")");
        boolean text = shape.endsWith(")" + STRING);
        String[] target = find(name.endsWith("BO") ? name.substring(0, name.length() - 2) : name, text ? shape.replace(")" + STRING, ")J") : shape);
        if (target != null) {
            int slot = 0;
            for (Type type : Type.getArgumentTypes(shape)) {
                method.visitVarInsn(type.getOpcode(Opcodes.ILOAD), slot);
                slot += type.getSize();
            }
            method.visitMethodInsn(Opcodes.INVOKESTATIC, queued ? RelayWriter.ENTRIES : target[1], target[0], target[2], false);
            if (text) method.visitMethodInsn(Opcodes.INVOKESTATIC, ADAPTER, "text", "(J)" + STRING, false);
        } else {
            method.visitLdcInsn(name.substring(1));
            method.visitMethodInsn(Opcodes.INVOKESTATIC, RENDERER + "bridge/Missing", "call", "(" + STRING + ")V", false);
            switch (Type.getReturnType(desc).getSort()) {
                case Type.VOID:
                    break;
                case Type.LONG:
                    method.visitInsn(Opcodes.LCONST_0);
                    break;
                case Type.FLOAT:
                    method.visitInsn(Opcodes.FCONST_0);
                    break;
                case Type.DOUBLE:
                    method.visitInsn(Opcodes.DCONST_0);
                    break;
                case Type.OBJECT:
                case Type.ARRAY:
                    method.visitInsn(Opcodes.ACONST_NULL);
                    break;
                default:
                    method.visitInsn(Opcodes.ICONST_0);
            }
        }
        finish(method, desc);
    }

    private static void finish(MethodVisitor method, String desc) {
        method.visitInsn(Type.getReturnType(desc).getOpcode(Opcodes.IRETURN));
        int size = Type.getArgumentsAndReturnSizes(desc) >> 2;
        method.visitMaxs(Math.max(size, 2), size);
        method.visitEnd();
    }

    private String[] find(String name, String desc) {
        for (String base : new String[]{name, name.substring(1)}) {
            String owner = targets.get(base + desc);
            if (owner != null) return new String[]{base, owner, desc};
            for (String suffix : SUFFIXES) {
                if (!base.endsWith(suffix)) continue;
                String core = base.substring(0, base.length() - suffix.length());
                owner = targets.get(core + desc);
                if (owner != null) return new String[]{core, owner, desc};
            }
        }
        return null;
    }
}
