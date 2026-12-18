package dev.realwalkers.worldgen;
import dev.realwalkers.territory.TerritoryHundredPlan;
import static dev.realwalkers.worldgen.ClaimCityLayout.*;
import static dev.realwalkers.worldgen.CityFirstLayout.Use.*;
public final class RoadHierarchyCheck {
    public static void main(String[] args){
        int[] count=new int[5];int pairs=0,gates=0,lamps=0;
        for(int k=0;k<6;k++){
            long seed=k==0?177361:2237L*k;
            var claims=TerritoryHundredPlan.make(seed,-15,-15,t->false);
            for(int f=0;f<claims.size();f+=3){
                var city=claims.get(f);var plan=OldTownRoadPlan.forClaim(city,seed,f,true,true,true,true);
                for(int x=city.minX();x<=city.maxX();x++)for(int z=city.minZ();z<=city.maxZ();z++){
                    var us=parcel(city,x,z,seed,f,17).use();
                    if(us!=STREET&&us!=SQUARE)continue;
                    byte[] a=OrganicStreetSurface.paint(city,x,z,seed,f,gate(city,x,z),us==SQUARE,17);
                    for(byte b:a)count[b]++;
                    for(var post:RoadLighting.posts(a,style(seed,x,z,f))){
                        if(a[post.z()*16+post.x()]!=0)throw new AssertionError("Lamp blocks street");
                        lamps++;
                    }
                    for(int face:new int[]{EAST,SOUTH}){
                        int nx=x+(face==EAST?1:0),nz=z+(face==SOUTH?1:0);
                        if(!street(city,nx,nz,seed,f,17))continue;
                        byte[] b=OrganicStreetSurface.paint(city,nx,nz,seed,f,gate(city,nx,nz),parcel(city,nx,nz,seed,f,17).use()==SQUARE,17);
                        int overlap=0;
                        for(int i=0;i<16;i++)if(a[face==EAST?i*16+15:240+i]>0&&b[face==EAST?i*16:i]>0)overlap++;
                        int expected=switch(plan.streetRank(x,z,face)){case 4->11;case 3->7;default->5;};
                        if(overlap<expected)throw new AssertionError("Broken road seam "+overlap+" / "+expected);
                        if(expected==11)gates++;
                        pairs++;
                    }
                }
            }
        }
        for(int i=1;i<=4;i++)if(count[i]==0)throw new AssertionError("Missing rank "+i);
        var real=HillsideFootpath.trace(WEST,75,8,(x,z)->75+x/3);
        if(real.isEmpty()||!HillsideFootpath.trace(WEST,75,8,(x,z)->75).isEmpty()||
           !HillsideFootpath.trace(WEST,75,8,(x,z)->x==4?HillsideFootpath.INVALID:75+x/3).isEmpty())
            throw new AssertionError("Unwalkable hill policy");
        for(int i=1;i<real.size();i++){
            var a=real.get(i-1);var b=real.get(i);
            if(Math.abs(a.y()-b.y())>1||Math.abs(a.x()-b.x())+Math.abs(a.z()-b.z())!=1)
                throw new AssertionError("Trail not walkable");
        }
        if(lamps==0)throw new AssertionError("No lighting");
        System.out.println("ROAD_HIERARCHY_PASS seams="+pairs+" arterialSeams="+gates+" hillside="+real.size()+" lamps="+lamps);
    }
}
