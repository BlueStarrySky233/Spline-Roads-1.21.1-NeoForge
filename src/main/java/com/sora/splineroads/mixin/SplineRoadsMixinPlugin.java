package com.sora.splineroads.mixin;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import net.neoforged.fml.loading.LoadingModList;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

/** Gates compatibility mixins on optional mods being present. */
public final class SplineRoadsMixinPlugin implements IMixinConfigPlugin {
    private static final boolean MTR = isPresent("mtr");
    private static final boolean WORLD_MAP = isPresent("xaeroworldmap");
    private static final boolean MINIMAP = isPresent("xaerominimap");
    private static final boolean DH_LEGACY = isPresentStartingWith("distanthorizons", "3.3.");
    private static final boolean IRIS = isPresent("oculus") || isPresent("iris");
    private static final boolean VETTURA = isPresent("vettura");

    private static final String VETTURA_WORLD = "com/antaurora/vettura/vehicle/physics/LevelVehicleWorld";
    private static final String BRIDGE = "com/sora/splineroads/editor/ContinuousCollision";

    private static final String IRIS_DH_CTOR =
        "(Ljava/lang/String;ZZLnet/irisshaders/iris/gl/blending/BlendModeOverride;"
        + "[Lnet/irisshaders/iris/gl/blending/BufferBlendOverride;"
        + "Ljava/lang/String;Ljava/lang/String;Ljava/lang/String;Ljava/lang/String;Ljava/lang/String;"
        + "Lnet/irisshaders/iris/uniforms/custom/CustomUniforms;"
        + "Lnet/irisshaders/iris/pipeline/IrisRenderingPipeline;)V";

    static {
        System.getLogger("SplineRoads").log(System.Logger.Level.INFO,
            "[SR] mixins loaded; optional hooks: MTR=" + MTR + ", XaeroWorldMap=" + WORLD_MAP
                + ", XaeroMinimap=" + MINIMAP + ", DhLegacy=" + DH_LEGACY + ", Iris/Oculus=" + IRIS
                + ", Vettura=" + VETTURA);
    }

    private static boolean isPresent(String id) {
        try {
            return LoadingModList.get().getModFileById(id) != null;
        } catch (RuntimeException | LinkageError unavailable) {
            return false;
        }
    }

    private static boolean isPresentStartingWith(String id, String prefix) {
        try {
            var info = LoadingModList.get().getModFileById(id);
            return info != null && info.versionString() != null && info.versionString().startsWith(prefix);
        } catch (RuntimeException | LinkageError unavailable) {
            return false;
        }
    }

    @Override public void onLoad(String mixinPackage) {}
    @Override public String getRefMapperConfig() { return null; }

    @Override
    public boolean shouldApplyMixin(String targetClassName, String mixinClassName) {
        if (mixinClassName.contains("Simulator")) return MTR;
        if (mixinClassName.contains("XaeroWorldMap")) return WORLD_MAP;
        if (mixinClassName.contains("XaeroMinimap")) return MINIMAP;
        if (mixinClassName.contains("DhLegacyRoads")) return DH_LEGACY;
        if (mixinClassName.contains("OculusDhRoads")) return IRIS;
        if (mixinClassName.contains("VetturaDecks")) return VETTURA;
        return true;
    }

    @Override public void acceptTargets(Set<String> myTargets, Set<String> otherTargets) {}
    @Override public List<String> getMixins() { return null; }

    @Override
    public void preApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {
        if (mixinClassName.endsWith(".OculusDhRoadsMixin")) transformOculusDhProgram(targetClass);
        else if (mixinClassName.endsWith(".VetturaDecksMixin")) transformVettura(targetClass);
    }

    /** Replaces the 1.20.1 Oculus/Iris DH constructor-argument coremod. */
    private static void transformOculusDhProgram(ClassNode node) {
        for (MethodNode method : node.methods) {
            if (!"<init>".equals(method.name) || !IRIS_DH_CTOR.equals(method.desc)) continue;
            for (AbstractInsnNode insn : method.instructions) {
                if (insn instanceof MethodInsnNode call
                    && "com/sora/splineroads/editor/OculusFarRoads".equals(call.owner)
                    && "inputs".equals(call.name)) return;
            }
            InsnList sequence = new InsnList();
            for (int slot = 6; slot <= 10; slot++) sequence.add(new VarInsnNode(Opcodes.ALOAD, slot));
            sequence.add(new MethodInsnNode(Opcodes.INVOKESTATIC,
                "com/sora/splineroads/editor/OculusFarRoads", "inputs",
                "(Ljava/lang/String;Ljava/lang/String;Ljava/lang/String;Ljava/lang/String;Ljava/lang/String;)[Ljava/lang/String;",
                false));
            sequence.add(new InsnNode(Opcodes.DUP));
            sequence.add(new InsnNode(Opcodes.ICONST_0));
            sequence.add(new InsnNode(Opcodes.AALOAD));
            sequence.add(new VarInsnNode(Opcodes.ASTORE, 6));
            sequence.add(new InsnNode(Opcodes.DUP));
            sequence.add(new InsnNode(Opcodes.ICONST_1));
            sequence.add(new InsnNode(Opcodes.AALOAD));
            sequence.add(new VarInsnNode(Opcodes.ASTORE, 10));
            method.instructions.insert(sequence);
            return;
        }
    }

