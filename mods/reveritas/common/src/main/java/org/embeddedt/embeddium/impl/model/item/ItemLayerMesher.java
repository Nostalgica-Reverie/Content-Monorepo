package org.embeddedt.embeddium.impl.model.item;

import it.unimi.dsi.fastutil.ints.Int2IntOpenHashMap;
import it.unimi.dsi.fastutil.ints.IntArrayList;
import it.unimi.dsi.fastutil.longs.LongArrayFIFOQueue;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Meshes the layers of a generated item model (a sprite extruded one texel deep) so that the mesh is watertight
 * (MC-73186): the front and back faces cover only the opaque texels, and every vertex on their outline is also a
 * vertex of the side faces, so each seam is an edge shared by two triangles and the rasterizer can't leave pixels
 * uncovered there.
 * <p>
 * The opaque texels next to the outline, including those that touch it only at a corner, are fenced in by
 * constraints, so that rounding can't carry a sample across the outline. A texel with transparent neighbours above or
 * below only joins the texels beside it into a one-texel-high strip: its pieces map the texture exactly along the
 * strip, and across it their UVs stay well inside the texel row, where nearest sampling can't change colour. Columns
 * work the same way, and any other fenced texel (a corner) is fenced on its own, with its UVs well inside it in both
 * directions. Side faces follow the same rule. The rest of the front face is triangulated from the remaining texel
 * corners and maps the texture exactly; it never touches the outline, so it needs no margin. So texel boundaries stay
 * straight, and a long straight stretch of outline costs a few pieces rather than one per texel. Neighbouring triangles
 * are paired into quads where that is safe.
 * <p>
 * All layers share one triangulation, so where they overlap they get identical pieces, their depths match exactly,
 * and an overlay layer can't lose the depth test against the layer under it.
 * <p>
 * Everything is in the texel space of a grid whose size is the least common multiple of the layers' sizes, so that
 * every layer's texels are whole grid cells: x grows to the right and y grows downwards, cell (x, y) spans the corners
 * (x, y) to (x + 1, y + 1), and UVs are in grid cells too.
 */
public final class ItemLayerMesher {
    // How far UVs are kept from a texel's edges, in texels, along an axis in which a piece or side face lies within
    // that texel and doesn't map the texture exactly.
    private static final float TEXEL_UV_INSET = 0.1F;

    // How a layer's texel is fenced: not at all, on its own, or in a strip along its row or column.
    private static final byte FENCE_NONE = 0;
    private static final byte FENCE_TEXEL = 1;
    private static final byte FENCE_ROW = 2;
    private static final byte FENCE_COLUMN = 3;

    private ItemLayerMesher() {
    }

    /**
     * One layer's sprite. The caller decides which pixels count as opaque.
     */
    public interface LayerTexels {
        int width();

        int height();

        int frameCount();

        boolean isOpaque(int frame, int x, int y);
    }

    /**
     * A piece of a layer's front face. Its corners are texel corners, ordered so that {@code (x1 - x0) * (y2 - y0) -
     * (y1 - y0) * (x2 - x0) > 0}; that is the front face's winding, and the back face uses the corners in reverse.
     * A triangle repeats its last corner. Each corner has its own UV.
     */
    public static final class Piece {
        private final int[] x;
        private final int[] y;
        private final float[] u;
        private final float[] v;

        private Piece(int[] x, int[] y, float[] u, float[] v) {
            this.x = x;
            this.y = y;
            this.u = u;
            this.v = v;
        }

        public int x(int corner) {
            return this.x[corner];
        }

        public int y(int corner) {
            return this.y[corner];
        }

        public float u(int corner) {
            return this.u[corner];
        }

        public float v(int corner) {
            return this.v[corner];
        }
    }

    /**
     * A side face along the outline from texel corner (x0, y0) to (x1, y1), facing (dx, dy). The ends are ordered so
     * that the layer's texels lie to the right when walking from the first to the second as seen in texture space,
     * so that the quad (first end at the back, second end at the back, second end at the front, first end at the
     * front) faces outwards. UVs are given for those four corners, in that order.
     */
    public static final class SideFace {
        private final int x0;
        private final int y0;
        private final int x1;
        private final int y1;
        private final int dx;
        private final int dy;
        private final float[] u;
        private final float[] v;

        private SideFace(int x0, int y0, int x1, int y1, int dx, int dy, float[] u, float[] v) {
            this.x0 = x0;
            this.y0 = y0;
            this.x1 = x1;
            this.y1 = y1;
            this.dx = dx;
            this.dy = dy;
            this.u = u;
            this.v = v;
        }

        public int x0() {
            return this.x0;
        }

        public int y0() {
            return this.y0;
        }

        public int x1() {
            return this.x1;
        }

        public int y1() {
            return this.y1;
        }

        public int dx() {
            return this.dx;
        }

        public int dy() {
            return this.dy;
        }

        public float u(int corner) {
            return this.u[corner];
        }

        public float v(int corner) {
            return this.v[corner];
        }
    }

    /**
     * A layer's mesh, on a grid of the given size.
     */
    public record LayerMesh(int width, int height, List<Piece> pieces, List<SideFace> sideFaces) {
    }

