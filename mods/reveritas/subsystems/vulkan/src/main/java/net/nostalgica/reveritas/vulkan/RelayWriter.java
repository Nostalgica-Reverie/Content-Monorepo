package net.nostalgica.reveritas.vulkan;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.nostalgica.reveritas.vulkan.relay.Relay;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Label;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;

public final class RelayWriter {
    private static final String PACKAGE = "net/nostalgica/reveritas/vulkan/";
    public static final String ENTRIES = PACKAGE + "relay/Entries", RUNNER = PACKAGE + "relay/EntryRunner";
    private static final String RELAY = PACKAGE + "relay/Relay", STATE = PACKAGE + "gl/RelayState", COPIES = PACKAGE + "gl/RelayCopies", CALLS = PACKAGE + "gl/RelayCalls";
    private static final int GROUP = 32;

    private static final Pattern UNIFORM = Pattern.compile("ngl(?:Program)?Uniform(Matrix)?(\\d)(?:x(\\d))?(f|i|ui|d)v");
    private static final Pattern VECTOR = Pattern.compile("ngl(?:Color|Vertex|Normal|TexCoord|MultiTexCoord|SecondaryColor|RasterPos|WindowPos|VertexAttrib|VertexAttribI|VertexAttribL)(\\d)N?(b|ub|s|us|i|ui|f|d)v");
    private static final Pattern SETTING = Pattern.compile("ngl(?:Fog|Light|LightModel|Material|TexEnv|TexGen|TexParameter|TexParameterI|TextureParameter|SamplerParameter|PointParameter|ClearBuffer)(f|i|ui|d)v");
    private static final Pattern MATRIX = Pattern.compile("ngl(?:Load|Mult)(?:Transpose)?Matrix(f|d)");
    private static final Pattern NAMES = Pattern.compile("ngl(?:Delete\\w+|DrawBuffers|InvalidateFramebuffer)");
    private static final Pattern COMPRESSED = Pattern.compile("nglCompressedTex\\w+");
    private static final Pattern HARMLESS = Pattern.compile("n?gl(?:Vertex\\d\\w*|VertexP\\w+|VertexAttrib(?:I|L|P)?\\d\\w*|Normal\\w+|TexCoord\\w+|MultiTexCoord\\w+|SecondaryColor\\w+|FogCoord\\w+|EdgeFlag\\w*|IndexPointer"
            + "|(?:Program)?Uniform\\w+|Tex(?:ture)?Parameter\\w+|Tex(?:ture)?(?:Sub)?Image\\w+|Tex(?:ture)?Storage\\w+|Tex(?:ture)?Buffer\\w*|Copy\\w+|Compressed\\w+|Clear\\w*|Draw\\w+|MultiDraw\\w+|Rect\\w+"
            + "|Fog[fi]v?|Light\\w+|Material\\w+|ColorMaterial|TexGen\\w+|ClipPlane|Hint|Scissor\\w*|Stencil\\w+|LogicOp|FrontFace|DepthRange\\w*|BlendColor|PointSize|PointParameter\\w+|LineStipple|PolygonStipple"
            + "|Flush|Finish|Generate\\w+|Get\\w+|Is\\w+|Are\\w+|Check\\w+|Read\\w+|PixelTransfer\\w+|PixelZoom|Accum|Bitmap|RasterPos\\w+|WindowPos\\w+|Buffer\\w+|FlushMappedBufferRange|MapBuffer\\w*|UnmapBuffer"
            + "|Invalidate\\w+|BindBufferBase|BindBufferRange|Gen\\w+|Create\\w+|Delete(?:Renderbuffers|Queries|Samplers|Shader|Program|ObjectARB|Sync)|ShaderSource|CompileShader|AttachShader|DetachShader|AttachObjectARB"
            + "|DetachObjectARB|BindAttribLocation|BindFragDataLocation\\w*|ValidateProgram|ProgramParameteri|ReleaseShaderCompiler|BindSampler|SamplerParameter\\w+|Framebuffer\\w+|NamedFramebuffer\\w+|BindRenderbuffer|Renderbuffer\\w+"
            + "|NamedRenderbuffer\\w+|BlitFramebuffer|BlitNamedFramebuffer|BeginQuery|EndQuery|QueryCounter|BeginConditionalRender|EndConditionalRender|FenceSync|ClientWaitSync|WaitSync|MemoryBarrier|TextureBarrier"
            + "|Debug\\w+|PushDebugGroup|PopDebugGroup|ObjectLabel|ObjectPtrLabel|MapGrid\\w+|Map1\\w|SampleCoverage|SampleMaski|ClampColor|MinSampleShading|ProvokingVertex|PrimitiveRestartIndex|PassThrough"
            + "|InitNames|LoadName|PushName|PopName|IndexMask|ListBase|PrioritizeTextures|BindImageTexture|ShaderStorageBlockBinding|PushClientAttrib|PixelStorei)");

