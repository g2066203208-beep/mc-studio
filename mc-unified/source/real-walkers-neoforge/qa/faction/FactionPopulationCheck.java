package dev.realwalkers;

import java.util.Map;
import java.util.UUID;

public final class FactionPopulationCheck {
    public static void main(String[] args) {
        var saved = new FactionPopulationLedger();
        var npc = new UUID(0, 1);
        var other = new UUID(0, 2);
        verify(saved.observe(npc, "village"), "first join");
        verify(!saved.observe(npc, "village"), "duplicate join");
        verify(!saved.depart(npc, false), "chunk unload/dimension change");
        verify(saved.observe(other, "village"), "second distinct identity");
        verify(saved.countSnapshot().equals(Map.of("village", 2)), "unloaded member counted");
        var reload = new FactionPopulationLedger();
        saved.memberSnapshot().forEach(reload::observe);
        verify(reload.countSnapshot().equals(saved.countSnapshot()), "reload map");
        verify(reload.observe(npc, "mechanical"), "faction reassignment");
        verify(reload.countSnapshot().equals(Map.of("village", 1, "mechanical", 1)), "reassignment counts");
        verify(reload.depart(npc, true), "permanent death/deletion");
        verify(!reload.depart(npc, true), "repeat departure makes no change");
        verify(reload.observe(npc, "mechanical"), "same UUID revival registered");
        verify(!reload.observe(npc, "mechanical"), "same revival UUID cannot double-count");
        verify(reload.observe(npc, ""), "leave faction");
        verify(reload.countSnapshot().equals(Map.of("village", 1)), "only faction citizens counted");
        System.out.println("Godone census identity, reload, unload, reassignment, death and revival checks passed");
    }

    private static void verify(boolean condition, String scenario) {
        if (!condition) throw new AssertionError(scenario);
    }
}
