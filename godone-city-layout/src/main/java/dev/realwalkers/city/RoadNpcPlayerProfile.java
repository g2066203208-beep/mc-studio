package dev.realwalkers.city;

/** Godone's own authored NPC identity presets; appearance is metadata, never inferred from pixels. */
public record RoadNpcPlayerProfile(String name, String skinPath, Sex sex) {
    public enum Sex { MALE, FEMALE }
    public static final byte AUTO=0, FEMALE=1, MALE=2;
    private static final RoadNpcPlayerProfile[] BUILTIN={
        new RoadNpcPlayerProfile("Kai","textures/entity/player/wide/kai.png",Sex.MALE),
        new RoadNpcPlayerProfile("Noor","textures/entity/player/wide/noor.png",Sex.FEMALE),
        new RoadNpcPlayerProfile("Steve","textures/entity/player/wide/steve.png",Sex.MALE),
        new RoadNpcPlayerProfile("Zuri","textures/entity/player/wide/zuri.png",Sex.FEMALE)
    };
    public static RoadNpcPlayerProfile at(int index){return BUILTIN[Math.floorMod(index,BUILTIN.length)];}
    public Sex resolveSex(byte override){
        return switch(normalize(override)){case FEMALE->Sex.FEMALE;case MALE->Sex.MALE;default->sex;};
    }
    public static byte normalize(byte input){return input==FEMALE||input==MALE?input:AUTO;}
}
