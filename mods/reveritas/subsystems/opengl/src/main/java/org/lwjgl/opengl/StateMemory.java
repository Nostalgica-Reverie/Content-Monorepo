package org.lwjgl.opengl;

import java.nio.DoubleBuffer;
import java.nio.FloatBuffer;
import java.nio.IntBuffer;
import java.util.HashSet;
import java.util.Set;

public final class StateMemory {
    public static final int UNKNOWN = Integer.MIN_VALUE;

    private static final boolean CHECK = Boolean.getBoolean("reveritas.checkState");

    private static final int[] SWITCHES = {
        GL11.GL_ALPHA_TEST, GL11.GL_BLEND, GL11.GL_CULL_FACE, GL11.GL_DEPTH_TEST, GL11.GL_LIGHTING, GL11.GL_FOG, GL11.GL_COLOR_MATERIAL,
        GL11.GL_NORMALIZE, GL12.GL_RESCALE_NORMAL, GL11.GL_SCISSOR_TEST, GL11.GL_STENCIL_TEST, GL11.GL_POLYGON_OFFSET_FILL,
        GL11.GL_COLOR_LOGIC_OP, GL11.GL_LIGHT0, GL11.GL_LIGHT1
    };
    private static final int TEXTURE_UNITS = 32;
    private static final byte OFF = 0, ON = 1, UNSURE = 2, FOREIGN = 3;

    private static final byte[] switches = new byte[1 << 16];
    private static final byte[] textures = new byte[TEXTURE_UNITS];
    private static final int[] viewport = new int[4];
    private static final Matrix modelView = new Matrix(), projection = new Matrix();
    private static final Set<Integer> listsWithState = new HashSet<Integer>(), listsWithVertexState = new HashSet<Integer>();
    private static final Attributes[] attributes = new Attributes[16];

    private static final FloatBuffer question = org.lwjgl.BufferUtils.createFloatBuffer(16);

    private static boolean active;
    private static final int NOTHING = 0, LAYOUT = 1, SHADER = 2;

    private static Runnable deferred;
    private static int ours = NOTHING;
    private static boolean storageKept;
    private static int unit = UNKNOWN;
    private static int mode = UNKNOWN;
    private static int program = UNKNOWN;
    private static boolean viewportKnown;
    private static final float[] color = new float[4], light = new float[2];
    private static boolean colorKnown, lightKnown;
    private static int attributeDepth;
    private static int list, listMode;
    private static boolean listHasState, listHasVertexState;
    private static int mistakes, comparisons;

    private StateMemory() {
    }

    public static void start() {
        java.util.Arrays.fill(switches, FOREIGN);
        for (int name : SWITCHES) switches[name] = UNSURE;
        forget();
        active = true;
    }

    private static void forget() {
        for (int name : SWITCHES) switches[name] = UNSURE;
        java.util.Arrays.fill(textures, UNSURE);
        unit = mode = program = UNKNOWN;
        viewportKnown = colorKnown = lightKnown = false;
        modelView.forget();
        projection.forget();
    }

    private static boolean happens() {
        if (list != 0) {
            listHasState = true;
            if (listMode == GL11.GL_COMPILE) return false;
        }
        return active;
    }

    private static Matrix matrix() {
        if (mode == UNKNOWN) mode = GL11.glGetInteger(GL11.GL_MATRIX_MODE);
        return mode == GL11.GL_MODELVIEW ? modelView : mode == GL11.GL_PROJECTION ? projection : null;
    }

    public static void defer(Runnable draw) {
        deferred = draw;
    }

    public static void drawOwn(int shader, int layout, int[] storage, int first, int count) {
        int kept = ours;
        ours = NOTHING;
        if (kept != SHADER) GL20.glUseProgram(shader);
        if (kept == NOTHING) GL30.glBindVertexArray(layout);
        if (!storageKept) {
            for (int i = 0; i < storage.length; i++) GL30.glBindBufferBase(GL43.GL_SHADER_STORAGE_BUFFER, i, storage[i]);
            storageKept = true;
        }
        GL11.glDrawArrays(GL11.GL_TRIANGLES, first, count);
        ours = SHADER;
    }

    private static void undoSetup() {
        int kept = ours;
        ours = NOTHING;
        if (kept == SHADER) GL20.glUseProgram(0);
        GL30.glBindVertexArray(0);
    }

    public static void before() {
        if (deferred != null) drawDeferred();
        if (ours != NOTHING) undoSetup();
    }

