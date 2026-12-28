package com.modularwarfare.client.fpp.enhanced.belt;

import org.joml.Matrix4f;
import org.joml.Vector3f;
import com.modularwarfare.client.fpp.enhanced.configs.BeltChainConfig;

/** One centre per link in a gravity-aligned, camera-relative frame. No GL or gameplay dependencies. */
final class BeltSolver {
    private static final float STEP = 1f / 120f;
    private static final int MAX_STEPS = 8;
    private final BeltChainConfig cfg;
    private final float pitch, cosBend, sinBend, angle;
    final Vector3f[] p;
    private final Vector3f[] swing, previous;
    private final Vector3f velocity = new Vector3f(), impulse = new Vector3f();
    final Matrix4f[] links;
    final Obstacle[] obstacles;
    private final Vector3f anchor = new Vector3f(), axis = new Vector3f(), delta = new Vector3f();
    private final Vector3f tangent = new Vector3f(), along = new Vector3f(), side = new Vector3f();
    private final Vector3f normal = new Vector3f(), point = new Vector3f(), travel = new Vector3f();
    private final Vector3f pin = new Vector3f(), guide = new Vector3f(), lastPin = new Vector3f();
    private float remainder, feed, fallSpeed;
    int size;

    /** Oriented boxes follow their animated nodes. Scaled-out props stop colliding. */
    static final class Obstacle {
        final Matrix4f local = new Matrix4f(), world = new Matrix4f();
        final Vector3f half = new Vector3f(), v = new Vector3f();
        BeltChainConfig.ContactFace face;
        boolean enabled;

        void set(Matrix4f root, Matrix4f node, BeltChainConfig.Box box, float radius) {
            world.set(root).mul(node).translate(box.center[0], box.center[1], box.center[2]);
            float det = world.determinant3x3();
            enabled = Float.isFinite(det) && Math.abs(det) > .01f;
            if (enabled) {
                face = box.contactFace;
                world.invertAffine(local);
                half.set(box.halfSize).add(radius, radius, radius);
            }
        }

        boolean project(Vector3f position) {
            if (!enabled) return false;
            local.transformPosition(position, v);
            float x = half.x - Math.abs(v.x), y = half.y - Math.abs(v.y), z = half.z - Math.abs(v.z);
            if (x <= 0 || y <= 0 || z <= 0) return false;
            switch (face) {
                case POS_X: v.x = half.x; break;
                case NEG_X: v.x = -half.x; break;
                case POS_Y: v.y = half.y; break;
                case NEG_Y: v.y = -half.y; break;
                case POS_Z: v.z = half.z; break;
                case NEG_Z: v.z = -half.z; break;
                default:
                    if (x <= y && x <= z) v.x = Math.copySign(half.x, v.x);
                    else if (y <= z) v.y = Math.copySign(half.y, v.y);
                    else v.z = Math.copySign(half.z, v.z);
            }
            world.transformPosition(v, position);
            return true;
        }
    }

    BeltSolver(BeltChainConfig c) {
        cfg = c;
        pitch = c.linkSpacing;
        double bend = Math.toRadians(c.physics.maxBendAngle);
        cosBend = (float)Math.cos(bend);
        sinBend = (float)Math.sin(bend);
        angle = (float)Math.toRadians(c.linkAngle);
        p = new Vector3f[c.maxLinks];
        previous = new Vector3f[c.maxLinks];
        swing = new Vector3f[c.maxLinks];
        links = new Matrix4f[c.maxLinks];
        for (int i = 0; i < p.length; i++) {
            p[i] = new Vector3f();
            previous[i] = new Vector3f();
            swing[i] = new Vector3f();
            links[i] = new Matrix4f();
        }
        obstacles = new Obstacle[c.boxes.length];
        for (int i = 0; i < obstacles.length; i++) obstacles[i] = new Obstacle();
    }

    void clear() {
        size = 0;
        feed = remainder = fallSpeed = 0;
    }

    // Spread the deflection from a box rim or latch over the approaching links.
    // A projection on the contact link alone can put a sharp corner in a taut strip.
    private void avoid(Vector3f start, Vector3f dir, int remaining) {
        int ahead = Math.min(4, remaining);
        for (int n = ahead; n > 0; --n) {
            point.set(start).fma(n * pitch, dir);
            boolean touched = false;
            for (Obstacle o : obstacles) touched |= o.project(point);
            if (!touched) continue;
            point.sub(start);
            if (point.lengthSquared() < 1e-10f) continue;
            point.normalize();
            if (point.dot(dir) > 0) dir.set(point);
        }
    }

    private void bend(Vector3f dir, Vector3f prior) {
        float dot = dir.dot(prior);
        if (dot >= cosBend) return;
        dir.fma(-dot, prior);
        if (dir.lengthSquared() < 1e-8f) {
            dir.set(Math.abs(prior.x) < .8f ? 1 : 0, 0, Math.abs(prior.x) < .8f ? 0 : 1);
            dir.fma(-dir.dot(prior), prior);
        }
        dir.normalize(sinBend).fma(cosBend, prior);
    }

    private void grow(int count) {
        for (int i = size; i < count; i++) {
            if (i < 2) swing[i].set(0, -1, 0);
            else swing[i].set(swing[i-1]);
            previous[i].set(swing[i]);
        }
        size = count;
    }

