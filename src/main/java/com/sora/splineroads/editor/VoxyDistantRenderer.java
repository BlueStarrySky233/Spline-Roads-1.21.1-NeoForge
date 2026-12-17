package com.sora.splineroads.editor;

import com.mojang.logging.LogUtils;
import com.sora.splineroads.graph.Point3;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.InventoryMenu;
import org.joml.Matrix4f;
import org.lwjgl.opengl.GL20C;
import org.lwjgl.opengl.GL45C;
import org.slf4j.Logger;

/**
 * Draws the cartographic road meshes in Voxy's distant pipeline through its public
 * {@code LodPipelineHooks} extension point. Every Voxy type is reflective so this class still loads
 * when Voxy is absent. The Voxy shader supplies the block atlas and the day/night lightmap.
 */
final class VoxyDistantRenderer {
    private static final Logger LOG = LogUtils.getLogger();
    private static final Class<?> VIEWPORT = resolve("me.cortex.voxy.client.core.rendering.Viewport");
    private static final Class<?> PIPELINE = resolve("me.cortex.voxy.client.core.AbstractRenderPipeline");
    private static final Field CAMERA_X = field("cameraX");
    private static final Field CAMERA_Y = field("cameraY");
    private static final Field CAMERA_Z = field("cameraZ");
    private static final Field MVP = field("MVP");
    private static final Field FAR_PLANE = field("farPlane");
    private static final Method SETUP = setup();
    private static final Class<?> BUILDER = resolve("me.cortex.voxy.client.compat.create.DistantMeshBuilder");
    private static final Class<?> MESH = resolve("me.cortex.voxy.client.compat.create.DistantMesh");
    private static final MethodHandle BUILDER_NEW = constructor();
    private static final MethodHandle BUILDER_RAW_VERTEX = rawVertex();
    private static final MethodHandle BUILDER_EMPTY = builderCall("isEmpty", boolean.class);
    private static final MethodHandle BUILDER_BUILD = builderBuild();
    private static final MethodHandle BUILDER_DISCARD = builderCall("discard", void.class);
    private static final MethodHandle MESH_DRAW = meshCall("draw");
    private static final MethodHandle MESH_FREE = meshCall("free");
    private static final MethodHandle SHADER_FOR_COPYCAT = forCopycat();
    private static final MethodHandle BIND_TEXTURES = shaderStatic("bindTextures", MethodType.methodType(void.class));
    private static final MethodHandle UPLOAD_TRANSFORM = shaderStatic("uploadTransform",
            MethodType.methodType(void.class, Matrix4f.class));
    private static final Method SHADER_BIND = shaderBind();
    private static final int BUILDS_PER_FRAME = 2;
    private static final int REBUILD_DISTANCE = 32;
    private static final int FACE_UP = 1;
    /** Lane paint is far thinner than one pixel beyond Voxy's range; widen the distant LOD copy. */
    private static final double MARKING_LOD_WIDTH = 0.55;

    private record Batch(CartographicMesh source, Object mesh) {}

    private final Map<UUID, Batch> batches = new HashMap<>();
    private final Set<UUID> failed = new HashSet<>();
    private RoadMapSampling.Scene scene;
    private TextureAtlasSprite white;
    private boolean whiteLoaded;
    private final Map<CartographicMesh.Material, TextureAtlasSprite> sprites =
            new EnumMap<>(CartographicMesh.Material.class);
    private boolean broken;
    private boolean probed;
    private boolean loggedBuild;
    private double builtX, builtZ;
    private boolean hasBuiltPosition;

    void onResourceReload() {
        clear();
        white = null;
        whiteLoaded = false;
        sprites.clear();
    }

    void changed(UUID id) {
        failed.remove(id);
        var old = batches.remove(id);
        if (old != null) free(old.mesh());
    }

    void reset() {
        clear();
        scene = null;
        hasBuiltPosition = false;
    }

