package com.modularwarfare.client.fpp.enhanced.belt;

import com.modularwarfare.client.fpp.enhanced.configs.BeltChainConfig;
import com.modularwarfare.client.fpp.enhanced.configs.BeltChainConfig.Handoff;

/** Keeps the outgoing box independent of MWF's pending replacement, including skipped frames. */
final class BeltTimeline {
    private final BeltChainConfig cfg;
    private int oldCount;
    private float elapsed;
    Handoff active;
    boolean detached, reset;
    float grip;
    int count;

    BeltTimeline(BeltChainConfig config) {
        cfg = config;
    }

    void clear() {
        active = null;
        elapsed = 0;
        detached = false;
        count = 0;
    }

    void update(float frame, int original, int displayed, int shots, float dt) {
        if (cfg.countsShots()) original = displayed = shots;
        Handoff next = null;
        for (Handoff event : cfg.handoffs) {
            if (frame >= event.startFrame - .001f && frame <= event.endFrame + .001f) {
                next = event;
                break;
            }
        }
        reset = next != active && active != null;
        if (next != active) {
            active = next;
            oldCount = original;
            elapsed = 0;
            detached = false;
        }
        grip = 0;
        count = displayed;
        if (active != null) {
            count = oldCount;
            if (active.gripNode != null && frame >= active.gripFrame)
                grip = Math.min(1f, (frame - active.gripFrame) * .5f);
            if (frame >= active.releaseFrame) {
                if (detached) elapsed += dt;
                detached = true;
                if (elapsed >= active.dropSeconds) count = 0;
            } else if (detached) {
                // A clip restarted or was scrubbed backwards.
                detached = false;
                elapsed = 0;
                reset = true;
            }
        }
        if ("fixed".equals(cfg.lengthSource) && (!detached || active != null && elapsed < active.dropSeconds))
            count = cfg.maxLinks;
        count = Math.max(0, Math.min(cfg.maxLinks, count));
    }
}
