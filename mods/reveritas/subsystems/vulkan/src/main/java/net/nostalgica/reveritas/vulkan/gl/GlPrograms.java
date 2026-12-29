package net.nostalgica.reveritas.vulkan.gl;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.lwjgl.opengl.GL11C;
import org.lwjgl.system.MemoryUtil;
import org.lwjgl.system.Pointer;
import net.nostalgica.reveritas.vulkan.shader.FixedFunction;
import net.nostalgica.reveritas.vulkan.shader.GlslException;
import net.nostalgica.reveritas.vulkan.shader.GlslShader;
import net.nostalgica.reveritas.vulkan.shader.GlslTranslator;
import net.nostalgica.reveritas.vulkan.shader.LinkedShaders;
import net.nostalgica.reveritas.vulkan.shader.LinkedShaders.Uniform;
import net.nostalgica.reveritas.vulkan.shader.ProgramBuilder;
import net.nostalgica.reveritas.vulkan.vk.Vk;

/** Shader and program objects and their uniforms. Shaders and programs share one name space, as in GL. */
public final class GlPrograms {
    private static final int FLOAT = 0, INT = 1, UINT = 2, BOOL = 3;

    private static final class Shader {
        final int name, type;
        String source = "";
        String log = "";
        GlslShader parsed;
        boolean deleted;
        int attachments;

        Shader(int name, int type) {
            this.name = name;
            this.type = type;
        }
    }

    private static final class Program {
        final int name;
        final List<Shader> attached = new ArrayList<>();
        final Map<String, Integer> attributeBindings = new HashMap<>(), outputBindings = new HashMap<>(), outputIndices = new HashMap<>();
        final Map<String, Integer> locations = new HashMap<>();
        String log = "";
        boolean deleted, validated;
        /** Null until a link succeeds; a failed relink of a program in use keeps the old executable running in GlState. */
        GlProgram linked;
        LinkedShaders info;
        /** Per location: std140 offset, or the sampler or texel buffer index; -1 for unused locations. */
        int[] offsets = {};
        Uniform[] uniforms = {};
        /** Array elements from this location to the end of the array. */
        int[] remaining = {};
        byte[] kinds = {}, rows = {}, columns = {};

        Program(int name) {
            this.name = name;
        }
    }

    private static Object[] objects = new Object[64];
    private static int nextName = 1;
    /** Program object behind GlState.program. */
    private static Program current;

    private GlPrograms() {
    }

    private static void error(int code) {
        if (GlState.error == 0) GlState.error = code;
    }

    private static Object object(int name) {
        return name > 0 && name < objects.length ? objects[name] : null;
    }

    private static Program program(int name) {
        if (object(name) instanceof Program program) return program;
        error(object(name) == null ? GL11C.GL_INVALID_VALUE : GL11C.GL_INVALID_OPERATION);
        return null;
    }

    private static Program linkedProgram(int name) {
        Program program = program(name);
        if (program == null || program.info != null) return program;
        error(GL11C.GL_INVALID_OPERATION);
        return null;
    }

    private static Shader shader(int name) {
        if (object(name) instanceof Shader shader) return shader;
        error(object(name) == null ? GL11C.GL_INVALID_VALUE : GL11C.GL_INVALID_OPERATION);
        return null;
    }

    private static int newName() {
        if (nextName == objects.length) objects = Arrays.copyOf(objects, nextName * 2);
        return nextName++;
    }

    private static void putInt(long address, int value) {
        if (address != 0) MemoryUtil.memPutInt(address, value);
    }

    /** glGet*Log, glGet*Name and glGetShaderSource all return text the same way. */
    private static void putText(String text, int capacity, long length, long address) {
        byte[] bytes = text.getBytes(StandardCharsets.UTF_8);
        int count = Math.max(0, Math.min(bytes.length, capacity - 1));
        if (address != 0 && capacity > 0) {
            for (int i = 0; i < count; i++) MemoryUtil.memPutByte(address + i, bytes[i]);
            MemoryUtil.memPutByte(address + count, (byte) 0);
        }
        putInt(length, count);
    }

    private static int textLength(String text) {
        return text.isEmpty() ? 0 : text.getBytes(StandardCharsets.UTF_8).length + 1;
    }

    public static int glCreateShader(int type) {
        if (type != GlslShader.VERTEX && type != GlslShader.FRAGMENT && type != GlslShader.GEOMETRY && type != 0x91B9 && type != 0x8E88 && type != 0x8E87) {
            error(GL11C.GL_INVALID_ENUM);
            return 0;
        }
        int name = newName();
        objects[name] = new Shader(name, type);
        return name;
    }

    public static int glCreateProgram() {
        int name = newName();
        objects[name] = new Program(name);
        return name;
    }

    public static boolean glIsShader(int name) {
        return object(name) instanceof Shader;
    }

    public static boolean glIsProgram(int name) {
        return object(name) instanceof Program;
    }

    public static void glDeleteShader(int name) {
        if (name == 0) return;
        Shader shader = shader(name);
        if (shader == null) return;
        shader.deleted = true;
        if (shader.attachments == 0) objects[name] = null;
    }

    public static void glDeleteProgram(int name) {
        if (name == 0) return;
        Program program = program(name);
        if (program == null) return;
        program.deleted = true;
        if (program != current) free(program);
    }

    private static void free(Program program) {
        for (Shader shader : new ArrayList<>(program.attached)) detach(program, shader);
        if (program.linked != null) ProgramBuilder.destroy(program.linked);
        program.linked = null;
        objects[program.name] = null;
    }

    /** Frees every program before the device goes away. Call before Frames.destroy. */
    public static void destroy() {
        glUseProgram(0);
        for (Object object : objects) if (object instanceof Program program) free(program);
        Arrays.fill(objects, null);
        FixedFunction.destroy();
    }

    private static void detach(Program program, Shader shader) {
        program.attached.remove(shader);
        if (--shader.attachments == 0 && shader.deleted) objects[shader.name] = null;
    }

    public static void glAttachShader(int programName, int shaderName) {
        Program program = program(programName);
        Shader shader = shader(shaderName);
        if (program == null || shader == null) return;
        if (program.attached.contains(shader)) {
            error(GL11C.GL_INVALID_OPERATION);
            return;
        }
        program.attached.add(shader);
        shader.attachments++;
    }

    public static void glDetachShader(int programName, int shaderName) {
        Program program = program(programName);
        Shader shader = shader(shaderName);
        if (program == null || shader == null) return;
        if (program.attached.contains(shader)) detach(program, shader);
        else error(GL11C.GL_INVALID_OPERATION);
    }

    public static void nglShaderSource(int name, int count, long strings, long lengths) {
        Shader shader = shader(name);
        if (shader == null) return;
        StringBuilder source = new StringBuilder();
        for (int i = 0; i < count; i++) {
            long text = MemoryUtil.memGetAddress(strings + (long) i * Pointer.POINTER_SIZE);
            int length = lengths == 0 ? -1 : MemoryUtil.memGetInt(lengths + i * 4L);
            source.append(length < 0 ? MemoryUtil.memUTF8(text) : MemoryUtil.memUTF8(text, length));
        }
        shader.source = source.toString();
    }

    public static void glCompileShader(int name) {
        Shader shader = shader(name);
        if (shader == null) return;
        shader.parsed = null;
        shader.log = "";
        if (shader.type != GlslShader.VERTEX && shader.type != GlslShader.FRAGMENT && (shader.type != GlslShader.GEOMETRY || !Vk.geometryShader)) {
            shader.log = "ERROR: this shader type is not supported\n";
            return;
        }
        try {
            GlslShader parsed = new GlslShader(shader.type, shader.source);
            ProgramBuilder.check(parsed);
            shader.parsed = parsed;
        } catch (GlslException e) {
            shader.log = e.getMessage();
        }
    }

