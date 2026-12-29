package net.nostalgica.celeritas.vulkan;

import java.io.IOException;
import java.io.InputStream;
import java.util.HashMap;
import java.util.Map;
import java.util.function.Function;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;

/** Gives LWJGL 2's native GL methods Java bodies that call the renderer. */
public final class GlRedirect {
    private static final String GL_PACKAGE = "org/lwjgl/opengl/";
    private static final String RENDERER = "net/nostalgica/celeritas/vulkan/";
    private static final String ADAPTER = "net/nostalgica/celeritas/vulkan/LwjglTwo";
    private static final String STRING = "Ljava/lang/String;";
    private static final String[] IMPLEMENTATIONS = {"GlFixed", "Matrices", "GlImmediate", "GlCurrent", "GlLists", "GlAttribs", "GlGet", "GlTextures",
            "GlFramebuffers", "GlPrograms", "GlBuffers", "GlArrays", "GlDraw", "GlQueries", "GlSync", "PixelTransfer", "GlEvaluators"};
    private static final String[] SUFFIXES = {"ARB", "EXT", "APPLE", "KHR", "OES", "ATI", "NV"};

    /** Name and descriptor to the class that implements it. */
    private final Map<String, String> targets = new HashMap<>();

    /** @param classes reads a class file by internal name */
    public GlRedirect(Function<String, InputStream> classes) {
        for (String name : IMPLEMENTATIONS) collect(RENDERER + "gl/" + name, classes);
        collect(ADAPTER, classes);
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

    /** The patched class, or null when it has nothing to redirect. */
    public byte[] transform(byte[] bytes) {
        ClassReader reader = new ClassReader(bytes);
        String owner = reader.getClassName();
        boolean context = owner.equals(GL_PACKAGE + "GLContext"), factory = owner.equals(GL_PACKAGE + "ContextGL");
        if (!context && !factory && !owner.matches(GL_PACKAGE + "(GL\\d\\d|(AMD|APPLE|ARB|ATI|EXT|KHR|NV)[A-Z][A-Za-z0-9]*|INTELMapTexture|GREMEDY\\w+)")) return null;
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
                    // Only null checks look at the address, since every function is redirected.
                    if (name.equals("ngetFunctionAddress")) method.visitInsn(Opcodes.LCONST_1);
                    finish(method, desc);
                } else if (isNative && name.startsWith("ngl")) {
                    method = super.visitMethod(access & ~Opcodes.ACC_NATIVE, name, desc, signature, exceptions);
                    writeCall(method, name, desc);
                } else {
                    return super.visitMethod(access, name, desc, signature, exceptions);
                }
                changed[0] = true;
                return null;
            }
        }, 0);
        return changed[0] ? writer.toByteArray() : null;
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
        // The last argument is the function pointer, and BO marks an offset into a buffer object.
        String shape = desc.replace("J)", ")");
        boolean text = shape.endsWith(")" + STRING);
        String[] target = find(name.endsWith("BO") ? name.substring(0, name.length() - 2) : name, text ? shape.replace(")" + STRING, ")J") : shape);
        if (target != null) {
            int slot = 0;
            for (Type type : Type.getArgumentTypes(shape)) {
                method.visitVarInsn(type.getOpcode(Opcodes.ILOAD), slot);
                slot += type.getSize();
            }
            method.visitMethodInsn(Opcodes.INVOKESTATIC, target[1], target[0], target[2], false);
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

    /** {name, owner, descriptor} of the implementation, or null. */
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
