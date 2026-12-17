package com.sora.splineroads.mixin;

import com.sora.splineroads.editor.ContinuousCollision;
import net.minecraft.core.SectionPos;
import net.minecraft.server.level.ServerChunkCache;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.chunk.ChunkSource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Replaces the 1.20.1 ServerChunkCache light-update coremod. */
@Mixin(ServerChunkCache.class)
public abstract class ServerChunkCacheMixin {
    @Inject(method = "onLightUpdate", at = @At("RETURN"))
    private void splineroads$serverLight(LightLayer layer, SectionPos pos, CallbackInfo callback) {
        ContinuousCollision.serverLight((ChunkSource)(Object)this, pos);
    }
}