    public static void glLinkProgram(int name) {
        Program program = program(name);
        if (program == null) return;
        GlProgram previous = program.linked;
        program.linked = null;
        program.info = null;
        program.log = "";
        try {
            List<GlslShader> shaders = new ArrayList<>();
            for (Shader shader : program.attached) {
                if (shader.parsed == null) throw new GlslException("ERROR: shader " + shader.name + " is not compiled\n");
                shaders.add(shader.parsed);
            }
            LinkedShaders info = GlslTranslator.link(shaders, program.attributeBindings, program.outputBindings, program.outputIndices);
            program.linked = ProgramBuilder.build(name, info);
            program.info = info;
            program.log = info.log.toString();
            install(program);
            PipelineWarmup.linked(program.linked);
        } catch (GlslException e) {
            program.log = e.getMessage();
        }
        if (previous != null) {
            // shortcut: a failed relink of the bound program falls back to fixed function instead of the old executable.
            if (program == current) {
                GlState.program = program.linked;
                GlState.dirty |= Dirty.PROGRAM | Dirty.DESCRIPTORS | Dirty.CONSTANTS | Dirty.VERTEX;
            }
            ProgramBuilder.destroy(previous);
        }
    }

    private static void install(Program program) {
        LinkedShaders info = program.info;
        int count = info.uniformLocations;
        program.offsets = new int[count];
        program.uniforms = new Uniform[count];
        program.remaining = new int[count];
        program.kinds = new byte[count];
        program.rows = new byte[count];
        program.columns = new byte[count];
        program.locations.clear();
        for (Uniform uniform : info.uniforms) {
            if (uniform.location() < 0) continue;
            int step = uniform.kind() == LinkedShaders.DATA ? uniform.arrayStride() : 1;
            int[] shape = shape(uniform.glType());
            for (int i = 0; i < uniform.size(); i++) {
                int location = uniform.location() + i;
                program.offsets[location] = uniform.index() + i * step;
                program.uniforms[location] = uniform;
                program.remaining[location] = uniform.size() - i;
                program.kinds[location] = (byte) shape[0];
                program.rows[location] = (byte) shape[1];
                program.columns[location] = (byte) shape[2];
                if (uniform.name().endsWith("[0]")) program.locations.put(uniform.name().substring(0, uniform.name().length() - 2) + i + "]", location);
            }
            String name = uniform.name();
            program.locations.put(name.endsWith("[0]") ? name.substring(0, name.length() - 3) : name, uniform.location());
        }
        long memory = program.linked.uniforms;
        for (LinkedShaders.InitialValue initial : info.initialValues) {
            initial.write(memory);
        }
    }

    /** Kind, rows and columns of a uniform type. Samplers count as one int. */
    private static int[] shape(int type) {
        return switch (type) {
            case 0x1406 -> new int[]{FLOAT, 1, 1};
            case 0x8B50, 0x8B51, 0x8B52 -> new int[]{FLOAT, type - 0x8B50 + 2, 1};
            case 0x8B53, 0x8B54, 0x8B55 -> new int[]{INT, type - 0x8B53 + 2, 1};
            case 0x1405 -> new int[]{UINT, 1, 1};
            case 0x8DC6, 0x8DC7, 0x8DC8 -> new int[]{UINT, type - 0x8DC6 + 2, 1};
            case 0x8B56 -> new int[]{BOOL, 1, 1};
            case 0x8B57, 0x8B58, 0x8B59 -> new int[]{BOOL, type - 0x8B57 + 2, 1};
            case 0x8B5A, 0x8B5B, 0x8B5C -> new int[]{FLOAT, type - 0x8B5A + 2, type - 0x8B5A + 2};
            case 0x8B65 -> new int[]{FLOAT, 3, 2};
            case 0x8B66 -> new int[]{FLOAT, 4, 2};
            case 0x8B67 -> new int[]{FLOAT, 2, 3};
            case 0x8B68 -> new int[]{FLOAT, 4, 3};
            case 0x8B69 -> new int[]{FLOAT, 2, 4};
            case 0x8B6A -> new int[]{FLOAT, 3, 4};
            default -> new int[]{INT, 1, 1};
        };
    }

    public static void glUseProgram(int name) {
        if (GlLists.recording && GlLists.add(() -> glUseProgram(name))) return;
        if (current == null ? name == 0 : current.name == name && !current.deleted) return;
        Program program = null;
        if (name != 0) {
            program = linkedProgram(name);
            if (program == null) return;
        }
        Program previous = current;
        current = program;
        GlState.program = program == null ? null : program.linked;
        GlState.dirty |= Dirty.PROGRAM;
        if (previous != null && previous.deleted && previous != program) free(previous);
    }

    /** Name of the program in use, for GL_CURRENT_PROGRAM. */
    public static int currentProgram() {
        return current == null ? 0 : current.name;
    }

    public static void glValidateProgram(int name) {
        Program program = program(name);
        if (program != null) program.validated = program.linked != null;
    }

    public static void nglGetShaderiv(int name, int parameter, long out) {
        Shader shader = shader(name);
        if (shader == null) return;
        switch (parameter) {
            case 0x8B4F -> putInt(out, shader.type);
            case 0x8B80 -> putInt(out, shader.deleted ? 1 : 0);
            case 0x8B81 -> putInt(out, shader.parsed != null ? 1 : 0);
            case 0x8B84 -> putInt(out, textLength(shader.log));
            case 0x8B88 -> putInt(out, textLength(shader.source));
            default -> error(GL11C.GL_INVALID_ENUM);
        }
    }

    private static int longestName(List<String> names) {
        int longest = 0;
        for (String name : names) longest = Math.max(longest, name.length() + 1);
        return longest;
    }

    public static void nglGetProgramiv(int name, int parameter, long out) {
        Program program = program(name);
        if (program == null) return;
        LinkedShaders info = program.info == null ? new LinkedShaders() : program.info;
        switch (parameter) {
            case 0x8B80 -> putInt(out, program.deleted ? 1 : 0);
            case 0x8B82 -> putInt(out, program.linked != null ? 1 : 0);
            case 0x8B83 -> putInt(out, program.validated ? 1 : 0);
            case 0x8B84 -> putInt(out, textLength(program.log));
            case 0x8B85 -> putInt(out, program.attached.size());
            case 0x8B86 -> putInt(out, info.uniforms.size());
            case 0x8B87 -> putInt(out, longestName(info.uniforms.stream().map(Uniform::name).toList()));
            case 0x8B89 -> putInt(out, info.attributes.size());
            case 0x8B8A -> putInt(out, longestName(info.attributes.stream().map(LinkedShaders.Attribute::name).toList()));
            case 0x8A36 -> putInt(out, info.uniformBlocks.size());
            case 0x8A35 -> putInt(out, longestName(info.uniformBlocks.stream().map(LinkedShaders.Block::name).toList()));
            // Binary length, retrievable hint, separable, transform feedback varyings, atomic counters.
            case 0x8741, 0x8257, 0x8258, 0x8C83, 0x8C76, 0x92D9 -> putInt(out, 0);
            case 0x8C7F -> putInt(out, 0x8C8C);
            default -> error(GL11C.GL_INVALID_ENUM);
        }
    }

    public static void nglGetShaderInfoLog(int name, int capacity, long length, long out) {
        Shader shader = shader(name);
        if (shader != null) putText(shader.log, capacity, length, out);
    }

    public static void nglGetProgramInfoLog(int name, int capacity, long length, long out) {
        Program program = program(name);
        if (program != null) putText(program.log, capacity, length, out);
    }

    public static void nglGetShaderSource(int name, int capacity, long length, long out) {
        Shader shader = shader(name);
        if (shader != null) putText(shader.source, capacity, length, out);
    }

