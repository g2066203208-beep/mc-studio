package dev.realwalkers.worldgen;

import dev.realwalkers.territory.TerritoryHundredPlan.Claim;
import static dev.realwalkers.worldgen.CityFirstLayout.*;

final class ClaimCityLayout {
    static final int WEST=1,EAST=2,NORTH=4,SOUTH=8;
    private ClaimCityLayout(){}
    static int edge(Claim c,int x,int z){
        if(!c.owns(x,z))return 0;
        return (!c.owns(x-1,z)?WEST:0)|(!c.owns(x+1,z)?EAST:0)|
            (!c.owns(x,z-1)?NORTH:0)|(!c.owns(x,z+1)?SOUTH:0);
    }
    static int gate(Claim c,int x,int z){
        int u=x-(c.centerX()>>4),v=z-(c.centerZ()>>4);
        return edge(c,x,z)&((v==0?WEST|EAST:0)|(u==0?NORTH|SOUTH:0));
    }
    /** Up to two outside chunks on the same centerline, never a parcel or a second boundary. */
    static int approach(Claim c,int x,int z){
        if(c.owns(x,z))return 0;
        for(int d=1;d<=2;d++){
            if((gate(c,x+d,z)&WEST)!=0)return WEST;
            if((gate(c,x-d,z)&EAST)!=0)return EAST;
            if((gate(c,x,z+d)&NORTH)!=0)return NORTH;
            if((gate(c,x,z-d)&SOUTH)!=0)return SOUTH;
        }
        return 0;
    }
    static boolean vertical(int u,int v,int faction){return u==0||Math.floorMod(u,faction==1?4:3)==0;}
    static boolean horizontal(int u,int v,int faction){return v==0||Math.floorMod(v,faction==1?3:4)==0;}
    static boolean street(Claim c,int x,int z,int faction){
        if(!c.owns(x,z))return false;
        if(edge(c,x,z)!=0)return gate(c,x,z)!=0;
        int u=x-(c.centerX()>>4),v=z-(c.centerZ()>>4);
        return vertical(u,v,faction)||horizontal(u,v,faction);
    }
    static Parcel parcel(Claim c,int x,int z,long seed,int faction){
        if(!c.owns(x,z))return new Parcel(Use.OUTSIDE,0,0);
        int u=x-(c.centerX()>>4),v=z-(c.centerZ()>>4);
        if(u==0&&v==0)return new Parcel(Use.SQUARE,0,0);
        if(street(c,x,z,faction))return new Parcel(Use.STREET,0,0);
        if(edge(c,x,z)!=0)return new Parcel(Use.WALL,0,0);
        int dx=0,dz=0;
        if(street(c,x,z+(v>0?-1:1),faction))dz=v>0?-1:1;
        else if(street(c,x+(u>0?-1:1),z,faction))dx=u>0?-1:1;
        else if(street(c,x,z+(v>0?1:-1),faction))dz=v>0?1:-1;
        else if(street(c,x+(u>0?1:-1),z,faction))dx=u>0?1:-1;
        boolean center=Math.max(Math.abs(u),Math.abs(v))<=4;
        int keep=center?8:profile(faction).gardenDenominator()+2;
        boolean garden=Math.floorMod(seed^u*9137L^v*3617L^faction*71L,keep)<profile(faction).gardenNumerator();
        var use=u==1&&v==1?Use.HALL:u==-1&&v==1?Use.MARKET:
            dx==0&&dz==0||garden?Use.GARDEN:Use.HOME;
        return new Parcel(use,dx,dz);
    }
}
