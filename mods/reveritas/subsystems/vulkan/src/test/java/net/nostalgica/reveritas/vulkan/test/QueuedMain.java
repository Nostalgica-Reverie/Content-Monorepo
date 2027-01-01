package net.nostalgica.reveritas.vulkan.test;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.HashMap;
import java.util.Map;
import java.util.TreeMap;
import net.nostalgica.reveritas.vulkan.GlRedirect;
import net.nostalgica.reveritas.vulkan.RelayWriter;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Handle;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

public final class QueuedMain extends ClassLoader {
    private static final String PACKAGE = "net/nostalgica/reveritas/vulkan/", RELAY = PACKAGE + "relay/Relay", INSTALLER = PACKAGE + "VulkanInstaller";
    private static final Map<String, String> DIRECT = Map.of("gl/ModelParts.draw", "drawModel", "gl/ModelParts.item", "drawItem", "gl/GlImmediate.letter", "drawLetter", "gl/GlImmediate.line", "drawLine");

    private final Map<String, String> targets;
    private final Map<String, byte[]> written;

    private QueuedMain() {
        super(QueuedMain.class.getClassLoader());
        targets = new GlRedirect(this::methods, true).targets();
        RelayWriter writer = new RelayWriter(targets, this::methods);
        written = new HashMap<>(writer.write());
        Map<String, StringBuilder> kinds = new TreeMap<>();
        writer.kinds().forEach((name, kind) -> kinds.computeIfAbsent(kind, k -> new StringBuilder()).append(' ').append(name, 0, name.indexOf('(')));
        kinds.forEach((kind, names) -> System.out.println(kind + " " + names.chars().filter(c -> c == ' ').count() + (Boolean.getBoolean("reveritas.vulkan.names") ? names : "")));
    }

    public static void main(String[] args) throws Exception {
        QueuedMain loader = new QueuedMain();
        Thread.currentThread().setContextClassLoader(loader);
        loader.loadClass("net.nostalgica.reveritas.vulkan.gl.RelayTests").getMethod("run").invoke(null);
        loader.loadClass("net.nostalgica.reveritas.vulkan.test.FixedMain").getMethod("main", String[].class).invoke(null, (Object) new String[] {"draw"});
    }

    private InputStream read(String name) {
        return getParent().getResourceAsStream(name + ".class");
    }

    private InputStream methods(String name) {
        try (InputStream in = read(name)) {
            if (in == null) return null;
            ClassWriter writer = new ClassWriter(0);
            new ClassReader(in).accept(new ClassVisitor(Opcodes.ASM9) {
                @Override
                public void visit(int version, int access, String type, String signature, String parent, String[] interfaces) {
                    writer.visit(Opcodes.V1_8, access, type, null, parent, interfaces);
                }

                @Override
                public MethodVisitor visitMethod(int access, String method, String desc, String signature, String[] exceptions) {
                    writer.visitMethod(access, method, desc, null, null).visitEnd();
                    return null;
                }
            }, ClassReader.SKIP_CODE);
            return new ByteArrayInputStream(writer.toByteArray());
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    private static boolean isTest(String name) {
        return name.startsWith(PACKAGE + "test/") || name.startsWith(PACKAGE + "gl/") && name.replaceAll("\\$.*", "").endsWith("Tests");
    }

    private static boolean isLayer(String name) {
        return name.startsWith(PACKAGE) && !isTest(name) && !name.startsWith(PACKAGE + "relay/") && !name.startsWith(PACKAGE + "gl/Relay") && !name.equals(INSTALLER);
    }

    @Override
    protected Class<?> loadClass(String name, boolean resolve) throws ClassNotFoundException {
        String path = name.replace('.', '/');
        if (!path.startsWith(PACKAGE)) return super.loadClass(name, resolve);
        synchronized (getClassLoadingLock(name)) {
            Class<?> found = findLoadedClass(name);
            if (found != null) return found;
            byte[] bytes = written.get(path);
            if (bytes == null) {
                try (InputStream in = read(path)) {
                    if (in == null) throw new ClassNotFoundException(name);
                    bytes = in.readAllBytes();
                } catch (IOException e) {
                    throw new ClassNotFoundException(name, e);
                }
                if (isTest(path) && !path.equals(PACKAGE + "gl/RelayTests$Start")) bytes = rewrite(bytes);
            }
            return defineClass(name, bytes, 0, bytes.length);
        }
    }

    private byte[] rewrite(byte[] bytes) {
        ClassReader reader = new ClassReader(bytes);
        ClassWriter writer = new ClassWriter(reader, ClassWriter.COMPUTE_MAXS);
        reader.accept(new ClassVisitor(Opcodes.ASM9, writer) {
            @Override
            public MethodVisitor visitMethod(int access, String name, String desc, String signature, String[] exceptions) {
                return new Rewriter(super.visitMethod(access, name, desc, signature, exceptions));
            }
        }, 0);
        return writer.toByteArray();
    }

    private final class Rewriter extends MethodVisitor {
        Rewriter(MethodVisitor next) {
            super(Opcodes.ASM9, next);
        }

        private void drain() {
            super.visitMethodInsn(Opcodes.INVOKESTATIC, RELAY, "drain", "()V", false);
        }

        private void reset() {
            super.visitMethodInsn(Opcodes.INVOKESTATIC, PACKAGE + "gl/RelayState", "reset", "()V", false);
        }

        @Override
        public void visitMethodInsn(int opcode, String owner, String name, String desc, boolean isInterface) {
            String direct = owner.startsWith(PACKAGE) ? DIRECT.get(owner.substring(PACKAGE.length()) + "." + name) : null;
            if (direct != null) {
                super.visitMethodInsn(opcode, INSTALLER, direct, desc, false);
            } else if (owner.equals(targets.get(name + desc))) {
                super.visitMethodInsn(opcode, RelayWriter.ENTRIES, name, desc, false);
            } else if (owner.equals(PACKAGE + "vk/Vk") && name.equals("init")) {
                super.visitMethodInsn(opcode, PACKAGE + "gl/RelayTests", "start", desc, false);
            } else if (isLayer(owner)) {
                drain();
                super.visitMethodInsn(opcode, owner, name, desc, isInterface);
                reset();
            } else if (owner.equals("java/lang/reflect/Field")) {
                drain();
                super.visitMethodInsn(opcode, owner, name, desc, isInterface);
            } else {
                super.visitMethodInsn(opcode, owner, name, desc, isInterface);
            }
        }

        @Override
        public void visitFieldInsn(int opcode, String owner, String name, String desc) {
            if (!isLayer(owner)) {
                super.visitFieldInsn(opcode, owner, name, desc);
                return;
            }
            drain();
            super.visitFieldInsn(opcode, owner, name, desc);
            if (opcode == Opcodes.PUTSTATIC || opcode == Opcodes.PUTFIELD) reset();
        }

        @Override
        public void visitInvokeDynamicInsn(String name, String desc, Handle bootstrap, Object... arguments) {
            for (int i = 0; i < arguments.length; i++) {
                if (arguments[i] instanceof Handle handle && handle.getOwner().equals(targets.get(handle.getName() + handle.getDesc()))) {
                    arguments[i] = new Handle(handle.getTag(), RelayWriter.ENTRIES, handle.getName(), handle.getDesc(), false);
                }
            }
            super.visitInvokeDynamicInsn(name, desc, bootstrap, arguments);
        }
    }
}
