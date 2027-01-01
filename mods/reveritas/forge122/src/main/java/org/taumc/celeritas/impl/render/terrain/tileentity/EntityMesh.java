package org.taumc.celeritas.impl.render.terrain.tileentity;

import com.google.common.collect.ImmutableList;
import net.minecraft.client.model.ModelBox;
import net.minecraft.client.model.ModelRenderer;
import net.minecraft.client.model.PositionTextureVertex;
import net.minecraft.client.model.TexturedQuad;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.block.model.IBakedModel;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.util.EnumFacing;
import org.embeddedt.embeddium.impl.render.chunk.compile.ChunkBuildBuffers;
import org.embeddedt.embeddium.impl.render.chunk.terrain.material.Material;
import org.embeddedt.embeddium.impl.render.chunk.vertex.format.ChunkVertexEncoder;
import org.embeddedt.embeddium.impl.util.QuadUtil;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.taumc.celeritas.impl.render.model.ModelQuads;
import org.taumc.celeritas.mixin.features.render.model.ModelBoxAccessor;

import java.util.ArrayList;
import java.util.List;

final class EntityMesh {
    private static final int FLOATS = 5, BLOCK_INTS = 7, BLOCK_UV = 4;
    private static final int LIGHT_CELL_CENTER = 0x00080008;
    private static final float SCALE = 0.0625F, AMBIENT = 0.4F, DIFFUSE = 0.6F;
    private static final Vector3f LIGHT0 = new Vector3f(0.2F, 1.0F, -0.7F).normalize(), LIGHT1 = new Vector3f(-0.2F, 1.0F, 0.7F).normalize();

    private final float[] vertices;
    final List<TextureAtlasSprite> animatedSprites;

    private EntityMesh(float[] vertices, List<TextureAtlasSprite> animatedSprites) {
        this.vertices = vertices;
        this.animatedSprites = animatedSprites;
    }

    static EntityMesh of(IBakedModel model) {
        List<BakedQuad> quads = new ArrayList<>(model.getQuads(null, null, 0));
        for (EnumFacing side : EnumFacing.VALUES) {
            quads.addAll(model.getQuads(null, side, 0));
        }
        float[] vertices = new float[quads.size() * 4 * FLOATS];
        List<TextureAtlasSprite> animatedSprites = new ArrayList<>();
        int at = 0;
        for (BakedQuad quad : quads) {
            int[] data = quad.getVertexData();
            if (data.length != 4 * BLOCK_INTS) {
                return null;
            }
            for (int start = 0; start < data.length; start += BLOCK_INTS) {
                for (int i = 0; i < 3; i++) {
                    vertices[at++] = Float.intBitsToFloat(data[start + i]);
                }
                vertices[at++] = Float.intBitsToFloat(data[start + BLOCK_UV]);
                vertices[at++] = Float.intBitsToFloat(data[start + BLOCK_UV + 1]);
            }
            TextureAtlasSprite sprite = quad.getSprite();
            if (sprite != null && sprite.hasAnimationMetadata() && !animatedSprites.contains(sprite)) {
                animatedSprites.add(sprite);
            }
        }
        return new EntityMesh(vertices, animatedSprites);
    }

    static EntityMesh of(ModelRenderer... parts) {
        int count = 0;
        for (ModelRenderer part : parts) {
            if (part.getClass() != ModelRenderer.class || part.childModels != null) {
                return null;
            }
            for (ModelBox box : part.cubeList) {
                if (!ModelQuads.canJoin(box)) {
                    return null;
                }
                count += ((ModelBoxAccessor) box).celeritas$getQuadList().length;
            }
        }
        float[] vertices = new float[count * 4 * FLOATS];
        Vector3f position = new Vector3f();
        int at = 0;
        for (ModelRenderer part : parts) {
            Matrix4f pose = new Matrix4f().translation(part.rotationPointX * SCALE, part.rotationPointY * SCALE, part.rotationPointZ * SCALE)
                    .rotateZ(part.rotateAngleZ).rotateY(part.rotateAngleY).rotateX(part.rotateAngleX).scale(SCALE);
            for (ModelBox box : part.cubeList) {
                for (TexturedQuad quad : ((ModelBoxAccessor) box).celeritas$getQuadList()) {
                    for (PositionTextureVertex vertex : quad.vertexPositions) {
                        pose.transformPosition((float) vertex.vector3D.x, (float) vertex.vector3D.y, (float) vertex.vector3D.z, position);
                        vertices[at++] = position.x;
                        vertices[at++] = position.y;
                        vertices[at++] = position.z;
                        vertices[at++] = vertex.texturePositionX;
                        vertices[at++] = vertex.texturePositionY;
                    }
                }
            }
        }
        return new EntityMesh(vertices, ImmutableList.of());
    }

    void write(Matrix4f pose, @Nullable EntitySprite sprite, int light, ChunkBuildBuffers buffers, Material material) {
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
                vertex.u = sprite == null ? this.vertices[at + 3] : sprite.u(this.vertices[at + 3]);
                vertex.v = sprite == null ? this.vertices[at + 4] : sprite.v(this.vertices[at + 4]);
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
