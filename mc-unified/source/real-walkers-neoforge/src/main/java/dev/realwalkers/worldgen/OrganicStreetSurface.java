package dev.realwalkers.worldgen;

import dev.realwalkers.territory.TerritoryHundredPlan.Claim;
import static dev.realwalkers.worldgen.ClaimCityLayout.*;

/** Block-scale paving masks. Opposite chunk sides share the same keyed endpoint. */
final class OrganicStreetSurface {
    private OrganicStreetSurface(){}
    static byte[] paint(Claim c,int cx,int cz,long seed,int faction,int gate,boolean square){
        return paint(c,cx,cz,seed,faction,gate,square,8);
    }
    static byte[] paint(Claim c,int cx,int cz,long seed,int faction,int gate,boolean square,int revision){
        var map=new byte[256];
        int u=cx-(c.centerX()>>4),v=cz-(c.centerZ()>>4);
        long local=style(seed,cx,cz,faction);
        int mx=u==0?7:5+(int)Math.floorMod(local,6L);
        int mz=v==0?7:5+(int)Math.floorMod(local>>>11,6L);
        for(int face:new int[]{WEST,EAST,NORTH,SOUTH}){
            int x=cx+(face==WEST?-1:face==EAST?1:0),z=cz+(face==NORTH?-1:face==SOUTH?1:0);
            boolean ew=(face&3)!=0,negative=face==WEST||face==NORTH;
            boolean road=(gate&face)!=0||street(c,x,z,seed,faction,revision);
            boolean main=road&&(revision>=9?
                (gate&face)!=0||OldTownRoadPlan.forClaim(c,seed,faction,revision>=10,revision>=13,revision>=14,revision>=16,revision).trunk(cx,cz,face):(ew?v==0:u==0));
            boolean walk=false,market=false,farmTrack=false;
            if(!road&&c.owns(x,z)){
                var lot=parcel(c,x,z,seed,faction,revision);
                walk=lot.faceX()==cx-x&&lot.faceZ()==cz-z&&switch(lot.use()){case HOME,HALL,CHAPEL,PRECINCT,MARKET,INN,FARM,RANCH->true;
                    case GARDEN->revision>=NeighborhoodPocket.REVISION&&NeighborhoodPocket.access(c,x,z,seed,faction,lot,revision);
                    default->false;};
                if(walk&&revision>=21&&lot.use()==CityFirstLayout.Use.FARM){
                    var field=OldTownRoadPlan.forClaim(c,seed,faction,true,true,true,true,revision).food(seed,faction,true);
                    farmTrack=field.broad()&&(revision<22||field.fields().getFirst().x==x&&field.fields().getFirst().z==z);
                }
                market=walk&&revision>=16&&lot.use()==CityFirstLayout.Use.MARKET;
            }
            if(!road&&!walk)continue;
            long shared=style(seed^(ew?0x71597a1L:0x2183be9L),Math.min(cx,x),Math.min(cz,z),faction);
            int end=main?7:walk?8:5+(int)Math.floorMod(shared,6L);
            int rank=revision<17?(main?3:road?2:1):main||market?4:farmTrack?2:walk?1:
                OldTownRoadPlan.forClaim(c,seed,faction,true,true,true,true,revision).streetRank(cx,cz,face);
            int width=revision<17?(main||market?5:walk?1:2+(int)(shared&1)):
                switch(rank){case 4->5;case 3->3;case 2->2;default->1;};
            int half=ew?mx:mz, mid=ew?mz:mx, bound=negative?0:15;
            int len=Math.abs(half-bound);
            for(int i=0;i<=len;i++){
                int along=bound+(negative?i:-i);
                int across=end+(int)Math.round((mid-end)*(i/(double)Math.max(1,len)));
                for(int d=-width;d<=width;d++){
                    int xx=ew?along:across+d,zz=ew?across+d:along;
                    if(xx>=0&&xx<16&&zz>=0&&zz<16)map[zz*16+xx]=(byte)Math.max(map[zz*16+xx],rank);
                }
            }
        }
        if(square)for(int z=1;z<15;z++)for(int x=1;x<15;x++)
            if(Math.abs(x-7.5)+Math.abs(z-7.5)<12)map[z*16+x]=(byte)(revision>=17?4:3);
        return map;
    }
}
