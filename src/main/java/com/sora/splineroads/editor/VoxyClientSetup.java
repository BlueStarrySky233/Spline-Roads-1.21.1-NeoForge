package com.sora.splineroads.editor;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;

@EventBusSubscriber(modid = "splineroads", value = Dist.CLIENT, bus = EventBusSubscriber.Bus.MOD)
public final class VoxyClientSetup {
    @SubscribeEvent
    public static void setup(FMLClientSetupEvent event) {
        if (!ModList.get().isLoaded("voxy")) return;
        event.enqueueWork(VoxyRoadBridge::install);
    }

    private VoxyClientSetup() {}
}
