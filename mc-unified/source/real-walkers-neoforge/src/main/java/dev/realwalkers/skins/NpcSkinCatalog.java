package dev.realwalkers.skins;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.SplittableRandom;
import java.util.UUID;
import java.util.regex.Pattern;

/** A local, explicitly qualified catalog. Identity is a decoded pixel digest, not a filename. */
public final class NpcSkinCatalog {
    private static final Pattern DIGEST = Pattern.compile("[0-9a-f]{64}");
    private NpcSkinCatalog() {}

    public record Skin(String digest, boolean slim) {
        public String key() { return digest + (slim ? ":slim" : ":wide"); }
    }

    public static List<Skin> decode(List<String> rows) {
        return parse(rows, "eye-animation-verified", 16_384);
    }

    static List<Skin> decodeSourceReviewed(List<String> rows) {
        return parse(rows, "source-reviewed", 16_384);
    }

    static List<Skin> decodeStagedQa(List<String> rows) {
        return parse(rows, "awaiting-live-npc-verification", 8);
    }

    private static List<Skin> parse(List<String> rows, String status, int max) {
        if (rows.size() > max) throw new IllegalArgumentException("skin catalog size");
        var ids = new HashSet<String>();
        var entries = new ArrayList<Skin>();
        for (String row : rows) {
            if (row.isBlank() || row.startsWith("#")) continue;
            String[] columns = row.split("\t", -1);
            if (columns.length != 3 || !validDigest(columns[0])
                || !Set.of("wide", "slim").contains(columns[1]) || !status.equals(columns[2])
                || !ids.add(columns[0])) throw new IllegalArgumentException("unverified or duplicate skin entry");
            entries.add(new Skin(columns[0], columns[1].equals("slim")));
        }
        entries.sort(java.util.Comparator.comparing(Skin::digest));
        return List.copyOf(entries);
    }

    public static boolean validDigest(String digest) { return DIGEST.matcher(digest).matches(); }

    public static Skin choose(List<Skin> sorted, Set<String> reservedDigests, UUID npc, long worldSeed) {
        var random = new SplittableRandom(worldSeed ^ npc.getMostSignificantBits() ^ Long.rotateLeft(npc.getLeastSignificantBits(), 19));
        Skin selected = null;
        int unused = 0;
        for (Skin skin : sorted) {
            if (!reservedDigests.contains(skin.digest()) && random.nextInt(++unused) == 0) selected = skin;
        }
        return selected;  // exhaust rather than automatically create duplicate identities
    }
}
