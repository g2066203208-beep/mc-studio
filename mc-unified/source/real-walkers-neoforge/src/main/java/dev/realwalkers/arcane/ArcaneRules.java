package dev.realwalkers.arcane;

/** Element and rune are independent gameplay axes. No per-spell item registry. */
public final class ArcaneRules {
    public static final int CHARGE_TICKS=12, RECOVERY_TICKS=12, MAX_MANA=100;
    public enum Element {
        FIRE("火",0xffff7647), WATER("水",0xff53baf1), WIND("风",0xffa6e3c4),
        EARTH("土",0xffca9b63), LIGHT("光",0xffffdc8a), SHADOW("暗",0xffad91e6);
        public final String label; public final int color;
        Element(String label,int color){this.label=label;this.color=color;}
    }
    public enum Rune {
        BOLT("投射",8), SHIELD("护盾",12), CHAIN("连锁",16), FIELD("领域",20), BURST("爆发",14);
        public final String label; public final int cost;
        Rune(String label,int cost){this.label=label;this.cost=cost;}
    }
    public record Spell(Element element,Rune rune) {
        public String name(){return element.label+" · "+rune.label;}
        public int cost(){return rune.cost;}
    }
    public static boolean valid(int e,int r){return e>=0 && e<Element.values().length && r>=0 && r<Rune.values().length;}
    public static Spell select(int e,int r){if(!valid(e,r))throw new IllegalArgumentException("Invalid arcane axes");return new Spell(Element.values()[e],Rune.values()[r]);}
    private ArcaneRules(){}
}
