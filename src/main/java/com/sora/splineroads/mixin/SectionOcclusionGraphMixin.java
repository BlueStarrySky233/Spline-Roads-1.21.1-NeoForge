package com.sora.splineroads.mixin;

import com.sora.splineroads.editor.client.EditorTerrainView;
import net.minecraft.client.renderer.SectionOcclusionGraph;
import net.minecraft.util.Mth;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** Replaces the 1.20.1 LevelRenderer downward visibility coremod on the 1.21.1 culling graph. */
@Mixin(SectionOcclusionGraph.class)
public abstract class SectionOcclusionGraphMixin {
    @Redirect(method = "getRelativeFrom",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/util/Mth;abs(I)I"))
    private static int splineroads$downwardCullOffset(int value) {
        return Mth.abs(EditorTerrainView.downwardCullOffset(value));
    }
}
