package com.modularwarfare.client.fpp.enhanced.belt;

/** Visual history for one holder, shared by all views and independent of model reloads. */
public final class BeltFeed {
    private final String[] weapon = new String[9];
    private final int[] links = new int[9];
    private final int[] rounds = new int[9];
    private final int[] startRounds = new int[9];

    public boolean tracked(int slot) {
        return weapon[slot] != null;
    }

    public void clear(int slot) {
        weapon[slot] = null;
        links[slot] = 0;
    }

    public int count(int slot, String id) {
        if (id == null || !id.equals(weapon[slot])) return 0;
        // Local predictions may be corrected by the server mid-burst. A
        // correction only retracts the unconfirmed part of this box's strip.
        if (startRounds[slot] >= 0)
            return Math.min(links[slot], Math.max(0, startRounds[slot] - rounds[slot]));
        return links[slot];
    }

    // Only a successful shot adds a link. An inventory update, even a large
    // decrease, cannot manufacture links for a partly used box.
    public void shot(int slot, String id, int remaining, boolean local) {
        observe(slot, id, remaining);
        if (!tracked(slot)) startRounds[slot] = local ? remaining : -1;
        weapon[slot] = id;
        // Local triggerShoot precedes consumeShot. Remote FIRE events may
        // arrive on either side of their equipment update.
        rounds[slot] = local ? Math.max(0, remaining - 1) : remaining;
        if (links[slot] < 256) links[slot]++;
    }

    /** Also handle equipment sync for observers that do not receive the local reload event. */
    public void observe(int slot, String id, int remaining) {
        if (weapon[slot] == null) return;
        int ceiling = startRounds[slot] < 0 ? rounds[slot] : startRounds[slot];
        if (!weapon[slot].equals(id) || remaining < 0 || remaining > ceiling) clear(slot);
        else rounds[slot] = remaining;
    }
}
