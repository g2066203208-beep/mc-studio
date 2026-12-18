package dev.realwalkers.worldgen;

import java.util.*;

/** Pure chunk-coordinate CAD for a city. No blocks, chunks, world time or terrain are consulted. */
public final class CityFirstLayout {
    public static final int RADIUS=4;
    public static final int APPROACH_LENGTH=48, APPROACH_BLEND=32;
    static final int EDGE_LOW=-RADIUS*16, EDGE_HIGH=(RADIUS+1)*16-1;
    public enum Use { OUTSIDE, WALL, STREET, SQUARE, HALL, CHAPEL, PRECINCT, MARKET, INN, FARM, RANCH, HOME, GARDEN, POND, WOODLAND }
    public record Parcel(Use use,int faceX,int faceZ){}
    // One algorithm; profiles change density, scale and silhouette rather than storing builds.
    public record Profile(int palette,int homeInset,int minWall,int wallVariants,int roofDivisor,int gardenNumerator,int gardenDenominator){}
    private static final List<Profile> PROFILES=List.of(
        new Profile(0,3,4,2,2,2,3),new Profile(1,2,5,3,4,1,4),
        new Profile(2,3,5,3,1,3,4),new Profile(3,3,4,2,2,1,3),
        new Profile(4,2,4,3,3,1,2));
    public static Profile profile(int settlementIndex){return PROFILES.get(settlementIndex<5?settlementIndex:0);}
    private CityFirstLayout(){}
    public static boolean road(int x,int z){return Math.abs(x)<=RADIUS&&Math.abs(z)<=RADIUS
        && (x==0||z==0||Math.abs(x)==2&&Math.abs(z)<RADIUS);}
    public static Parcel at(int x,int z,long seed,int faction){
        if(Math.max(Math.abs(x),Math.abs(z))>RADIUS)return new Parcel(Use.OUTSIDE,0,0);
        if(x==0&&z==0)return new Parcel(Use.SQUARE,0,0);
        if(road(x,z))return new Parcel(Use.STREET,0,0);
        if(Math.max(Math.abs(x),Math.abs(z))==RADIUS)return new Parcel(Use.WALL,0,0);
        int faceX=0,faceZ=0;
        // Every public door and residence fronts a real perpendicular street, not empty land.
        if(z>0&&road(x,z-1))faceZ=-1;
        else if(z<0&&road(x,z+1))faceZ=1;
        else if(road(x-1,z))faceX=-1;
        else if(road(x+1,z))faceX=1;
        var profile=profile(faction);
        var use=x==1&&z==1?Use.HALL:x==-1&&z==1?Use.MARKET:
            Math.abs(x)==3&&Math.abs(z)==3&&Math.floorMod(seed^x*9137L^z*3617L^faction*71L,profile.gardenDenominator())<profile.gardenNumerator()?Use.GARDEN:Use.HOME;
        if(faceX==0&&faceZ==0)use=Use.GARDEN;
        return new Parcel(use,faceX,faceZ);
    }
    /** Returns gate-axis distance beyond the curtain, or zero where neither gate feeds the column. */
    public static int gateRun(int x,int z){
        if(Math.abs(z-7)<=15){if(x<EDGE_LOW)return EDGE_LOW-x;if(x>EDGE_HIGH)return x-EDGE_HIGH;}
        if(Math.abs(x-7)<=15){if(z<EDGE_LOW)return EDGE_LOW-z;if(z>EDGE_HIGH)return z-EDGE_HIGH;}
        return 0;
    }
    public static int gateOffset(int x,int z){
        return Math.abs(((x<EDGE_LOW||x>EDGE_HIGH)?z:x)-7);
    }
    public static boolean pavedApproach(int x,int z){
        int run=gateRun(x,z);
        return run>0&&run<=APPROACH_LENGTH&&gateOffset(x,z)<=5;
    }
    public static boolean apronChunk(int x,int z,int buffer){
        int axis=Math.max(Math.abs(x),Math.abs(z)),side=Math.min(Math.abs(x),Math.abs(z));
        return axis>RADIUS&&axis<=RADIUS+3+buffer&&side<=buffer;
    }
    public static int approachGrade(int floor,int end,int run){
        int rise=Math.max(-10,Math.min(10,end-floor));
        return floor+rise*Math.max(0,Math.min(40,run-8))/40;
    }
    public static double apronWeight(int run,int offset){
        double t=Math.max(0,Math.min(1,1-(run-APPROACH_LENGTH)/(double)APPROACH_BLEND));
        double w=Math.max(0,Math.min(1,1-(offset-5)/11.0));
        return t*t*(3-2*t)*w*w*(3-2*w);
    }
    public static double weight(int edgeDistance){
        double t=Math.max(0,Math.min(1,1-edgeDistance/48.0));return t*t*(3-2*t);
    }
}
