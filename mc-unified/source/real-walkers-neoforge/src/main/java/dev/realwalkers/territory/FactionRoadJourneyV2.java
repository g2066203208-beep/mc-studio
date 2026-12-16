package dev.realwalkers.territory;

import static dev.realwalkers.territory.FactionRoadMaterials.Tile;

/** Previous paved landscape signature, for exact-block migration only. */
final class FactionRoadJourneyV2 {
    public static final int FIRST=-48,END=240,LENGTH=END-FIRST;
    public static final int WATER_START=91,WATER_END=116;
    public static final int BRIDGE_START=87,BRIDGE_END=120,STONE_START=136,RED_START=199;
    private FactionRoadJourneyV2(){}
    public static int center(int s){
        if(s>=BRIDGE_START)return naturalCenter(BRIDGE_START);
        return naturalCenter(s);
    }
    private static int naturalCenter(int s){
        return (int)Math.round(4*Math.sin(s*.061)+2*Math.sin(s*.019+1));
    }
    public static boolean water(int s,int z){
        // Two gently ragged banks, signaled by a much deeper sand apron.
        int shift=(int)Math.round(2*Math.sin(z*.13)+Math.cos(z*.071));
        return Math.abs(z)<=26&&s>=WATER_START+shift&&s<=WATER_END+shift;
    }
    public static boolean sandApron(int s,int z,long seed){
        if(Math.abs(z)>22)return false;
        double wave=FactionRoadMaterials.blendNoise(s,z,11,seed);
        boolean west=s>59+(int)(13*wave)&&s<WATER_START+3;
        boolean east=s>WATER_END-3&&s<139+(int)(14*wave);
        return west||east;
    }
    public static Tile road(int s,int lane,int x,int z,long seed){
        int side=Math.abs(lane);
        if(s>=BRIDGE_START && s<=BRIDGE_END){
            if(side>FactionRoadGraph.HALF_WIDTH)return null;
            if(s==BRIDGE_START||s==BRIDGE_END)return Tile.SANDSTONE;
            return side==FactionRoadGraph.HALF_WIDTH?Tile.STRIPPED_SPRUCE:Tile.OAK_PLANKS;
        }
        if(s>=STONE_START){
            if(side>FactionRoadGraph.HALF_WIDTH)return null;
            if(s==STONE_START||s==RED_START)return Tile.ANDESITE;
            if(s>RED_START)return side==FactionRoadGraph.HALF_WIDTH?Tile.GRANITE:Tile.RED_BRICKS;
            return side==FactionRoadGraph.HALF_WIDTH?Tile.ANDESITE:Tile.STONE_BRICKS;
        }
        if(side>FactionRoadGraph.OUTER_HALF_WIDTH)return null;
        double n=FactionRoadMaterials.blendNoise(x,z,9,seed);
        double fleck=FactionRoadMaterials.blendNoise(x,z,4,seed^0x6d2b79f5L);
        if(s<0){
            double fade=(s+23)/22.0+(n-.5)*.6;
            if(fade>.75)return FactionRoadMaterials.naturalPlains(x,z,s,lane,seed);
            if(side>5&&n<.62)return null;
            if(fade>.43)return fleck<.56?Tile.GRAVEL:Tile.COARSE_DIRT;
            return side>=4&&n<.63?Tile.COBBLESTONE:fleck<.79?Tile.GRAVEL:Tile.ANDESITE;
        }
        if(s<BRIDGE_START){
            if(side>5){if(!sandApron(s,z-center(s),seed))return FactionRoadMaterials.naturalPlains(x,z,s,lane,seed);return null;}
            double sand=(s-53)/27.0+(n-.5)*.36+(side-.5)*.017;
            if(sand<.44)return FactionRoadMaterials.naturalPlains(x,z,s,lane,seed);
            if(sand<.65)return n<.55?Tile.COARSE_DIRT:Tile.SANDSTONE;
            return side>=4||fleck>.64?Tile.SAND:n<.48?Tile.SANDSTONE:Tile.SMOOTH_SANDSTONE;
        }
        // Short apron between bridge and the straight, full-width stone header.
        if(side>FactionRoadGraph.HALF_WIDTH)return null;
        return side>=4&&n>.64?Tile.SAND:Tile.SANDSTONE;
    }
}
