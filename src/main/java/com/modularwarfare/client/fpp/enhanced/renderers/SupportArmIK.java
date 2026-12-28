package com.modularwarfare.client.fpp.enhanced.renderers;

import com.modularwarfare.client.fpp.basic.configs.AttachmentRenderConfig.GripPose;
import com.modularwarfare.client.fpp.enhanced.configs.GunEnhancedRenderConfig.SupportArm;
import com.modularwarfare.client.fpp.enhanced.configs.EnhancedRenderConfig.Animation;
import mchhui.hegltf.DataMesh;
import mchhui.hegltf.DataNode;
import mchhui.hegltf.GltfRenderModel;
import mchhui.hegltf.GltfRenderModel.NodeState;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.Objects;

/** Two-bone support arm, evaluated after animation and sprint contact, before skinning.
 * All calculations use model space. A binding owns its scratch and never edits the GLB. */
final class SupportArmIK {
    private static final float EPS = 1e-6f;
    private final GltfRenderModel gun, grip;
    private final SupportArm arm;
    private final GripPose pose;
    private final String item, guard, binding;
    private final Matrix4f wristOffset;
    private final ArrayList<Link> links = new ArrayList<>();

    private static final class Link {
        final String name;
        final Link parent;
        final Quaternionf finger;
        final Matrix4f result = new Matrix4f();
        final Matrix4f delta = new Matrix4f();
        Link(String name, Link parent, float[] target) {
            this.name = name;
            this.parent = parent;
            finger = target == null ? null : rotation(target);
        }
    }

    private static Quaternionf rotation(float[] q) {
        return new Quaternionf(q[0], q[1], q[2], q[3]).normalize();
    }

    private static boolean quaternion(float[] q) {
        if (q == null || q.length != 4) return false;
        float n = 0;
        for (float f : q) n += f * f;
        return n > 0.98f && n < 1.02f;
    }

    private static boolean vector(org.lwjgl.util.vector.Vector3f v) {
        return v != null && Float.isFinite(v.x) && Float.isFinite(v.y) && Float.isFinite(v.z);
    }

    private static boolean valid(Matrix4f m) {
        float d = m.determinant3x3();
        return d > 1e-12f && Float.isFinite(d) && Float.isFinite(m.m30())
                && Float.isFinite(m.m31()) && Float.isFinite(m.m32());
    }

    private static boolean skinned(DataNode n) {
        if (n != null) for (DataMesh mesh : n.meshes.values()) {
            if (mesh != null && mesh.skin && !mesh.proxy) return true;
        }
        return false;
    }

    static SupportArmIK bind(GltfRenderModel gun, SupportArm arm, GripPose pose,
            GltfRenderModel grip, String item, String guard, String binding, Matrix4f contact) {
        if (arm.profile.trim().isEmpty() || arm.upper == null || arm.forearm == null || arm.hand == null
                || arm.fingers == null || arm.fingers.length == 0 || pose.fingers == null
                || pose.fingers.size() != arm.fingers.length || !vector(arm.rest) || !vector(pose.wrist)
                || !quaternion(pose.orientation) || !valid(contact)
                || !(arm.fadeStart >= 0f && arm.fadeEnd > arm.fadeStart && Float.isFinite(arm.fadeEnd)
                && arm.shoulderTravel >= 0f && Float.isFinite(arm.shoulderTravel)
                && arm.bendReserve >= 0f && Float.isFinite(arm.bendReserve)
                && arm.rollShare >= 0f && arm.rollShare <= 1f)) return null;

        java.util.Map<String, DataNode> nodes = gun.geoModel.nodes;
        if (!skinned(nodes.get(arm.mesh)) || !nodes.containsKey(arm.reference)
                || !nodes.containsKey(binding) || !gun.geoModel.joints.contains(arm.upper)
                || !gun.geoModel.joints.contains(arm.forearm) || !gun.geoModel.joints.contains(arm.hand)
                || !nodes.containsKey(arm.forearm) || !nodes.containsKey(arm.hand)
                || !arm.upper.equals(nodes.get(arm.forearm).parent)
                || !arm.forearm.equals(nodes.get(arm.hand).parent)) return null;
        HashSet<String> digits = new HashSet<>();
        for (String key : arm.fingers) {
            if (key == null || !digits.add(key) || !gun.geoModel.joints.contains(key)
                    || !quaternion(pose.fingers.get(key))) return null;
        }
        // Require complete finger paths back to this hand. Never address an unrelated branch.
        for (String key : digits) {
            DataNode n = nodes.get(key);
            int left = digits.size();
            while (n != null && left-- > 0 && digits.contains(n.name)) n = nodes.get(n.parent);
            if (n == null || !arm.hand.equals(n.name)) return null;
        }
        SupportArmIK rig = new SupportArmIK(gun, arm, pose, grip, item, guard, binding, contact);
        HashSet<String> visited = new HashSet<>();
        if (!rig.collect(arm.upper, null, visited) || !visited.containsAll(digits)
                || visited.contains(binding) || visited.contains(arm.reference)) return null;
        return rig;
    }