    private final Map<String, String> targets;
    private final Set<String> hooks, copies, calls;
    private final List<String[]> commands = new ArrayList<>();
    final Map<String, String> kinds = new TreeMap<>();

    public RelayWriter(Map<String, String> targets, Function<String, InputStream> classes) {
        this.targets = new TreeMap<>(targets);
        hooks = methods(STATE, classes);
        copies = methods(COPIES, classes);
        calls = methods(CALLS, classes);
    }

    private static Set<String> methods(String owner, Function<String, InputStream> classes) {
        Set<String> found = new HashSet<>();
        try (InputStream in = classes.apply(owner)) {
            if (in == null) throw new IllegalStateException("Missing " + owner);
            new ClassReader(in).accept(new ClassVisitor(Opcodes.ASM5) {
                @Override
                public MethodVisitor visitMethod(int access, String name, String desc, String signature, String[] exceptions) {
                    int entry = Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC;
                    if ((access & entry) == entry) found.add(name + desc);
                    return null;
                }
            }, ClassReader.SKIP_CODE | ClassReader.SKIP_DEBUG);
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
        return found;
    }

    public Map<String, byte[]> write() {
        Map<String, byte[]> written = new LinkedHashMap<>();
        written.put(ENTRIES, writeEntries());
        written.put(RUNNER, writeRunner());
        return written;
    }

    public Map<String, String> kinds() {
        return kinds;
    }

    private static ClassWriter open(String name, String... interfaces) {
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        writer.visit(Opcodes.V1_5, Opcodes.ACC_PUBLIC | Opcodes.ACC_FINAL | Opcodes.ACC_SUPER, name, null, "java/lang/Object", interfaces);
        return writer;
    }

    private static boolean isText(Type type) {
        return type.getSort() >= Type.ARRAY;
    }

    private byte[] writeEntries() {
        ClassWriter writer = open(ENTRIES);
        for (Map.Entry<String, String> target : targets.entrySet()) {
            String key = target.getKey(), name = key.substring(0, key.indexOf('(')), desc = key.substring(name.length());
            MethodVisitor method = writer.visitMethod(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, name, desc, null, null);
            method.visitCode();
            kinds.put(key, writeEntry(method, target.getValue(), name, desc));
            method.visitMaxs(0, 0);
            method.visitEnd();
        }
        writer.visitEnd();
        return writer.toByteArray();
    }

    private String writeEntry(MethodVisitor method, String owner, String name, String desc) {
        Label queued = new Label();
        method.visitFieldInsn(Opcodes.GETSTATIC, RELAY, "direct", "Z");
        method.visitJumpInsn(Opcodes.IFEQ, queued);
        call(method, owner, name, desc);
        method.visitLabel(queued);
        if (calls.contains(name + desc)) {
            call(method, CALLS, name, desc);
            return "special";
        }
        Type[] arguments = Type.getArgumentTypes(desc);
        boolean objects = false;
        for (Type argument : arguments) objects |= isText(argument);
        boolean pointers = name.startsWith("ngl"), answers = Type.getReturnType(desc) != Type.VOID_TYPE;
        if (hooks.contains(name + desc)) {
            load(method, desc);
            method.visitMethodInsn(Opcodes.INVOKESTATIC, STATE, name, desc, false);
        } else if (!HARMLESS.matcher(name).matches()) {
            method.visitMethodInsn(Opcodes.INVOKESTATIC, STATE, "forget", "()V", false);
        }
        int after = 0;
        for (Type argument : arguments) after += argument.getSize();
        boolean copied = !answers && !objects && size(method, name, desc, arguments);
        if (answers || objects || pointers && !copied) {
            waits(method, owner, name, desc);
            return "waits";
        }
        int size = Relay.HEADER + arguments.length * 8;
        if (copied) {
            Label fits = new Label();
            method.visitVarInsn(Opcodes.ISTORE, after);
            method.visitVarInsn(Opcodes.ILOAD, after);
            method.visitJumpInsn(Opcodes.IFGE, fits);
            waits(method, owner, name, desc);
            method.visitLabel(fits);
        }
        method.visitIntInsn(Opcodes.SIPUSH, Relay.FIRST_ENTRY + commands.size());
        method.visitIntInsn(Opcodes.SIPUSH, size);
        if (copied) method.visitVarInsn(Opcodes.ILOAD, after);
        method.visitMethodInsn(Opcodes.INVOKESTATIC, RELAY, "begin", copied ? "(III)J" : "(II)J", false);
        method.visitVarInsn(Opcodes.LSTORE, after + 1);
        commands.add(new String[]{owner, name, desc});
        int pointer = pointers ? pointer(arguments) : -1;
        for (int i = 0, slot = 0; i < arguments.length; slot += arguments[i++].getSize()) {
            address(method, after + 1, Relay.HEADER + i * 8);
            method.visitVarInsn(arguments[i].getOpcode(Opcodes.ILOAD), slot);
            if (i == pointer) {
                address(method, after + 1, size);
                method.visitVarInsn(Opcodes.ILOAD, after);
                method.visitMethodInsn(Opcodes.INVOKESTATIC, RELAY, "putCopy", "(JJJI)V", false);
            } else {
                method.visitMethodInsn(Opcodes.INVOKESTATIC, RELAY, "put" + accessor(arguments[i]), "(J" + carrier(arguments[i]) + ")V", false);
            }
        }
        method.visitMethodInsn(Opcodes.INVOKESTATIC, RELAY, "end", "()V", false);
        method.visitInsn(Opcodes.RETURN);
        return pointers ? "copied" : "queued";
    }

    private static int pointer(Type[] arguments) {
        for (int i = arguments.length - 1; i >= 0; i--) if (arguments[i] == Type.LONG_TYPE) return i;
        return -1;
    }

    private static int bytes(String type) {
        switch (type) {
            case "b":
            case "ub":
                return 1;
            case "s":
            case "us":
                return 2;
            case "d":
                return 8;
            default:
                return 4;
        }
    }

    private boolean size(MethodVisitor method, String name, String desc, Type[] arguments) {
        String shape = desc.replace(")V", ")I");
        if (copies.contains(name + shape)) {
            load(method, desc);
            method.visitMethodInsn(Opcodes.INVOKESTATIC, COPIES, name, shape, false);
            return true;
        }
        if (!name.startsWith("ngl")) return false;
        int pointer = pointer(arguments);
        if (pointer < 0) return false;
        int slot = 0, longs = 0, count = -1;
        for (int i = 0; i < pointer; i++) {
            if (arguments[i] == Type.LONG_TYPE) longs++;
            if (arguments[i] == Type.INT_TYPE) count = slot;
            slot += arguments[i].getSize();
        }
        if (longs > 0 || pointer != arguments.length - 1) return false;
        int unit;
        Matcher matcher = UNIFORM.matcher(name);
        if (matcher.matches()) {
            int rows = Integer.parseInt(matcher.group(2)), columns = matcher.group(1) == null ? 1 : matcher.group(3) == null ? rows : Integer.parseInt(matcher.group(3));
            unit = rows * columns * bytes(matcher.group(4));
        } else if ((matcher = VECTOR.matcher(name)).matches()) {
            unit = Integer.parseInt(matcher.group(1)) * bytes(matcher.group(2));
            count = -1;
        } else if ((matcher = SETTING.matcher(name)).matches()) {
            unit = 4 * bytes(matcher.group(1));
            count = -1;
        } else if ((matcher = MATRIX.matcher(name)).matches()) {
            unit = 16 * bytes(matcher.group(1));
            count = -1;
        } else if (name.equals("nglClipPlane")) {
            unit = 32;
            count = -1;
        } else if (NAMES.matcher(name).matches()) {
            unit = 4;
        } else if (COMPRESSED.matcher(name).matches()) {
            method.visitVarInsn(Opcodes.ILOAD, count);
            method.visitVarInsn(Opcodes.LLOAD, slot);
            method.visitMethodInsn(Opcodes.INVOKESTATIC, COPIES, "compressed", "(IJ)I", false);
            return true;
        } else {
            return false;
        }
        method.visitVarInsn(Opcodes.LLOAD, slot);
        if (count < 0) method.visitInsn(Opcodes.ICONST_1);
        else method.visitVarInsn(Opcodes.ILOAD, count);
        method.visitIntInsn(Opcodes.SIPUSH, unit);
        method.visitMethodInsn(Opcodes.INVOKESTATIC, COPIES, "sized", "(JII)I", false);
        return true;
    }

    private static void waits(MethodVisitor method, String owner, String name, String desc) {
        method.visitLdcInsn(name);
        method.visitMethodInsn(Opcodes.INVOKESTATIC, RELAY, "waitFor", "(Ljava/lang/String;)V", false);
        call(method, owner, name, desc);
    }

    private static void load(MethodVisitor method, String desc) {
        int slot = 0;
        for (Type type : Type.getArgumentTypes(desc)) {
            method.visitVarInsn(type.getOpcode(Opcodes.ILOAD), slot);
            slot += type.getSize();
        }
    }

    private static void call(MethodVisitor method, String owner, String name, String desc) {
        load(method, desc);
        method.visitMethodInsn(Opcodes.INVOKESTATIC, owner, name, desc, false);
        method.visitInsn(Type.getReturnType(desc).getOpcode(Opcodes.IRETURN));
    }

    private static void address(MethodVisitor method, int slot, int offset) {
        method.visitVarInsn(Opcodes.LLOAD, slot);
        method.visitLdcInsn((long) offset);
        method.visitInsn(Opcodes.LADD);
    }

    private static String accessor(Type type) {
        switch (type.getSort()) {
            case Type.LONG:
                return "Long";
            case Type.FLOAT:
                return "Float";
            case Type.DOUBLE:
                return "Double";
            default:
                return "Int";
        }
    }

    private static String carrier(Type type) {
        switch (type.getSort()) {
            case Type.LONG:
            case Type.FLOAT:
            case Type.DOUBLE:
                return type.getDescriptor();
            default:
                return "I";
        }
    }

    private byte[] writeRunner() {
        ClassWriter writer = open(RUNNER, RELAY + "$Runner");
        MethodVisitor method = writer.visitMethod(Opcodes.ACC_PUBLIC, "<init>", "()V", null, null);
        method.visitCode();
        method.visitVarInsn(Opcodes.ALOAD, 0);
        method.visitMethodInsn(Opcodes.INVOKESPECIAL, "java/lang/Object", "<init>", "()V", false);
        method.visitInsn(Opcodes.RETURN);
        method.visitMaxs(0, 0);
        method.visitEnd();
        int groups = (commands.size() + GROUP - 1) / GROUP;
        method = writer.visitMethod(Opcodes.ACC_PUBLIC, "run", "(IJ)V", null, null);
        method.visitCode();
        Label[] labels = labels(groups);
        Label unknown = new Label();
        method.visitVarInsn(Opcodes.ILOAD, 1);
        method.visitInsn(Opcodes.ICONST_5);
        method.visitInsn(Opcodes.ISHR);
        method.visitTableSwitchInsn(0, groups - 1, unknown, labels);
        for (int i = 0; i < groups; i++) {
            method.visitLabel(labels[i]);
            method.visitVarInsn(Opcodes.ILOAD, 1);
            method.visitVarInsn(Opcodes.LLOAD, 2);
            method.visitMethodInsn(Opcodes.INVOKESTATIC, RUNNER, "run" + i, "(IJ)V", false);
            method.visitInsn(Opcodes.RETURN);
        }
        fail(method, unknown);
        for (int i = 0; i < groups; i++) writeGroup(writer, i);
        writer.visitEnd();
        return writer.toByteArray();
    }

    private static Label[] labels(int count) {
        Label[] labels = new Label[count];
        for (int i = 0; i < count; i++) labels[i] = new Label();
        return labels;
    }

    private static void fail(MethodVisitor method, Label unknown) {
        method.visitLabel(unknown);
        method.visitTypeInsn(Opcodes.NEW, "java/lang/IllegalStateException");
        method.visitInsn(Opcodes.DUP);
        method.visitMethodInsn(Opcodes.INVOKESPECIAL, "java/lang/IllegalStateException", "<init>", "()V", false);
        method.visitInsn(Opcodes.ATHROW);
        method.visitMaxs(0, 0);
        method.visitEnd();
    }

    private void writeGroup(ClassWriter writer, int group) {
        int first = group * GROUP, count = Math.min(GROUP, commands.size() - first);
        MethodVisitor method = writer.visitMethod(Opcodes.ACC_PRIVATE | Opcodes.ACC_STATIC, "run" + group, "(IJ)V", null, null);
        method.visitCode();
        Label[] labels = labels(count);
        Label unknown = new Label();
        method.visitVarInsn(Opcodes.ILOAD, 0);
        method.visitIntInsn(Opcodes.BIPUSH, GROUP - 1);
        method.visitInsn(Opcodes.IAND);
        method.visitTableSwitchInsn(0, count - 1, unknown, labels);
        for (int i = 0; i < count; i++) {
            String[] command = commands.get(first + i);
            method.visitLabel(labels[i]);
            Type[] arguments = Type.getArgumentTypes(command[2]);
            for (int a = 0; a < arguments.length; a++) {
                address(method, 1, Relay.HEADER + a * 8);
                method.visitMethodInsn(Opcodes.INVOKESTATIC, RELAY, "get" + accessor(arguments[a]), "(J)" + carrier(arguments[a]), false);
            }
            method.visitMethodInsn(Opcodes.INVOKESTATIC, command[0], command[1], command[2], false);
            method.visitInsn(Opcodes.RETURN);
        }
        fail(method, unknown);
    }
}
