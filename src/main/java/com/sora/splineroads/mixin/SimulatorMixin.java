package com.sora.splineroads.mixin;

import com.sora.splineroads.rail.RailSelection;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Replaces the 1.20.1 MTR selected-rail snapshot coremod. */
@Mixin(targets = "org.mtr.core.simulation.Simulator")
public abstract class SimulatorMixin {
    @Inject(method = "tick", at = @At("RETURN"))
    private void splineroads$tick(CallbackInfo callback) {
        RailSelection.tick(this);
    }
}
