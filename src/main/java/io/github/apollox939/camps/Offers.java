package io.github.apollox939.camps;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Camps offered with /camp-transfer, waiting for the other player's answer: one for each player at a time. */
final class Offers {
    static final long LASTS_MS = 60_000;

    record Offer(UUID from, int camp, long until) {}

    private final Map<UUID, Offer> waiting = new HashMap<>();

    /** Offers a camp to a player. False if they still have another offer to answer. */
    boolean make(UUID to, UUID from, int camp, long now) {
        Offer o = waiting.get(to);
        if (o != null && now <= o.until) return false;
        waiting.put(to, new Offer(from, camp, now + LASTS_MS));
        return true;
    }

    /** The offer a player is answering, which is then gone. Null if there's none, or it's too late. */
    Offer take(UUID to, long now) {
        Offer o = waiting.remove(to);
        return o == null || now > o.until ? null : o;
    }
}
