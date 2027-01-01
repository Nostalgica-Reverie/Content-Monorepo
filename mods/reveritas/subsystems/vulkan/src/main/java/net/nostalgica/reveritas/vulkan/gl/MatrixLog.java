package net.nostalgica.reveritas.vulkan.gl;

import java.util.Arrays;

final class MatrixLog {
    private static final int LOAD = 0, MULTIPLY = 1, TRANSLATE = 2, SCALE = 3, ROTATE = 4, UNKNOWN = 5;
    private static final int[] SIZES = {16, 16, 3, 3, 4, 0};
    private static final int MAX_STEPS = 256;

    private final int matrixMode;
    private final int[] savedSteps = new int[Matrices.DEPTH], savedUsed = new int[Matrices.DEPTH], savedStart = new int[Matrices.DEPTH], savedStartUsed = new int[Matrices.DEPTH];
    private byte[] kinds = new byte[256];
    private double[] values = new double[2048];
    private final float[] operand = new float[16];
    private int depth, steps, used, start, startUsed;

    MatrixLog(int matrixMode) {
        this.matrixMode = matrixMode;
    }

    int depth() {
        return depth;
    }

    void reload() {
        depth = steps = used = start = startUsed = 0;
        int levels = Matrices.depth(matrixMode);
        for (int i = 0; i <= levels; i++) {
            if (i > 0) push();
            load(Matrices.level(matrixMode, i));
        }
    }

    private int add(int kind) {
        if (kind == LOAD || kind == UNKNOWN) {
            int base = depth == 0 ? 0 : savedSteps[depth - 1];
            steps = base;
            used = depth == 0 ? 0 : savedUsed[depth - 1];
            start = steps;
            startUsed = used;
        } else if (steps - start >= MAX_STEPS) {
            float[] now = new float[16];
            evaluate(now);
            load(now);
        }
        if (steps == kinds.length) kinds = Arrays.copyOf(kinds, steps * 2);
        if (used + 16 > values.length) values = Arrays.copyOf(values, values.length * 2);
        kinds[steps++] = (byte) kind;
        int at = used;
        used += SIZES[kind];
        return at;
    }

    boolean known() {
        return steps == start || kinds[start] != UNKNOWN;
    }

    void forget() {
        add(UNKNOWN);
    }

    void load(float[] m) {
        int at = add(LOAD);
        for (int i = 0; i < 16; i++) values[at + i] = m[i];
    }

    void multiply(float[] m) {
        if (!known()) return;
        int at = add(MULTIPLY);
        for (int i = 0; i < 16; i++) values[at + i] = m[i];
    }

    void translate(float x, float y, float z) {
        if (x == 0f && y == 0f && z == 0f || !known()) return;
        three(add(TRANSLATE), x, y, z);
    }

    void scale(float x, float y, float z) {
        if (x == 1f && y == 1f && z == 1f || !known()) return;
        three(add(SCALE), x, y, z);
    }

    void rotate(double angle, float x, float y, float z) {
        if (angle == 0 || !known()) return;
        int at = add(ROTATE);
        three(at, x, y, z);
        values[at + 3] = angle;
    }

    private void three(int at, float x, float y, float z) {
        values[at] = x;
        values[at + 1] = y;
        values[at + 2] = z;
    }

    void push() {
        if (depth + 1 == Matrices.DEPTH) return;
        savedSteps[depth] = steps;
        savedUsed[depth] = used;
        savedStart[depth] = start;
        savedStartUsed[depth++] = startUsed;
    }

    void pop() {
        if (depth == 0) return;
        steps = savedSteps[--depth];
        used = savedUsed[depth];
        start = savedStart[depth];
        startUsed = savedStartUsed[depth];
    }

    void evaluate(float[] out) {
        for (int i = 0; i < 16; i++) out[i] = i % 5 == 0 ? 1f : 0f;
        int at = startUsed;
        for (int i = start; i < steps; i++) {
            int kind = kinds[i];
            switch (kind) {
                case LOAD -> {
                    for (int v = 0; v < 16; v++) out[v] = (float) values[at + v];
                }
                case MULTIPLY -> {
                    for (int v = 0; v < 16; v++) operand[v] = (float) values[at + v];
                    Matrices.multiply(out, operand, out);
                }
                case TRANSLATE -> Matrices.translate(out, (float) values[at], (float) values[at + 1], (float) values[at + 2]);
                case SCALE -> Matrices.scale(out, (float) values[at], (float) values[at + 1], (float) values[at + 2]);
                case ROTATE -> {
                    long turned = Matrices.computeSinCos(values[at + 3]);
                    Matrices.rotate(out, Float.intBitsToFloat((int) (turned >> 32)), Float.intBitsToFloat((int) turned), (float) values[at], (float) values[at + 1], (float) values[at + 2]);
                }
                default -> throw new IllegalStateException("The matrix is not known");
            }
            at += SIZES[kind];
        }
    }
}