    /**
     * Builds one mesh per layer, in the order given.
     */
    public static List<LayerMesh> build(List<? extends LayerTexels> layers) {
        if (layers.isEmpty()) {
            return List.of();
        }
        int width = 1, height = 1;
        for (LayerTexels layer : layers) {
            width = lcm(width, layer.width());
            height = lcm(height, layer.height());
        }
        List<Layer> gridLayers = new ArrayList<>(layers.size());
        for (LayerTexels layer : layers) {
            gridLayers.add(new Layer(layer, width, height));
        }
        return buildLayers(gridLayers);
    }

    private static int lcm(int a, int b) {
        int x = a, y = b;
        while (y != 0) {
            int t = x % y;
            x = y;
            y = t;
        }
        return a / x * b;
    }

    /**
     * A layer's opacity, read once per frame at its own resolution, its fencing, and its side faces on the grid.
     */
    private static final class Layer {
        final int width;
        final int height;
        final int texelWidth;
        final int texelHeight;
        // Grid cells per texel of the layer.
        final int scaleX;
        final int scaleY;
        // Bit set over the layer's own texels: opaque in any frame.
        final long[] opaque;
        // Per texel of the layer: one of the FENCE_ constants.
        final byte[] fence;
        // Six ints per side face, one per straight stretch of exposed texel edges: x0, y0, x1, y1, dx, dy, with
        // x0 <= x1 and y0 <= y1.
        final IntArrayList sideFaces = new IntArrayList();

        Layer(LayerTexels texels, int width, int height) {
            this.width = width;
            this.height = height;
            int texelWidth = this.texelWidth = texels.width();
            int texelHeight = this.texelHeight = texels.height();
            this.scaleX = width / texelWidth;
            this.scaleY = height / texelHeight;

            // Whether the texel's edge on the side given by the index (up, down, left, right) is on the outline in any
            // frame, and whether it touches a transparent texel diagonally in any frame.
            int words = words(texelWidth * texelHeight);
            long[] opaque = this.opaque = new long[words];
            long[][] exposed = new long[4][words];
            long[] diagonal = new long[words];
            long[] frame = new long[words];
            for (int f = 0; f < texels.frameCount(); f++) {
                Arrays.fill(frame, 0);
                for (int y = 0; y < texelHeight; y++) {
                    for (int x = 0; x < texelWidth; x++) {
                        if (texels.isOpaque(f, x, y)) {
                            set(frame, x + y * texelWidth);
                        }
                    }
                }
                for (int y = 0; y < texelHeight; y++) {
                    for (int x = 0; x < texelWidth; x++) {
                        int i = x + y * texelWidth;
                        if (!get(frame, i)) {
                            continue;
                        }
                        set(opaque, i);
                        if (y == 0 || !get(frame, i - texelWidth)) set(exposed[0], i);
                        if (y == texelHeight - 1 || !get(frame, i + texelWidth)) set(exposed[1], i);
                        if (x == 0 || !get(frame, i - 1)) set(exposed[2], i);
                        if (x == texelWidth - 1 || !get(frame, i + 1)) set(exposed[3], i);
                        if (!isOpaque(frame, texelWidth, texelHeight, x - 1, y - 1) || !isOpaque(frame, texelWidth, texelHeight, x + 1, y - 1)
                                || !isOpaque(frame, texelWidth, texelHeight, x - 1, y + 1) || !isOpaque(frame, texelWidth, texelHeight, x + 1, y + 1)) {
                            set(diagonal, i);
                        }
                    }
                }
            }

            // A strip keeps its UVs inside the texels across it, so transparent neighbours on both of its long sides
            // are fine, and so are diagonal ones. Transparent neighbours along it need an inset that way too.
            this.fence = new byte[texelWidth * texelHeight];
            for (int i = 0; i < this.fence.length; i++) {
                if (!get(opaque, i)) {
                    continue;
                }
                boolean acrossRow = get(exposed[0], i) || get(exposed[1], i);
                boolean acrossColumn = get(exposed[2], i) || get(exposed[3], i);
                if (acrossRow && acrossColumn) {
                    this.fence[i] = FENCE_TEXEL;
                } else if (acrossRow) {
                    this.fence[i] = FENCE_ROW;
                } else if (acrossColumn) {
                    this.fence[i] = FENCE_COLUMN;
                } else if (get(diagonal, i)) {
                    this.fence[i] = FENCE_TEXEL;
                }
            }

            // Side faces along the lines above (dy = -1) and below (dy = 1) each row, then left (dx = -1) and right
            // (dx = 1) of each column.
            for (int side = 0; side < 4; side++) {
                boolean horizontal = side < 2;
                int lines = horizontal ? texelHeight : texelWidth, length = horizontal ? texelWidth : texelHeight;
                for (int line = 0; line < lines; line++) {
                    int start = -1;
                    for (int t = 0; t <= length; t++) {
                        boolean edge = t < length && get(exposed[side], horizontal ? t + line * texelWidth : line + t * texelWidth);
                        if (edge && start < 0) {
                            start = t;
                        } else if (!edge && start >= 0) {
                            if (horizontal) {
                                int y = (side == 0 ? line : line + 1) * this.scaleY;
                                addFace(this.sideFaces, start * this.scaleX, y, t * this.scaleX, y, 0, side == 0 ? -1 : 1);
                            } else {
                                int x = (side == 2 ? line : line + 1) * this.scaleX;
                                addFace(this.sideFaces, x, start * this.scaleY, x, t * this.scaleY, side == 2 ? -1 : 1, 0);
                            }
                            start = -1;
                        }
                    }
                }
            }
        }