    public static void nglGetAttachedShaders(int name, int capacity, long count, long out) {
        Program program = program(name);
        if (program == null) return;
        int written = Math.min(capacity, program.attached.size());
        for (int i = 0; i < written; i++) putInt(out + i * 4L, program.attached.get(i).name);
        putInt(count, written);
    }

    public static int nglGetUniformLocation(int name, long uniform) {
        Program program = linkedProgram(name);
        return program == null ? -1 : program.locations.getOrDefault(MemoryUtil.memUTF8(uniform), -1);
    }

    public static int nglGetAttribLocation(int name, long attribute) {
        Program program = linkedProgram(name);
        if (program == null) return -1;
        String wanted = MemoryUtil.memUTF8(attribute);
        for (LinkedShaders.Attribute candidate : program.info.attributes) if (candidate.name().equals(wanted)) return candidate.location();
        return -1;
    }

    public static void nglBindAttribLocation(int name, int index, long attribute) {
        Program program = program(name);
        if (index < 0 || index >= 16) error(GL11C.GL_INVALID_VALUE);
        else if (program != null) program.attributeBindings.put(MemoryUtil.memUTF8(attribute), index);
    }

    public static void nglBindFragDataLocation(int name, int color, long output) {
        nglBindFragDataLocationIndexed(name, color, 0, output);
    }

    public static void nglBindFragDataLocationIndexed(int name, int color, int index, long output) {
        Program program = program(name);
        if (program == null) return;
        if (color < 0 || color >= 8 || index < 0 || index > 1) {
            error(GL11C.GL_INVALID_VALUE);
            return;
        }
        String text = MemoryUtil.memUTF8(output);
        program.outputBindings.put(text, color);
        program.outputIndices.put(text, index);
    }

    public static int nglGetFragDataLocation(int name, long output) {
        Program program = linkedProgram(name);
        return program == null ? -1 : program.info.fragmentOutputs.getOrDefault(MemoryUtil.memUTF8(output), -1);
    }

    public static int nglGetFragDataIndex(int name, long output) {
        Program program = linkedProgram(name);
        return program == null ? -1 : program.info.fragmentIndices.getOrDefault(MemoryUtil.memUTF8(output), -1);
    }

    private static Uniform activeUniform(int name, int index) {
        Program program = linkedProgram(name);
        if (program == null) return null;
        if (index >= 0 && index < program.info.uniforms.size()) return program.info.uniforms.get(index);
        error(GL11C.GL_INVALID_VALUE);
        return null;
    }

    public static void nglGetActiveUniform(int name, int index, int capacity, long length, long size, long type, long out) {
        Uniform uniform = activeUniform(name, index);
        if (uniform == null) return;
        putInt(size, uniform.size());
        putInt(type, uniform.glType());
        putText(uniform.name(), capacity, length, out);
    }

    public static void nglGetActiveUniformName(int name, int index, int capacity, long length, long out) {
        Uniform uniform = activeUniform(name, index);
        if (uniform != null) putText(uniform.name(), capacity, length, out);
    }

    public static void nglGetActiveAttrib(int name, int index, int capacity, long length, long size, long type, long out) {
        Program program = linkedProgram(name);
        if (program == null) return;
        if (index < 0 || index >= program.info.attributes.size()) {
            error(GL11C.GL_INVALID_VALUE);
            return;
        }
        LinkedShaders.Attribute attribute = program.info.attributes.get(index);
        putInt(size, attribute.size());
        putInt(type, attribute.glType());
        putText(attribute.name(), capacity, length, out);
    }

    public static void nglGetUniformIndices(int name, int count, long names, long out) {
        Program program = linkedProgram(name);
        if (program == null) return;
        for (int i = 0; i < count; i++) {
            String wanted = MemoryUtil.memUTF8(MemoryUtil.memGetAddress(names + (long) i * Pointer.POINTER_SIZE));
            int found = -1;
            for (int j = 0; j < program.info.uniforms.size(); j++) {
                String candidate = program.info.uniforms.get(j).name();
                if (candidate.equals(wanted) || candidate.equals(wanted + "[0]")) found = j;
            }
            putInt(out + i * 4L, found);
        }
    }

    public static void nglGetActiveUniformsiv(int name, int count, long indices, int parameter, long out) {
        for (int i = 0; i < count; i++) {
            Uniform uniform = activeUniform(name, MemoryUtil.memGetInt(indices + i * 4L));
            if (uniform == null) return;
            boolean block = uniform.block() >= 0;
            switch (parameter) {
                case 0x8A37 -> putInt(out + i * 4L, uniform.glType());
                case 0x8A38 -> putInt(out + i * 4L, uniform.size());
                case 0x8A39 -> putInt(out + i * 4L, uniform.name().length() + 1);
                case 0x8A3A -> putInt(out + i * 4L, uniform.block());
                case 0x8A3B -> putInt(out + i * 4L, block ? uniform.index() : -1);
                case 0x8A3C -> putInt(out + i * 4L, block ? uniform.arrayStride() : -1);
                case 0x8A3D -> putInt(out + i * 4L, block ? uniform.matrixStride() : -1);
                case 0x8A3E -> putInt(out + i * 4L, 0);
                default -> error(GL11C.GL_INVALID_ENUM);
            }
        }
    }

    public static int nglGetUniformBlockIndex(int name, long block) {
        Program program = linkedProgram(name);
        return program == null ? -1 : blockIndex(program.info.uniformBlocks, MemoryUtil.memUTF8(block));
    }

    private static int blockIndex(List<LinkedShaders.Block> blocks, String name) {
        for (int i = 0; i < blocks.size(); i++) if (blocks.get(i).name().equals(name)) return i;
        return -1;
    }

    private static Program blockProgram(int name, int index) {
        Program program = linkedProgram(name);
        if (program == null || index >= 0 && index < program.info.uniformBlocks.size()) return program;
        error(GL11C.GL_INVALID_VALUE);
        return null;
    }

    public static void nglGetActiveUniformBlockiv(int name, int index, int parameter, long out) {
        Program program = blockProgram(name, index);
        if (program == null) return;
        LinkedShaders.Block block = program.info.uniformBlocks.get(index);
        List<Uniform> uniforms = program.info.uniforms;
        switch (parameter) {
            case 0x8A3F -> putInt(out, program.linked.uniformBlockBindings[index]);
            case 0x8A40 -> putInt(out, block.size());
            case 0x8A41 -> putInt(out, block.name().length() + 1);
            case 0x8A42 -> putInt(out, (int) uniforms.stream().filter(uniform -> uniform.block() == index).count());
            case 0x8A43 -> {
                long at = out;
                for (int i = 0; i < uniforms.size(); i++) {
                    if (uniforms.get(i).block() != index) continue;
                    putInt(at, i);
                    at += 4;
                }
            }
            case 0x8A44, 0x8A45, 0x8A46 -> putInt(out, 1);
            default -> error(GL11C.GL_INVALID_ENUM);
        }
    }

    public static void nglGetActiveUniformBlockName(int name, int index, int capacity, long length, long out) {
        Program program = blockProgram(name, index);
        if (program != null) putText(program.info.uniformBlocks.get(index).name(), capacity, length, out);
    }

    public static void glUniformBlockBinding(int name, int index, int binding) {
        Program program = blockProgram(name, index);
        if (program == null) return;
        if (binding < 0 || binding >= GlState.uniformBuffers.length) {
            error(GL11C.GL_INVALID_VALUE);
            return;
        }
        bindBlock(program, program.linked.uniformBlockBindings, index, binding);
    }

    public static void glShaderStorageBlockBinding(int name, int index, int binding) {
        Program program = linkedProgram(name);
        if (program == null) return;
        if (index < 0 || index >= program.linked.storageBlockCount || binding < 0 || binding >= GlState.storageBuffers.length) {
            error(GL11C.GL_INVALID_VALUE);
            return;
        }
        bindBlock(program, program.linked.storageBlockBindings, index, binding);
    }

