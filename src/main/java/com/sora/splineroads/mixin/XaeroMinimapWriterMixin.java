package com.sora.splineroads.mixin;

import com.sora.splineroads.client.XaeroRoadMap;
import java.lang.reflect.Field;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * Feeds road materials into Xaero's minimap writer, and lets the writer rebuild its cached chunk
 * column once roads change.
 *
 * <p>Replaces the 1.20.1 AsmAPI coremod. Both redirects use {@code require = 0}: a Xaero build
 * whose writer internals differ keeps working, only without the road overlay.
 */
@Mixin(targets = "xaero.common.minimap.write.MinimapWriter")
public abstract class XaeroMinimapWriterMixin {
  @Redirect(method = {"loadPixel", "findBlock"},
      at = @At(value = "INVOKE",
          target = "Lnet/minecraft/world/level/chunk/LevelChunk;getBlockState(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/block/state/BlockState;"),
      require = 0)
  private static BlockState splineroads$readMini(LevelChunk chunk, BlockPos pos) {
    return XaeroRoadMap.readMini(chunk, pos);
  }

  /** The cached column is read through a reflective field; drop it so roads are re-sampled. */
  @Redirect(method = "writeTile",
      at = @At(value = "INVOKE",
          target = "Ljava/lang/reflect/Field;get(Ljava/lang/Object;)Ljava/lang/Object;"),
      require = 0)
  private static Object splineroads$chunkClean(Field field, Object owner) throws IllegalAccessException {
    return XaeroRoadMap.miniChunkClean(field, owner);
  }
}