    private SupportArmIK(GltfRenderModel gun, SupportArm arm, GripPose pose, GltfRenderModel grip,
            String item, String guard, String binding, Matrix4f contact) {
        this.gun = gun;
        this.arm = arm;
        this.pose = pose;
        this.grip = grip;
        this.item = item;
        this.guard = guard;
        this.binding = binding;
        wristOffset = contact.translate(pose.wrist.x, pose.wrist.y, pose.wrist.z)
                .rotate(rotation(pose.orientation));
    }

    private boolean collect(String name, Link parent, HashSet<String> seen) {
        DataNode node = gun.geoModel.nodes.get(name);
        if (node == null || !seen.add(name)) return false;
        Link link = new Link(name, parent, pose.fingers.get(name));
        links.add(link);
        for (String child : node.childlist) if (!collect(child, link, seen)) return false;
        return true;
    }

    boolean matches(GltfRenderModel gun, SupportArm arm, GripPose pose, GltfRenderModel grip,
            String item, String guard) {
        return gun == this.gun && arm == this.arm && pose == this.pose && grip == this.grip
                && Objects.equals(item, this.item) && Objects.equals(guard, this.guard);
    }

    private final Vector3f shoulder = new Vector3f(), elbow = new Vector3f(), wrist = new Vector3f();
    private final Vector3f newShoulder = new Vector3f(), newElbow = new Vector3f(), target = new Vector3f();
    private final Vector3f axis = new Vector3f(), pole = new Vector3f(), upper = new Vector3f(), lower = new Vector3f();
    private final Vector3f tmp = new Vector3f(), point = new Vector3f();
    private final Quaternionf upperTurn = new Quaternionf(), lowerTurn = new Quaternionf(), wristTurn = new Quaternionf();
    private final Quaternionf q = new Quaternionf(), r = new Quaternionf();
    private final Matrix4f mat = new Matrix4f(), correction = new Matrix4f();

    private static void around(Matrix4f m, Vector3f to, Quaternionf rotation, Vector3f from) {
        m.translation(to).rotate(rotation).translate(-from.x, -from.y, -from.z);
    }

    private static float smooth(float t) {
        t = Math.max(0f, Math.min(1f, t));
        return t * t * (3f - 2f * t);
    }

    // The pose cache already includes all three sample times and layer weights.
    // Two actions can reuse the same source frame with different grip settings.
    private Animation cachedClip;
    private Object clipKey = this;

    Object poseKey(Animation clip) {
        if (clip != cachedClip) {
            cachedClip = clip;
            clipKey = clip == null ? this : new Object();
        }
        return clipKey;
    }

    private static float layer(float base, Animation clip, double frame, float blend) {
        if (clip == null || !(blend > 0)) return base;
        return base + (clip.gripWeight(frame, base) - base) * Math.min(1f, blend);
    }

