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
    static long mix(long h){
        h=(h^(h>>>30))*0xbf58476d1ce4e5b9L;
        h=(h^(h>>>27))*0x94d049bb133111ebL;
        return h^(h>>>31);
    }
    static long style(long seed,int u,int v,int faction){
        return mix(seed+u*0x9e3779b97f4a7c15L+v*0x632be59bd9b4e019L+faction*733L);
    }
    private static boolean axis(int offset,long seed){
        if(offset==0)return true;
        int dist=Math.abs(offset),at=0;
        long direction=offset<0?~seed:seed;
        for(int i=0;at<dist;i++)at+=3+(int)Math.floorMod(mix(direction+i*0x9e3779b97f4a7c15L),3L);
        return at==dist;
    }
    private static boolean vertical(Claim c,int u,int v,long seed,int faction,int revision){
        return revision<4?vertical(u,v,faction):axis(u,style(seed,c.centerX(),c.centerZ(),faction));
    }
    private static boolean horizontal(Claim c,int u,int v,long seed,int faction,int revision){
        return revision<4?horizontal(u,v,faction):axis(v,style(seed^0x753a76f5L,c.centerX(),c.centerZ(),faction));
    }
    static int monumentalFace(Claim c,int x,int z){
        int sides=edge(c,x,z);
        if((sides&(WEST|EAST))!=0&&Math.abs(z-(c.centerZ()>>4))<=1)return sides&(WEST|EAST);
        if((sides&(NORTH|SOUTH))!=0&&Math.abs(x-(c.centerX()>>4))<=1)return sides&(NORTH|SOUTH);
        return 0;
    }
    static boolean street(Claim c,int x,int z,int faction){
        return street(c,x,z,0L,faction,3);
    }
    static boolean street(Claim c,int x,int z,long seed,int faction,int revision){
        if(!c.owns(x,z))return false;
        if(edge(c,x,z)!=0)return gate(c,x,z)!=0;
        int u=x-(c.centerX()>>4),v=z-(c.centerZ()>>4);
        if(revision>=9)return OldTownRoadPlan.forClaim(c,seed,faction,revision>=10,revision>=13,revision>=14,revision>=16,revision).road(x,z);
        if(revision>=8){
            if(u==0||v==0)return true;
            long district=style(seed,c.centerX(),c.centerZ(),faction);
            // The two sides of each artery have independent lanes, so local roads end at T junctions.
            return axis(u,district^(v<0?0x5f4f26a71L:0x61c886468L))||
                axis(v,district^(u<0?0x27d4eb2f1L:0x165667b19L));
        }
        return vertical(c,u,v,seed,faction,revision)||horizontal(c,u,v,seed,faction,revision);
    }
    static Parcel parcel(Claim c,int x,int z,long seed,int faction){
        return parcel(c,x,z,seed,faction,3);
    }
    static Parcel parcel(Claim c,int x,int z,long seed,int faction,int revision){
        if(!c.owns(x,z))return new Parcel(Use.OUTSIDE,0,0);
        int u=x-(c.centerX()>>4),v=z-(c.centerZ()>>4);
        if(u==0&&v==0)return new Parcel(Use.SQUARE,0,0);
        var publicSites=revision>=10?OldTownRoadPlan.forClaim(c,seed,faction,true,revision>=13,revision>=14,revision>=16,revision):null;
        var hall=publicSites==null?null:publicSites.hall;
        var chapel=publicSites==null?null:publicSites.chapel;
        var precinct=publicSites==null?null:publicSites.precinct;
        var market=publicSites==null?null:publicSites.market;
        var inn=revision>=18&&publicSites!=null?publicSites.inn:null;
        if(inn!=null&&inn.owns(x,z))
            return inn.portChunk(x,z)?new Parcel(Use.INN,inn.dx(),inn.dz()):new Parcel(Use.INN,0,0);
        if(market!=null&&market.owns(x,z))
            return market.portChunk(x,z)?new Parcel(Use.MARKET,market.dx(),market.dz()):new Parcel(Use.MARKET,0,0);
        if(precinct!=null&&PrecinctBuilding.covers(precinct,x,z))
            return precinct.portChunk(x,z)?new Parcel(Use.PRECINCT,precinct.dx(),precinct.dz()):new Parcel(Use.PRECINCT,0,0);
        if(chapel!=null&&chapel.owns(x,z))
            return chapel.portChunk(x,z)?new Parcel(Use.CHAPEL,chapel.dx(),chapel.dz()):new Parcel(Use.CHAPEL,0,0);
        if(hall!=null&&hall.owns(x,z))
            return hall.portChunk(x,z)?new Parcel(Use.HALL,hall.dx(),hall.dz()):new Parcel(Use.HALL,0,0);
        if(street(c,x,z,seed,faction,revision))return new Parcel(Use.STREET,0,0);
        if(publicSites!=null&&publicSites.landscape!=null){
            var scenic=publicSites.landscape;
            if(scenic.pond!=null&&scenic.pond.owns(x,z))return new Parcel(Use.POND,0,0);
            if(scenic.forest!=null&&scenic.forest.owns(x,z))return new Parcel(Use.WOODLAND,0,0);
        }
        if(revision>=19&&publicSites!=null){
            var food=publicSites.food(seed,faction,revision>=20);
            var here=new net.minecraft.world.level.ChunkPos(x,z);
            boolean farm=food.farm(here);
            if(farm||food.ranch(here)){
                var list=farm?food.fields():food.paddocks();
                int face=list.getFirst().equals(here)?(farm?food.fieldFront():food.stockFront()):0;
                if(farm&&food.broad()&&revision>=21)face=publicSites.fieldTracks(seed,faction,revision>=22).port(here);
                return new Parcel(farm?Use.FARM:Use.RANCH,FoodDistrict.dx(face),FoodDistrict.dz(face));
            }
        }
        if(edge(c,x,z)!=0)return new Parcel(Use.WALL,0,0);
        int dx=0,dz=0;
        if(street(c,x,z+(v>0?-1:1),seed,faction,revision))dz=v>0?-1:1;
        else if(street(c,x+(u>0?-1:1),z,seed,faction,revision))dx=u>0?-1:1;
        else if(street(c,x,z+(v>0?1:-1),seed,faction,revision))dz=v>0?1:-1;
        else if(street(c,x+(u>0?1:-1),z,seed,faction,revision))dx=u>0?1:-1;
        boolean center=Math.max(Math.abs(u),Math.abs(v))<=4;
        int keep=center?8:profile(faction).gardenDenominator()+2;
        boolean garden=Math.floorMod(revision>=4?style(seed,u+c.centerX(),v+c.centerZ(),faction):seed^u*9137L^v*3617L^faction*71L,keep)<profile(faction).gardenNumerator();
        if(revision>=25&&(dx!=0||dz!=0)){
            boolean inner=Math.abs(u)+Math.abs(v)<=13&&Math.max(Math.abs(u),Math.abs(v))<=8;
            if(inner)garden=garden&&Math.floorMod(style(seed^0x48d32d5L,x,z,faction),5L)==0;
        }
        if(revision>=12&&DenseTownFabric.compact(u,v)){
            // Preserve some close-in greens, and all non-fronting terrain; no filling hills indiscriminately.
            garden=garden&&Math.floorMod(style(seed^0x4e37c1dL,x,z,faction),3L)==0;
        }
        if(revision>=FamilyHomestead.COURTYARD_REVISION&&faction==0&&garden&&(dx!=0||dz!=0)){
            // Infill single breaks along existing residential rows, not solitary hills or district parks.
            var a=parcel(c,x+dz,z-dx,seed,faction,ChunmingStreetFinish.REVISION);
            var b=parcel(c,x-dz,z+dx,seed,faction,ChunmingStreetFinish.REVISION);
            garden=!(a.use()==Use.HOME&&b.use()==Use.HOME&&a.faceX()==dx&&b.faceX()==dx
                &&a.faceZ()==dz&&b.faceZ()==dz);
            if(garden&&revision>=NeighborhoodPocket.REVISION){
                // Extend one existing frontage by at most one plot; never absorb large park interiors.
                boolean left=a.use()==Use.HOME&&a.faceX()==dx&&a.faceZ()==dz;
                boolean right=b.use()==Use.HOME&&b.faceX()==dx&&b.faceZ()==dz;
                var flank=parcel(c,x-dx,z-dz,seed,faction,ChunmingStreetFinish.REVISION);
                garden=!((left&&b.use()==Use.GARDEN||right&&a.use()==Use.GARDEN)&&flank.use()==Use.GARDEN);
            }

        }
        var use=u==1&&v==1&&hall==null?Use.HALL:u==-1&&v==1&&market==null?Use.MARKET:
            dx==0&&dz==0||garden?Use.GARDEN:Use.HOME;
        return new Parcel(use,dx,dz);
    }
}