    private static void bindBlock(Program program, int[] bindings, int index, int binding) {
        if (bindings[index] == binding) return;
        bindings[index] = binding;
        if (program == current) GlState.dirty |= Dirty.DESCRIPTORS;
    }

    public static int nglGetProgramResourceIndex(int name, int type, long resource) {
        Program program = linkedProgram(name);
        if (program == null) return -1;
        String wanted = MemoryUtil.memUTF8(resource);
        return switch (type) {
            case 0x92E6 -> blockIndex(program.info.storageBlocks, wanted);
            case 0x92E2 -> blockIndex(program.info.uniformBlocks, wanted);
            default -> -1;
        };
    }

    public static int nglGetProgramResourceLocation(int name, int type, long resource) {
        return switch (type) {
            case 0x92E1 -> nglGetUniformLocation(name, resource);
            case 0x92E3 -> nglGetAttribLocation(name, resource);
            case 0x92E4 -> nglGetFragDataLocation(name, resource);
            default -> -1;
        };
    }

    public static void glProgramParameteri(int name, int parameter, int value) {
        program(name);
    }

    public static void nglGetProgramBinary(int name, int capacity, long length, long format, long out) {
        putInt(length, 0);
        error(GL11C.GL_INVALID_OPERATION);
    }

    public static void nglProgramBinary(int name, int format, long binary, int length) {
        error(GL11C.GL_INVALID_ENUM);
    }

    public static void nglShaderBinary(int count, long shaders, int format, long binary, int length) {
        error(GL11C.GL_INVALID_ENUM);
    }

    public static void glReleaseShaderCompiler() {
    }

    public static void nglGetShaderPrecisionFormat(int shader, int precision, long range, long bits) {
        boolean integer = precision >= 0x8DF3;
        putInt(range, integer ? 31 : 127);
        putInt(range + 4, integer ? 30 : 127);
        putInt(bits, integer ? 0 : 23);
    }

    public static int glCreateShaderObjectARB(int type) {
        return glCreateShader(type);
    }

    public static int glCreateProgramObjectARB() {
        return glCreateProgram();
    }

    public static void glUseProgramObjectARB(int name) {
        glUseProgram(name);
    }

    public static void glDeleteObjectARB(int name) {
        if (object(name) instanceof Shader) glDeleteShader(name);
        else glDeleteProgram(name);
    }

    public static void glAttachObjectARB(int program, int shader) {
        glAttachShader(program, shader);
    }

    public static void glDetachObjectARB(int program, int shader) {
        glDetachShader(program, shader);
    }

    public static int glGetHandleARB(int name) {
        return name == 0x8B40 ? currentProgram() : 0;
    }

    public static void nglGetObjectParameterivARB(int name, int parameter, long out) {
        boolean shader = object(name) instanceof Shader;
        if (parameter == 0x8B4E) putInt(out, shader ? 0x8B48 : 0x8B40);
        else if (shader) nglGetShaderiv(name, parameter, out);
        else nglGetProgramiv(name, parameter, out);
    }

    public static void nglGetObjectParameterfvARB(int name, int parameter, long out) {
        nglGetObjectParameterivARB(name, parameter, out);
        MemoryUtil.memPutFloat(out, MemoryUtil.memGetInt(out));
    }

    public static void nglGetInfoLogARB(int name, int capacity, long length, long out) {
        if (object(name) instanceof Shader) nglGetShaderInfoLog(name, capacity, length, out);
        else nglGetProgramInfoLog(name, capacity, length, out);
    }

    public static void nglGetAttachedObjectsARB(int name, int capacity, long count, long out) {
        nglGetAttachedShaders(name, capacity, count, out);
    }

    /** Checks a uniform call and returns the number of elements to write, 0 to ignore the call. */
    private static int elements(Program program, int location, int count, int rows, int columns, int kind) {
        if (location == -1) return 0;
        if (program == null || program.linked == null || location < 0 || location >= program.uniforms.length || program.uniforms[location] == null
                || program.kinds[location] != kind && (program.kinds[location] != BOOL || columns > 1) || program.rows[location] != rows || program.columns[location] != columns || count > 1 && program.uniforms[location].arrayStride() == 0 && program.uniforms[location].size() == 1) {
            error(GL11C.GL_INVALID_OPERATION);
            return 0;
        }
        return Math.min(count, program.remaining[location]);
    }

    private static void changed(Program program) {
        program.linked.uniformsVersion++;
        if (program == current) GlState.dirty |= Dirty.CONSTANTS;
    }

    /** Writes one raw component. Returns whether it changed. */
    private static boolean store(long address, int bits) {
        if (MemoryUtil.memGetInt(address) == bits) return false;
        MemoryUtil.memPutInt(address, bits);
        return true;
    }

    private static void setSampler(Program program, int location, int unit) {
        if (unit < 0 || unit >= GlState.UNITS) {
            error(GL11C.GL_INVALID_VALUE);
            return;
        }
        int[] units = program.uniforms[location].kind() == LinkedShaders.SAMPLER ? program.linked.samplerUnits : program.linked.texelBufferUnits;
        int index = program.offsets[location];
        if (units[index] == unit) return;
        units[index] = unit;
        if (program == current) GlState.dirty |= Dirty.DESCRIPTORS;
    }

    private static int fromFloat(int kind, float value) {
        return kind == BOOL ? value != 0f ? 1 : 0 : Float.floatToRawIntBits(value);
    }

    private static int fromInt(int kind, int value) {
        return kind == BOOL && value != 0 ? 1 : value;
    }

    private static void floats(Program program, int location, int count, int rows, long values) {
        count = elements(program, location, count, rows, 1, FLOAT);
        if (count == 0) return;
        if (program.uniforms[location].kind() != LinkedShaders.DATA) {
            error(GL11C.GL_INVALID_OPERATION);
            return;
        }
        int kind = program.kinds[location], stride = program.uniforms[location].arrayStride();
        long address = program.linked.uniforms + program.offsets[location];
        boolean change = false;
        for (int i = 0; i < count; i++, address += stride) {
            for (int j = 0; j < rows; j++, values += 4) change |= store(address + j * 4L, fromFloat(kind, MemoryUtil.memGetFloat(values)));
        }
        if (change) changed(program);
    }

    private static void ints(Program program, int location, int count, int rows, long values, int wanted) {
        count = elements(program, location, count, rows, 1, wanted);
        if (count == 0) return;
        if (program.uniforms[location].kind() != LinkedShaders.DATA) {
            for (int i = 0; i < count; i++) setSampler(program, location + i, MemoryUtil.memGetInt(values + i * 4L));
            return;
        }
        int kind = program.kinds[location], stride = program.uniforms[location].arrayStride();
        long address = program.linked.uniforms + program.offsets[location];
        boolean change = false;
        for (int i = 0; i < count; i++, address += stride) {
            for (int j = 0; j < rows; j++, values += 4) change |= store(address + j * 4L, fromInt(kind, MemoryUtil.memGetInt(values)));
        }
        if (change) changed(program);
    }

    private static void doubles(Program program, int location, int count, int rows, long values) {
        count = elements(program, location, count, rows, 1, FLOAT);
        if (count == 0) return;
        int kind = program.kinds[location], stride = program.uniforms[location].arrayStride();
        long address = program.linked.uniforms + program.offsets[location];
        boolean change = false;
        for (int i = 0; i < count; i++, address += stride) {
            for (int j = 0; j < rows; j++, values += 8) change |= store(address + j * 4L, fromFloat(kind, (float) MemoryUtil.memGetDouble(values)));
        }
        if (change) changed(program);
    }