    void apply(GltfRenderModel model, Animation clip, double frame,
            Animation sprint, double sprintFrame, float sprintAlpha,
            Animation aim, double aimFrame, float aimAlpha) {
        if (model != gun) return;
        NodeState ref = gun.nodeStates.get(arm.reference), mount = gun.nodeStates.get(binding);
        if (ref == null || mount == null || !valid(ref.mat) || !valid(mount.mat)) return;
        for (int i = 0; i < links.size(); ++i) {
            Link link = links.get(i);
            NodeState state = gun.nodeStates.get(link.name);
            if (state == null || ((link.finger != null || link.name.equals(arm.upper)
                    || link.name.equals(arm.forearm) || link.name.equals(arm.hand)) && !valid(state.mat))) return;
        }
        Matrix4f hand = gun.nodeStates.get(arm.hand).mat;
        gun.nodeStates.get(arm.upper).mat.getTranslation(shoulder);
        gun.nodeStates.get(arm.forearm).mat.getTranslation(elbow);
        hand.getTranslation(wrist);
        // Evaluate release using the unmodified animation. No previous-frame feedback.
        ref.mat.invert(mat).transformPosition(wrist, tmp);
        float distance = tmp.sub(arm.rest.x, arm.rest.y, arm.rest.z).length();
        float weight = smooth((arm.fadeEnd - distance) / (arm.fadeEnd - arm.fadeStart));
        if (clip != null) weight = clip.gripWeight(frame, weight);
        weight = layer(weight, sprint, sprintFrame, sprintAlpha);
        weight = layer(weight, aim, aimFrame, aimAlpha);
        if (!(weight > 0)) return;
        mount.mat.mul(wristOffset, mat);
        if (!valid(mat)) return;
        mat.getTranslation(target);
        float a = elbow.sub(shoulder, upper).length();
        float b = wrist.sub(elbow, lower).length();
        float reach = shoulder.distance(target);
        if (!(a > EPS && b > EPS && reach > Math.abs(a - b) + EPS
                && reach < a + b + arm.shoulderTravel && arm.bendReserve < Math.min(a,b))) return;
        // Fade out at an impossible mount instead of snapping to an extended arm.
        weight *= smooth((a+b+arm.shoulderTravel-reach) / Math.max(EPS, arm.bendReserve * 0.5f));
        if (!(weight > 0)) return;
        wrist.lerp(target, weight, target);
        float length = target.sub(shoulder, axis).length();
        if (!(length > Math.abs(a-b)+EPS)) return;
        axis.div(length);
        float travel = Math.min(arm.shoulderTravel, Math.max(0f, length - (a+b-arm.bendReserve)));
        travel = Math.min(travel, arm.shoulderTravel * weight);
        newShoulder.set(shoulder).fma(travel, axis);
        length -= travel;
        if (length >= a + b) return;
        // Transport the original elbow plane along the swing. Absolute world up is
        // unstable when the weapon rolls during inspect or sprint.
        wrist.sub(shoulder, tmp);
        if (tmp.lengthSquared() < EPS*EPS) return;
        tmp.normalize();
        pole.set(upper).fma(-upper.dot(tmp), tmp);
        if (pole.lengthSquared() < EPS*EPS || tmp.dot(axis) < -0.9999f) return;
        q.rotationTo(tmp, axis).transform(pole.normalize());
        float along = (a*a - b*b + length*length) / (2f * length);
        float height = (float) Math.sqrt(Math.max(0f, a*a - along*along));
        newElbow.set(newShoulder).fma(along, axis).fma(height, pole);
        upperTurn.rotationTo(upper, newElbow.sub(newShoulder, tmp));
        lowerTurn.rotationTo(lower, target.sub(newElbow, tmp));
        tmp.normalize();
        hand.getUnnormalizedRotation(q).normalize();
        mat.getUnnormalizedRotation(r).normalize();
        q.slerp(r, weight, wristTurn).mul(q.conjugate()).normalize();

        // Share only the twist about elbow -> wrist. Keep the palm exactly on the grip.
        r.set(wristTurn).mul(q.set(lowerTurn).conjugate());
        float twist = r.x*tmp.x + r.y*tmp.y + r.z*tmp.z;
        if (r.w < 0f) twist = -twist;
        float angle = 2f * (float) Math.atan2(twist, Math.abs(r.w));
        angle = Math.max(-0.85f, Math.min(0.85f, angle * arm.rollShare));
        lowerTurn.premul(q.rotationAxis(angle, tmp));

        // Stage all transforms. Any invalid intermediate leaves the entire input untouched.
        for (int i = 0; i < links.size(); ++i) {
            Link link = links.get(i);
            Matrix4f original = gun.nodeStates.get(link.name).mat;
            if (link.name.equals(arm.upper)) around(link.delta, newShoulder, upperTurn, shoulder);
            else if (link.name.equals(arm.forearm)) around(link.delta, newElbow, lowerTurn, elbow);
            else if (link.name.equals(arm.hand)) around(link.delta, target, wristTurn, wrist);
            else {
                link.delta.set(link.parent.delta);
                if (link.finger != null) {
                    link.delta.mul(original, mat).getTranslation(point);
                    mat.getUnnormalizedRotation(q).normalize();
                    link.parent.result.getUnnormalizedRotation(r).normalize().mul(link.finger);
                    q.slerp(r, weight, r).mul(q.conjugate()).normalize();
                    around(correction, point, r, point);
                    link.delta.mulLocal(correction);
                }
            }
            if (!valid(link.delta)) return;
            link.delta.mul(original, link.result);
        }
        for (int i = 0; i < links.size(); ++i) {
            Link link = links.get(i);
            gun.nodeStates.get(link.name).mat.set(link.result);
        }
    }
}
