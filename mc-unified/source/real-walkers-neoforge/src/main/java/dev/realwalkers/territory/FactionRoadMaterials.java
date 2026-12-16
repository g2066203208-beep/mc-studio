package dev.realwalkers.territory;

/** Versioned, deterministic source of all four full-height Godone road palettes. */
public final class FactionRoadMaterials {
    public enum Style { EARTH, SAND, TIMBER, STONE }
    public enum Tile { PACKED_MUD, COARSE_DIRT, ROOTED_DIRT, SAND, SANDSTONE, SMOOTH_SANDSTONE,
        OAK_PLANKS, SPRUCE_PLANKS, STRIPPED_SPRUCE, STONE_BRICKS, ANDESITE, COBBLESTONE }
    public static final int SHOWCASE_START=96, SHOWCASE_LENGTH=80;
    private static final int[] SEAM={0,-2,-4,-2,0,2,4};
    private static final Style[] STYLES=Style.values();
    private FactionRoadMaterials(){}
    private static Style style(int station,int lane,boolean showcase,int profile,int length) {
        int shift=SEAM[Math.max(0,Math.min(6,lane+3))];
        if(station+shift<24||station+shift>=length-24)return Style.EARTH;
        if(!showcase) return switch(Math.floorMod(profile,8)){
            case 0->Style.SAND;case 1->Style.TIMBER;case 2,3->Style.STONE;default->Style.EARTH;
        };
        int u=station-SHOWCASE_START+shift;
        return STYLES[Math.min(3,Math.max(0,Math.floorDiv(u,20)))];
    }
    public static Tile surface(int station,int lane,boolean showcase,int profile,int length){
        var style=style(station,lane,showcase,profile,length);
        int n=Math.floorMod((Math.floorDiv(station,3)*1597334677) ^
                   (Math.floorDiv(lane+3,2)*10395331) ^ profile,13);
        boolean shoulder=Math.abs(lane)==3;
        int section=Math.floorMod(station-SHOWCASE_START+SEAM[Math.max(0,Math.min(6,lane+3))],20);
        boolean seam=showcase&&station>=SHOWCASE_START+15&&station<=SHOWCASE_START+66&&(section<2||section>=18);
        return switch(style){
            case EARTH->shoulder||seam?Tile.COARSE_DIRT:n<3?Tile.ROOTED_DIRT:Tile.PACKED_MUD;
            case SAND->shoulder||seam?Tile.SANDSTONE:n<4?Tile.SAND:Tile.SMOOTH_SANDSTONE;
            case TIMBER->shoulder?Tile.STRIPPED_SPRUCE:seam||n<3?Tile.SPRUCE_PLANKS:Tile.OAK_PLANKS;
            case STONE->shoulder||seam?Tile.ANDESITE:n<3?Tile.COBBLESTONE:Tile.STONE_BRICKS;
        };
    }
}