    private static void matrix(Program program, int location, int count, int columns, int rows, boolean transpose, long values, boolean isDouble) {
        count = elements(program, location, count, rows, columns, FLOAT);
        if (count == 0) return;
        int stride = program.uniforms[location].arrayStride(), size = isDouble ? 8 : 4;
        long address = program.linked.uniforms + program.offsets[location];
        boolean change = false;
        for (int i = 0; i < count; i++, address += stride, values += (long) rows * columns * size) {
            for (int c = 0; c < columns; c++) {
                for (int r = 0; r < rows; r++) {
                    long from = values + (long) (transpose ? r * columns + c : c * rows + r) * size;
                    float value = isDouble ? (float) MemoryUtil.memGetDouble(from) : MemoryUtil.memGetFloat(from);
                    change |= store(address + c * 16L + r * 4L, Float.floatToRawIntBits(value));
                }
            }
        }
        if (change) changed(program);
    }

    /** glGetUniform: {@code wanted} is the kind to convert to, 4 for double. */
    private static void read(int name, int location, long out, int wanted, int capacity) {
        Program program = linkedProgram(name);
        if (program == null) return;
        if (location < 0 || location >= program.uniforms.length || program.uniforms[location] == null) {
            error(GL11C.GL_INVALID_OPERATION);
            return;
        }
        Uniform uniform = program.uniforms[location];
        int rows = program.rows[location], columns = program.columns[location], kind = program.kinds[location], size = wanted == 4 ? 8 : 4;
        if ((long) rows * columns * size > capacity) {
            error(GL11C.GL_INVALID_OPERATION);
            return;
        }
        for (int c = 0; c < columns; c++) {
            for (int r = 0; r < rows; r++, out += size) {
                int bits = uniform.kind() == LinkedShaders.SAMPLER ? program.linked.samplerUnits[program.offsets[location]]
                        : uniform.kind() == LinkedShaders.TEXEL_BUFFER ? program.linked.texelBufferUnits[program.offsets[location]]
                        : MemoryUtil.memGetInt(program.linked.uniforms + program.offsets[location] + c * 16L + r * 4L);
                double value = kind == FLOAT ? Float.intBitsToFloat(bits) : kind == UINT ? Integer.toUnsignedLong(bits) : bits;
                if (wanted == 4) MemoryUtil.memPutDouble(out, value);
                else if (wanted == FLOAT) MemoryUtil.memPutFloat(out, (float) value);
                else MemoryUtil.memPutInt(out, kind == FLOAT ? Math.round((float) value) : bits);
            }
        }
    }

    public static void nglGetUniformfv(int name, int location, long out) {
        read(name, location, out, FLOAT, Integer.MAX_VALUE);
    }

    public static void nglGetnUniformfv(int name, int location, int capacity, long out) {
        read(name, location, out, FLOAT, capacity);
    }

    public static void nglGetUniformiv(int name, int location, long out) {
        read(name, location, out, INT, Integer.MAX_VALUE);
    }

    public static void nglGetnUniformiv(int name, int location, int capacity, long out) {
        read(name, location, out, INT, capacity);
    }

    public static void nglGetUniformuiv(int name, int location, long out) {
        read(name, location, out, UINT, Integer.MAX_VALUE);
    }

    public static void nglGetnUniformuiv(int name, int location, int capacity, long out) {
        read(name, location, out, UINT, capacity);
    }

    public static void nglGetUniformdv(int name, int location, long out) {
        read(name, location, out, 4, Integer.MAX_VALUE);
    }

    public static void nglGetnUniformdv(int name, int location, int capacity, long out) {
        read(name, location, out, 4, capacity);
    }

    private static void uniform(Program program, int location, float x) {
        if (elements(program, location, 1, 1, 1, FLOAT) == 0) return;
        if (program.uniforms[location].kind() != LinkedShaders.DATA) {
            error(GL11C.GL_INVALID_OPERATION);
            return;
        }
        int kind = program.kinds[location];
        long address = program.linked.uniforms + program.offsets[location];
        if (store(address, fromFloat(kind, x))) changed(program);
    }

    public static void glUniform1f(int location, float x) {
        if (GlLists.recording && GlLists.add(() -> glUniform1f(location, x))) return;
        uniform(current, location, x);
    }

    public static void glProgramUniform1f(int name, int location, float x) {
        Program program = linkedProgram(name);
        if (program != null) uniform(program, location, x);
    }

    private static void uniform(Program program, int location, int x, int wanted) {
        if (elements(program, location, 1, 1, 1, wanted) == 0) return;
        if (program.uniforms[location].kind() != LinkedShaders.DATA) {
            setSampler(program, location, x);
            return;
        }
        int kind = program.kinds[location];
        long address = program.linked.uniforms + program.offsets[location];
        if (store(address, fromInt(kind, x))) changed(program);
    }

    public static void glUniform1i(int location, int x) {
        if (GlLists.recording && GlLists.add(() -> glUniform1i(location, x))) return;
        uniform(current, location, x, INT);
    }

    public static void glProgramUniform1i(int name, int location, int x) {
        Program program = linkedProgram(name);
        if (program != null) uniform(program, location, x, INT);
    }

    public static void glUniform1ui(int location, int x) {
        if (GlLists.recording && GlLists.add(() -> glUniform1ui(location, x))) return;
        uniform(current, location, x, UINT);
    }

    public static void glProgramUniform1ui(int name, int location, int x) {
        Program program = linkedProgram(name);
        if (program != null) uniform(program, location, x, UINT);
    }

    public static void glUniform1d(int location, double x) {
        if (GlLists.recording && GlLists.add(() -> glUniform1d(location, x))) return;
        uniform(current, location, (float) x);
    }

    public static void glProgramUniform1d(int name, int location, double x) {
        Program program = linkedProgram(name);
        if (program != null) uniform(program, location, (float) x);
    }

    private static void uniform(Program program, int location, float x, float y) {
        if (elements(program, location, 1, 2, 1, FLOAT) == 0) return;
        int kind = program.kinds[location];
        long address = program.linked.uniforms + program.offsets[location];
        if (store(address, fromFloat(kind, x)) | store(address + 4, fromFloat(kind, y))) changed(program);
    }

    public static void glUniform2f(int location, float x, float y) {
        if (GlLists.recording && GlLists.add(() -> glUniform2f(location, x, y))) return;
        uniform(current, location, x, y);
    }

    public static void glProgramUniform2f(int name, int location, float x, float y) {
        Program program = linkedProgram(name);
        if (program != null) uniform(program, location, x, y);
    }

    private static void uniform(Program program, int location, int x, int y, int wanted) {
        if (elements(program, location, 1, 2, 1, wanted) == 0) return;
        int kind = program.kinds[location];
        long address = program.linked.uniforms + program.offsets[location];
        if (store(address, fromInt(kind, x)) | store(address + 4, fromInt(kind, y))) changed(program);
    }

    public static void glUniform2i(int location, int x, int y) {
        if (GlLists.recording && GlLists.add(() -> glUniform2i(location, x, y))) return;
        uniform(current, location, x, y, INT);
    }

    public static void glProgramUniform2i(int name, int location, int x, int y) {
        Program program = linkedProgram(name);
        if (program != null) uniform(program, location, x, y, INT);
    }

    public static void glUniform2ui(int location, int x, int y) {
        if (GlLists.recording && GlLists.add(() -> glUniform2ui(location, x, y))) return;
        uniform(current, location, x, y, UINT);
    }

    public static void glProgramUniform2ui(int name, int location, int x, int y) {
        Program program = linkedProgram(name);
        if (program != null) uniform(program, location, x, y, UINT);
    }

    public static void glUniform2d(int location, double x, double y) {
        if (GlLists.recording && GlLists.add(() -> glUniform2d(location, x, y))) return;
        uniform(current, location, (float) x, (float) y);
    }

