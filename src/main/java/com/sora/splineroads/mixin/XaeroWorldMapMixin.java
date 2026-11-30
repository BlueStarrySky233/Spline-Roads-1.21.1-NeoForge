package com.sora.splineroads.mixin;

import com.sora.splineroads.client.XaeroRoadMap;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * Feeds road materials into Xaero's world map renderer without touching block states.
 *
 * <p>Replaces the 1.20.1 AsmAPI coremod: instead of rewriting the {@code LevelChunk.getBlockState}
 * call, this redirects it to {@link XaeroRoadMap#readWorld}. {@code require = 0} keeps a Xaero
 * version whose writer internals differ from aborting startup.
 */
@Mixin(targets = "xaero.map.MapWriter")
public abstract class XaeroWorldMapMixin {
  @Redirect(method = {"loadPixel", "findBlock"},
      at = @At(value = "INVOKE",
          target = "Lnet/minecraft/world/level/chunk/LevelChunk;getBlockState(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/block/state/BlockState;"),
      require = 0)
  private static BlockState splineroads$readWorld(LevelChunk chunk, BlockPos pos) {
    return XaeroRoadMap.readWorld(chunk, pos);
  }
}