    /** Replaces the 1.20.1 Vettura vehicle-collision coremod. */
    private static void transformVettura(ClassNode node) {
        boolean level = false, pos = false;
        for (var field : node.fields) {
            if ("level".equals(field.name) && "Lnet/minecraft/world/level/Level;".equals(field.desc)) level = true;
            if ("pos".equals(field.name) && "Lnet/minecraft/core/BlockPos$MutableBlockPos;".equals(field.desc)) pos = true;
        }
        if (!level || !pos) return;
        for (MethodNode method : node.methods) {
            if (!("top".equals(method.name) || "solid".equals(method.name) || "solidBox".equals(method.name))) continue;
            var reads = new ArrayList<MethodInsnNode>();
            var shapes = new ArrayList<MethodInsnNode>();
            boolean already = false;
            for (AbstractInsnNode insn : method.instructions) {
                if (!(insn instanceof MethodInsnNode call)) continue;
                if (BRIDGE.equals(call.owner) && ("vehicleState".equals(call.name)
                    || "vehicleSample".equals(call.name) || "vehicleShape".equals(call.name))) {
                    already = true;
                    break;
                }
                if (call.getOpcode() != Opcodes.INVOKEVIRTUAL) continue;
                if ("net/minecraft/world/level/chunk/LevelChunk".equals(call.owner)
                    && "getBlockState".equals(call.name)
                    && "(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/block/state/BlockState;".equals(call.desc)) {
                    reads.add(call);
                } else if ("net/minecraft/world/level/block/state/BlockState".equals(call.owner)
                    && "getCollisionShape".equals(call.name)
                    && "(Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/phys/shapes/VoxelShape;".equals(call.desc)) {
                    shapes.add(call);
                }
            }
            if (already) continue;
            boolean paired = reads.size() == 1 && shapes.size() == 1
                && method.instructions.indexOf(reads.get(0)) < method.instructions.indexOf(shapes.get(0));
            int sample = method.maxLocals;
            if (paired) method.maxLocals++;
            for (MethodInsnNode read : reads) {
                InsnList sequence = new InsnList();
                if (paired) sequence.add(new InsnNode(Opcodes.DUP));
                sequence.add(new VarInsnNode(Opcodes.ALOAD, 0));
                sequence.add(new FieldInsnNode(Opcodes.GETFIELD, VETTURA_WORLD, "level", "Lnet/minecraft/world/level/Level;"));
                sequence.add(new VarInsnNode(Opcodes.ALOAD, 0));
                sequence.add(new FieldInsnNode(Opcodes.GETFIELD, VETTURA_WORLD, "pos", "Lnet/minecraft/core/BlockPos$MutableBlockPos;"));
                if (paired) {
                    sequence.add(new MethodInsnNode(Opcodes.INVOKESTATIC, BRIDGE, "vehicleSample",
                        "(Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/phys/shapes/VoxelShape;", false));
                    sequence.add(new InsnNode(Opcodes.DUP));
                    sequence.add(new VarInsnNode(Opcodes.ASTORE, sample));
                    sequence.add(new MethodInsnNode(Opcodes.INVOKESTATIC, BRIDGE, "vehicleState",
                        "(Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/phys/shapes/VoxelShape;)Lnet/minecraft/world/level/block/state/BlockState;", false));
                } else {
                    sequence.add(new MethodInsnNode(Opcodes.INVOKESTATIC, BRIDGE, "vehicleState",
                        "(Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/block/state/BlockState;", false));
                }
                method.instructions.insert(read, sequence);
            }
            if (paired) {
                method.instructions.insertBefore(shapes.get(0), new VarInsnNode(Opcodes.ALOAD, sample));
                method.instructions.set(shapes.get(0), new MethodInsnNode(Opcodes.INVOKESTATIC, BRIDGE, "vehicleShape",
                    "(Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/phys/shapes/VoxelShape;)Lnet/minecraft/world/phys/shapes/VoxelShape;", false));
            }
        }
    }

    @Override public void postApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {}
}
