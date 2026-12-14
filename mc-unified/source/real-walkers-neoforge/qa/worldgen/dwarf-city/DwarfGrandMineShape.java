package dev.aeroprobe;

final class DwarfGrandMineShape {
    static final int X=-8608,Z=8864, RX=126,RZ=119, MIN=-63,MAX=196;
    static final int MOUTH_X=-39,MOUTH_Z=44, LAKE=-47;
    private DwarfGrandMineShape(){}
    static double mouth(int x,int y,int z){
        double shift=Math.clamp((196-y)/60.0,0,1);
        double a=(x-X-MOUTH_X+shift*24)/(26+shift*12);
        double b=(z-Z-MOUTH_Z+shift*25)/(29+shift*14);
        return a*a+b*b+.06*Math.sin(x*.16+z*.11);
    }
    static double bowl(int x,int y,int z){
        double a=(x-X+10*Math.sin(y*.023))/126.0;
        double b=(z-Z-8*Math.cos(y*.028))/119.0;
        double c=(y-38)/121.0;
        return a*a+b*b+c*c+.041*Math.sin(x*.095+z*.071)+
            .031*Math.cos(x*.141-z*.108+y*.053)+.016*Math.sin(y*.17+z*.14);
    }
    static boolean hollow(int x,int y,int z){
        if(y<MIN||y>MAX)return false;
        if(y>=111&&mouth(x,y,z)<1)return true;
        if(y>154||bowl(x,y,z)>1)return false;
        // Leave coherent stone buttresses and mineable ledges against the walls.
        if(y>=-35&&y<=98){
            double a=(x-X+61)/17.0,b=(z-Z-34)/22.0;
            double c=(x-X-69)/19.0,d=(z-Z+52)/21.0;
            double flare=(Math.abs(y-34)/89.0)*.52+.68;
            if(a*a+b*b<flare||c*c+d*d<flare)return false;
        }
        return true;
    }
    static boolean rockShell(int x,int y,int z){
        if(y<MIN-1||y>MAX||hollow(x,y,z))return false;
        if(y>=110&&mouth(x,y,z)<1.20)return true;
        if(y>155)return false;
        double q=bowl(x,y,z);
        return q>=.994&&q<=1.13;
    }
    static boolean lakeAt(int x,int y,int z){
        if(y>LAKE)return false;
        double a=(x-X+13)/78.0,b=(z-Z-23)/71.0;
        return a*a+b*b+.095*Math.sin(x*.13+z*.10)<1;
    }
    static boolean lampAt(int x,int y,int z){
        // Low underwater edge lights; dark away from sheltered working galleries.
        if(y==-60&&lakeAt(x,y,z)&&(Math.floorMod(x,14)==2&&Math.floorMod(z,14)==5))return true;
        if(y<0||y>184||Math.floorMod(y,18)!=2)return false;
        if(Math.floorMod(x,24)!=7&&Math.floorMod(z,24)!=9)return false;
        return hollow(x+1,y,z)||hollow(x-1,y,z)||hollow(x,y,z+1)||hollow(x,y,z-1);
    }
}