        // Whether the grid cell (x, y) is opaque in any frame.
        boolean isOpaque(int x, int y) {
            return x >= 0 && y >= 0 && x < this.width && y < this.height
                    && get(this.opaque, x / this.scaleX + y / this.scaleY * this.texelWidth);
        }

        // How the layer's texel containing grid cell (x, y) is fenced.
        byte fenceAt(int x, int y) {
            return this.fence[x / this.scaleX + y / this.scaleY * this.texelWidth];
        }

        private static boolean isOpaque(long[] texels, int width, int height, int x, int y) {
            return x >= 0 && y >= 0 && x < width && y < height && get(texels, x + y * width);
        }
    }

    private static int words(int bits) {
        return (bits + 63) >>> 6;
    }

    private static boolean get(long[] bits, int i) {
        return (bits[i >>> 6] & (1L << i)) != 0;
    }

    private static void set(long[] bits, int i) {
        bits[i >>> 6] |= 1L << i;
    }

    private static void addFace(IntArrayList faces, int x0, int y0, int x1, int y1, int dx, int dy) {
        faces.add(x0);
        faces.add(y0);
        faces.add(x1);
        faces.add(y1);
        faces.add(dx);
        faces.add(dy);
    }

    private static List<LayerMesh> buildLayers(List<Layer> layers) {
        int width = layers.get(0).width;
        int height = layers.get(0).height;
        int stride = width + 1;
        int corners = stride * (height + 1);

        // The edges of every fenced texel and strip, in the same six-int form as side faces (with no facing), each
        // edge once.
        IntArrayList fences = new IntArrayList();
        LongOpenHashSet fenceEdges = new LongOpenHashSet();
        long[] covered = new long[words(width * height)];
        for (Layer layer : layers) {
            for (int y = 0; y < height; y++) {
                for (int x = 0; x < width; x++) {
                    if (layer.isOpaque(x, y)) {
                        set(covered, x + y * width);
                    }
                }
            }
            for (int ty = 0; ty < layer.texelHeight; ty++) {
                for (int tx = 0; tx < layer.texelWidth; tx++) {
                    if (layer.fence[tx + ty * layer.texelWidth] == FENCE_TEXEL) {
                        addFencedRectangle(fences, fenceEdges, stride, layer, tx, ty, tx + 1, ty + 1);
                    }
                }
            }
            for (int ty = 0; ty < layer.texelHeight; ty++) {
                int start = -1;
                for (int tx = 0; tx <= layer.texelWidth; tx++) {
                    boolean inStrip = tx < layer.texelWidth && layer.fence[tx + ty * layer.texelWidth] == FENCE_ROW;
                    if (inStrip && start < 0) {
                        start = tx;
                    } else if (!inStrip && start >= 0) {
                        addFencedRectangle(fences, fenceEdges, stride, layer, start, ty, tx, ty + 1);
                        start = -1;
                    }
                }
            }
            for (int tx = 0; tx < layer.texelWidth; tx++) {
                int start = -1;
                for (int ty = 0; ty <= layer.texelHeight; ty++) {
                    boolean inStrip = ty < layer.texelHeight && layer.fence[tx + ty * layer.texelWidth] == FENCE_COLUMN;
                    if (inStrip && start < 0) {
                        start = ty;
                    } else if (!inStrip && start >= 0) {
                        addFencedRectangle(fences, fenceEdges, stride, layer, tx, start, tx + 1, ty);
                        start = -1;
                    }
                }
            }
        }

        // Texel corners that the triangulation must use: the ends of every side face and fence, and the points where
        // one of them crosses or touches the middle of another.
        long[] vertices = new long[words(corners)];
        long[] insideHorizontal = new long[vertices.length];
        long[] insideVertical = new long[vertices.length];
        for (Layer layer : layers) {
            markSegments(layer.sideFaces, stride, vertices, insideHorizontal, insideVertical);
        }
        markSegments(fences, stride, vertices, insideHorizontal, insideVertical);
        for (int i = 0; i < vertices.length; i++) {
            vertices[i] |= insideHorizontal[i] & insideVertical[i];
        }

        // Split side faces and fences at every vertex in their middle, so that no vertex lies inside one of their edges.
        List<IntArrayList> splitFaces = new ArrayList<>();
        for (Layer layer : layers) {
            splitFaces.add(splitSegments(layer.sideFaces, stride, vertices));
        }
        IntArrayList splitFences = splitSegments(fences, stride, vertices);

        int constraintCount = splitFences.size() / 6;
        for (IntArrayList faces : splitFaces) {
            constraintCount += faces.size() / 6;
        }
        Triangulation triangulation = new Triangulation(width, height, vertices, constraintCount);
        for (IntArrayList faces : splitFaces) {
            addConstraints(triangulation, faces, stride);
        }
        addConstraints(triangulation, splitFences, stride);
        // Ten ints per piece: four corners as x, y, then a texel the piece covers.
        IntArrayList pieces = triangulation.pieces(covered);

        List<LayerMesh> meshes = new ArrayList<>();
        for (int l = 0; l < layers.size(); l++) {
            Layer layer = layers.get(l);
            List<Piece> layerPieces = new ArrayList<>(pieces.size() / 10);
            for (int k = 0; k < pieces.size(); k += 10) {
                if (!layer.isOpaque(pieces.getInt(k + 8), pieces.getInt(k + 9))) {
                    continue;
                }
                int[] xs = new int[4], ys = new int[4];
                float[] us = new float[4], vs = new float[4];
                for (int c = 0; c < 4; c++) {
                    xs[c] = pieces.getInt(k + 2 * c);
                    ys[c] = pieces.getInt(k + 2 * c + 1);
                }
                setPieceUvs(layer, pieces.getInt(k + 8), pieces.getInt(k + 9), xs, ys, us, vs);
                layerPieces.add(new Piece(xs, ys, us, vs));
            }

            IntArrayList faces = splitFaces.get(l);
            List<SideFace> sideFaces = new ArrayList<>(faces.size() / 6);
            for (int k = 0; k < faces.size(); k += 6) {
                sideFaces.add(createSideFace(layer, faces, k));
            }
            meshes.add(new LayerMesh(width, height, layerPieces, sideFaces));
        }
        return meshes;
    }

