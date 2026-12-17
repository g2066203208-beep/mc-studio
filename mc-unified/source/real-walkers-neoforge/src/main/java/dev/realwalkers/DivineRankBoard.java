package dev.realwalkers;

import java.util.*;
import java.util.function.Predicate;
import java.util.regex.Pattern;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;

/** Ordered council admission, independent of the permanent floor plan. Server thread only. */
public final class DivineRankBoard {
    public static final int LIMIT = DivineGallery.SPEAKER_RANKS;
    private static final String KEY = "DivineRankBoard";
    private static final String CHIEF = "angel";
    private static final String SEALED = "demon";
    private static final Pattern ID = Pattern.compile("[a-z][a-z0-9_-]{0,40}");

    public record Entry(String deityId, long score) {}

    private Map<String, Long> activeScores = Map.of();
    private List<Entry> top = List.of();
    private List<Entry> all = List.of();
    private Set<String> topIds = Set.of();

    /** Only pass a complete snapshot of active gods from the authoritative game system.
     * Missing entries are inactive, and scores are not inferred from proxy, seat or faction.
     * Equal scores never allow outsiders to displace existing eligible gods. */
    public boolean update(Map<String, Long> activeActualScores, Predicate<String> authorizedActualDeity) {
        Objects.requireNonNull(activeActualScores, "activeActualScores");
        Objects.requireNonNull(authorizedActualDeity, "authorizedActualDeity");
        var clean = new TreeMap<String, Long>();
        activeActualScores.forEach((id, score) -> {
            if (score != null && authorized(id, authorizedActualDeity)) clean.put(id, score);
        });
        var next = select(clean, top.stream().map(Entry::deityId).toList());
        boolean changed = !activeScores.equals(clean) || !next.equals(all);
        if (changed) install(clean, next);
        return changed;
    }

    /** Active Angel chief first, followed by up to seven other main-table gods. */
    public List<Entry> ranked() { return top; }

    /** All active gods, including ranked gallery participants at index 8 and beyond. */
    public List<Entry> allRanked() { return all; }

    public boolean eligible(String deityId) { return deityId != null && topIds.contains(deityId); }

    /** Vacancy assignment must happen only after ranking and may not renumber existing offices.
     * This returns only admitted gods without a permanent seat to allocate in ranked order. */
    public List<String> admittedWithoutSeat(Predicate<String> hasPermanentSeat) {
        Objects.requireNonNull(hasPermanentSeat, "hasPermanentSeat");
        return top.stream().map(Entry::deityId).filter(hasPermanentSeat.negate()).toList();
    }

    public void save(CompoundTag parent) {
        var board = new CompoundTag();
        var scores = new ListTag();
        new TreeMap<>(activeScores).forEach((id, score) -> {
            var row = new CompoundTag();
            row.putString("Deity", id);
            row.putLong("Score", score);
            scores.add(row);
        });
        board.put("Scores", scores);
        var incumbents = new ListTag();
        for (Entry entry : top) {
            var row = new CompoundTag();
            row.putString("Deity", entry.deityId());
            incumbents.add(row);
        }
        board.put("Incumbents", incumbents);
        parent.put(KEY, board);
    }

    /** Revalidates stored IDs against the current registered deity source.
     * A missing legacy record starts empty; the caller may then apply an actual score snapshot. */
    public void load(CompoundTag parent, Predicate<String> authorizedActualDeity) {
        Objects.requireNonNull(authorizedActualDeity, "authorizedActualDeity");
        var board = parent.getCompound(KEY);
        var loaded = new TreeMap<String, Long>();
        for (var raw : board.getList("Scores", Tag.TAG_COMPOUND)) {
            var row = (CompoundTag) raw;
            String id = row.getString("Deity");
            if (row.contains("Score", Tag.TAG_LONG) && authorized(id, authorizedActualDeity))
                loaded.putIfAbsent(id, row.getLong("Score"));
        }
        var incumbents = new LinkedHashSet<String>();
        int oldRank = 0;
        for (var raw : board.getList("Incumbents", Tag.TAG_COMPOUND)) {
            if (oldRank++ >= LIMIT) break;
            String id = ((CompoundTag) raw).getString("Deity");
            if (loaded.containsKey(id)) incumbents.add(id);
        }
        install(loaded, select(loaded, incumbents));
    }

    private static boolean authorized(String id, Predicate<String> source) {
        return id != null && !SEALED.equals(id) && ID.matcher(id).matches() && source.test(id);
    }

    private static List<Entry> select(Map<String, Long> scores, Iterable<String> prior) {
        var admitted = new HashMap<String, Integer>();
        for (String id : prior) admitted.put(id, admitted.size());
        Comparator<Entry> order = Comparator.comparingLong(Entry::score).reversed()
            .thenComparingInt(entry -> admitted.getOrDefault(entry.deityId(), LIMIT))
            .thenComparing(Entry::deityId);
        return scores.entrySet().stream().map(row -> new Entry(row.getKey(), row.getValue()))
            .sorted(order).toList();
    }

    private void install(Map<String, Long> scores, List<Entry> selected) {
        activeScores = Map.copyOf(scores);
        all = List.copyOf(selected);
        var members = new ArrayList<Entry>(LIMIT);
        all.stream().filter(entry -> CHIEF.equals(entry.deityId())).findFirst().ifPresent(members::add);
        all.stream().filter(entry -> !CHIEF.equals(entry.deityId())).limit(LIMIT - 1L).forEach(members::add);
        top = List.copyOf(members);
        var ids = new HashSet<String>();
        for (Entry entry : top) ids.add(entry.deityId());
        topIds = Set.copyOf(ids);
    }
}