    void render(Object pipeline, Object viewport, int depthFunc) {
        if (!probed) {
            probed = true;
            LOG.info("SR Voxy wiring setup={} mvp={} builder={} vertex={} build={} shader={} textures={} transform={} draw={}",
                    SETUP != null, MVP != null, BUILDER_NEW != null, BUILDER_RAW_VERTEX != null,
                    BUILDER_BUILD != null, SHADER_FOR_COPYCAT != null, BIND_TEXTURES != null,
                    UPLOAD_TRANSFORM != null, MESH_DRAW != null);
        }
        if (broken || SETUP == null || MVP == null || BUILDER_NEW == null || BUILDER_RAW_VERTEX == null
                || BUILDER_BUILD == null || SHADER_FOR_COPYCAT == null || BIND_TEXTURES == null
                || UPLOAD_TRANSFORM == null || MESH_DRAW == null || SHADER_BIND == null) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) return;

        double cameraX, cameraY, cameraZ;
        try {
            cameraX = CAMERA_X.getDouble(viewport);
            cameraY = CAMERA_Y.getDouble(viewport);
            cameraZ = CAMERA_Z.getDouble(viewport);
        } catch (Throwable unavailable) {
            return;
        }
        float far = 512f;
        if (FAR_PLANE != null) try {
            far = FAR_PLANE.getFloat(viewport);
        } catch (Throwable ignored) {}
        ClientRoadMaps.distantView((int) Math.ceil(Math.max(64f, far) / 16f));

        var current = RoadMapSampling.current;
        if (current == null || current.level != mc.level) {
            if (scene != null) {
                clear();
                scene = null;
            }
            return;
        }
        if (scene != current) {
            clear();
            failed.clear();
            scene = current;
            hasBuiltPosition = false;
        }
        if (hasBuiltPosition && (Math.abs(cameraX - builtX) > REBUILD_DISTANCE
                || Math.abs(cameraZ - builtZ) > REBUILD_DISTANCE)) {
            clear();
            builtX = cameraX;
            builtZ = cameraZ;
        } else if (!hasBuiltPosition) {
            hasBuiltPosition = true;
            builtX = cameraX;
            builtZ = cameraZ;
        }
        ensureGeometry(current, mc, cameraX, cameraY, cameraZ);
        if (batches.isEmpty()) return;

