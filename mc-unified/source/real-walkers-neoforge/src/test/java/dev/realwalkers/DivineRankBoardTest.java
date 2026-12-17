package dev.realwalkers;

import java.util.*;
import java.util.function.Predicate;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;

public final class DivineRankBoardTest {
    private static final Set<String> REGISTERED = new HashSet<>(Set.of("a_challenger", "demon", "angel"));
    private static final Predicate<String> ACTUAL = REGISTERED::contains;

    public static void main(String[] args) {
        var board = new DivineRankBoard();
        check(board.ranked().isEmpty() && !board.eligible("d01"), "empty board");
        var scores = new HashMap<String, Long>();
        for (int i = 1; i <= 5; ++i) {
            var id = String.format(Locale.ROOT, "d%02d", i);
            REGISTERED.add(id);
            scores.put(id, 100L - i);
        }
        scores.put("demon", Long.MAX_VALUE);
        scores.put("angel", Long.MIN_VALUE);
        scores.put("fake", Long.MAX_VALUE);
        check(board.update(scores, ACTUAL), "initial update");
        check(board.ranked().size() == 6 && board.eligible("d05")
            && !board.eligible("demon") && !board.eligible("fake"), "exclude sealed and invented");
        check(board.ranked().getFirst().deityId().equals("angel") &&
            board.allRanked().getLast().deityId().equals("angel"), "chief fixed despite lowest score");
        scores.put("a_challenger", 95L);
        board.update(scores, ACTUAL);
        check(!board.eligible("a_challenger") && board.eligible("d05"), "tied outsider cannot displace");
        check(board.allRanked().size() == 7 && board.allRanked().get(5).deityId().equals("a_challenger"),
            "rank-seven challenger stays in gallery");
        check(!board.update(scores, ACTUAL), "unchanged snapshot");

        var payload = new CompoundTag();
        board.save(payload);
        var reloaded = new DivineRankBoard();
        reloaded.load(payload.copy(), ACTUAL);
        check(reloaded.ranked().equals(board.ranked()) && reloaded.eligible("d05"), "persist tie advantage");
        // Legacy top-32 hint: if an old main god retires, the old #7 was never a main incumbent.
        REGISTERED.add("ab_gallery");
        var legacy = payload.copy();
        var saved = legacy.getCompound("DivineRankBoard");
        var seventh = new CompoundTag();
        seventh.putString("Deity", "ab_gallery");
        seventh.putLong("Score", 95L);
        saved.getList("Scores", Tag.TAG_COMPOUND).add(seventh);
        saved.getList("Incumbents", Tag.TAG_COMPOUND).add(seventh);
        board.load(legacy, id -> ACTUAL.test(id) && !id.equals("d05"));
        check(board.eligible("a_challenger") && !board.eligible("ab_gallery"),
            "legacy incumbent hints never include old rank seven");
        scores.put("a_challenger", 96L);
        reloaded.update(scores, ACTUAL);
        check(reloaded.eligible("a_challenger") && !reloaded.eligible("d05"), "strict score displacement");
        check(reloaded.admittedWithoutSeat(id -> !id.equals("a_challenger")).equals(List.of("a_challenger")),
            "only unseated eligible challenger requires allocation");
        scores.put("d05", 96L);
        reloaded.update(scores, ACTUAL);
        check(!reloaded.eligible("d05"), "evicted deity is now challenger");
        reloaded.save(payload);
        board.load(payload.copy(), id -> ACTUAL.test(id) && !id.equals("a_challenger"));
        check(board.eligible("d05") && !board.eligible("a_challenger"), "reload revalidates retired IDs");
        scores.remove("d01");
        reloaded.update(scores, ACTUAL);
        check(reloaded.ranked().size() == 6 && reloaded.eligible("d05"), "inactive member leaves vacancy");
        reloaded.update(Map.of("d01", Long.MIN_VALUE, "d02", Long.MAX_VALUE), ACTUAL);
        check(reloaded.ranked().getFirst().deityId().equals("d02"), "extreme scores sort without overflow");
        scores.remove("angel");
        reloaded.update(scores, ACTUAL);
        check(reloaded.ranked().size() == 5 && !reloaded.eligible("angel"), "absent chief chair stays empty");
        reloaded.load(new CompoundTag(), ACTUAL);
        check(reloaded.ranked().isEmpty(), "legacy load clears stale board");
        System.out.println("DivineRankBoardTest PASS");
    }

    private static void check(boolean pass, String condition) {
        if (!pass) throw new AssertionError(condition);
    }
}
