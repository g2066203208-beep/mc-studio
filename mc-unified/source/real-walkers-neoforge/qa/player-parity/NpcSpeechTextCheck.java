package dev.realwalkers.player;

public final class NpcSpeechTextCheck {
    private static void check(boolean value) {
        if (!value) throw new AssertionError();
    }
    public static void main(String[] args) {
        check(NpcSpeechText.normalize("  我在这里  ", 12).orElseThrow().equals("我在这里"));
        check(NpcSpeechText.normalize("你🐴", 2).isPresent());
        check(NpcSpeechText.normalize("你🐴", 1).isEmpty());
        check(NpcSpeechText.normalize("oops\n[NPC] fake", 32).isEmpty());
        check(NpcSpeechText.normalize("s\u202e", 32).isEmpty());
        check(NpcSpeechText.normalize(" ", 32).isEmpty());
        check(NpcSpeechText.normalize("s\ud800", 32).isEmpty());
        check(NpcSpeechText.normalize("s\u2028", 32).isEmpty());
        System.out.println("8 NPC speech fixtures passed");
    }
}