    // Fences the rectangle of the layer's texels from (tx0, ty0) to (tx1, ty1), exclusive.
    private static void addFencedRectangle(IntArrayList fences, LongOpenHashSet edges, int stride, Layer layer, int tx0, int ty0, int tx1, int ty1) {
        int x0 = tx0 * layer.scaleX, y0 = ty0 * layer.scaleY, x1 = tx1 * layer.scaleX, y1 = ty1 * layer.scaleY;
        addFence(fences, edges, stride, x0, y0, x1, y0);
        addFence(fences, edges, stride, x0, y1, x1, y1);
        addFence(fences, edges, stride, x0, y0, x0, y1);
        addFence(fences, edges, stride, x1, y0, x1, y1);
    }

    private static void addFence(IntArrayList fences, LongOpenHashSet edges, int stride, int x0, int y0, int x1, int y1) {
        if (edges.add(((long) (x0 + y0 * stride) << 32) | (x1 + y1 * stride))) {
            addFace(fences, x0, y0, x1, y1, 0, 0);
        }
    }

    /**
     * Marks the ends of the given segments as vertices, and the corners strictly inside them as inside a horizontal or
     * vertical segment.
     */
    private static void markSegments(IntArrayList segments, int stride, long[] vertices, long[] insideHorizontal, long[] insideVertical) {
        for (int k = 0; k < segments.size(); k += 6) {
            int x0 = segments.getInt(k), y0 = segments.getInt(k + 1), x1 = segments.getInt(k + 2), y1 = segments.getInt(k + 3);
            set(vertices, x0 + y0 * stride);
            set(vertices, x1 + y1 * stride);
            if (y0 == y1) {
                for (int x = x0 + 1; x < x1; x++) set(insideHorizontal, x + y0 * stride);
            } else {
                for (int y = y0 + 1; y < y1; y++) set(insideVertical, x0 + y * stride);
            }
        }
    }

    private static IntArrayList splitSegments(IntArrayList segments, int stride, long[] vertices) {
        IntArrayList split = new IntArrayList(segments.size());
        for (int k = 0; k < segments.size(); k += 6) {
            int x0 = segments.getInt(k), y0 = segments.getInt(k + 1), x1 = segments.getInt(k + 2), y1 = segments.getInt(k + 3);
            int dx = segments.getInt(k + 4), dy = segments.getInt(k + 5);
            boolean horizontal = y0 == y1;
            int length = horizontal ? x1 - x0 : y1 - y0;
            int start = 0;
            for (int t = 1; t <= length; t++) {
                if (t == length || get(vertices, horizontal ? (x0 + t) + y0 * stride : x0 + (y0 + t) * stride)) {
                    if (horizontal) {
                        addFace(split, x0 + start, y0, x0 + t, y0, dx, dy);
                    } else {
                        addFace(split, x0, y0 + start, x0, y0 + t, dx, dy);
                    }
                    start = t;
                }
            }
        }
        return split;
    }

    private static void addConstraints(Triangulation triangulation, IntArrayList segments, int stride) {
        for (int k = 0; k < segments.size(); k += 6) {
            triangulation.addConstraint(segments.getInt(k) + segments.getInt(k + 1) * stride, segments.getInt(k + 2) + segments.getInt(k + 3) * stride);
        }
    }

    /**
     * Sets the UVs of a piece of the layer that covers grid cell (cellX, cellY). The piece lies within the fenced texel
     * or strip there, if any; across a strip or in a fenced texel it is mapped onto the texel shrunk towards its
     * centre, and otherwise it maps the texture exactly.
     */
    private static void setPieceUvs(Layer layer, int cellX, int cellY, int[] xs, int[] ys, float[] us, float[] vs) {
        byte fence = layer.fenceAt(cellX, cellY);
        boolean insetU = fence == FENCE_TEXEL || fence == FENCE_COLUMN;
        boolean insetV = fence == FENCE_TEXEL || fence == FENCE_ROW;
        int texelX = cellX / layer.scaleX, texelY = cellY / layer.scaleY;
        for (int c = 0; c < 4; c++) {
            us[c] = insetU ? shrinkTowardsTexelCentre(xs[c], texelX, layer.scaleX) : xs[c];
            vs[c] = insetV ? shrinkTowardsTexelCentre(ys[c], texelY, layer.scaleY) : ys[c];
        }
    }

    // Maps a grid coordinate within the given texel of the layer (scale grid cells wide) onto the texel shrunk by
    // TEXEL_UV_INSET on each side.
    private static float shrinkTowardsTexelCentre(float coord, int texel, int scale) {
        float centre = (texel + 0.5F) * scale;
        return centre + (coord - centre) * (1 - 2 * TEXEL_UV_INSET);
    }

