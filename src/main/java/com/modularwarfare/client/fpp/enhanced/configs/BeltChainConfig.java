package com.modularwarfare.client.fpp.enhanced.configs;

/**
 * A strip of identical rigid links. Coordinates are GLB node-local metres.
 * +X is the pin axis, -Y is the direction of travel along the strip.
 */
public final class BeltChainConfig {
    public String exitNode, guideNode, linkModel;
    public float[] exitOffset = {0, 0, 0}, guideOffset = {0, -1, 0};
    public float linkSpacing, linkAngle;
    public int maxLinks = 100;
    public int guideLinks = 2;
    public String lengthSource = "consumedAmmo";
    public boolean replacesShells;
    public Physics physics = new Physics();
    public Box[] boxes = new Box[0];
    public Handoff[] handoffs = new Handoff[0];

    public static final class Physics {
        public float gravity = 9.81f, damping = .965f, maxBendAngle = 36f, radius = .01f;
    }

    public enum ContactFace { NEAREST, POS_X, NEG_X, POS_Y, NEG_Y, POS_Z, NEG_Z }

    public static final class Box {
        public String node;
        public float[] center = {0, 0, 0}, halfSize;
        /** Use a specific local face when a strip can only slide on one side of a prop. */
        public ContactFace contactFace = ContactFace.NEAREST;
    }

    /** Absolute, inclusive exported frames. Missing grip means release straight from the outlet. */
    public static final class Handoff {
        public float startFrame, gripFrame, releaseFrame, endFrame;
        public String gripNode;
        public float[] offset = {0, 0, 0};
        public float dropSeconds = .38f;
        public boolean slide;
    }

    public boolean countsShots() { return "shotsSinceReload".equals(lengthSource); }

    private static boolean xyz(float[] p) {
        return p != null && p.length == 3 && Float.isFinite(p[0]) && Float.isFinite(p[1]) && Float.isFinite(p[2]);
    }

    public boolean valid() {
        if (exitNode == null || linkModel == null || !xyz(exitOffset) || !xyz(guideOffset)
                || !(linkSpacing >= .001f && linkSpacing <= 1f) || !Float.isFinite(linkAngle)
                || maxLinks < 1 || maxLinks > 256 || guideLinks < 2 || guideLinks > 256
                || physics == null || boxes == null || handoffs == null
                || !(physics.gravity >= 0 && physics.gravity <= 100 && physics.damping >= 0 && physics.damping < 1
                     && physics.maxBendAngle > 0 && physics.maxBendAngle <= 120 && physics.radius >= 0 && physics.radius <= 1)
                || !(countsShots() || "consumedAmmo".equals(lengthSource) || "fixed".equals(lengthSource))) return false;
        for (Box b : boxes) {
            if (b == null || b.node == null || b.contactFace == null || !xyz(b.center) || !xyz(b.halfSize)
                    || b.halfSize[0] <= 0 || b.halfSize[1] <= 0 || b.halfSize[2] <= 0) return false;
        }
        float end = -1;
        for (Handoff h : handoffs) {
            if (h == null || !xyz(h.offset) || !(h.startFrame > end && h.startFrame <= h.releaseFrame
                    && h.releaseFrame <= h.endFrame && h.dropSeconds >= 0 && h.dropSeconds <= 3)
                    || h.gripNode != null && !(h.gripFrame >= h.startFrame && h.gripFrame <= h.releaseFrame)) return false;
            end = h.endFrame;
        }
        return true;
    }
}
