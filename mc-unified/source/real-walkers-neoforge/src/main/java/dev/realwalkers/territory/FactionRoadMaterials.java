package dev.realwalkers.territory;

/** Versioned, deterministic source of all four full-height Godone road palettes. */
public final class FactionRoadMaterials {
    public enum Style { EARTH, SAND, TIMBER, STONE }
    public enum Tile { PACKED_MUD, COARSE_DIRT, ROOTED_DIRT, SAND, SANDSTONE, SMOOTH_SANDSTONE,
        OAK_PLANKS, SPRUCE_PLANKS, STRIPPED_SPRUCE, STONE_BRICKS, ANDESITE, COBBLESTONE, GRAVEL, RED_BRICKS, GRANITE }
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
    /**
     * Ordinary flat plains road. Falloff and low-frequency wear stay coherent across
     * chunk boundaries. The center has 11 uninterrupted full-block columns; only
     * shoulders may retain grass. Null means leave the original ground alone.
     */
    public static Tile naturalPlains(int x,int z,int station,int lane,long seed){
        int side=Math.abs(lane);
        if(side>FactionRoadGraph.OUTER_HALF_WIDTH)return null;
        double wear=noise(x,z,13,seed);
        double fine=noise(x,z,5,seed^0x2e6f702b6418f957L);
        if(side>FactionRoadGraph.HALF_WIDTH){
            double verge=noise(x,z,8,seed^0x45dcc0f7bde12931L);
            if(verge < (side==6?.40:.68))return null;
            return fine>.52?Tile.ROOTED_DIRT:Tile.COARSE_DIRT;
        }
        // Broad, interrupted wear patches. A mild tendency towards the wheel paths
        // is never enough on its own to make continuous stripes.
        double rut=Math.max(0,1-Math.abs(side-3)*.55)*.065;
        double earth=.76*wear+.24*fine+rut;
        if(earth>.48)return Tile.PACKED_MUD;
        if(earth<.29)return Tile.ROOTED_DIRT;
        return Tile.COARSE_DIRT;
    }
    static double blendNoise(int x,int z,int scale,long seed){return noise(x,z,scale,seed);}
    private static double noise(int x,int z,int scale,long seed){
        int gx=Math.floorDiv(x,scale),gz=Math.floorDiv(z,scale);
        double a=(double)Math.floorMod(x,scale)/scale,b=(double)Math.floorMod(z,scale)/scale;
        a=a*a*(3-2*a);b=b*b*(3-2*b);
        return mix(mix(random(gx,gz,seed),random(gx+1,gz,seed),a),
                   mix(random(gx,gz+1,seed),random(gx+1,gz+1,seed),a),b);
    }
    private static double mix(double a,double b,double w){return a+(b-a)*w;}
    private static double random(int x,int z,long seed){
        long k=seed^(x*0x9e3779b97f4a7c15L)^(z*0xc2b2ae3d27d4eb4fL);
        k=(k^(k>>>30))*0xbf58476d1ce4e5b9L;k=(k^(k>>>27))*0x94d049bb133111ebL;k^=k>>>31;
        return (k>>>11)*0x1.0p-53;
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
