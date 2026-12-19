package dev.realwalkers;

import java.util.Arrays;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/** Stable ancestry IDs. Neither faith nor settlement membership inherits from this roster. */
public enum CharacterLineage {
    UNSET("", "未设定"),
    MECHANICAL("mechanical", "制械核心"),
    WEREWOLF("werewolf", "狼人"),
    VAMPIRE("vampire", "吸血鬼"),
    BEASTFOLK("beastfolk", "兽裔"),
    CATFOLK("catfolk", "猫族"),
    RABBITFOLK("rabbitfolk", "兔人"),
    FAIRY("fairy", "小精灵"),
    ELF("elf", "精灵"),
    TREEFOLK("treefolk", "树人"),
    ORC("orc", "兽人"),
    DWARF("dwarf", "矮人"),
    GOBLIN("goblin", "哥布林"),
    GNOME("gnome", "侏儒"),
    OUTWORLDER("outworlder", "异乡人");

    private static final Map<String,CharacterLineage> BY_ID = Arrays.stream(values())
        .collect(Collectors.toUnmodifiableMap(CharacterLineage::id, Function.identity()));
    private final String id, title;
    CharacterLineage(String id,String title){this.id=id;this.title=title;}
    public String id(){return id;}
    public String title(){return title;}
    double bodyScale(){return switch(this){case FAIRY->.54;case GNOME->.73;case DWARF->.84;default->1;};}
    public static CharacterLineage byId(String id){return id==null?UNSET:BY_ID.getOrDefault(id,UNSET);}
}