    public static void beforeLetters() {
        if (deferred != null) drawDeferred();
        if (ours != SHADER) return;
        ours = NOTHING;
        GL20.glUseProgram(0);
        ours = LAYOUT;
    }

    public static void changeStorage() {
        storageKept = false;
    }

    public static void beforePixelState() {
        if (deferred != null) drawDeferred();
    }

    public static void beforeTexCoord(int texture) {
        if (deferred != null && texture != GL13.GL_TEXTURE1) drawDeferred();
    }

    public static void beforeEnable(int name) {
        if (deferred != null) beforeSwitch(name, ON);
    }

    public static void beforeDisable(int name) {
        if (deferred != null) beforeSwitch(name, OFF);
    }

    private static void beforeSwitch(int name, byte value) {
        if (list == 0 && recallSwitch(name) == value) return;
        if (!isVertexState(name)) drawDeferred();
    }

    private static boolean isVertexState(int name) {
        return name == GL12.GL_RESCALE_NORMAL || name == GL11.GL_NORMALIZE || name == GL11.GL_LIGHTING || name == GL11.GL_LIGHT0
            || name == GL11.GL_LIGHT1 || name == GL11.GL_COLOR_MATERIAL;
    }

    public static void beforeMatrix() {
        if (deferred != null && mode != GL11.GL_MODELVIEW) drawDeferred();
    }

    private static void drawDeferred() {
        Runnable draw = deferred;
        deferred = null;
        draw.run();
    }

    public static float[] modelView() {
        if (!active || list != 0 || matrix() != modelView) return null;
        float[] values = modelView.get();
        if (values != null) return values;
        GL11.glGetFloat(GL11.GL_MODELVIEW_MATRIX, question);
        return modelView.get();
    }

    public static void newList(int name, int mode) {
        list = name;
        listMode = mode;
        listHasState = listHasVertexState = false;
    }

    public static void endList() {
        if (listHasState) listsWithState.add(list);
        else listsWithState.remove(list);
        if (listHasVertexState) listsWithVertexState.add(list);
        else listsWithVertexState.remove(list);
        list = 0;
    }

    public static void callList(int name) {
        if (!listsWithVertexState.isEmpty() && listsWithVertexState.contains(name) && vertexStateHappens()) colorKnown = lightKnown = false;
        if (!listsWithState.isEmpty() && listsWithState.contains(name) && happens()) forget();
    }

    public static void callLists() {
        if (!listsWithVertexState.isEmpty() && vertexStateHappens()) colorKnown = lightKnown = false;
        if (!listsWithState.isEmpty() && happens()) forget();
    }

    public static void enable(int name) {
        change(name, ON);
    }

    public static void disable(int name) {
        change(name, OFF);
    }

    private static void change(int name, byte value) {
        if (!happens() || name < 0 || name >= switches.length) return;
        if (name == GL11.GL_TEXTURE_2D) {
            if (unit == UNKNOWN) java.util.Arrays.fill(textures, UNSURE);
            else if (unit < TEXTURE_UNITS) textures[unit] = value;
        } else if (switches[name] != FOREIGN) {
            switches[name] = value;
        }
    }

    private static boolean vertexStateHappens() {
        if (list != 0) {
            listHasVertexState = true;
            if (listMode == GL11.GL_COMPILE) return false;
        }
        return active;
    }

    public static void color(float red, float green, float blue, float alpha) {
        if (!vertexStateHappens()) return;
        color[0] = red;
        color[1] = green;
        color[2] = blue;
        color[3] = alpha;
        colorKnown = true;
    }

    public static void color(float red, float green, float blue) {
        color(red, green, blue, 1);
    }

    public static void color(double red, double green, double blue, double alpha) {
        color((float) red, (float) green, (float) blue, (float) alpha);
    }

    public static void color(double red, double green, double blue) {
        color((float) red, (float) green, (float) blue, 1);
    }

    public static void changeColor() {
        if (vertexStateHappens()) colorKnown = false;
    }

    public static void texCoord(int texture, float s, float t) {
        if (texture != GL13.GL_TEXTURE1 || !vertexStateHappens()) return;
        light[0] = s;
        light[1] = t;
        lightKnown = true;
    }

    public static void changeTexCoord() {
        if (vertexStateHappens()) lightKnown = false;
    }