    /**
     * Verlet on unit pendulum directions, independent of the geometric projection below.
     * Projected contacts and bend corrections must never feed back as velocity along the tail.
     */
    private void stepSwing() {
        for (int i = 1; i < size; i++) {
            Vector3f d = swing[i];
            float arm = .085f + pitch * i * .42f;
            d.sub(previous[i], delta).mul(cfg.physics.damping);
            previous[i].set(d);
            d.add(delta).fma(-.55f / arm, impulse);
            d.y -= cfg.physics.gravity * STEP * STEP / arm;
            if (d.lengthSquared() < .01f) d.set(0,-1,0);
            else d.normalize();
        }
    }

    private void layout() {
        p[0].set(anchor);
        along.set(axis);
        for (int i = 1; i < size; i++) {
            // The guide extends over the lip of a box. Fade its influence over the last two pitches.
            float free = Math.min(1f, Math.max(0f, (i - cfg.guideLinks + 1) * .5f));
            axis.lerp(swing[i], free, tangent);
            if (tangent.lengthSquared() < .001f) tangent.set(along);
            else tangent.normalize();
            bend(tangent, along);
            Vector3f a = p[i-1], b = p[i];
            if (obstacles.length > 0) {
                // Keep only the outlet pinned. A moving prop may reach the very first joint.
                avoid(a, tangent, size - i);
                if (i > 1) bend(tangent, along);
            }
            b.set(a).fma(pitch, tangent);
            along.set(tangent);
        }
    }

    // Move the upper links along the existing curve. The first freed link follows
    // the second, instead of a rigid hook falling straight through the box.
    private void slideDown(float distance) {
        if (size == 1) {
            p[0].y -= distance;
            return;
        }
        while (distance > 0) {
            float step = Math.min(distance, pitch);
            distance -= step;
            p[0].lerp(p[1], step / pitch);
            for (int i = 1; i < size; i++) {
                if (i + 1 < size) p[i].lerp(p[i + 1], step / pitch, point);
                else point.set(p[i]).sub(0, step, 0);
                point.sub(p[i-1], tangent);
                if (tangent.lengthSquared() < 1e-10f) tangent.set(0,-1,0);
                else tangent.normalize();
                if (i > 1) bend(tangent, along);
                p[i].set(p[i-1]).fma(pitch, tangent);
                along.set(tangent);
            }
        }
    }

    void advance(int count, Vector3f origin, Vector3f direction, Vector3f axle, boolean attached, boolean slide, float dt) {
        count = Math.max(0, Math.min(count, p.length));
        if (count == 0) { clear(); return; }
        boolean grew = count > size;
        if (attached) {
            fallSpeed = 0;
            pin.set(axle);
            if (size == 0 || count < size || count > size + 3 || dt > .2f || origin.distanceSquared(anchor) > .36f) {
                clear();
                grow(count);
                anchor.set(origin);
                axis.set(direction);
                velocity.zero();
                layout();
                return;
            }
            if (count > size) {
                // Slide the repeating pattern one pitch out of the receiver instead of popping at the tip.
                feed = 1f;
                grow(count);
            }
        } else if (size == 0) return;
        dt = Math.min(MAX_STEPS * STEP, Math.max(0, dt));
        feed = Math.max(0f, feed - dt / .055f);
        remainder += dt;
        int steps = Math.min(MAX_STEPS, (int)(remainder / STEP));
        remainder -= steps * STEP;
        lastPin.set(anchor);
        guide.set(axis);
        for (int s = 1; s <= steps; s++) {
            if (attached) {
                float f = (float)s / steps;
                lastPin.lerp(origin, f, travel).sub(anchor);
                anchor.add(travel);
                guide.lerp(direction, f, axis);
                if (axis.lengthSquared() < 1e-8f) axis.set(direction);
                else axis.normalize();
                travel.sub(velocity, impulse);
                velocity.lerp(travel, .4f);
                if (impulse.lengthSquared() > .0004f) impulse.normalize(.02f);
                impulse.mul(.4f);
                stepSwing();
            } else if (slide) {
                fallSpeed += cfg.physics.gravity * STEP;
                slideDown(fallSpeed * STEP);
            } else {
                // Preserve the exit velocity at release, then fall out of view without re-pinning.
                if (velocity.lengthSquared() > .0025f) velocity.normalize(.05f);
                velocity.y -= cfg.physics.gravity * STEP * STEP;
                for (int i = 0; i < size; i++) p[i].add(velocity);
            }
        }
        // A shot may arrive between physics steps on a high refresh display.
        if (attached && (steps > 0 || grew)) layout();
    }

    /** Parallel transport the pin axis. Using world up here would flip a vertical link by 180 degrees. */
    void pose(Matrix4f inverseRoot, Vector3f origin, boolean attached) {
        side.set(pin);
        if (attached) origin.sub(anchor, travel);
        else travel.zero();
        for (int i = 0; i < size; i++) {
            if (size == 1) tangent.set(axis);
            else p[Math.min(size-1, i+1)].sub(p[Math.max(0, i-1)], tangent);
            if (tangent.lengthSquared() < 1e-9f) tangent.set(axis);
            else tangent.normalize();
            side.fma(-side.dot(tangent), tangent);
            if (side.lengthSquared() < 1e-8f) {
                side.set(0, 1, 0);
                if (Math.abs(tangent.y) > .9f) side.set(1, 0, 0);
                side.fma(-side.dot(tangent), tangent);
            }
            side.normalize();
            tangent.cross(side, normal);
            point.set(p[i]).add(travel).fma(-feed * pitch, tangent);
            links[i].set(side.x, side.y, side.z, 0, -tangent.x, -tangent.y, -tangent.z, 0,
                    normal.x, normal.y, normal.z, 0, point.x, point.y, point.z, 1).rotateX(angle).mulLocal(inverseRoot);
        }
    }
}