    private static SideFace createSideFace(Layer layer, IntArrayList faces, int k) {
        int dx = faces.getInt(k + 4), dy = faces.getInt(k + 5);
        int ax = faces.getInt(k), ay = faces.getInt(k + 1), bx = faces.getInt(k + 2), by = faces.getInt(k + 3);
        // Walking direction that keeps the layer's texels on the right: (-dy, dx).
        boolean forward = (bx - ax) * -dy + (by - ay) * dx > 0;
        int x0 = forward ? ax : bx, y0 = forward ? ay : by;
        int x1 = forward ? bx : ax, y1 = forward ? by : ay;

        // Across the face, its UVs span the inner part of the texel row or column it belongs to. Along it, a face within
        // one texel is shrunk towards that texel's centre: it is a corner texel's, where the next texel along may be
        // transparent. A longer face maps the texture exactly, as the fenced corners split off its transparent ends.
        float[] u = new float[4], v = new float[4];
        if (dy != 0) {
            int texelX = Math.min(x0, x1) / layer.scaleX;
            int texelY = (dy < 0 ? y0 : y0 - 1) / layer.scaleY;
            boolean withinTexel = Math.max(x0, x1) <= (texelX + 1) * layer.scaleX;
            u[0] = u[3] = withinTexel ? shrinkTowardsTexelCentre(x0, texelX, layer.scaleX) : x0;
            u[1] = u[2] = withinTexel ? shrinkTowardsTexelCentre(x1, texelX, layer.scaleX) : x1;
            v[0] = v[1] = (texelY + TEXEL_UV_INSET) * layer.scaleY;
            v[2] = v[3] = (texelY + 1 - TEXEL_UV_INSET) * layer.scaleY;
        } else {
            int texelX = (dx < 0 ? x0 : x0 - 1) / layer.scaleX;
            int texelY = Math.min(y0, y1) / layer.scaleY;
            boolean withinTexel = Math.max(y0, y1) <= (texelY + 1) * layer.scaleY;
            v[0] = v[3] = withinTexel ? shrinkTowardsTexelCentre(y0, texelY, layer.scaleY) : y0;
            v[1] = v[2] = withinTexel ? shrinkTowardsTexelCentre(y1, texelY, layer.scaleY) : y1;
            u[0] = u[1] = (texelX + TEXEL_UV_INSET) * layer.scaleX;
            u[2] = u[3] = (texelX + 1 - TEXEL_UV_INSET) * layer.scaleX;
        }
        return new SideFace(x0, y0, x1, y1, dx, dy, u, v);
    }

    /**
     * A constrained Delaunay triangulation of texel corners, covering the whole texture. Coordinates are small
     * integers, so every predicate is computed exactly.
     */
    private static final class Triangulation {
        private final int stride;
        // Vertex ids by texel corner index (x + y * stride), and each vertex's coordinates.
        private final Int2IntOpenHashMap ids;
        private final int[] xs;
        private final int[] ys;
        // Per triangle: its vertices, counter-clockwise in the sense of orient() > 0 (the first is -1 once the triangle
        // is removed), and the neighbour across each edge, where edge i runs from vertex i to vertex i + 1 (-1 on the
        // texture's border).
        private int[] vertices;
        private int[] neighbours;
        private int triangleCount;
        private final IntArrayList freeTriangles = new IntArrayList();
        // A triangle that has each vertex, to walk around the vertex from.
        private final int[] vertexTriangle;
        private final LongOpenHashSet constraints;
        private int lastTriangle;

        // Scratch space for insert().
        private int[] cavityStamp;
        private int stamp;
        private final IntArrayList cavity = new IntArrayList();
        private final IntArrayList boundary = new IntArrayList();
        private final IntArrayList created = new IntArrayList();
        private final int[] fanStartingAt;

        // Scratch space for addConstraint().
        private final LongArrayFIFOQueue crossing = new LongArrayFIFOQueue();

        Triangulation(int width, int height, long[] isVertex, int constraintCount) {
            this.stride = width + 1;
            this.constraints = new LongOpenHashSet(constraintCount);
            int topLeft = 0, topRight = width, bottomLeft = height * this.stride, bottomRight = width + height * this.stride;
            int count = 4;
            for (long word : isVertex) {
                count += Long.bitCount(word);
            }
            this.ids = new Int2IntOpenHashMap(count);
            this.ids.defaultReturnValue(-1);
            this.xs = new int[count];
            this.ys = new int[count];
            this.vertexTriangle = new int[count];
            this.fanStartingAt = new int[count];
            Arrays.fill(this.fanStartingAt, -1);
            // A triangulation of n points has fewer than 2n triangles.
            int capacity = 2 * count;
            this.vertices = new int[3 * capacity];
            this.neighbours = new int[3 * capacity];
            this.cavityStamp = new int[capacity];

            int lower = this.addTriangle(this.addVertex(topLeft), this.addVertex(bottomRight), this.addVertex(bottomLeft));
            int upper = this.addTriangle(this.vertexId(topLeft), this.addVertex(topRight), this.vertexId(bottomRight));
            this.link(lower, 0, upper, 2);
            this.lastTriangle = lower;
            for (int w = 0; w < isVertex.length; w++) {
                for (long bits = isVertex[w]; bits != 0; bits &= bits - 1) {
                    int p = (w << 6) + Long.numberOfTrailingZeros(bits);
                    if (this.vertexId(p) < 0) {
                        this.insert(this.addVertex(p));
                    }
                }
            }
        }

