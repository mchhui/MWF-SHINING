package com.modularwarfare.client.fpp.enhanced.belt;

import com.modularwarfare.ModularWarfare;
import com.modularwarfare.client.fpp.enhanced.configs.BeltChainConfig;
import com.modularwarfare.client.fpp.enhanced.configs.GunEnhancedRenderConfig;
import com.modularwarfare.client.fpp.enhanced.models.ModelEnhancedGun;
import mchhui.hegltf.DataMesh;
import mchhui.hegltf.DataNode;
import mchhui.hegltf.GltfRenderModel;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import java.util.ArrayList;
import java.util.Set;

/** Per holder/view, never per GLB asset. Shadow, scope and colour passes share one simulation. */
public final class BeltLayer {
    private static long frame, now;
    private final GltfRenderModel owner;
    private final BeltChainConfig[] configs;
    private final ArrayList<Strip> strips = new ArrayList<>();
    private long updated = -1, lastTime;
    private int lastSlot = -1;
    private boolean replacesShells;
    public final Matrix4f root = new Matrix4f();
    private final Matrix4f inverse = new Matrix4f();

    public static void beginFrame(boolean paused) {
        if (!paused) {
            frame++;
            now = System.nanoTime();
        }
    }

    public static BeltLayer resolve(ModelEnhancedGun model, GunEnhancedRenderConfig config) {
        BeltChainConfig[] defs = config.beltChains;
        if (defs == null || defs.length == 0) return null;
        // ANIM_READY can still have no meshes. PROXY_READY meshes are deleted on GPU upload.
        if (!model.model.geoModel.isFullReady()) {
            model.beltLayer = null;
            return null;
        }
        BeltLayer cached = model.beltLayer;
        if (cached == null || cached.owner != model.model || cached.configs != defs) {
            cached = model.beltLayer = new BeltLayer(model.model, defs);
        }
        return cached.strips.isEmpty() ? null : cached;
    }

    private BeltLayer(GltfRenderModel model, BeltChainConfig[] definitions) {
        owner = model;
        configs = definitions;
        for (BeltChainConfig c : configs) {
            if (!usable(c)) {
                ModularWarfare.LOGGER.warn("Ignoring invalid belt or missing rigid link/socket: {}", c == null ? null : c.linkModel);
                continue;
            }
            strips.add(new Strip(c, owner.geoModel.nodes.get(c.linkModel)));
            replacesShells |= c.replacesShells;
        }
    }

    private boolean usable(BeltChainConfig c) {
        if (c == null || !c.valid() || !owner.geoModel.nodes.containsKey(c.exitNode)
                || c.guideNode != null && !owner.geoModel.nodes.containsKey(c.guideNode)) return false;
        DataNode link = owner.geoModel.nodes.get(c.linkModel);
        if (link == null || link.meshes.isEmpty()) return false;
        for (DataMesh mesh : link.meshes.values()) if (mesh.skin) return false;
        for (BeltChainConfig.Box box : c.boxes) if (!owner.geoModel.nodes.containsKey(box.node)) return false;
        for (BeltChainConfig.Handoff h : c.handoffs)
            if (h.gripNode != null && !owner.geoModel.nodes.containsKey(h.gripNode)) return false;
        return true;
    }

    public void excludeTemplates(Set<String> except) {
        for (Strip strip : strips) except.add(strip.config.linkModel);
    }

    public boolean replacesShells() { return replacesShells; }
    public boolean needsUpdate() { return updated != frame; }

    public void update(ModelEnhancedGun gun, int slot, float clipFrame, int original, int displayed, int shots) {
        if (!needsUpdate() || !root.isFinite() || Math.abs(root.determinant3x3()) < 1e-9f) return;
        float dt = (now - lastTime) * 1e-9f;
        boolean cut = lastSlot != slot || lastTime == 0 || dt > .25f || frame - updated > 8;
        updated = frame;
        lastSlot = slot;
        lastTime = now;
        root.invertAffine(inverse);
        for (Strip strip : strips) {
            if (cut) {
                strip.solver.clear();
                strip.time.clear();
            }
            strip.update(gun, root, inverse, clipFrame, original, displayed, shots, cut ? 0 : dt);
        }
    }

    public void draw() {
        for (int i = 0; i < strips.size(); i++) {
            Strip s = strips.get(i);
            owner.drawRigidCopies(s.mesh, s.solver.links, s.solver.size);
        }
    }

    private static final class Strip {
        final BeltChainConfig config;
        final DataMesh[] mesh;
        final BeltTimeline time;
        final BeltSolver solver;
        final Vector3f origin = new Vector3f(), direction = new Vector3f(), axle = new Vector3f(), grip = new Vector3f();

        Strip(BeltChainConfig c, DataNode template) {
            config = c;
            mesh = template.meshes.values().toArray(new DataMesh[0]);
            time = new BeltTimeline(c);
            solver = new BeltSolver(c);
        }

        void update(ModelEnhancedGun model, Matrix4f root, Matrix4f inverse, float frame, int old, int current, int shots, float dt) {
            time.update(frame, old, current, shots, dt);
            if (time.reset || time.count == 0) solver.clear();
            if (time.count == 0) return;
            Matrix4f socket = model.getGlobalTransform(config.exitNode);
            Matrix4f guide = config.guideNode == null ? socket : model.getGlobalTransform(config.guideNode);
            socket.transformPosition(origin.set(config.exitOffset));
            guide.transformPosition(direction.set(config.guideOffset)).sub(origin);
            if (time.grip > 0 && !time.detached) {
                Matrix4f hand = model.getGlobalTransform(time.active.gripNode);
                if (Math.abs(hand.determinant3x3()) > .01f)
                    origin.lerp(hand.transformPosition(grip.set(time.active.offset)), time.grip);
            }
            root.transformPosition(origin);
            root.transformDirection(direction);
            root.transformDirection(socket.transformDirection(axle.set(1, 0, 0)));
            if (direction.lengthSquared() < 1e-9f || axle.lengthSquared() < 1e-9f
                    || !direction.isFinite() || !axle.isFinite() || !origin.isFinite()) {
                solver.clear();
                return;
            }
            for (int i = 0; i < config.boxes.length; i++) {
                BeltChainConfig.Box box = config.boxes[i];
                solver.obstacles[i].set(root, model.getGlobalTransform(box.node), box, config.physics.radius);
            }
            solver.advance(time.count, origin, direction.normalize(), axle.normalize(), !time.detached,
                    time.detached && time.active.slide, dt);
            solver.pose(inverse, origin, !time.detached);
        }
    }
}