    public static float[] color() {
        if (CHECK && colorKnown) {
            GL11.glGetFloat(GL11.GL_CURRENT_COLOR, question);
            for (int i = 0; i < 4; i++) compare("color " + i, Math.round(color[i] * 255), Math.round(question.get(i) * 255));
        }
        if (!colorKnown) {
            GL11.glGetFloat(GL11.GL_CURRENT_COLOR, question);
            color(question.get(0), question.get(1), question.get(2), question.get(3));
        }
        return color;
    }

    public static float[] light() {
        if (CHECK || !lightKnown) {
            int before = GL11.glGetInteger(GL13.GL_ACTIVE_TEXTURE);
            GL13.glActiveTexture(GL13.GL_TEXTURE1);
            GL11.glGetFloat(GL11.GL_CURRENT_TEXTURE_COORDS, question);
            GL13.glActiveTexture(before);
            for (int i = 0; i < 2 && lightKnown; i++) compare("light " + i, Math.round(light[i]), Math.round(question.get(i)));
            texCoord(GL13.GL_TEXTURE1, question.get(0), question.get(1));
        }
        return light;
    }

    public static void changeIndexed(int name, int index) {
        change(name, UNSURE);
    }

    public static void activeTexture(int texture) {
        if (happens()) unit = texture - GL13.GL_TEXTURE0;
    }

    public static void viewport(int x, int y, int width, int height) {
        if (!happens()) return;
        viewport[0] = x;
        viewport[1] = y;
        viewport[2] = width;
        viewport[3] = height;
        viewportKnown = true;
    }

    public static void pushAttrib(int mask) {
        if (!happens()) return;
        if (attributeDepth < attributes.length) {
            if (attributes[attributeDepth] == null) attributes[attributeDepth] = new Attributes();
            attributes[attributeDepth].save(mask);
        }
        attributeDepth++;
    }

    public static void popAttrib() {
        if (!happens()) return;
        if (attributeDepth > 0 && --attributeDepth < attributes.length) {
            attributes[attributeDepth].restore();
        } else {
            for (int name : SWITCHES) switches[name] = UNSURE;
            java.util.Arrays.fill(textures, UNSURE);
            unit = mode = UNKNOWN;
            viewportKnown = colorKnown = lightKnown = false;
        }
    }

    public static void useProgram(int name) {
        if (happens()) program = name;
    }

    public static int program() {
        if (ours == SHADER) return 0;
        if (program == UNKNOWN) program = GL11.glGetInteger(GL20.GL_CURRENT_PROGRAM);
        return program;
    }

    public static void matrixMode(int newMode) {
        if (happens()) mode = newMode;
    }

    public static void pushMatrix() {
        Matrix matrix = happens() ? matrix() : null;
        if (matrix != null) matrix.push();
    }

    public static void popMatrix() {
        Matrix matrix = happens() ? matrix() : null;
        if (matrix != null) matrix.pop();
    }

    public static void loadIdentity() {
        Matrix matrix = happens() ? matrix() : null;
        if (matrix != null) matrix.reset();
    }

    public static void loadMatrix(FloatBuffer values) {
        Matrix matrix = happens() ? matrix() : null;
        if (matrix == null) return;
        matrix.reset();
        matrix.multiply(values);
    }

    public static void loadMatrix(DoubleBuffer values) {
        Matrix matrix = happens() ? matrix() : null;
        if (matrix == null) return;
        matrix.reset();
        matrix.multiply(values);
    }

    public static void multMatrix(FloatBuffer values) {
        Matrix matrix = happens() ? matrix() : null;
        if (matrix != null) matrix.multiply(values);
    }

    public static void multMatrix(DoubleBuffer values) {
        Matrix matrix = happens() ? matrix() : null;
        if (matrix != null) matrix.multiply(values);
    }

    public static void changeMatrix() {
        Matrix matrix = happens() ? matrix() : null;
        if (matrix != null) matrix.lose();
    }

    public static void translate(float x, float y, float z) {
        Matrix matrix = happens() ? matrix() : null;
        if (matrix != null) matrix.add(Matrix.TRANSLATE, x, y, z, 0);
    }

    public static void translate(double x, double y, double z) {
        translate((float) x, (float) y, (float) z);
    }

    public static void scale(float x, float y, float z) {
        Matrix matrix = happens() ? matrix() : null;
        if (matrix != null) matrix.add(Matrix.SCALE, x, y, z, 0);
    }

    public static void scale(double x, double y, double z) {
        scale((float) x, (float) y, (float) z);
    }

    public static void rotate(float angle, float x, float y, float z) {
        Matrix matrix = happens() ? matrix() : null;
        if (matrix != null) matrix.add(Matrix.ROTATE, x, y, z, angle);
    }

