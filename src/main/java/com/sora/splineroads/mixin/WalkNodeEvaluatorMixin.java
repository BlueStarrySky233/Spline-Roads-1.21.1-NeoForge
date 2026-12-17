package com.sora.splineroads.mixin;

import com.sora.splineroads.editor.ContinuousCollision;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.pathfinder.PathType;
import net.minecraft.world.level.pathfinder.WalkNodeEvaluator;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Replaces the 1.20.1 deck pathfinding coremod. */
@Mixin(WalkNodeEvaluator.class)
public abstract class WalkNodeEvaluatorMixin {
    @Inject(method = "getFloorLevel(Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/core/BlockPos;)D", at = @At("RETURN"), cancellable = true)
    private static void splineroads$floor(BlockGetter view, BlockPos pos, CallbackInfoReturnable<Double> cir) {
        cir.setReturnValue(ContinuousCollision.floor(cir.getReturnValue(), view, pos));
    }

    @Inject(method = "getPathTypeFromState(Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/pathfinder/PathType;", at = @At("RETURN"), cancellable = true)
    private static void splineroads$pathType(BlockGetter view, BlockPos pos, CallbackInfoReturnable<PathType> cir) {
        cir.setReturnValue(ContinuousCollision.pathType(cir.getReturnValue(), view, pos));
    }
}
