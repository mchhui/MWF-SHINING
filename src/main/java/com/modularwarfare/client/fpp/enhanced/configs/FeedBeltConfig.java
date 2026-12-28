package com.modularwarfare.client.fpp.enhanced.configs;

import java.util.HashSet;

/** The incoming, animated belt belongs to the box even when all pockets are empty. */
public final class FeedBeltConfig {
    public HashSet<String> links = new HashSet<>();
    public float advanceStartFrame, advanceEndFrame;

    // Ammo was already debited. Retain the trailing cartridge on its moving
    // socket until the one-pitch wrap, when slot 1 becomes slot 0 again.
    public int renderCount(int remaining, float frame) {
        if (frame >= advanceStartFrame && frame < advanceEndFrame && remaining > 0)
            return remaining + 1;
        return remaining;
    }
}
