package net.nostalgica.reveritas.state;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.Label;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;

public final class StateMemoryInstaller {
    private static final Logger LOGGER = LogManager.getLogger("Reveritas");
    private static final String GL = "org/lwjgl/opengl/";
    private static final String MEMORY = GL + "StateMemory";
    private static final int UNKNOWN = Integer.MIN_VALUE;

    private static final Map<String, String> CHANGES = new HashMap<>();
    private static final Set<String> SILENT = new HashSet<>(Arrays.asList("glMatrixMode", "glActiveTexture", "glActiveTextureARB"));
    private static final Set<String> MATRIX = new HashSet<>(Arrays.asList("glPushMatrix", "glPopMatrix", "glLoadIdentity", "glLoadMatrix", "glMultMatrix",
        "glTranslatef", "glTranslated", "glScalef", "glScaled", "glRotatef", "glRotated", "glOrtho", "glFrustum"));
    private static final Map<String, String> ANNOUNCEMENTS = new HashMap<>();
    private static final Map<String, String[]> QUESTIONS = new HashMap<>();

    static {
        String[] changes = {
            "GL11.glEnable enable", "GL11.glDisable disable", "GL11.glViewport viewport", "GL11.glNewList newList", "GL11.glEndList endList",
            "GL11.glCallList callList", "GL11.glCallLists !callLists", "GL11.glPushAttrib pushAttrib", "GL11.glPopAttrib popAttrib",
            "GL11.glMatrixMode matrixMode", "GL11.glPushMatrix pushMatrix", "GL11.glPopMatrix popMatrix", "GL11.glLoadIdentity loadIdentity",
            "GL11.glLoadMatrix loadMatrix", "GL11.glMultMatrix multMatrix", "GL11.glTranslatef translate", "GL11.glTranslated translate",
            "GL11.glScalef scale", "GL11.glScaled scale", "GL11.glRotatef rotate", "GL11.glRotated rotate", "GL11.glOrtho ortho",
            "GL11.glFrustum frustum", "GL13.glActiveTexture activeTexture", "ARBMultitexture.glActiveTextureARB activeTexture",
            "GL13.glLoadTransposeMatrix !changeMatrix", "GL13.glMultTransposeMatrix !changeMatrix",
            "ARBTransposeMatrix.glLoadTransposeMatrixARB !changeMatrix", "ARBTransposeMatrix.glMultTransposeMatrixARB !changeMatrix",
            "GL20.glUseProgram useProgram", "ARBShaderObjects.glUseProgramObjectARB useProgram",
            "GL11.glColor3f color", "GL11.glColor4f color", "GL11.glColor3d color", "GL11.glColor4d color", "GL11.glColor3b !changeColor",
            "GL11.glColor4b !changeColor", "GL11.glColor3ub !changeColor", "GL11.glColor4ub !changeColor",
            "GL13.glMultiTexCoord2f texCoord", "ARBMultitexture.glMultiTexCoord2fARB texCoord",
            "GL30.glBindBufferBase !changeStorage", "GL30.glBindBufferRange !changeStorage", "GL15.glDeleteBuffers !changeStorage",
            "GL30.glEnablei changeIndexed", "GL30.glDisablei changeIndexed"
        };
        for (String change : changes) CHANGES.put(change.substring(0, change.indexOf(' ')), change.substring(change.indexOf(' ') + 1));
        for (String name : MATRIX) ANNOUNCEMENTS.put(name, "beforeMatrix");
        for (String size : new String[] {"3", "4"}) {
            for (String type : new String[] {"f", "d", "b", "ub"}) SILENT.add("glColor" + size + type);
        }
        for (String type : new String[] {"f", "d", "b", "i"}) SILENT.add("glNormal3" + type);
        for (String name : new String[] {"glBegin", "glEnd", "glVertex2f", "glVertex3f", "glVertex2d", "glVertex3d", "glTexCoord2f", "glTexCoord2d"}) {
            ANNOUNCEMENTS.put(name, "beforeLetters");
        }
        for (String name : new String[] {"glBindTexture", "glBlendFunc", "glBlendFuncSeparate", "glDepthMask", "glDepthFunc", "glAlphaFunc", "glColorMask",
            "glCullFace", "glPolygonOffset", "glShadeModel", "glFog", "glFogf", "glFogi", "glLight", "glLightf", "glLightModel", "glColorMaterial",
            "glTexEnv", "glTexEnvi", "glTexEnvf", "glTexParameteri", "glTexParameterf"}) ANNOUNCEMENTS.put(name, "beforePixelState");
        ANNOUNCEMENTS.put("glMultiTexCoord2f", "beforeTexCoord");
        ANNOUNCEMENTS.put("glMultiTexCoord2fARB", "beforeTexCoord");
        ANNOUNCEMENTS.put("glEnable", "beforeEnable");
        ANNOUNCEMENTS.put("glDisable", "beforeDisable");
        QUESTIONS.put("glIsEnabled(I)Z", new String[] {"isEnabled", "heardEnabled"});
        QUESTIONS.put("glGetInteger(I)I", new String[] {"getInteger", "heardInteger"});
        QUESTIONS.put("glGetInteger(ILjava/nio/IntBuffer;)V", new String[] {"getIntegers", "heardIntegers"});
        QUESTIONS.put("glGetFloat(ILjava/nio/FloatBuffer;)V", new String[] {"getFloats", "heardFloats"});
    }

