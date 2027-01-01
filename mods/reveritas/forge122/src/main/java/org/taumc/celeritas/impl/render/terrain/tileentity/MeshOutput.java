package org.taumc.celeritas.impl.render.terrain.tileentity;

import net.minecraft.util.math.BlockPos;
import org.embeddedt.embeddium.impl.render.chunk.compile.ChunkBuildBuffers;
import org.embeddedt.embeddium.impl.render.chunk.terrain.material.Material;
import org.joml.Matrix4f;

final class MeshOutput {
    private final ChunkBuildBuffers buffers;
    private final Material material;
    private final int light;
    private final BlockPos pos;

    MeshOutput(ChunkBuildBuffers buffers, Material material, int light, BlockPos pos) {
        this.buffers = buffers;
        this.material = material;
        this.light = light;
        this.pos = pos;
    }

    Matrix4f pose(float x, float y, float z) {
        return new Matrix4f().translation((this.pos.getX() & 15) + x, (this.pos.getY() & 15) + y, (this.pos.getZ() & 15) + z);
    }

    void write(EntityMesh mesh, Matrix4f pose, EntitySprite sprite) {
        mesh.write(pose, sprite, this.light, this.buffers, this.material);
    }
}
