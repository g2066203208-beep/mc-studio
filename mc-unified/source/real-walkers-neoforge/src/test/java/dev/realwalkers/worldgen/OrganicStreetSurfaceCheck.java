package dev.realwalkers.worldgen;

import dev.realwalkers.territory.TerritoryHundredPlan;
import static dev.realwalkers.worldgen.ClaimCityLayout.*;
import static dev.realwalkers.worldgen.CityFirstLayout.Use.*;

public final class OrganicStreetSurfaceCheck {
    public static void main(String[] args){
        int streets=0,seams=0,fronts=0,greens=0;
        for(int n=0;n<30;n++){
            long seed=n*397L+25;
            var cities=TerritoryHundredPlan.make(seed,-15,-15,k->false);
            for(int f=0;f<cities.size();f+=7){
                var c=cities.get(f);
                int cx=c.centerX()>>4,cz=c.centerZ()>>4;
                for(int x=c.minX();x<=c.maxX();x++)for(int z=c.minZ();z<=c.maxZ();z++){
                    var p=parcel(c,x,z,seed,f,8);
                    if(p.use()==HOME||p.use()==HALL||p.use()==MARKET){
                        int nx=x+p.faceX(),nz=z+p.faceZ();
                        byte[] m=paint(c,nx,nz,seed,f,cx,cz);
                        int bx=p.faceX()==0?8:p.faceX()>0?0:15,bz=p.faceZ()==0?8:p.faceZ()>0?0:15;
                        need(m[bz*16+bx]>0,"unpaved doorstep");
                        fronts++;
                    }
                    if(p.use()!=STREET&&p.use()!=SQUARE)continue;
                    byte[] m=paint(c,x,z,seed,f,cx,cz);
                    streets++;
                    if(x!=cx&&z!=cz)for(byte a:m)if(a==0){greens++;break;}
                    for(int[] d:new int[][]{{1,0},{0,1}}){
                        if(!street(c,x+d[0],z+d[1],seed,f,8))continue;
                        byte[] s=paint(c,x+d[0],z+d[1],seed,f,cx,cz);
                        int count=0;
                        for(int i=0;i<16;i++)
                            if((d[0]==1?m[i*16+15]>0&&s[i*16]>0:m[240+i]>0&&s[i]>0))count++;
                        need(count>=(d[0]==1&&z==cz||d[1]==1&&x==cx?11:5),"road seam narrowed");
                        seams++;
                    }
                }
            }
        }
        need(greens>1000,"too little unpaved verge");
        System.out.printf("GODONE_ORGANIC_STREETS_PASS streets=%d roadSeams=%d frontDoors=%d greenLaneChunks=%d%n",streets,seams,fronts,greens);
    }
    private static byte[] paint(dev.realwalkers.territory.TerritoryHundredPlan.Claim c,int x,int z,long seed,int f,int cx,int cz){
        return OrganicStreetSurface.paint(c,x,z,seed,f,gate(c,x,z),x==cx&&z==cz);
    }
    private static void need(boolean b,String message){if(!b)throw new AssertionError(message);}
}