        private int addVertex(int corner) {
            int id = this.ids.size();
            this.ids.put(corner, id);
            this.xs[id] = corner % this.stride;
            this.ys[id] = corner / this.stride;
            return id;
        }

        private int vertexId(int corner) {
            return this.ids.get(corner);
        }

        private long orient(int a, int b, int c) {
            return (long) (this.xs[b] - this.xs[a]) * (this.ys[c] - this.ys[a]) - (long) (this.ys[b] - this.ys[a]) * (this.xs[c] - this.xs[a]);
        }

        // Positive if p lies inside the circumcircle of triangle t.
        private long inCircle(int t, int p) {
            int a = this.vertex(t, 0), b = this.vertex(t, 1), c = this.vertex(t, 2);
            long adx = this.xs[a] - this.xs[p], ady = this.ys[a] - this.ys[p];
            long bdx = this.xs[b] - this.xs[p], bdy = this.ys[b] - this.ys[p];
            long cdx = this.xs[c] - this.xs[p], cdy = this.ys[c] - this.ys[p];
            return (adx * adx + ady * ady) * (bdx * cdy - cdx * bdy)
                    + (bdx * bdx + bdy * bdy) * (cdx * ady - adx * cdy)
                    + (cdx * cdx + cdy * cdy) * (adx * bdy - bdx * ady);
        }

        private static long key(int a, int b) {
            return ((long) a << 32) | (b & 0xFFFFFFFFL);
        }

        private int vertex(int t, int i) {
            return this.vertices[3 * t + i % 3];
        }

        private int neighbour(int t, int i) {
            return this.neighbours[3 * t + i % 3];
        }

        private boolean isAlive(int t) {
            return this.vertices[3 * t] >= 0;
        }

        // The index of the edge of t that runs from a to b.
        private int edgeIndex(int t, int a, int b) {
            for (int i = 0; i < 3; i++) {
                if (this.vertex(t, i) == a && this.vertex(t, i + 1) == b) {
                    return i;
                }
            }
            throw new IllegalStateException();
        }

        private void link(int t, int i, int u, int j) {
            this.neighbours[3 * t + i] = u;
            if (u >= 0) {
                this.neighbours[3 * u + j] = t;
            }
        }

        private int addTriangle(int a, int b, int c) {
            int t = this.freeTriangles.isEmpty() ? this.triangleCount++ : this.freeTriangles.removeInt(this.freeTriangles.size() - 1);
            if (3 * t + 3 > this.vertices.length) {
                this.vertices = Arrays.copyOf(this.vertices, this.vertices.length * 2);
                this.neighbours = Arrays.copyOf(this.neighbours, this.neighbours.length * 2);
                this.cavityStamp = Arrays.copyOf(this.cavityStamp, this.cavityStamp.length * 2);
            }
            this.setTriangle(t, a, b, c);
            this.neighbours[3 * t] = this.neighbours[3 * t + 1] = this.neighbours[3 * t + 2] = -1;
            return t;
        }

        private void setTriangle(int t, int a, int b, int c) {
            this.vertices[3 * t] = a;
            this.vertices[3 * t + 1] = b;
            this.vertices[3 * t + 2] = c;
            this.vertexTriangle[a] = t;
            this.vertexTriangle[b] = t;
            this.vertexTriangle[c] = t;
        }

        /**
         * Finds a triangle that contains p, possibly on its edge, by walking from the last triangle created.
         */
        private int locate(int p) {
            int t = this.lastTriangle;
            walk:
            while (true) {
                for (int i = 0; i < 3; i++) {
                    if (this.orient(this.vertex(t, i), this.vertex(t, i + 1), p) < 0) {
                        t = this.neighbour(t, i);
                        continue walk;
                    }
                }
                return t;
            }
        }

        /**
         * Adds p by removing every triangle whose circumcircle contains it and connecting p to the hole's edges.
         */
        private void insert(int p) {
            int start = this.locate(p);
            this.stamp++;
            this.cavity.clear();
            this.cavity.add(start);
            this.cavityStamp[start] = this.stamp;
            for (int k = 0; k < this.cavity.size(); k++) {
                int t = this.cavity.getInt(k);
                for (int i = 0; i < 3; i++) {
                    int n = this.neighbour(t, i);
                    if (n >= 0 && this.cavityStamp[n] != this.stamp && this.inCircle(n, p) > 0) {
                        this.cavityStamp[n] = this.stamp;
                        this.cavity.add(n);
                    }
                }
            }

            // The hole's edges as (a, b, the triangle on the other side), each oriented as in its removed triangle.
            this.boundary.clear();
            for (int k = 0; k < this.cavity.size(); k++) {
                int t = this.cavity.getInt(k);
                for (int i = 0; i < 3; i++) {
                    int n = this.neighbour(t, i);
                    if (n < 0 || this.cavityStamp[n] != this.stamp) {
                        this.boundary.add(this.vertex(t, i));
                        this.boundary.add(this.vertex(t, i + 1));
                        this.boundary.add(n);
                    }
                }
            }
            for (int k = 0; k < this.cavity.size(); k++) {
                int t = this.cavity.getInt(k);
                this.vertices[3 * t] = -1;
                this.freeTriangles.add(t);
            }

            this.created.clear();
            for (int k = 0; k < this.boundary.size(); k += 3) {
                int a = this.boundary.getInt(k), b = this.boundary.getInt(k + 1), n = this.boundary.getInt(k + 2);
                // A point on the border of the texture splits the border edge it lies on.
                if (this.orient(a, b, p) == 0) {
                    continue;
                }
                int t = this.addTriangle(a, b, p);
                if (n >= 0) {
                    this.link(t, 0, n, this.edgeIndex(n, b, a));
                }
                this.fanStartingAt[a] = t;
                this.created.add(t);
            }
            // Each new triangle (a, b, p) meets the one starting at b along (b, p).
            for (int k = 0; k < this.created.size(); k++) {
                int t = this.created.getInt(k);
                int next = this.fanStartingAt[this.vertex(t, 1)];
                if (next >= 0) {
                    this.link(t, 1, next, 2);
                }
            }
            for (int k = 0; k < this.created.size(); k++) {
                this.fanStartingAt[this.vertex(this.created.getInt(k), 0)] = -1;
            }
            this.lastTriangle = this.created.getInt(this.created.size() - 1);
        }