    private static final String[] CLASSES = {
        "GL11", "GL12", "GL13", "GL14", "GL15", "GL20", "GL21", "GL30", "GL31", "GL32", "GL33", "GL40", "GL41", "GL42", "GL43", "GL44", "GL45",
        "ARBMultitexture", "ARBTransposeMatrix", "ARBShaderObjects", "ARBVertexShader", "ARBVertexBufferObject", "ARBVertexArrayObject",
        "ARBFramebufferObject", "ARBImaging", "ARBDrawBuffers", "EXTFramebufferObject", "EXTFramebufferBlit", "EXTBlendFuncSeparate"
    };

    private static Runnable start;
    private static boolean remembering;

    private StateMemoryInstaller() {
    }

    public static void install() {
        if (Boolean.getBoolean("reveritas.askDriver")) return;
        try {
            ClassLoader loader = Class.forName("org.lwjgl.LWJGLUtil", false, StateMemoryInstaller.class.getClassLoader()).getClassLoader();
            Method find = ClassLoader.class.getDeclaredMethod("findLoadedClass", String.class);
            Method define = ClassLoader.class.getDeclaredMethod("defineClass", String.class, byte[].class, int.class, int.class);
            find.setAccessible(true);
            define.setAccessible(true);
            Map<String, byte[]> classes = new HashMap<>();
            for (String name : CLASSES) {
                if (find.invoke(loader, "org.lwjgl.opengl." + name) != null) throw new IllegalStateException(name + " is already loaded");
                classes.put(name, patch(name, read(loader, GL + name + ".class")));
            }
            ClassLoader own = StateMemoryInstaller.class.getClassLoader();
            classes.put("StateMemory", read(own, MEMORY + ".class"));
            for (String nested : new String[] {"$Matrix", "$Attributes"}) classes.put("StateMemory" + nested, read(own, MEMORY + nested + ".class"));
            for (Map.Entry<String, byte[]> entry : classes.entrySet()) {
                define.invoke(loader, "org.lwjgl.opengl." + entry.getKey(), entry.getValue(), 0, entry.getValue().length);
            }
            java.lang.invoke.MethodHandle handle = MethodHandles.publicLookup()
                .findStatic(Class.forName("org.lwjgl.opengl.StateMemory", true, loader), "start", MethodType.methodType(void.class));
            start = () -> {
                try {
                    handle.invokeExact();
                } catch (Throwable e) {
                    throw new IllegalStateException(e);
                }
            };
        } catch (IOException | ReflectiveOperationException | RuntimeException | LinkageError e) {
            LOGGER.warn("GL state is not remembered, so questions about it stay slow", e);
        }
    }

    public static void start() {
        if (start == null) return;
        start.run();
        start = null;
        remembering = true;
    }

    public static boolean isRemembering() {
        return remembering;
    }

    private static byte[] read(ClassLoader loader, String path) throws IOException {
        try (InputStream in = loader.getResourceAsStream(path)) {
            if (in == null) throw new IOException("Missing " + path);
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buffer = new byte[8192];
            for (int count = in.read(buffer); count >= 0; count = in.read(buffer)) out.write(buffer, 0, count);
            return out.toByteArray();
        }
    }