    public static void glProgramUniform2d(int name, int location, double x, double y) {
        Program program = linkedProgram(name);
        if (program != null) uniform(program, location, (float) x, (float) y);
    }

    private static void uniform(Program program, int location, float x, float y, float z) {
        if (elements(program, location, 1, 3, 1, FLOAT) == 0) return;
        int kind = program.kinds[location];
        long address = program.linked.uniforms + program.offsets[location];
        if (store(address, fromFloat(kind, x)) | store(address + 4, fromFloat(kind, y)) | store(address + 8, fromFloat(kind, z))) changed(program);
    }

    public static void glUniform3f(int location, float x, float y, float z) {
        if (GlLists.recording && GlLists.add(() -> glUniform3f(location, x, y, z))) return;
        uniform(current, location, x, y, z);
    }

    public static void glProgramUniform3f(int name, int location, float x, float y, float z) {
        Program program = linkedProgram(name);
        if (program != null) uniform(program, location, x, y, z);
    }

    private static void uniform(Program program, int location, int x, int y, int z, int wanted) {
        if (elements(program, location, 1, 3, 1, wanted) == 0) return;
        int kind = program.kinds[location];
        long address = program.linked.uniforms + program.offsets[location];
        if (store(address, fromInt(kind, x)) | store(address + 4, fromInt(kind, y)) | store(address + 8, fromInt(kind, z))) changed(program);
    }

    public static void glUniform3i(int location, int x, int y, int z) {
        if (GlLists.recording && GlLists.add(() -> glUniform3i(location, x, y, z))) return;
        uniform(current, location, x, y, z, INT);
    }

    public static void glProgramUniform3i(int name, int location, int x, int y, int z) {
        Program program = linkedProgram(name);
        if (program != null) uniform(program, location, x, y, z, INT);
    }

    public static void glUniform3ui(int location, int x, int y, int z) {
        if (GlLists.recording && GlLists.add(() -> glUniform3ui(location, x, y, z))) return;
        uniform(current, location, x, y, z, UINT);
    }

    public static void glProgramUniform3ui(int name, int location, int x, int y, int z) {
        Program program = linkedProgram(name);
        if (program != null) uniform(program, location, x, y, z, UINT);
    }

    public static void glUniform3d(int location, double x, double y, double z) {
        if (GlLists.recording && GlLists.add(() -> glUniform3d(location, x, y, z))) return;
        uniform(current, location, (float) x, (float) y, (float) z);
    }

    public static void glProgramUniform3d(int name, int location, double x, double y, double z) {
        Program program = linkedProgram(name);
        if (program != null) uniform(program, location, (float) x, (float) y, (float) z);
    }

    private static void uniform(Program program, int location, float x, float y, float z, float w) {
        if (elements(program, location, 1, 4, 1, FLOAT) == 0) return;
        int kind = program.kinds[location];
        long address = program.linked.uniforms + program.offsets[location];
        if (store(address, fromFloat(kind, x)) | store(address + 4, fromFloat(kind, y)) | store(address + 8, fromFloat(kind, z)) | store(address + 12, fromFloat(kind, w))) changed(program);
    }

    public static void glUniform4f(int location, float x, float y, float z, float w) {
        if (GlLists.recording && GlLists.add(() -> glUniform4f(location, x, y, z, w))) return;
        uniform(current, location, x, y, z, w);
    }

    public static void glProgramUniform4f(int name, int location, float x, float y, float z, float w) {
        Program program = linkedProgram(name);
        if (program != null) uniform(program, location, x, y, z, w);
    }

    private static void uniform(Program program, int location, int x, int y, int z, int w, int wanted) {
        if (elements(program, location, 1, 4, 1, wanted) == 0) return;
        int kind = program.kinds[location];
        long address = program.linked.uniforms + program.offsets[location];
        if (store(address, fromInt(kind, x)) | store(address + 4, fromInt(kind, y)) | store(address + 8, fromInt(kind, z)) | store(address + 12, fromInt(kind, w))) changed(program);
    }

    public static void glUniform4i(int location, int x, int y, int z, int w) {
        if (GlLists.recording && GlLists.add(() -> glUniform4i(location, x, y, z, w))) return;
        uniform(current, location, x, y, z, w, INT);
    }

    public static void glProgramUniform4i(int name, int location, int x, int y, int z, int w) {
        Program program = linkedProgram(name);
        if (program != null) uniform(program, location, x, y, z, w, INT);
    }

    public static void glUniform4ui(int location, int x, int y, int z, int w) {
        if (GlLists.recording && GlLists.add(() -> glUniform4ui(location, x, y, z, w))) return;
        uniform(current, location, x, y, z, w, UINT);
    }

    public static void glProgramUniform4ui(int name, int location, int x, int y, int z, int w) {
        Program program = linkedProgram(name);
        if (program != null) uniform(program, location, x, y, z, w, UINT);
    }

    public static void glUniform4d(int location, double x, double y, double z, double w) {
        if (GlLists.recording && GlLists.add(() -> glUniform4d(location, x, y, z, w))) return;
        uniform(current, location, (float) x, (float) y, (float) z, (float) w);
    }

    public static void glProgramUniform4d(int name, int location, double x, double y, double z, double w) {
        Program program = linkedProgram(name);
        if (program != null) uniform(program, location, (float) x, (float) y, (float) z, (float) w);
    }

    /** Pointer arguments of calls in a display list. Lives as long as the process: lists with uniforms are rare and small. */
    private static long copy(long values, long size) {
        long out = MemoryUtil.nmemAllocChecked(Math.max(size, 1));
        MemoryUtil.memCopy(values, out, size);
        return out;
    }

    public static void nglUniform1fv(int location, int count, long values) {
        if (GlLists.recording) {
            long copy = copy(values, 4L * count);
            if (GlLists.add(() -> nglUniform1fv(location, count, copy))) return;
        }
        floats(current, location, count, 1, values);
    }

    public static void nglProgramUniform1fv(int name, int location, int count, long values) {
        Program program = linkedProgram(name);
        if (program != null) floats(program, location, count, 1, values);
    }

    public static void nglUniform1iv(int location, int count, long values) {
        if (GlLists.recording) {
            long copy = copy(values, 4L * count);
            if (GlLists.add(() -> nglUniform1iv(location, count, copy))) return;
        }
        ints(current, location, count, 1, values, INT);
    }

    public static void nglProgramUniform1iv(int name, int location, int count, long values) {
        Program program = linkedProgram(name);
        if (program != null) ints(program, location, count, 1, values, INT);
    }

    public static void nglUniform1uiv(int location, int count, long values) {
        if (GlLists.recording) {
            long copy = copy(values, 4L * count);
            if (GlLists.add(() -> nglUniform1uiv(location, count, copy))) return;
        }
        ints(current, location, count, 1, values, UINT);
    }

    public static void nglProgramUniform1uiv(int name, int location, int count, long values) {
        Program program = linkedProgram(name);
        if (program != null) ints(program, location, count, 1, values, UINT);
    }

    public static void nglUniform1dv(int location, int count, long values) {
        if (GlLists.recording) {
            long copy = copy(values, 8L * count);
            if (GlLists.add(() -> nglUniform1dv(location, count, copy))) return;
        }
        doubles(current, location, count, 1, values);
    }

    public static void nglProgramUniform1dv(int name, int location, int count, long values) {
        Program program = linkedProgram(name);
        if (program != null) doubles(program, location, count, 1, values);
    }

    public static void nglUniform2fv(int location, int count, long values) {
        if (GlLists.recording) {
            long copy = copy(values, 8L * count);
            if (GlLists.add(() -> nglUniform2fv(location, count, copy))) return;
        }
        floats(current, location, count, 2, values);
    }

    public static void nglProgramUniform2fv(int name, int location, int count, long values) {
        Program program = linkedProgram(name);
        if (program != null) floats(program, location, count, 2, values);
    }

