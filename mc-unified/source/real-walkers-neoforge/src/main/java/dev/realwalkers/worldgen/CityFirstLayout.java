package dev.realwalkers.worldgen;

import java.util.*;

/** Pure chunk-coordinate CAD for a city. No blocks, chunks, world time or terrain are consulted. */
public final class CityFirstLayout {
    public static final int RADIUS=4;
    public enum Use { OUTSIDE, WALL, STREET, SQUARE, HALL, MARKET, HOME, GARDEN }
    public record Parcel(Use use,int faceX,int faceZ){}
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
        var use=x==1&&z==1?Use.HALL:x==-1&&z==1?Use.MARKET:
            Math.abs(x)==3&&Math.abs(z)==3&&Math.floorMod(seed^x*9137L^z*3617L^faction*71L,3)!=0?Use.GARDEN:Use.HOME;
        if(faceX==0&&faceZ==0)use=Use.GARDEN;
        return new Parcel(use,faceX,faceZ);
    }
    public static double weight(int edgeDistance){
        double t=Math.max(0,Math.min(1,1-edgeDistance/48.0));return t*t*(3-2*t);
    }
}
