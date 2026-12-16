package dev.realwalkers.territory;

import static dev.realwalkers.territory.FactionRoadMaterials.Tile;

/** Reusable, continuous plains-to-water-to-stone road profile. */
public final class FactionRoadJourney {
    public static final int LENGTH=192;
    public static final int WATER_START=91,WATER_END=116;
    public static final int BRIDGE_START=87,BRIDGE_END=120;
    private FactionRoadJourney(){}
    public static int center(int s){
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
        if(side>FactionRoadGraph.OUTER_HALF_WIDTH)return null;
        double n=FactionRoadMaterials.blendNoise(x,z,9,seed);
        double fleck=FactionRoadMaterials.blendNoise(x,z,4,seed^0x6d2b79f5L);
        if(s>=BRIDGE_START&&s<=BRIDGE_END){
            if(side>5)return null;
            if(side==5||s==BRIDGE_START||s==BRIDGE_END)return s==BRIDGE_START||s==BRIDGE_END?Tile.SANDSTONE:Tile.STRIPPED_SPRUCE;
            return n>.73&&fleck>.35?Tile.SPRUCE_PLANKS:Tile.OAK_PLANKS;
        }
        if(s<BRIDGE_START){
            if(side>5){if(!sandApron(s,z-center(s),seed))return FactionRoadMaterials.naturalPlains(x,z,s,lane,seed);return null;}
            double sand=(s-53)/27.0+(n-.5)*.36+(side-.5)*.017;
            if(sand<.44)return FactionRoadMaterials.naturalPlains(x,z,s,lane,seed);
            if(sand<.65)return n<.55?Tile.COARSE_DIRT:Tile.SANDSTONE;
            return side>=4||fleck>.64?Tile.SAND:n<.48?Tile.SANDSTONE:Tile.SMOOTH_SANDSTONE;
        }
        double paved=(s-122)/34.0+(n-.5)*.34-side*.018;
        if(side>5&&n<.56)return null;
        if(paved<.33)return side>=4?Tile.SAND:Tile.SANDSTONE;
        if(paved<.62)return n>.45?Tile.ANDESITE:Tile.SANDSTONE;
        if(side>=4||fleck>.60)return n<.45?Tile.COBBLESTONE:Tile.ANDESITE;
        return Tile.STONE_BRICKS;
    }
}
