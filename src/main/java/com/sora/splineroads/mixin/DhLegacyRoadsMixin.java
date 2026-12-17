package com.sora.splineroads.mixin;

import com.seibel.distanthorizons.core.render.RenderParams;
import com.seibel.distanthorizons.core.wrapperInterfaces.minecraft.IProfilerWrapper;
import com.sora.splineroads.editor.DhVersion;
import com.sora.splineroads.editor.FarRoadRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Replaces the 1.20.1 Distant Horizons 3.3 opaque-pass far-road coremod. */
@Mixin(targets = "com.seibel.distanthorizons.core.render.renderer.LodRenderer")
public abstract class DhLegacyRoadsMixin {
    @Inject(method = "renderTerrain(Lcom/seibel/distanthorizons/core/render/RenderParams;Lcom/seibel/distanthorizons/core/wrapperInterfaces/minecraft/IProfilerWrapper;Z)V",
        at = @At(value = "INVOKE",
            target = "Lcom/seibel/distanthorizons/core/render/renderer/LodRenderer;renderTerrain(Lcom/seibel/distanthorizons/core/wrapperInterfaces/render/renderPass/IDhTerrainRenderer;Lcom/seibel/distanthorizons/core/render/RenderBufferHandler;Lcom/seibel/distanthorizons/core/render/RenderParams;ZLcom/seibel/distanthorizons/core/wrapperInterfaces/minecraft/IProfilerWrapper;)V",
            ordinal = 0, shift = At.Shift.AFTER),
        require = 0)
    private void splineroads$legacyFarRoads(RenderParams params, IProfilerWrapper profiler, boolean flag, CallbackInfo callback) {
        if (!DhVersion.legacy()) return;
        var camera = params.exactCameraPosition;
        FarRoadRenderer.draw(params.dhMvmProjMatrix.getValuesAsArray(), params.farClipPlane, params.nearClipPlane,
            camera.x, camera.y, camera.z);
    }
}