    public static void rotate(double angle, double x, double y, double z) {
        rotate((float) angle, (float) x, (float) y, (float) z);
    }

    public static void ortho(double left, double right, double bottom, double top, double near, double far) {
        Matrix matrix = happens() ? matrix() : null;
        if (matrix == null) return;
        float[] m = matrix.multiplier();
        if (m == null) return;
        int i = matrix.end();
        m[i] = (float) (2 / (right - left));
        m[i + 5] = (float) (2 / (top - bottom));
        m[i + 10] = (float) (-2 / (far - near));
        m[i + 12] = (float) (-(right + left) / (right - left));
        m[i + 13] = (float) (-(top + bottom) / (top - bottom));
        m[i + 14] = (float) (-(far + near) / (far - near));
        m[i + 15] = 1;
    }

    public static void frustum(double left, double right, double bottom, double top, double near, double far) {
        Matrix matrix = happens() ? matrix() : null;
        if (matrix == null) return;
        float[] m = matrix.multiplier();
        if (m == null) return;
        int i = matrix.end();
        m[i] = (float) (2 * near / (right - left));
        m[i + 5] = (float) (2 * near / (top - bottom));
        m[i + 8] = (float) ((right + left) / (right - left));
        m[i + 9] = (float) ((top + bottom) / (top - bottom));
        m[i + 10] = (float) (-(far + near) / (far - near));
        m[i + 11] = -1;
        m[i + 14] = (float) (-2 * far * near / (far - near));
    }

    public static int isEnabled(int name) {
        return CHECK ? UNKNOWN : recallSwitch(name);
    }

    private static int recallSwitch(int name) {
        if (!active || name < 0 || name >= switches.length) return UNKNOWN;
        byte value = name != GL11.GL_TEXTURE_2D ? switches[name] : unit >= 0 && unit < TEXTURE_UNITS ? textures[unit] : UNSURE;
        return value <= ON ? value : UNKNOWN;
    }

    public static void heardEnabled(int name, boolean value) {
        if (!active || name < 0 || name >= switches.length) return;
        if (CHECK) compare("switch " + Integer.toHexString(name), recallSwitch(name), value ? 1 : 0);
        byte known = value ? ON : OFF;
        if (name == GL11.GL_TEXTURE_2D) {
            if (unit >= 0 && unit < TEXTURE_UNITS) textures[unit] = known;
        } else if (switches[name] != FOREIGN) {
            switches[name] = known;
        }
    }

    public static int getInteger(int name) {
        if (ours != NOTHING && name != GL13.GL_ACTIVE_TEXTURE && name != GL11.GL_MATRIX_MODE) undoSetup();
        return CHECK ? UNKNOWN : recallInteger(name);
    }

    private static int recallInteger(int name) {
        if (!active) return UNKNOWN;
        if (name == GL13.GL_ACTIVE_TEXTURE) return unit == UNKNOWN ? UNKNOWN : GL13.GL_TEXTURE0 + unit;
        return name == GL11.GL_MATRIX_MODE ? mode : UNKNOWN;
    }

    public static void heardInteger(int name, int value) {
        if (!active) return;
        if (CHECK) compare("integer " + Integer.toHexString(name), recallInteger(name), value);
        if (name == GL13.GL_ACTIVE_TEXTURE) unit = value - GL13.GL_TEXTURE0;
        else if (name == GL11.GL_MATRIX_MODE) mode = value;
    }

    public static boolean getIntegers(int name, IntBuffer target) {
        if (ours != NOTHING && name != GL11.GL_VIEWPORT) undoSetup();
        if (CHECK || !active || name != GL11.GL_VIEWPORT || !viewportKnown || target.remaining() < 4) return false;
        for (int i = 0; i < 4; i++) target.put(target.position() + i, viewport[i]);
        return true;
    }

    public static void heardIntegers(int name, IntBuffer values) {
        if (!active || name != GL11.GL_VIEWPORT) return;
        for (int i = 0; i < 4; i++) {
            int value = values.get(values.position() + i);
            if (CHECK && viewportKnown) compare("viewport " + i, viewport[i], value);
            viewport[i] = value;
        }
        viewportKnown = true;
    }

    private static Matrix matrixCalled(int name) {
        return !active ? null : name == GL11.GL_MODELVIEW_MATRIX ? modelView : name == GL11.GL_PROJECTION_MATRIX ? projection : null;
    }

