package dev.realwalkers;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Pattern;

/** Server-thread identity accounting. Never an input to NPC perception or decisions. */
final class FactionPopulationLedger {
    private static final Pattern FACTION = Pattern.compile("[a-z][a-z0-9_]{0,23}");
    private final Map<UUID, String> members = new HashMap<>();
    private final Map<String, Integer> counts = new HashMap<>();

    boolean observe(UUID id, String faction) {
        if (!FACTION.matcher(faction).matches()) return remove(id);
        var previous = members.put(id, faction);
        if (faction.equals(previous)) return false;
        if (previous != null) decrement(previous);
        counts.merge(faction, 1, Integer::sum);
        return true;
    }

    boolean depart(UUID id, boolean permanent) {
        return permanent && remove(id);
    }

    private boolean remove(UUID id) {
        var old = members.remove(id);
        if (old == null) return false;
        decrement(old);
        return true;
    }

    private void decrement(String faction) {
        counts.computeIfPresent(faction, (key, count) -> count <= 1 ? null : count - 1);
    }

    Map<UUID, String> memberSnapshot() { return Map.copyOf(members); }
    Map<String, Integer> countSnapshot() { return Map.copyOf(counts); }
}
