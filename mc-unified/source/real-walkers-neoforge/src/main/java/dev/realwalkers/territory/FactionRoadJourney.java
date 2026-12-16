package dev.realwalkers.territory;

import static dev.realwalkers.territory.FactionRoadMaterials.Tile;

/** Reusable, continuous plains-to-water-to-stone road profile. */
public final class FactionRoadJourney {
    public static final int FIRST=-48,END=240,LENGTH=END-FIRST;
    public static final int WATER_START=91,WATER_END=116;
    public static final int BRIDGE_START=87,BRIDGE_END=120,STONE_START=136,RED_START=199;
    private FactionRoadJourney(){}
    public static int center(int s){
        if(s>=BRIDGE_START)return naturalCenter(BRIDGE_START);
        return naturalCenter(s);
    }
    private static int naturalCenter(int s){
        return (int)Math.round(4*Math.sin(s*.061)+2*Math.sin(s*.019+1));
    }
    public static final int BANK_EXTENT=34;
    private static double channelCenter(int z){
        return 103.5+3.5*Math.sin(z*.095)+1.25*Math.sin(z*.20);
    }
    private static double halfWater(int z){
        double cap=Math.max(0,(Math.abs(z)-17)/16.0);
        return 11.5-7.5*cap*cap+1.0*Math.sin(z*.17+.7);
    }
    public static boolean water(int s,int z){
        return Math.abs(z)<=32&&Math.abs(s-channelCenter(z))<=halfWater(z);
    }
    public static boolean sandApron(int s,int z,long seed){
        if(Math.abs(z)>BANK_EXTENT)return false;
        double n=FactionRoadMaterials.blendNoise(s,z,7,seed);
        return Math.abs(s-channelCenter(z))<=halfWater(z)+1.1+3.2*n;
    }
    public static boolean meadow(int s,int lane,int x,int z,long seed){
        if(s>133||Math.abs(lane)<8||Math.abs(lane)>15)return false;
        return FactionRoadMaterials.blendNoise(x,z,5,seed^0x2af97a31L)>.77
            && FactionRoadMaterials.blendNoise(x,z,13,seed^0x4009ab31L)>.47;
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
            if(fade>.43)return fleck<.69?Tile.GRAVEL:Tile.COARSE_DIRT;
            return side==5&&n<.28?Tile.COBBLESTONE:fleck>.90?Tile.ANDESITE:Tile.GRAVEL;
        }
        if(s<BRIDGE_START){
            if(side>5){if(!sandApron(s,lane+center(s),seed))return FactionRoadMaterials.naturalPlains(x,z,s,lane,seed);return null;}
            double sand=(s-53)/27.0+(n-.5)*.36+(side-.5)*.017;
            if(sand<.44){
                // Worn track reads as one earthy surface rather than painted patches.
                return side>=5&&n<.50?Tile.COARSE_DIRT:fleck<.17?Tile.ROOTED_DIRT:Tile.PACKED_MUD;
            }
            if(sand<.65)return n<.59?Tile.PACKED_MUD:Tile.SANDSTONE;
            return side>=4||fleck>.64?Tile.SAND:n<.48?Tile.SANDSTONE:Tile.SMOOTH_SANDSTONE;
        }
        // Short apron between bridge and the straight, full-width stone header.
        if(side>FactionRoadGraph.HALF_WIDTH)return null;
        return side>=4&&n>.64?Tile.SAND:Tile.SANDSTONE;
    }
}