    public static boolean getFloats(int name, FloatBuffer target) {
        Matrix matrix = matrixCalled(name);
        if (CHECK || matrix == null || target.remaining() < 16) return false;
        float[] values = matrix.get();
        if (values == null) return false;
        for (int i = 0; i < 16; i++) target.put(target.position() + i, values[i]);
        return true;
    }

    public static void heardFloats(int name, FloatBuffer values) {
        Matrix matrix = matrixCalled(name);
        if (matrix == null) return;
        if (CHECK) {
            float[] mine = matrix.get();
            if (mine != null) count();
            for (int i = 0; mine != null && i < 16; i++) {
                float value = values.get(values.position() + i);
                if (Math.abs(mine[i] - value) > 1e-4f * Math.max(1, Math.abs(value))) mistake("matrix " + Integer.toHexString(name) + " at " + i, mine[i], value);
            }
        }
        matrix.reset();
        matrix.multiply(values);
    }

    private static void compare(String what, int mine, int real) {
        if (mine == UNKNOWN) return;
        count();
        if (mine != real) mistake(what, mine, real);
    }

    private static void count() {
        if (++comparisons % 100_000 == 0) System.out.println("StateMemory compared " + comparisons + " answers, " + mistakes + " wrong");
    }

    private static void mistake(String what, float mine, float real) {
        if (mistakes++ < 40) new IllegalStateException("StateMemory is wrong about " + what + ": " + mine + ", the driver says " + real).printStackTrace();
    }

    private static final class Attributes {
        private final byte[] switches = new byte[SWITCHES.length], textures = new byte[TEXTURE_UNITS];
        private final int[] viewport = new int[4];
        private int mask, mode, unit;
        private final float[] color = new float[4], light = new float[2];
        private boolean viewportKnown, colorKnown, lightKnown;

        Attributes() {
        }

        void save(int mask) {
            this.mask = mask;
            mode = StateMemory.mode;
            unit = StateMemory.unit;
            viewportKnown = StateMemory.viewportKnown;
            colorKnown = StateMemory.colorKnown;
            lightKnown = StateMemory.lightKnown;
            System.arraycopy(StateMemory.color, 0, color, 0, 4);
            System.arraycopy(StateMemory.light, 0, light, 0, 2);
            System.arraycopy(StateMemory.viewport, 0, viewport, 0, 4);
            System.arraycopy(StateMemory.textures, 0, textures, 0, TEXTURE_UNITS);
            for (int i = 0; i < SWITCHES.length; i++) switches[i] = StateMemory.switches[SWITCHES[i]];
        }

        void restore() {
            boolean all = (mask & GL11.GL_ENABLE_BIT) != 0;
            for (int i = 0; i < SWITCHES.length; i++) StateMemory.switches[SWITCHES[i]] = after(StateMemory.switches[SWITCHES[i]], switches[i], all);
            for (int i = 0; i < TEXTURE_UNITS; i++) StateMemory.textures[i] = after(StateMemory.textures[i], textures[i], all);
            if ((mask & GL11.GL_TRANSFORM_BIT) != 0) StateMemory.mode = mode;
            if ((mask & GL11.GL_TEXTURE_BIT) != 0) StateMemory.unit = unit;
            if ((mask & GL11.GL_CURRENT_BIT) != 0) {
                StateMemory.colorKnown = colorKnown;
                StateMemory.lightKnown = lightKnown;
                System.arraycopy(color, 0, StateMemory.color, 0, 4);
                System.arraycopy(light, 0, StateMemory.light, 0, 2);
            }
            if ((mask & GL11.GL_VIEWPORT_BIT) != 0) {
                StateMemory.viewportKnown = viewportKnown;
                System.arraycopy(viewport, 0, StateMemory.viewport, 0, 4);
            }
        }

        private byte after(byte now, byte saved, boolean all) {
            return all || now == saved ? saved : UNSURE;
        }
    }

    private static final class Matrix {
        static final int TRANSLATE = 0, SCALE = 1, ROTATE = 2, MULTIPLY = 3;
        private static final int DEPTH = 64;

        private final float[] log = new float[1 << 14];
        private final int[] sizes = new int[DEPTH], starts = new int[DEPTH];
        private final boolean[] knowns = new boolean[DEPTH];
        private final float[] result = new float[16], left = new float[16];
        private int size, start, depth;
        private boolean known;

        Matrix() {
        }

        void forget() {
            depth = 0;
            lose();
        }

        private int floor() {
            return depth == 0 ? 0 : sizes[depth - 1];
        }