    public static void nglUniform2iv(int location, int count, long values) {
        if (GlLists.recording) {
            long copy = copy(values, 8L * count);
            if (GlLists.add(() -> nglUniform2iv(location, count, copy))) return;
        }
        ints(current, location, count, 2, values, INT);
    }

    public static void nglProgramUniform2iv(int name, int location, int count, long values) {
        Program program = linkedProgram(name);
        if (program != null) ints(program, location, count, 2, values, INT);
    }

    public static void nglUniform2uiv(int location, int count, long values) {
        if (GlLists.recording) {
            long copy = copy(values, 8L * count);
            if (GlLists.add(() -> nglUniform2uiv(location, count, copy))) return;
        }
        ints(current, location, count, 2, values, UINT);
    }

    public static void nglProgramUniform2uiv(int name, int location, int count, long values) {
        Program program = linkedProgram(name);
        if (program != null) ints(program, location, count, 2, values, UINT);
    }

    public static void nglUniform2dv(int location, int count, long values) {
        if (GlLists.recording) {
            long copy = copy(values, 16L * count);
            if (GlLists.add(() -> nglUniform2dv(location, count, copy))) return;
        }
        doubles(current, location, count, 2, values);
    }

    public static void nglProgramUniform2dv(int name, int location, int count, long values) {
        Program program = linkedProgram(name);
        if (program != null) doubles(program, location, count, 2, values);
    }

    public static void nglUniform3fv(int location, int count, long values) {
        if (GlLists.recording) {
            long copy = copy(values, 12L * count);
            if (GlLists.add(() -> nglUniform3fv(location, count, copy))) return;
        }
        floats(current, location, count, 3, values);
    }

    public static void nglProgramUniform3fv(int name, int location, int count, long values) {
        Program program = linkedProgram(name);
        if (program != null) floats(program, location, count, 3, values);
    }

    public static void nglUniform3iv(int location, int count, long values) {
        if (GlLists.recording) {
            long copy = copy(values, 12L * count);
            if (GlLists.add(() -> nglUniform3iv(location, count, copy))) return;
        }
        ints(current, location, count, 3, values, INT);
    }

    public static void nglProgramUniform3iv(int name, int location, int count, long values) {
        Program program = linkedProgram(name);
        if (program != null) ints(program, location, count, 3, values, INT);
    }

    public static void nglUniform3uiv(int location, int count, long values) {
        if (GlLists.recording) {
            long copy = copy(values, 12L * count);
            if (GlLists.add(() -> nglUniform3uiv(location, count, copy))) return;
        }
        ints(current, location, count, 3, values, UINT);
    }

    public static void nglProgramUniform3uiv(int name, int location, int count, long values) {
        Program program = linkedProgram(name);
        if (program != null) ints(program, location, count, 3, values, UINT);
    }

    public static void nglUniform3dv(int location, int count, long values) {
        if (GlLists.recording) {
            long copy = copy(values, 24L * count);
            if (GlLists.add(() -> nglUniform3dv(location, count, copy))) return;
        }
        doubles(current, location, count, 3, values);
    }

    public static void nglProgramUniform3dv(int name, int location, int count, long values) {
        Program program = linkedProgram(name);
        if (program != null) doubles(program, location, count, 3, values);
    }

    public static void nglUniform4fv(int location, int count, long values) {
        if (GlLists.recording) {
            long copy = copy(values, 16L * count);
            if (GlLists.add(() -> nglUniform4fv(location, count, copy))) return;
        }
        floats(current, location, count, 4, values);
    }

    public static void nglProgramUniform4fv(int name, int location, int count, long values) {
        Program program = linkedProgram(name);
        if (program != null) floats(program, location, count, 4, values);
    }

    public static void nglUniform4iv(int location, int count, long values) {
        if (GlLists.recording) {
            long copy = copy(values, 16L * count);
            if (GlLists.add(() -> nglUniform4iv(location, count, copy))) return;
        }
        ints(current, location, count, 4, values, INT);
    }

    public static void nglProgramUniform4iv(int name, int location, int count, long values) {
        Program program = linkedProgram(name);
        if (program != null) ints(program, location, count, 4, values, INT);
    }

    public static void nglUniform4uiv(int location, int count, long values) {
        if (GlLists.recording) {
            long copy = copy(values, 16L * count);
            if (GlLists.add(() -> nglUniform4uiv(location, count, copy))) return;
        }
        ints(current, location, count, 4, values, UINT);
    }

    public static void nglProgramUniform4uiv(int name, int location, int count, long values) {
        Program program = linkedProgram(name);
        if (program != null) ints(program, location, count, 4, values, UINT);
    }

    public static void nglUniform4dv(int location, int count, long values) {
        if (GlLists.recording) {
            long copy = copy(values, 32L * count);
            if (GlLists.add(() -> nglUniform4dv(location, count, copy))) return;
        }
        doubles(current, location, count, 4, values);
    }

    public static void nglProgramUniform4dv(int name, int location, int count, long values) {
        Program program = linkedProgram(name);
        if (program != null) doubles(program, location, count, 4, values);
    }

    public static void nglUniformMatrix2fv(int location, int count, boolean transpose, long values) {
        if (GlLists.recording) {
            long copy = copy(values, 16L * count);
            if (GlLists.add(() -> nglUniformMatrix2fv(location, count, transpose, copy))) return;
        }
        matrix(current, location, count, 2, 2, transpose, values, false);
    }

    public static void nglProgramUniformMatrix2fv(int name, int location, int count, boolean transpose, long values) {
        Program program = linkedProgram(name);
        if (program != null) matrix(program, location, count, 2, 2, transpose, values, false);
    }

    public static void nglUniformMatrix2dv(int location, int count, boolean transpose, long values) {
        if (GlLists.recording) {
            long copy = copy(values, 32L * count);
            if (GlLists.add(() -> nglUniformMatrix2dv(location, count, transpose, copy))) return;
        }
        matrix(current, location, count, 2, 2, transpose, values, true);
    }

    public static void nglProgramUniformMatrix2dv(int name, int location, int count, boolean transpose, long values) {
        Program program = linkedProgram(name);
        if (program != null) matrix(program, location, count, 2, 2, transpose, values, true);
    }

    public static void nglUniformMatrix2x3fv(int location, int count, boolean transpose, long values) {
        if (GlLists.recording) {
            long copy = copy(values, 24L * count);
            if (GlLists.add(() -> nglUniformMatrix2x3fv(location, count, transpose, copy))) return;
        }
        matrix(current, location, count, 2, 3, transpose, values, false);
    }

    public static void nglProgramUniformMatrix2x3fv(int name, int location, int count, boolean transpose, long values) {
        Program program = linkedProgram(name);
        if (program != null) matrix(program, location, count, 2, 3, transpose, values, false);
    }

    public static void nglUniformMatrix2x3dv(int location, int count, boolean transpose, long values) {
        if (GlLists.recording) {
            long copy = copy(values, 48L * count);
            if (GlLists.add(() -> nglUniformMatrix2x3dv(location, count, transpose, copy))) return;
        }
        matrix(current, location, count, 2, 3, transpose, values, true);
    }

    public static void nglProgramUniformMatrix2x3dv(int name, int location, int count, boolean transpose, long values) {
        Program program = linkedProgram(name);
        if (program != null) matrix(program, location, count, 2, 3, transpose, values, true);
    }

    public static void nglUniformMatrix2x4fv(int location, int count, boolean transpose, long values) {
        if (GlLists.recording) {
            long copy = copy(values, 32L * count);
            if (GlLists.add(() -> nglUniformMatrix2x4fv(location, count, transpose, copy))) return;
        }
        matrix(current, location, count, 2, 4, transpose, values, false);
    }