        try {
            Matrix4f transform = new Matrix4f((Matrix4f) MVP.get(viewport)).translate(
                    (float) -cameraX, (float) -cameraY, (float) -cameraZ);
            SETUP.invoke(pipeline, viewport);
            Object shader = SHADER_FOR_COPYCAT.invoke(pipeline, false);
            SHADER_BIND.invoke(shader);
            BIND_TEXTURES.invoke();
            UPLOAD_TRANSFORM.invoke(transform);
            GL45C.glEnable(GL45C.GL_DEPTH_TEST);
            GL45C.glDepthFunc(depthFunc);
            GL45C.glDepthMask(true);
            GL45C.glDisable(GL45C.GL_BLEND);
            GL45C.glDisable(GL45C.GL_CULL_FACE);
            GL45C.glEnable(GL45C.GL_POLYGON_OFFSET_FILL);
            GL45C.glPolygonOffset(-4f, -4f);
            for (var batch : batches.values()) MESH_DRAW.invoke(batch.mesh());
        } catch (Throwable failure) {
            broken = true;
            clear();
            LOG.error("SR disabled Voxy distant roads after a render failure", failure);
        } finally {
            GL45C.glBindVertexArray(0);
            GL20C.glUseProgram(0);
            GL45C.glPolygonOffset(0f, 0f);
            GL45C.glDisable(GL45C.GL_POLYGON_OFFSET_FILL);
            GL45C.glDepthMask(true);
        }
    }

    private void ensureGeometry(RoadMapSampling.Scene current, Minecraft mc, double cameraX, double cameraY,
                                double cameraZ) {
        Set<UUID> live = new HashSet<>(current.meshes.keySet());
        var iterator = batches.entrySet().iterator();
        while (iterator.hasNext()) {
            var entry = iterator.next();
            if (!live.contains(entry.getKey())) {
                free(entry.getValue().mesh());
                iterator.remove();
            }
        }
        int builds = 0;
        double near = Math.max(48.0, mc.options.getEffectiveRenderDistance() * 16.0 - 16.0);
        var eye = new Point3(cameraX, cameraY, cameraZ);
        for (var entry : current.meshes.entrySet()) {
            UUID id = entry.getKey();
            CartographicMesh source = entry.getValue();
            Batch existing = batches.get(id);
            if (existing != null && existing.source() == source) continue;
            if (existing == null && failed.contains(id)) continue;
            if (builds >= BUILDS_PER_FRAME) break;
            try {
                Object mesh = build(source, eye, near);
                if (existing != null) {
                    free(existing.mesh());
                    batches.remove(id);
                }
                if (mesh != null) {
                    batches.put(id, new Batch(source, mesh));
                    builds++;
                }
            } catch (Throwable failure) {
                failed.add(id);
                if (existing != null) {
                    free(existing.mesh());
                    batches.remove(id);
                }
                if (!loggedBuild) {
                    loggedBuild = true;
                    LOG.warn("SR could not build Voxy distant road mesh", failure);
                }
            }
        }
        if (batches.size() != reported) {
            reported = batches.size();
            LOG.info("SR Voxy distant roads: {} road meshes", reported);
        }
    }

    private int reported = -1;

    private Object build(CartographicMesh source, Point3 eye, double near) throws Throwable {
        Object builder = BUILDER_NEW.invoke();
        TextureAtlasSprite white = whiteSprite();
        double nearSq = near * near;
        for (var face : source.faces) {
            if (face.color() == 0) continue;
            var d = face.triangle();
            Point3 a = d.a(), b = d.b(), c = d.c();
            double mx = (a.x() + b.x() + c.x()) / 3.0, mz = (a.z() + b.z() + c.z()) / 3.0;
            double dx = mx - eye.x(), dz = mz - eye.z();
            if (dx * dx + dz * dz < nearSq) continue;
            double top = face.groundMarking() ? .035
                    : switch (face.material()) {case ASPHALT, PAVING -> .055; default -> .018;};
            int rgb = face.color() & 0xFFFFFF;
            TextureAtlasSprite sprite = white;
            double scale = 1.0;
            boolean textured = false;
            if (!face.groundMarking() && face.color() == defaultColor(face.material())
                    && isTexturedMaterial(face.material())) {
                TextureAtlasSprite block = materialSprite(face.material());
                if (block != null) {
                    sprite = block;
                    rgb = materialTint(face.material());
                    scale = 4.0;
                    textured = true;
                }
            }
            if (face.groundMarking()) {
                markingTriangle(builder, white, a, b, c, top, rgb, 1.0);
                continue;
            }
            if (textured) {
                texturedTriangle(builder, sprite, a, b, c, top, rgb, scale);
                if (d.thickness() < .05) continue;
                double bottom = top - d.thickness();
                int sideColor = flatTint(face.material());
                triangle(builder, white, c, b, a, bottom, sideColor, .66f, 1.0, FACE_UP);
                side(builder, white, a, b, c, top, bottom, sideColor, 1.0);
                side(builder, white, b, c, a, top, bottom, sideColor, 1.0);
                side(builder, white, c, a, b, top, bottom, sideColor, 1.0);
                continue;
            }
            triangle(builder, sprite, a, b, c, top, rgb, 1f, scale, FACE_UP);
            if (d.thickness() < .05) continue;
            double bottom = top - d.thickness();
            triangle(builder, sprite, c, b, a, bottom, rgb, .66f, scale, FACE_UP);
            side(builder, sprite, a, b, c, top, bottom, rgb, scale);
            side(builder, sprite, b, c, a, top, bottom, rgb, scale);
            side(builder, sprite, c, a, b, top, bottom, rgb, scale);
        }
        if ((boolean) BUILDER_EMPTY.invoke(builder)) {
            if (BUILDER_DISCARD != null) BUILDER_DISCARD.invoke(builder);
            return null;
        }
        return BUILDER_BUILD.invoke(builder);
    }

    private record MarkPoint(Point3 p, double u, double v) {}

    private static boolean isTexturedMaterial(CartographicMesh.Material material) {
        return switch (material) {
            case ASPHALT, PAVING, RAILBED -> true;
            default -> false;
        };
    }

    private static int flatTint(CartographicMesh.Material material) {
        return switch (material) {
            case ASPHALT -> 0x6E7074;
            case PAVING -> 0x9B9C96;
            case RAILBED -> 0x73716E;
            default -> 0xFFFFFF;
        };
    }

    private static double coordU(Point3 p, int face) {
        return face <= 3 ? p.x() : p.z();
    }

    private static double coordV(Point3 p, int face) {
        return face <= 1 ? p.z() : p.y();
    }

    /**
     * Voxy's atlas sampler has no per-sprite wrapping. Split a road triangle at 4-block grid lines so
     * each piece has continuous UVs inside one copy of the sprite instead of fract() smearing across
     * a 10-25 block CartographicMesh triangle.
     */
    private static void texturedTriangle(Object builder, TextureAtlasSprite sprite, Point3 a, Point3 b, Point3 c,
                                         double lift, int rgb, double scale) throws Throwable {
        float ex = (float) (b.x() - a.x()), ey = (float) (b.y() - a.y()), ez = (float) (b.z() - a.z());
        float fx = (float) (c.x() - a.x()), fy = (float) (c.y() - a.y()), fz = (float) (c.z() - a.z());
        float nx = ey * fz - ez * fy, ny = ez * fx - ex * fz, nz = ex * fy - ey * fx;
        int face = nx == 0 && ny == 0 && nz == 0 ? FACE_UP : direction(nx, ny, nz);
        Point3 pa = new Point3(a.x(), a.y() + lift, a.z());
        Point3 pb = new Point3(b.x(), b.y() + lift, b.z());
        Point3 pc = new Point3(c.x(), c.y() + lift, c.z());
        MarkPoint ma = new MarkPoint(pa, coordU(pa, face), coordV(pa, face));
        MarkPoint mb = new MarkPoint(pb, coordU(pb, face), coordV(pb, face));
        MarkPoint mc = new MarkPoint(pc, coordU(pc, face), coordV(pc, face));
        double minU = Math.min(ma.u(), Math.min(mb.u(), mc.u()));
        double maxU = Math.max(ma.u(), Math.max(mb.u(), mc.u()));
        double minV = Math.min(ma.v(), Math.min(mb.v(), mc.v()));
        double maxV = Math.max(ma.v(), Math.max(mb.v(), mc.v()));
        int ix0 = (int) Math.floor(minU / scale), ix1 = (int) Math.floor((maxU - 1e-9) / scale);
        int iz0 = (int) Math.floor(minV / scale), iz1 = (int) Math.floor((maxV - 1e-9) / scale);
        List<MarkPoint> source = List.of(ma, mb, mc);
        for (int ix = ix0; ix <= ix1; ix++) {
            for (int iz = iz0; iz <= iz1; iz++) {
                double u0 = ix * scale, u1 = (ix + 1) * scale;
                double v0 = iz * scale, v1 = (iz + 1) * scale;
                List<MarkPoint> poly = clip(clip(clip(clip(source, true, u0, true), true, u1, false),
                        false, v0, true), false, v1, false);
                if (poly.size() < 3) continue;
                for (int i = 1; i + 1 < poly.size(); i++) {
                    emitTexturedVertex(builder, sprite, poly.get(0), ix, iz, scale, face, rgb);
                    emitTexturedVertex(builder, sprite, poly.get(i), ix, iz, scale, face, rgb);
                    emitTexturedVertex(builder, sprite, poly.get(i + 1), ix, iz, scale, face, rgb);
                    emitTexturedVertex(builder, sprite, poly.get(i + 1), ix, iz, scale, face, rgb);
                }
            }
        }
    }

    private static List<MarkPoint> clip(List<MarkPoint> in, boolean uAxis, double bound, boolean keepGreater) {
        if (in.isEmpty()) return List.of();
        List<MarkPoint> out = new ArrayList<>(in.size() + 2);
        MarkPoint prev = in.get(in.size() - 1);
        double pv = uAxis ? prev.u() : prev.v();
        boolean pin = keepGreater ? pv >= bound : pv <= bound;
        for (MarkPoint cur : in) {
            double cv = uAxis ? cur.u() : cur.v();
            boolean cin = keepGreater ? cv >= bound : cv <= bound;
            if (cin != pin) {
                double t = (bound - pv) / (cv - pv);
                Point3 p = new Point3(
                        prev.p().x() + (cur.p().x() - prev.p().x()) * t,
                        prev.p().y() + (cur.p().y() - prev.p().y()) * t,
                        prev.p().z() + (cur.p().z() - prev.p().z()) * t);
                out.add(new MarkPoint(p, prev.u() + (cur.u() - prev.u()) * t,
                        prev.v() + (cur.v() - prev.v()) * t));
            }
            if (cin) out.add(cur);
            prev = cur;
            pv = cv;
            pin = cin;
        }
        return out;
    }

    private static void emitTexturedVertex(Object builder, TextureAtlasSprite sprite, MarkPoint point,
                                           int ix, int iz, double scale, int face, int rgb) throws Throwable {
        double du = Math.max(0, Math.min(1, (point.u() - ix * scale) / scale));
        double dv = Math.max(0, Math.min(1, (point.v() - iz * scale) / scale));
        float tu = sprite.getU((float) du), tv = sprite.getV((float) dv);
        BUILDER_RAW_VERTEX.invoke(builder, (float) point.p().x(), (float) point.p().y(),
                (float) point.p().z(), tu, tv, 15, 0, 1f, face, rgb);
    }

    private static void markingTriangle(Object builder, TextureAtlasSprite sprite, Point3 a, Point3 b, Point3 c,
                                        double lift, int rgb, double scale) throws Throwable {
        Point3[] wide = widenMarking(a, b, c);
        triangle(builder, sprite, wide[0], wide[1], wide[2], lift, rgb, 1f, scale, FACE_UP);
    }

    /** Expand thin paint triangles perpendicular to their lane direction for the distant LOD. */
    private static Point3[] widenMarking(Point3 a, Point3 b, Point3 c) {
        double[] xs = {a.x(), b.x(), c.x()};
        double[] ys = {a.y(), b.y(), c.y()};
        double[] zs = {a.z(), b.z(), c.z()};
        double best = 0;
        int i0 = 0, i1 = 1;
        for (int i = 0; i < 3; i++) {
            int j = (i + 1) % 3;
            double dx = xs[j] - xs[i], dz = zs[j] - zs[i];
            double len = dx * dx + dz * dz;
            if (len > best) {
                best = len;
                i0 = i;
                i1 = j;
            }
        }
        double ex = xs[i1] - xs[i0], ez = zs[i1] - zs[i0];
        double length = Math.hypot(ex, ez);
        if (length < 1e-6) return new Point3[]{a, b, c};
        double nx = -ez / length, nz = ex / length;
        double p0 = xs[0] * nx + zs[0] * nz;
        double p1 = xs[1] * nx + zs[1] * nz;
        double p2 = xs[2] * nx + zs[2] * nz;
        double low = Math.min(p0, Math.min(p1, p2));
        double high = Math.max(p0, Math.max(p1, p2));
        double width = high - low;
        if (width < 1e-6 || width >= MARKING_LOD_WIDTH) return new Point3[]{a, b, c};
        double center = (low + high) * .5;
        double factor = MARKING_LOD_WIDTH / width;
        Point3[] out = new Point3[3];
        double[] projection = {p0, p1, p2};
        for (int i = 0; i < 3; i++) {
            double shift = (projection[i] - center) * (factor - 1);
            out[i] = new Point3(xs[i] + nx * shift, ys[i], zs[i] + nz * shift);
        }
        return out;
    }

    private static void triangle(Object builder, TextureAtlasSprite sprite, Point3 a, Point3 b, Point3 c,
                                 double lift, int rgb, float shade, double scale, int fallbackFace)
            throws Throwable {
        float ex = (float) (b.x() - a.x()), ey = (float) (b.y() - a.y()), ez = (float) (b.z() - a.z());
        float fx = (float) (c.x() - a.x()), fy = (float) (c.y() - a.y()), fz = (float) (c.z() - a.z());
        float nx = ey * fz - ez * fy, ny = ez * fx - ex * fz, nz = ex * fy - ey * fx;
        int face = nx == 0 && ny == 0 && nz == 0 ? fallbackFace : direction(nx, ny, nz);
        vertex(builder, sprite, (float) a.x(), (float) (a.y() + lift), (float) a.z(), shade, face, rgb, scale);
        vertex(builder, sprite, (float) b.x(), (float) (b.y() + lift), (float) b.z(), shade, face, rgb, scale);
        vertex(builder, sprite, (float) c.x(), (float) (c.y() + lift), (float) c.z(), shade, face, rgb, scale);
        vertex(builder, sprite, (float) c.x(), (float) (c.y() + lift), (float) c.z(), shade, face, rgb, scale);
    }

    private static void side(Object builder, TextureAtlasSprite sprite, Point3 a, Point3 b, Point3 inside,
                             double high, double low, int rgb, double scale) throws Throwable {
        double x = b.z() - a.z(), z = a.x() - b.x();
        double inward = x * (inside.x() - a.x()) + z * (inside.z() - a.z());
        int face = inward > 0 ? direction(-x, 0, -z) : direction(x, 0, z);
        float shade = (float) (Math.abs(z) > Math.abs(x) ? .80 : .88);
        vertex(builder, sprite, (float) a.x(), (float) (a.y() + high), (float) a.z(), shade, face, rgb, scale);
        vertex(builder, sprite, (float) b.x(), (float) (b.y() + high), (float) b.z(), shade, face, rgb, scale);
        vertex(builder, sprite, (float) b.x(), (float) (b.y() + low), (float) b.z(), shade, face, rgb, scale);
        vertex(builder, sprite, (float) a.x(), (float) (a.y() + low), (float) a.z(), shade, face, rgb, scale);
    }

    private static void vertex(Object builder, TextureAtlasSprite sprite, float x, float y, float z,
                               float shade, int face, int rgb, double scale) throws Throwable {
        double u, v;
        switch (face) {
            case 0, 1 -> {u = x / scale; v = z / scale;}
            case 2, 3 -> {u = x / scale; v = y / scale;}
            default -> {u = z / scale; v = y / scale;}
        }
        float tu = 0f, tv = 0f;
        if (sprite != null) {
            tu = sprite.getU((float) (u - Math.floor(u)));
            tv = sprite.getV((float) (v - Math.floor(v)));
        }
        BUILDER_RAW_VERTEX.invoke(builder, x, y, z, tu, tv, 15, 0, shade, face, rgb);
    }

    private static int direction(double x, double y, double z) {
        if (Math.abs(y) >= Math.max(Math.abs(x), Math.abs(z))) return y < 0 ? 0 : 1;
        if (Math.abs(z) >= Math.abs(x)) return z < 0 ? 2 : 3;
        return x < 0 ? 4 : 5;
    }

    private TextureAtlasSprite materialSprite(CartographicMesh.Material material) {
        if (sprites.containsKey(material)) return sprites.get(material);
        ResourceLocation id = spriteId(material);
        TextureAtlasSprite sprite = id == null ? null
                : Minecraft.getInstance().getTextureAtlas(InventoryMenu.BLOCK_ATLAS).apply(id);
        sprites.put(material, sprite);
        return sprite;
    }

    private static ResourceLocation spriteId(CartographicMesh.Material material) {
        return switch (material) {
            case ASPHALT -> ResourceLocation.fromNamespaceAndPath("splineroads", "block/terrain_asphalt");
            case PAVING -> ResourceLocation.fromNamespaceAndPath("minecraft", "block/smooth_stone");
            case RAILBED -> ResourceLocation.fromNamespaceAndPath("minecraft", "block/gravel");
            case CONCRETE -> ResourceLocation.fromNamespaceAndPath("minecraft", "block/light_gray_concrete");
            case STEEL -> ResourceLocation.fromNamespaceAndPath("minecraft", "block/iron_block");
            case SOIL -> ResourceLocation.fromNamespaceAndPath("minecraft", "block/dirt");
            case GREEN -> ResourceLocation.fromNamespaceAndPath("minecraft", "block/moss_block");
            case LOG -> ResourceLocation.fromNamespaceAndPath("minecraft", "block/oak_log");
            case LEAVES -> ResourceLocation.fromNamespaceAndPath("minecraft", "block/oak_leaves");
            case CHERRY -> ResourceLocation.fromNamespaceAndPath("minecraft", "block/cherry_leaves");
            default -> null;
        };
    }

    private static int materialTint(CartographicMesh.Material material) {
        return material == CartographicMesh.Material.ASPHALT ? 0xDCDCDC : 0xFFFFFF;
    }

    private static int defaultColor(CartographicMesh.Material material) {
        return switch (material) {
            case ASPHALT -> 0xFF35383D;
            case PAVING -> 0xFF9B9C96;
            case RAILBED -> 0xFF73716E;
            case CONCRETE -> 0xFFB9B9AE;
            case STEEL -> 0xFFA1AAAD;
            case SOIL -> 0xFF76553A;
            case GREEN -> 0xFF698941;
            case LOG -> 0xFF725137;
            case LEAVES -> 0xFF52773B;
            case CHERRY -> 0xFFCB94A6;
            case GLASS -> 0xFF809395;
            case INK -> 0xFFEEEEEA;
        };
    }

    private TextureAtlasSprite whiteSprite() {
        if (!whiteLoaded) {
            whiteLoaded = true;
            var atlas = Minecraft.getInstance().getTextureAtlas(InventoryMenu.BLOCK_ATLAS);
            white = atlas.apply(ResourceLocation.fromNamespaceAndPath("minecraft", "block/white_concrete"));
        }
        return white;
    }

    private void clear() {
        for (var batch : batches.values()) free(batch.mesh());
        batches.clear();
        failed.clear();
        reported = -1;
    }

    private static void free(Object mesh) {
        if (mesh == null || MESH_FREE == null) return;
        try {
            MESH_FREE.invoke(mesh);
        } catch (Throwable ignored) {}
    }

    private static Class<?> resolve(String name) {
        try {
            return Class.forName(name);
        } catch (Throwable absent) {
            return null;
        }
    }

    private static Field field(String name) {
        if (VIEWPORT == null) return null;
        try {
            Field field = VIEWPORT.getField(name);
            field.setAccessible(true);
            return field;
        } catch (Throwable absent) {
            return null;
        }
    }

    private static Method setup() {
        if (PIPELINE == null || VIEWPORT == null) return null;
        try {
            Method method = PIPELINE.getMethod("setupAndBindOpaque", VIEWPORT);
            method.setAccessible(true);
            return method;
        } catch (Throwable absent) {
            return null;
        }
    }

    private static MethodHandle constructor() {
        if (BUILDER == null) return null;
        try {
            return MethodHandles.publicLookup().findConstructor(BUILDER, MethodType.methodType(void.class));
        } catch (Throwable absent) {
            return null;
        }
    }

    private static MethodHandle rawVertex() {
        if (BUILDER == null) return null;
        try {
            return MethodHandles.publicLookup().findVirtual(BUILDER, "rawVertex", MethodType.methodType(void.class,
                    float.class, float.class, float.class, float.class, float.class, int.class, int.class,
                    float.class, int.class, int.class));
        } catch (Throwable absent) {
            return null;
        }
    }

    private static MethodHandle builderCall(String name, Class<?> result) {
        if (BUILDER == null) return null;
        try {
            return MethodHandles.publicLookup().findVirtual(BUILDER, name, MethodType.methodType(result));
        } catch (Throwable absent) {
            return null;
        }
    }

    private static MethodHandle builderBuild() {
        if (BUILDER == null || MESH == null) return null;
        try {
            return MethodHandles.publicLookup().findVirtual(BUILDER, "build", MethodType.methodType(MESH));
        } catch (Throwable absent) {
            return null;
        }
    }

    private static MethodHandle meshCall(String name) {
        if (MESH == null) return null;
        try {
            return MethodHandles.publicLookup().findVirtual(MESH, name, MethodType.methodType(void.class));
        } catch (Throwable absent) {
            return null;
        }
    }

    private static MethodHandle forCopycat() {
        if (PIPELINE == null) return null;
        Class<?> shaders = resolve("me.cortex.voxy.client.compat.create.DistantShaders");
        Class<?> shader = resolve("me.cortex.voxy.client.core.gl.shader.Shader");
        if (shaders == null || shader == null) return null;
        try {
            return MethodHandles.publicLookup().findStatic(shaders, "forCopycatPipeline",
                    MethodType.methodType(shader, PIPELINE, boolean.class));
        } catch (Throwable absent) {
            return null;
        }
    }

    private static MethodHandle shaderStatic(String name, MethodType type) {
        Class<?> shaders = resolve("me.cortex.voxy.client.compat.create.DistantShaders");
        if (shaders == null) return null;
        try {
            return MethodHandles.publicLookup().findStatic(shaders, name, type);
        } catch (Throwable absent) {
            return null;
        }
    }

    private static Method shaderBind() {
        Class<?> shader = resolve("me.cortex.voxy.client.core.gl.shader.Shader");
        if (shader == null) return null;
        try {
            return shader.getMethod("bind");
        } catch (Throwable absent) {
            return null;
        }
    }
}
