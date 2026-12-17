package com.sora.splineroads.mixin;

import org.spongepowered.asm.mixin.Mixin;

/**
 * Placeholder target for the Iris/Oculus DH shader-input transform. The actual bytecode edit is
 * installed by {@link SplineRoadsMixinPlugin#preApply}; this class only lets the plugin hook the
 * optional Iris class when it is present.
 */
@Mixin(targets = "net.irisshaders.iris.compat.dh.IrisLodRenderProgram")
public abstract class OculusDhRoadsMixin {
}
