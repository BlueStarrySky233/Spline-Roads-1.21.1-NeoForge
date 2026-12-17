package com.sora.splineroads.mixin;

import org.spongepowered.asm.mixin.Mixin;

/**
 * Placeholder target for the Vettura vehicle-collision transform. The actual bytecode edit is
 * installed by {@link SplineRoadsMixinPlugin#preApply}; the transform skips unexpected layouts.
 */
@Mixin(targets = "com.antaurora.vettura.vehicle.physics.LevelVehicleWorld")
public abstract class VetturaDecksMixin {
}
