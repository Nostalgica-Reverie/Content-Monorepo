package net.nostalgica.reveritas.vulkan;

import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

final class WindowRedirect {
    private static final String IMPLEMENTATION = "()Lorg/lwjgl/opengl/DisplayImplementation;";

    private WindowRedirect() {
    }

    static byte[] transform(byte[] display) {
        ClassReader reader = new ClassReader(display);
        ClassWriter writer = new ClassWriter(reader, 0);
        boolean[] changed = new boolean[1];
        reader.accept(new ClassVisitor(Opcodes.ASM5, writer) {
            @Override
            public MethodVisitor visitMethod(int access, String name, String desc, String signature, String[] exceptions) {
                MethodVisitor method = super.visitMethod(access, name, desc, signature, exceptions);
                if (!name.equals("createDisplayImplementation") || !desc.equals(IMPLEMENTATION)) return method;
                method.visitCode();
                method.visitMethodInsn(Opcodes.INVOKESTATIC, "org/lwjgl/opengl/SdlDisplay", "open", IMPLEMENTATION, false);
                method.visitInsn(Opcodes.ARETURN);
                method.visitMaxs(1, 0);
                method.visitEnd();
                changed[0] = true;
                return null;
            }
        }, 0);
        if (!changed[0]) throw new IllegalStateException("LWJGL 2 creates its window in an unknown way");
        return writer.toByteArray();
    }
}
