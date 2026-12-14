package dev.realwalkers.skins;

import java.util.List;
import java.util.stream.IntStream;

public final class NpcStagedSkinCatalogCheck {
    public static void main(String[] args) {
        String staged = "a".repeat(64) + "\twide\tawaiting-live-npc-verification";
        String approved = staged.replace("awaiting-live-npc-verification", "eye-animation-verified");
        if (NpcSkinCatalog.decodeStagedQa(List.of(staged)).size() != 1) throw new AssertionError("QA entry lost");
        reject(() -> NpcSkinCatalog.decode(List.of(staged)));
        reject(() -> NpcSkinCatalog.decodeStagedQa(List.of(approved)));
        reject(() -> NpcSkinCatalog.decodeStagedQa(List.of(staged, staged)));
        var tooMany = IntStream.range(1,10).mapToObj(i -> String.format("%064x\tslim\tawaiting-live-npc-verification",i)).toList();
        reject(() -> NpcSkinCatalog.decodeStagedQa(tooMany));
        System.out.println("Godone qualified/staged separation, duplicate and eight-profile cap passed");
    }

    private static void reject(Runnable action) {
        try { action.run(); } catch (IllegalArgumentException expected) { return; }
        throw new AssertionError("invalid catalog accepted");
    }
}
