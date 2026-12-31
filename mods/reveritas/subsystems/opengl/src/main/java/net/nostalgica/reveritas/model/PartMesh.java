package net.nostalgica.reveritas.model;

import java.util.Arrays;

public final class PartMesh {
    static final int FLOATS = 8, BOX = 24;

    final float[] vertices;
    int place, generation = -1;

    PartMesh(float[] vertices) {
        this.vertices = vertices;
    }

    int count() {
        return this.vertices.length / FLOATS;
    }

    int boxes() {
        return count() / BOX;
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof PartMesh && Arrays.equals(this.vertices, ((PartMesh) other).vertices);
    }

    @Override
    public int hashCode() {
        return Arrays.hashCode(this.vertices);
    }
}