    private static byte[] patch(String owner, byte[] bytes) {
        List<String> missing = new ArrayList<>();
        for (String change : CHANGES.keySet()) {
            if (change.startsWith(owner + ".")) missing.add(change);
        }
        ClassReader reader = new ClassReader(bytes);
        ClassWriter writer = new ClassWriter(reader, ClassWriter.COMPUTE_MAXS);
        reader.accept(new ClassVisitor(Opcodes.ASM5, writer) {
            @Override
            public MethodVisitor visitMethod(int access, String name, String descriptor, String signature, String[] exceptions) {
                MethodVisitor visitor = super.visitMethod(access, name, descriptor, signature, exceptions);
                if ((access & Opcodes.ACC_NATIVE) != 0) return visitor;
                String change = CHANGES.get(owner + "." + name);
                String[] question = owner.equals("GL11") ? QUESTIONS.get(name + descriptor) : null;
                if (question != null) return new Question(visitor, question, descriptor);
                if ((access & Opcodes.ACC_PUBLIC) == 0 || !name.startsWith("gl") || name.startsWith("glGet") || name.startsWith("glIs")) return visitor;
                if (change == null && name.startsWith("glMultiTexCoord")) change = "!changeTexCoord";
                if (!SILENT.contains(name)) visitor = new Announcement(visitor, ANNOUNCEMENTS.getOrDefault(name, "before"));
                if (change == null) return visitor;
                missing.remove(owner + "." + name);
                return new Report(visitor, change, descriptor);
            }
        }, 0);
        if (!missing.isEmpty()) throw new IllegalStateException("LWJGL has no " + missing);
        return writer.toByteArray();
    }

    private static final class Announcement extends MethodVisitor {
        private final String target;

        private Announcement(MethodVisitor visitor, String target) {
            super(Opcodes.ASM5, visitor);
            this.target = target;
        }

        @Override
        public void visitCode() {
            super.visitCode();
            boolean named = this.target.equals("beforeTexCoord") || this.target.equals("beforeEnable") || this.target.equals("beforeDisable");
            if (named) super.visitVarInsn(Opcodes.ILOAD, 0);
            super.visitMethodInsn(Opcodes.INVOKESTATIC, MEMORY, this.target, named ? "(I)V" : "()V", false);
        }
    }

    private static final class Report extends MethodVisitor {
        private final String target, descriptor;

        private Report(MethodVisitor visitor, String target, String descriptor) {
            super(Opcodes.ASM5, visitor);
            boolean plain = target.startsWith("!");
            this.target = plain ? target.substring(1) : target;
            this.descriptor = plain ? "()V" : descriptor;
        }

        @Override
        public void visitInsn(int opcode) {
            if (opcode == Opcodes.RETURN) {
                int slot = 0;
                for (Type type : Type.getArgumentTypes(this.descriptor)) {
                    super.visitVarInsn(type.getOpcode(Opcodes.ILOAD), slot);
                    slot += type.getSize();
                }
                super.visitMethodInsn(Opcodes.INVOKESTATIC, MEMORY, this.target, this.descriptor, false);
            }
            super.visitInsn(opcode);
        }
    }

    private static final class Question extends MethodVisitor {
        private final String[] targets;
        private final Type result;
        private final String arguments;

        private Question(MethodVisitor visitor, String[] targets, String descriptor) {
            super(Opcodes.ASM5, visitor);
            this.targets = targets;
            this.result = Type.getReturnType(descriptor);
            this.arguments = descriptor.substring(1, descriptor.indexOf(')'));
        }

        private boolean intoBuffer() {
            return this.result == Type.VOID_TYPE;
        }

        @Override
        public void visitCode() {
            super.visitCode();
            Label ask = new Label();
            super.visitVarInsn(Opcodes.ILOAD, 0);
            if (intoBuffer()) {
                super.visitVarInsn(Opcodes.ALOAD, 1);
                super.visitMethodInsn(Opcodes.INVOKESTATIC, MEMORY, this.targets[0], "(" + this.arguments + ")Z", false);
                super.visitJumpInsn(Opcodes.IFEQ, ask);
                super.visitInsn(Opcodes.RETURN);
            } else {
                super.visitMethodInsn(Opcodes.INVOKESTATIC, MEMORY, this.targets[0], "(I)I", false);
                super.visitInsn(Opcodes.DUP);
                super.visitLdcInsn(UNKNOWN);
                Label unknown = new Label();
                super.visitJumpInsn(Opcodes.IF_ICMPEQ, unknown);
                super.visitInsn(Opcodes.IRETURN);
                super.visitLabel(unknown);
                super.visitInsn(Opcodes.POP);
            }
            super.visitLabel(ask);
        }

        @Override
        public void visitInsn(int opcode) {
            if (opcode == Opcodes.RETURN) {
                super.visitVarInsn(Opcodes.ILOAD, 0);
                super.visitVarInsn(Opcodes.ALOAD, 1);
                super.visitMethodInsn(Opcodes.INVOKESTATIC, MEMORY, this.targets[1], "(" + this.arguments + ")V", false);
            } else if (opcode == Opcodes.IRETURN) {
                super.visitInsn(Opcodes.DUP);
                super.visitVarInsn(Opcodes.ILOAD, 0);
                super.visitInsn(Opcodes.SWAP);
                super.visitMethodInsn(Opcodes.INVOKESTATIC, MEMORY, this.targets[1], "(I" + this.result.getDescriptor() + ")V", false);
            }
            super.visitInsn(opcode);
        }
    }
}