        private boolean crosses(int p, int q, int a, int b) {
            return Long.signum(this.orient(p, q, a)) * Long.signum(this.orient(p, q, b)) < 0
                    && Long.signum(this.orient(a, b, p)) * Long.signum(this.orient(a, b, q)) < 0;
        }

        /**
         * The triangle with an edge from a to b, as (triangle << 2 | edge index), or -1 if there is none. Walks around
         * a in both directions, since a may lie on the texture's border.
         */
        private int findEdge(int a, int b) {
            int start = this.vertexTriangle[a];
            for (int direction = 0; direction < 2; direction++) {
                int t = start;
                do {
                    int i = this.edgeIndexOf(t, a);
                    if (this.vertex(t, i + 1) == b) {
                        return t << 2 | i;
                    }
                    // Counter-clockwise around a crosses the edge arriving at a, clockwise the edge leaving it.
                    t = direction == 0 ? this.neighbour(t, i + 2) : this.neighbour(t, i);
                } while (t >= 0 && t != start);
                if (t == start) {
                    break;
                }
            }
            return -1;
        }

        private int edgeIndexOf(int t, int a) {
            return this.vertex(t, 0) == a ? 0 : this.vertex(t, 1) == a ? 1 : 2;
        }

        /**
         * Makes the segment between texel corners (indexed x + y * stride) an edge, by flipping the edges that cross it.
         * No vertex lies in the middle of the segment.
         */
        void addConstraint(int pCorner, int qCorner) {
            int p = this.vertexId(pCorner), q = this.vertexId(qCorner);
            this.constraints.add(key(Math.min(p, q), Math.max(p, q)));
            if (this.findEdge(p, q) >= 0 || this.findEdge(q, p) >= 0) {
                return;
            }

            // Find the triangle at p that the segment leaves through, then walk along the segment to q.
            int t = -1, e = -1;
            int start = this.vertexTriangle[p];
            for (int direction = 0; direction < 2 && t < 0; direction++) {
                int u = start;
                do {
                    int i = this.edgeIndexOf(u, p);
                    int a = this.vertex(u, i + 1), b = this.vertex(u, i + 2);
                    if (this.orient(p, a, q) > 0 && this.orient(p, b, q) < 0) {
                        t = u;
                        e = (i + 1) % 3;
                        break;
                    }
                    u = direction == 0 ? this.neighbour(u, i + 2) : this.neighbour(u, i);
                } while (u >= 0 && u != start);
            }

            this.crossing.clear();
            while (true) {
                int a = this.vertex(t, e), b = this.vertex(t, e + 1);
                this.crossing.enqueue(key(a, b));
                int u = this.neighbour(t, e);
                int j = this.edgeIndex(u, b, a);
                if (this.vertex(u, j + 2) == q) {
                    break;
                }
                int exit = (j + 1) % 3;
                if (!this.crosses(p, q, this.vertex(u, exit), this.vertex(u, exit + 1))) {
                    exit = (j + 2) % 3;
                }
                t = u;
                e = exit;
            }

            while (!this.crossing.isEmpty()) {
                long edge = this.crossing.dequeueLong();
                int found = this.findEdge((int) (edge >>> 32), (int) edge);
                int f = found >> 2, i = found & 3;
                int a = this.vertex(f, i), b = this.vertex(f, i + 1), c = this.vertex(f, i + 2);
                int u = this.neighbour(f, i);
                int j = this.edgeIndex(u, b, a);
                int d = this.vertex(u, j + 2);
                // The quad a, d, b, c must be strictly convex for the flip to (c, d) to be valid.
                if (this.orient(a, d, c) > 0 && this.orient(d, b, c) > 0) {
                    this.flip(f, i, u, j);
                    if (this.crosses(p, q, c, d)) {
                        this.crossing.enqueue(key(c, d));
                    }
                } else {
                    this.crossing.enqueue(edge);
                }
            }
        }