    public static void nglProgramUniformMatrix2x4fv(int name, int location, int count, boolean transpose, long values) {
        Program program = linkedProgram(name);
        if (program != null) matrix(program, location, count, 2, 4, transpose, values, false);
    }

    public static void nglUniformMatrix2x4dv(int location, int count, boolean transpose, long values) {
        if (GlLists.recording) {
            long copy = copy(values, 64L * count);
            if (GlLists.add(() -> nglUniformMatrix2x4dv(location, count, transpose, copy))) return;
        }
        matrix(current, location, count, 2, 4, transpose, values, true);
    }

    public static void nglProgramUniformMatrix2x4dv(int name, int location, int count, boolean transpose, long values) {
        Program program = linkedProgram(name);
        if (program != null) matrix(program, location, count, 2, 4, transpose, values, true);
    }

    public static void nglUniformMatrix3x2fv(int location, int count, boolean transpose, long values) {
        if (GlLists.recording) {
            long copy = copy(values, 24L * count);
            if (GlLists.add(() -> nglUniformMatrix3x2fv(location, count, transpose, copy))) return;
        }
        matrix(current, location, count, 3, 2, transpose, values, false);
    }

    public static void nglProgramUniformMatrix3x2fv(int name, int location, int count, boolean transpose, long values) {
        Program program = linkedProgram(name);
        if (program != null) matrix(program, location, count, 3, 2, transpose, values, false);
    }

    public static void nglUniformMatrix3x2dv(int location, int count, boolean transpose, long values) {
        if (GlLists.recording) {
            long copy = copy(values, 48L * count);
            if (GlLists.add(() -> nglUniformMatrix3x2dv(location, count, transpose, copy))) return;
        }
        matrix(current, location, count, 3, 2, transpose, values, true);
    }

    public static void nglProgramUniformMatrix3x2dv(int name, int location, int count, boolean transpose, long values) {
        Program program = linkedProgram(name);
        if (program != null) matrix(program, location, count, 3, 2, transpose, values, true);
    }

    public static void nglUniformMatrix3fv(int location, int count, boolean transpose, long values) {
        if (GlLists.recording) {
            long copy = copy(values, 36L * count);
            if (GlLists.add(() -> nglUniformMatrix3fv(location, count, transpose, copy))) return;
        }
        matrix(current, location, count, 3, 3, transpose, values, false);
    }

    public static void nglProgramUniformMatrix3fv(int name, int location, int count, boolean transpose, long values) {
        Program program = linkedProgram(name);
        if (program != null) matrix(program, location, count, 3, 3, transpose, values, false);
    }

    public static void nglUniformMatrix3dv(int location, int count, boolean transpose, long values) {
        if (GlLists.recording) {
            long copy = copy(values, 72L * count);
            if (GlLists.add(() -> nglUniformMatrix3dv(location, count, transpose, copy))) return;
        }
        matrix(current, location, count, 3, 3, transpose, values, true);
    }

    public static void nglProgramUniformMatrix3dv(int name, int location, int count, boolean transpose, long values) {
        Program program = linkedProgram(name);
        if (program != null) matrix(program, location, count, 3, 3, transpose, values, true);
    }

    public static void nglUniformMatrix3x4fv(int location, int count, boolean transpose, long values) {
        if (GlLists.recording) {
            long copy = copy(values, 48L * count);
            if (GlLists.add(() -> nglUniformMatrix3x4fv(location, count, transpose, copy))) return;
        }
        matrix(current, location, count, 3, 4, transpose, values, false);
    }

    public static void nglProgramUniformMatrix3x4fv(int name, int location, int count, boolean transpose, long values) {
        Program program = linkedProgram(name);
        if (program != null) matrix(program, location, count, 3, 4, transpose, values, false);
    }

    public static void nglUniformMatrix3x4dv(int location, int count, boolean transpose, long values) {
        if (GlLists.recording) {
            long copy = copy(values, 96L * count);
            if (GlLists.add(() -> nglUniformMatrix3x4dv(location, count, transpose, copy))) return;
        }
        matrix(current, location, count, 3, 4, transpose, values, true);
    }

    public static void nglProgramUniformMatrix3x4dv(int name, int location, int count, boolean transpose, long values) {
        Program program = linkedProgram(name);
        if (program != null) matrix(program, location, count, 3, 4, transpose, values, true);
    }

    public static void nglUniformMatrix4x2fv(int location, int count, boolean transpose, long values) {
        if (GlLists.recording) {
            long copy = copy(values, 32L * count);
            if (GlLists.add(() -> nglUniformMatrix4x2fv(location, count, transpose, copy))) return;
        }
        matrix(current, location, count, 4, 2, transpose, values, false);
    }

    public static void nglProgramUniformMatrix4x2fv(int name, int location, int count, boolean transpose, long values) {
        Program program = linkedProgram(name);
        if (program != null) matrix(program, location, count, 4, 2, transpose, values, false);
    }

    public static void nglUniformMatrix4x2dv(int location, int count, boolean transpose, long values) {
        if (GlLists.recording) {
            long copy = copy(values, 64L * count);
            if (GlLists.add(() -> nglUniformMatrix4x2dv(location, count, transpose, copy))) return;
        }
        matrix(current, location, count, 4, 2, transpose, values, true);
    }

    public static void nglProgramUniformMatrix4x2dv(int name, int location, int count, boolean transpose, long values) {
        Program program = linkedProgram(name);
        if (program != null) matrix(program, location, count, 4, 2, transpose, values, true);
    }

    public static void nglUniformMatrix4x3fv(int location, int count, boolean transpose, long values) {
        if (GlLists.recording) {
            long copy = copy(values, 48L * count);
            if (GlLists.add(() -> nglUniformMatrix4x3fv(location, count, transpose, copy))) return;
        }
        matrix(current, location, count, 4, 3, transpose, values, false);
    }

    public static void nglProgramUniformMatrix4x3fv(int name, int location, int count, boolean transpose, long values) {
        Program program = linkedProgram(name);
        if (program != null) matrix(program, location, count, 4, 3, transpose, values, false);
    }

    public static void nglUniformMatrix4x3dv(int location, int count, boolean transpose, long values) {
        if (GlLists.recording) {
            long copy = copy(values, 96L * count);
            if (GlLists.add(() -> nglUniformMatrix4x3dv(location, count, transpose, copy))) return;
        }
        matrix(current, location, count, 4, 3, transpose, values, true);
    }

    public static void nglProgramUniformMatrix4x3dv(int name, int location, int count, boolean transpose, long values) {
        Program program = linkedProgram(name);
        if (program != null) matrix(program, location, count, 4, 3, transpose, values, true);
    }

    public static void nglUniformMatrix4fv(int location, int count, boolean transpose, long values) {
        if (GlLists.recording) {
            long copy = copy(values, 64L * count);
            if (GlLists.add(() -> nglUniformMatrix4fv(location, count, transpose, copy))) return;
        }
        matrix(current, location, count, 4, 4, transpose, values, false);
    }

    public static void nglProgramUniformMatrix4fv(int name, int location, int count, boolean transpose, long values) {
        Program program = linkedProgram(name);
        if (program != null) matrix(program, location, count, 4, 4, transpose, values, false);
    }

    public static void nglUniformMatrix4dv(int location, int count, boolean transpose, long values) {
        if (GlLists.recording) {
            long copy = copy(values, 128L * count);
            if (GlLists.add(() -> nglUniformMatrix4dv(location, count, transpose, copy))) return;
        }
        matrix(current, location, count, 4, 4, transpose, values, true);
    }

    public static void nglProgramUniformMatrix4dv(int name, int location, int count, boolean transpose, long values) {
        Program program = linkedProgram(name);
        if (program != null) matrix(program, location, count, 4, 4, transpose, values, true);
    }
}
