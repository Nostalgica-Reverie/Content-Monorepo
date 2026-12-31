package org.taumc.celeritas.impl.render.terrain.tileentity;

import net.minecraft.client.model.ModelBox;
import net.minecraft.client.model.ModelRenderer;
import net.minecraft.client.model.PositionTextureVertex;
import net.minecraft.client.model.TexturedQuad;
import org.embeddedt.embeddium.impl.render.chunk.compile.ChunkBuildBuffers;
import org.embeddedt.embeddium.impl.render.chunk.terrain.material.Material;
import org.embeddedt.embeddium.impl.render.chunk.vertex.format.ChunkVertexEncoder;
import org.embeddedt.embeddium.impl.util.QuadUtil;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.taumc.celeritas.impl.render.model.ModelQuads;
import org.taumc.celeritas.mixin.features.render.model.ModelBoxAccessor;

final class EntityMesh {
    private static final int FLOATS = 5;
    private static final int LIGHT_CELL_CENTER = 0x00080008;
    private static final float SCALE = 0.0625F, AMBIENT = 0.4F, DIFFUSE = 0.6F;
    private static final Vector3f LIGHT0 = new Vector3f(0.2F, 1.0F, -0.7F).normalize(), LIGHT1 = new Vector3f(-0.2F, 1.0F, 0.7F).normalize();

    private final float[] vertices;

    private EntityMesh(float[] vertices) {
        this.vertices = vertices;
    }

    static EntityMesh of(ModelRenderer part) {
        int count = 0;
        for (ModelBox box : part.cubeList) {
            if (!ModelQuads.canJoin(box)) {
                return null;
            }
            count += ((ModelBoxAccessor) box).celeritas$getQuadList().length;
        }
        float[] vertices = new float[count * 4 * FLOATS];
        int at = 0;
        for (ModelBox box : part.cubeList) {
            for (TexturedQuad quad : ((ModelBoxAccessor) box).celeritas$getQuadList()) {
                for (PositionTextureVertex vertex : quad.vertexPositions) {
                    vertices[at++] = (float) vertex.vector3D.x * SCALE;
                    vertices[at++] = (float) vertex.vector3D.y * SCALE;
                    vertices[at++] = (float) vertex.vector3D.z * SCALE;
                    vertices[at++] = vertex.texturePositionX;
                    vertices[at++] = vertex.texturePositionY;
                }
            }
        }
        return new EntityMesh(vertices);
    }

    void write(Matrix4f pose, EntitySprite sprite, int light, ChunkBuildBuffers buffers, Material material) {
        var quad = ChunkVertexEncoder.Vertex.uninitializedQuad();
        Vector3f position = new Vector3f(), toFirst = new Vector3f(), toThird = new Vector3f();
        for (int start = 0; start < this.vertices.length; start += 4 * FLOATS) {
            for (int i = 0; i < 4; i++) {
                int at = start + i * FLOATS;
                var vertex = quad[i];
                pose.transformPosition(this.vertices[at], this.vertices[at + 1], this.vertices[at + 2], position);
                vertex.x = position.x;
                vertex.y = position.y;
                vertex.z = position.z;
                vertex.u = sprite.u(this.vertices[at + 3]);
                vertex.v = sprite.v(this.vertices[at + 4]);
                vertex.light = light + LIGHT_CELL_CENTER;
            }
            toFirst.set(quad[0].x - quad[1].x, quad[0].y - quad[1].y, quad[0].z - quad[1].z);
            toThird.set(quad[2].x - quad[1].x, quad[2].y - quad[1].y, quad[2].z - quad[1].z);
            int color = color(toThird.cross(toFirst).normalize());
            int normal = QuadUtil.calculateNormal(quad);
            for (var vertex : quad) {
                vertex.color = color;
                vertex.vanillaNormal = normal;
                vertex.trueNormal = normal;
            }
            buffers.get(material).getVertexBuffer(QuadUtil.findNormalFace(normal)).push(quad, material);
        }
    }

    private static int color(Vector3f normal) {
        float brightness = AMBIENT + DIFFUSE * (Math.max(0, normal.dot(LIGHT0)) + Math.max(0, normal.dot(LIGHT1)));
        int gray = Math.round(Math.min(1, brightness) * 255);
        return 0xFF000000 | gray << 16 | gray << 8 | gray;
    }
}