        /**
         * Replaces edge i of t, shared with edge j of u, by the other diagonal of the quad they form.
         */
        private void flip(int t, int i, int u, int j) {
            int a = this.vertex(t, i), b = this.vertex(t, i + 1), c = this.vertex(t, i + 2);
            int d = this.vertex(u, j + 2);
            int bc = this.neighbour(t, i + 1), ca = this.neighbour(t, i + 2);
            int ad = this.neighbour(u, j + 1), db = this.neighbour(u, j + 2);
            this.setTriangle(t, c, a, d);
            this.setTriangle(u, d, b, c);
            this.link(t, 0, ca, ca >= 0 ? this.edgeIndex(ca, a, c) : 0);
            this.link(t, 1, ad, ad >= 0 ? this.edgeIndex(ad, d, a) : 0);
            this.link(t, 2, u, 2);
            this.link(u, 0, db, db >= 0 ? this.edgeIndex(db, b, d) : 0);
            this.link(u, 1, bc, bc >= 0 ? this.edgeIndex(bc, c, b) : 0);
        }

        /**
         * The triangles inside the covered texels, with neighbouring triangles paired into quads where the pair is
         * strictly convex (so either diagonal split covers the same area) and doesn't straddle a constraint. Ten ints
         * per piece: x0, y0, x1, y1, x2, y2, x3, y3, then a texel the piece covers.
         */
        IntArrayList pieces(long[] covered) {
            int width = this.stride - 1;
            int[] texel = new int[this.triangleCount];
            boolean[] inside = new boolean[this.triangleCount];
            int insideCount = 0;
            for (int t = 0; t < this.triangleCount; t++) {
                if (!this.isAlive(t)) {
                    continue;
                }
                int a = this.vertex(t, 0), b = this.vertex(t, 1), c = this.vertex(t, 2);
                // The triangle never crosses a side face, so the texel under its centroid is covered exactly when the
                // whole triangle is.
                int tx = Math.floorDiv(this.xs[a] + this.xs[b] + this.xs[c], 3);
                int ty = Math.floorDiv(this.ys[a] + this.ys[b] + this.ys[c], 3);
                texel[t] = tx + ty * width;
                inside[t] = get(covered, texel[t]);
                if (inside[t]) {
                    insideCount++;
                }
            }

            // Pairing candidates: the edges of each triangle across which it forms a strictly convex quad with its
            // neighbour, stored as edge indices, three slots per triangle.
            int[] optionEdges = new int[3 * this.triangleCount];
            int[] optionCount = new int[this.triangleCount];
            for (int t = 0; t < this.triangleCount; t++) {
                if (!this.isAlive(t) || !inside[t]) {
                    continue;
                }
                for (int i = 0; i < 3; i++) {
                    int a = this.vertex(t, i), b = this.vertex(t, i + 1);
                    int u = this.neighbour(t, i);
                    if (u < 0 || !inside[u] || this.constraints.contains(key(Math.min(a, b), Math.max(a, b)))) {
                        continue;
                    }
                    int c = this.vertex(t, i + 2), d = this.vertex(u, this.edgeIndex(u, b, a) + 2);
                    if (this.isStrictlyConvex(a, d, b, c)) {
                        optionEdges[3 * t + optionCount[t]++] = i;
                    }
                }
            }

            // Triangles with fewer options are paired first, so that fewer are left without a partner.
            int[] order = new int[this.triangleCount];
            int n = 0;
            for (int count = 0; count <= 3; count++) {
                for (int t = 0; t < this.triangleCount; t++) {
                    if (optionCount[t] == count) {
                        order[n++] = t;
                    }
                }
            }

            boolean[] used = new boolean[this.triangleCount];
            IntArrayList pieces = new IntArrayList(10 * insideCount);
            for (int k = 0; k < n; k++) {
                int t = order[k];
                if (!this.isAlive(t) || !inside[t] || used[t]) {
                    continue;
                }
                int bestEdge = -1;
                int bestRemaining = Integer.MAX_VALUE;
                for (int o = 0; o < optionCount[t]; o++) {
                    int edge = optionEdges[3 * t + o];
                    int u = this.neighbour(t, edge);
                    if (used[u]) {
                        continue;
                    }
                    int remaining = 0;
                    for (int r = 0; r < optionCount[u]; r++) {
                        if (!used[this.neighbour(u, optionEdges[3 * u + r])]) remaining++;
                    }
                    if (remaining < bestRemaining) {
                        bestEdge = edge;
                        bestRemaining = remaining;
                    }
                }

                used[t] = true;
                if (bestEdge >= 0) {
                    int u = this.neighbour(t, bestEdge);
                    used[u] = true;
                    int a = this.vertex(t, bestEdge), b = this.vertex(t, bestEdge + 1), c = this.vertex(t, bestEdge + 2);
                    int d = this.vertex(u, this.edgeIndex(u, b, a) + 2);
                    this.addCorners(pieces, a, d, b, c);
                } else {
                    this.addCorners(pieces, this.vertex(t, 0), this.vertex(t, 1), this.vertex(t, 2), this.vertex(t, 2));
                }
                pieces.add(texel[t] % width);
                pieces.add(texel[t] / width);
            }
            return pieces;
        }

        private void addCorners(IntArrayList pieces, int a, int b, int c, int d) {
            pieces.add(this.xs[a]);
            pieces.add(this.ys[a]);
            pieces.add(this.xs[b]);
            pieces.add(this.ys[b]);
            pieces.add(this.xs[c]);
            pieces.add(this.ys[c]);
            pieces.add(this.xs[d]);
            pieces.add(this.ys[d]);
        }

        private boolean isStrictlyConvex(int a, int b, int c, int d) {
            return this.orient(a, b, c) > 0 && this.orient(b, c, d) > 0 && this.orient(c, d, a) > 0 && this.orient(d, a, b) > 0;
        }
    }
}
