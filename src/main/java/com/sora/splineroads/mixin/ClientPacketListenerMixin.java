package com.sora.splineroads.mixin;

import com.sora.splineroads.editor.client.CityEditor;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundLightUpdatePacketData;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Replaces the 1.20.1 client light-packet coremod. */
@Mixin(ClientPacketListener.class)
public abstract class ClientPacketListenerMixin {
    @Inject(method = "applyLightData", at = @At("RETURN"))
    private void splineroads$lightPacket(int x, int z, ClientboundLightUpdatePacketData data, CallbackInfo callback) {
        CityEditor.lightPacket(x, z);
    }
}
