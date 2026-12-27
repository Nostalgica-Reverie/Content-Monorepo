package org.taumc.celeritas.mixin.features.mipmaps;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import org.embeddedt.embeddium.impl.render.chunk.sprite.SpriteTransparencyLevel;
import org.embeddedt.embeddium.impl.texture.MipmapStrategy;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.taumc.celeritas.impl.extensions.SpriteExtension;

import java.nio.IntBuffer;
import java.util.List;

@Mixin(TextureAtlasSprite.class)
public abstract class TextureAtlasSpriteMixin implements SpriteExtension, SpriteTransparencyLevel.Holder {
    @Shadow
    protected List<int[][]> framesTextureData;

    @Shadow
    @Final
    private String iconName;

    @Shadow
    protected int width;

    @Shadow
    protected int height;

    private SpriteTransparencyLevel embeddium$transparencyLevel = SpriteTransparencyLevel.TRANSLUCENT;

    private MipmapStrategy celeritas$mipmapStrategy = MipmapStrategy.DEFAULT;

    @Inject(method = "generateMipmaps", at = @At("HEAD"))
    private void processSprite(int mipLevel, CallbackInfo ci) {
        if (this.framesTextureData == null) {
            return;
        }

        SpriteTransparencyLevel level = SpriteTransparencyLevel.OPAQUE;

        for (int[][] frame : this.framesTextureData) {
            if (frame != null && frame[0] != null) {
                level = level.chooseNextLevel(SpriteTransparencyLevel.of(IntBuffer.wrap(frame[0]), frame[0].length));
            }
        }

        this.embeddium$transparencyLevel = level;

        boolean fillHoles = mipLevel > 0 && iconName != null && isBlockTexture(iconName);
        this.celeritas$mipmapStrategy = fillHoles ? MipmapStrategy.choose(iconName, level) : MipmapStrategy.DEFAULT;

        if (fillHoles) {
            for (int[][] frame : this.framesTextureData) {
                if (frame != null && frame[0] != null) {
                    this.celeritas$mipmapStrategy.fillHoles(IntBuffer.wrap(frame[0]), this.width, this.height);
                }
            }
        }
    }

    @WrapOperation(method = "generateMipmaps", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/texture/TextureUtil;generateMipmapData(II[[I)[[I"))
    private int[][] celeritas$generateMipmaps(int levels, int width, int[][] frame, Operation<int[][]> original) {
        if (frame[0] != null && width > 0) {
            int[][] mips = this.celeritas$mipmapStrategy.generate(frame[0], width, frame[0].length / width, levels);

            if (mips != null) {
                return mips;
            }
        }

        return original.call(levels, width, frame);
    }

    private static boolean isBlockTexture(String iconName) {
        return iconName.startsWith("block", iconName.indexOf(':') + 1);
    }

    @Override
    public SpriteTransparencyLevel embeddium$getTransparencyLevel() {
        return this.embeddium$transparencyLevel;
    }
}
