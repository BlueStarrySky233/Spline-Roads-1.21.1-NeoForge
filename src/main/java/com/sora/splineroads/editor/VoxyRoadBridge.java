package com.sora.splineroads.editor;

import com.mojang.logging.LogUtils;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.lang.reflect.Proxy;
import java.util.UUID;
import net.neoforged.fml.ModList;
import org.slf4j.Logger;

/** Optional hand-off to Voxy's supported distant-renderer hook, without compile-time Voxy types. */
final class VoxyRoadBridge {
    private static final Logger LOG = LogUtils.getLogger();
    private static final String HOOKS = "me.cortex.voxy.client.compat.LodPipelineHooks";
    private static final VoxyDistantRenderer RENDERER = new VoxyDistantRenderer();
    private static boolean installed;
    private static String state = "not installed";

    static void install() {
        if (installed) return;
        installed = true;
        if (!ModList.get().isLoaded("voxy")) {
            state = "voxy absent";
            return;
        }
        try {
            Class<?> hooks = Class.forName(HOOKS);
            Class<?> rendererType = Class.forName(HOOKS + "$Renderer");
            Object proxy = Proxy.newProxyInstance(rendererType.getClassLoader(), new Class<?>[]{rendererType},
                    (self, method, arguments) -> switch (method.getName()) {
                        case "render" -> {
                            RENDERER.render(arguments[0], arguments[1], (Integer) arguments[2]);
                            yield null;
                        }
                        case "onResourceReload" -> {
                            RENDERER.onResourceReload();
                            yield null;
                        }
                        case "toString" -> "SplineRoadsVoxyRenderer";
                        case "hashCode" -> System.identityHashCode(self);
                        case "equals" -> self == arguments[0];
                        default -> null;
                    });
            MethodHandle register = MethodHandles.publicLookup().findStatic(hooks, "register",
                    MethodType.methodType(void.class, rendererType));
            register.invoke(proxy);
            state = "registered";
            LOG.info("SR registered Voxy distant road renderer");
        } catch (Throwable failure) {
            state = "failed: " + failure;
            LOG.warn("SR could not register Voxy distant road renderer", failure);
        }
    }

    static void changed(UUID id) {
        RENDERER.changed(id);
    }

    static void reset() {
        RENDERER.reset();
    }

    static String state() {
        return state;
    }

    private VoxyRoadBridge() {}
}