        void lose() {
            known = false;
            size = start = floor();
        }

        void reset() {
            known = true;
            size = start = floor();
        }

        void push() {
            if (depth == DEPTH) {
                forget();
                return;
            }
            sizes[depth] = size;
            starts[depth] = start;
            knowns[depth++] = known;
        }

        void pop() {
            if (depth == 0) {
                lose();
                return;
            }
            depth--;
            size = sizes[depth];
            start = starts[depth];
            known = knowns[depth];
        }

        private boolean hasRoom() {
            if (known && size + 17 > log.length) lose();
            return known;
        }

        void add(int kind, float x, float y, float z, float angle) {
            if (!hasRoom()) return;
            float[] log = this.log;
            int i = size;
            log[i] = kind;
            log[i + 1] = x;
            log[i + 2] = y;
            log[i + 3] = z;
            log[i + 4] = angle;
            size = i + 5;
        }

        float[] multiplier() {
            if (!hasRoom()) return null;
            log[size] = MULTIPLY;
            java.util.Arrays.fill(log, size + 1, size + 17, 0);
            size += 17;
            return log;
        }

        int end() {
            return size - 16;
        }

        void multiply(FloatBuffer values) {
            float[] m = multiplier();
            for (int i = 0; m != null && i < 16; i++) m[end() + i] = values.get(values.position() + i);
        }

        void multiply(DoubleBuffer values) {
            float[] m = multiplier();
            for (int i = 0; m != null && i < 16; i++) m[end() + i] = (float) values.get(values.position() + i);
        }

        float[] get() {
            if (!known) return null;
            float[] m = result;
            if (size - start == 17 && log[start] == MULTIPLY) {
                System.arraycopy(log, start + 1, m, 0, 16);
                return m;
            }
            java.util.Arrays.fill(m, 0);
            m[0] = m[5] = m[10] = m[15] = 1;
            int i = start;
            while (i < size) {
                int kind = (int) log[i];
                if (kind == MULTIPLY) {
                    multiply(m, log, i + 1);
                    i += 17;
                    continue;
                }
                float x = log[i + 1], y = log[i + 2], z = log[i + 3];
                if (kind == TRANSLATE) {
                    for (int row = 0; row < 4; row++) m[12 + row] += m[row] * x + m[4 + row] * y + m[8 + row] * z;
                } else if (kind == SCALE) {
                    for (int row = 0; row < 4; row++) {
                        m[row] *= x;
                        m[4 + row] *= y;
                        m[8 + row] *= z;
                    }
                } else {
                    rotate(m, log[i + 4], x, y, z);
                }
                i += 5;
            }
            int before = floor();
            if (size - before > 17) {
                size = start = before;
                log[size] = MULTIPLY;
                System.arraycopy(m, 0, log, size + 1, 16);
                size += 17;
            }
            return m;
        }

        private void multiply(float[] m, float[] by, int at) {
            System.arraycopy(m, 0, left, 0, 16);
            for (int column = 0; column < 4; column++) {
                float a = by[at + column * 4], b = by[at + column * 4 + 1], c = by[at + column * 4 + 2], d = by[at + column * 4 + 3];
                for (int row = 0; row < 4; row++) m[column * 4 + row] = left[row] * a + left[4 + row] * b + left[8 + row] * c + left[12 + row] * d;
            }
        }

        private static void rotate(float[] m, float angle, float x, float y, float z) {
            double length = Math.sqrt(x * x + y * y + z * z);
            if (length == 0) return;
            double radians = Math.toRadians(angle), sin = Math.sin(radians), cos = Math.cos(radians), rest = 1 - cos;
            double u = x / length, v = y / length, w = z / length;
            float r00 = (float) (u * u * rest + cos), r01 = (float) (v * u * rest + w * sin), r02 = (float) (w * u * rest - v * sin);
            float r10 = (float) (u * v * rest - w * sin), r11 = (float) (v * v * rest + cos), r12 = (float) (w * v * rest + u * sin);
            float r20 = (float) (u * w * rest + v * sin), r21 = (float) (v * w * rest - u * sin), r22 = (float) (w * w * rest + cos);
            for (int row = 0; row < 4; row++) {
                float a = m[row], b = m[4 + row], c = m[8 + row];
                m[row] = a * r00 + b * r01 + c * r02;
                m[4 + row] = a * r10 + b * r11 + c * r12;
                m[8 + row] = a * r20 + b * r21 + c * r22;
            }
        }
    }
}
