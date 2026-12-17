package com.sora.splineroads.mixin;

import com.sora.splineroads.editor.RoadMapSampling;
import java.lang.reflect.Field;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Replaces the 1.20.1 Xaero minimap sampling coremod. */
@Mixin(targets = "xaero.common.minimap.write.MinimapWriter")
public abstract class XaeroMinimapWriterMixin {
    @Redirect(method = "findBlock",
        at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/chunk/LevelChunk;getBlockState(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/block/state/BlockState;",
            ordinal = 0),
        require = 0)
    private static BlockState splineroads$findBlock0(LevelChunk chunk, BlockPos pos) {
        return RoadMapSampling.readMini(chunk, pos);
    }

    @Redirect(method = "findBlock",
        at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/chunk/LevelChunk;getBlockState(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/block/state/BlockState;",
            ordinal = 1),
        require = 0)
    private static BlockState splineroads$findBlock1(LevelChunk chunk, BlockPos pos) {
        return RoadMapSampling.readMini(chunk, pos);
    }

    @Redirect(method = "loadPixel",
        at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/chunk/LevelChunk;getBlockState(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/block/state/BlockState;",
            ordinal = 0),
        require = 0)
    private static BlockState splineroads$loadPixel0(LevelChunk chunk, BlockPos pos) {
        return RoadMapSampling.readMini(chunk, pos);
    }

    @Redirect(method = "loadPixel",
        at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/chunk/LevelChunk;getBlockState(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/block/state/BlockState;",
            ordinal = 1),
        require = 0)
    private static BlockState splineroads$loadPixel1(LevelChunk chunk, BlockPos pos) {
        return RoadMapSampling.readMini(chunk, pos);
    }

    @Redirect(method = "writeTile",
        at = @At(value = "INVOKE", target = "Ljava/lang/reflect/Field;get(Ljava/lang/Object;)Ljava/lang/Object;"),
        require = 0)
    private static Object splineroads$chunkClean(Field field, Object owner) throws IllegalAccessException {
        return RoadMapSampling.miniChunkClean(field, owner);
    }

    @Redirect(method = "loadBlockColor",
        at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/chunk/LevelChunk;getHeight(Lnet/minecraft/world/level/levelgen/Heightmap$Types;II)I"),
        require = 0)
    private static int splineroads$miniHeight(LevelChunk chunk, Heightmap.Types type, int x, int z) {
        return RoadMapSampling.xaeroHeight(chunk, type, x, z);
    }

    @Inject(method = "getSectionBasedHeight", at = @At("RETURN"), cancellable = true, require = 0)
    private void splineroads$sectionHeight(LevelChunk chunk, int y, CallbackInfoReturnable<Integer> cir) {
        cir.setReturnValue(RoadMapSampling.xaeroSection(cir.getReturnValue(), chunk));
    }
}
