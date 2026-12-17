package com.sora.splineroads.mixin;

import com.sora.splineroads.editor.ContinuousCollision;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Replaces the 1.20.1 CollisionGetter/BlockGetter/Level coremods for the concrete Level world. */
@Mixin(Level.class)
public abstract class LevelMixin {
    @Inject(method = "getHeight(Lnet/minecraft/world/level/levelgen/Heightmap$Types;II)I", at = @At("RETURN"), cancellable = true)
    private void splineroads$weatherHeight(Heightmap.Types type, int x, int z, CallbackInfoReturnable<Integer> cir) {
        cir.setReturnValue(ContinuousCollision.weatherHeight(cir.getReturnValue(), (Level)(Object)this, type, x, z));
    }

    public Iterable<VoxelShape> getBlockCollisions(Entity entity, AABB box) {
        return ContinuousCollision.blockCollisions((Level)(Object)this, entity, box);
    }

    public BlockHitResult clip(ClipContext context) {
        var level=(Level)(Object)this;
        return ContinuousCollision.clip(ContinuousCollision.clipDefault(level, context), level, context);
    }
}
