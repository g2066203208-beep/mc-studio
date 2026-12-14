package dev.aeroprobe;

import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;

/** Expands laterally beneath the valley, with irregular rock layering and native blocks. */
final class DwarfCityRefinementPlan {
    static final int X=-8608, Z=8864;
    private static final BlockState AIR=Blocks.AIR.defaultBlockState();
    static final BlockState SEALED=Blocks.TUFF.defaultBlockState();
    static final BlockState VEIN_PROBE=Blocks.STRUCTURE_VOID.defaultBlockState();
    private static final BlockState BRICK=Blocks.TUFF_BRICKS.defaultBlockState();
    private static final BlockState DARK=Blocks.POLISHED_DEEPSLATE.defaultBlockState();
    private static final BlockState COPPER=Blocks.WAXED_WEATHERED_CUT_COPPER.defaultBlockState();
    private static final BlockState AMBER=Blocks.OCHRE_FROGLIGHT.defaultBlockState();
    private static final BlockState PEARL=Blocks.PEARLESCENT_FROGLIGHT.defaultBlockState();
    private final Map<BlockPos,BlockState> plan=new LinkedHashMap<>();
    private final Map<BlockPos,BlockState> protectedBlocks=new HashMap<>();
    private DwarfCityRefinementPlan(){
        DwarfWallSpiralPlan.build().forEach((p,s)->{if(!s.isAir())protectedBlocks.put(p,s);});
        DwarfDistrictPlan.build().forEach((p,s)->{if(!s.isAir())protectedBlocks.put(p,s);});
    }
    static Map<BlockPos,BlockState> build(){
        var p=new DwarfCityRefinementPlan();
        p.chamber(103,225,24,53,28,47,1);
        p.chamber(-103,232,-26,50,27,45,-1);
        p.approach(1,24,204);
        p.approach(-1,-26,210);
        p.mainWallVeins();
        p.streetLighting();
        p.bridgeLighting();
        p.deepLighting();
        return p.plan;
    }
    private void put(int x,int y,int z,BlockState state){
        BlockPos at=new BlockPos(X+x,y,Z+z);
        if(protectedBlocks.containsKey(at))return;
        if(state==VEIN_PROBE){plan.putIfAbsent(at,state);return;}
        if(state==SEALED && plan.get(at)==AIR)return;
        plan.put(at,state);
    }
    private void inset(int x,int y,int z,BlockState light){
        var at=new BlockPos(X+x,y,Z+z);
        var old=protectedBlocks.get(at);
        if(old==null || old==DARK || old==BRICK || old.is(Blocks.DEEPSLATE_BRICKS) ||
                old.is(Blocks.OCHRE_FROGLIGHT))plan.put(at,light);
    }
    private static double wing(int x,int y,int z,int cx,int cy,int cz,int rx,int ry,int rz){
        double a=(x-cx)/(double)rx,b=(y-cy)/(double)ry,c=(z-cz)/(double)rz;
        return a*a+b*b+c*c+
             .064*Math.sin(.13*z+.04*y)+.033*Math.cos(.19*x-.11*z)+.014*Math.sin(.37*y+.18*z);
    }
    private static double main(int x,int y,int z){
        double a=x/84.0,b=(y-227)/46.0,c=z/116.0;
        return a*a+b*b+c*c+(.028*Math.cos(z*.142)+.014*Math.sin(x*.21))*(a*a+c*c);
    }
    private void chamber(int x0,int y0,int z0,int rx,int ry,int rz,int dir){
        for(int x=x0-rx-5;x<=x0+rx+5;x++)for(int z=z0-rz-5;z<=z0+rz+5;z++){
            int floor=y0-ry+6+Math.floorDiv(Math.abs(z-z0),14);
            for(int y=floor-2;y<=y0+ry+5;y++){
                double q=wing(x,y,z,x0,y0,z0,rx,ry,rz);
                if(q>1.155 || main(x,y,z)<.92)continue;
                if(q<1 && y>=floor)put(x,y,z,AIR);
                else if(q<1.06 && y>=floor-1)put(x,y,z,SEALED);
                else if(q<1.08)put(x,y,z,SEALED);
                else put(x,y,z,VEIN_PROBE);
                if(y==floor-1&&q<.96){
                    // Low stepped shelves, fading into native rock beyond the paths.
                    if(Math.abs(z-z0)<6 || Math.abs(x-(x0-4*dir))<3)
                        put(x,y,z,Math.floorMod(x*19+z*7,19)<4?BRICK:DARK);
                }
            }
            if((Math.abs(z-z0)==7 && Math.floorMod(x-x0,12)==0 && Math.abs(x-x0)<rx*.73)
                ||(Math.abs(x-x0)<2 && Math.floorMod(z-z0,14)==0 && Math.abs(z-z0)<rz*.71)){
                put(x,floor,z,BRICK);put(x,floor+1,z,AMBER);put(x,floor+2,z,COPPER);
            }
        }
        // Sculpted frames break up the cavern profile without putting buildings in the void.
        for(int x=x0-rx/2;x<=x0+rx/2;x+=20){
            for(int z:new int[]{z0-rz/2,z0+rz/2}){
                int floor=y0-ry+7;
                int inset=3;
                for(int j=0;j<=16;j++){
                    int dx=j>=12?(j-11)/2:0;
                    put(x-dx,floor+j,z+inset, j%4==0?BRICK:DARK);
                }
                put(x,floor+3,z+inset,AMBER);
            }
        }
    }
    private void approach(int dir,int cz,int outerY){
        // A continuous graded passage to each side gallery; under the old spiral, not through it.
        int ax=dir*54,bx=dir*125;
        for(int d=0;d<=Math.abs(bx-ax);d++){
            int x=ax+dir*d, y=202+(outerY-202)*d/Math.abs(bx-ax);
            for(int dz=-5;dz<=5;dz++){
                int z=cz+dz;
                put(x,y-1,z,Math.abs(dz)>3?BRICK:DARK);
                int crown=y+7-Math.max(0,Math.abs(dz)-2);
                for(int yy=y;yy<=crown;yy++){
                    if(Math.abs(dz)==5||yy==crown){
                        if(main(x,yy,z)>.92||d%11==0)put(x,yy,z,d%11==0?BRICK:SEALED);
                    }else put(x,yy,z,AIR);
                }
                if(d%12==3&&Math.abs(dz)==4)put(x,y+2,z,AMBER);
            }
        }
    }
    private void mainWallVeins(){
        for(int y=194;y<=275;y++)for(int z=-120;z<=120;z++)for(int x=-87;x<=87;x++){
            double q=main(x,y,z);
            // Keep the player-visible native shell and its nearby mineable rock in scope.
            if(q>1.007&&q<1.19)put(x,y,z,VEIN_PROBE);
        }
        for(int y=-60;y<=185;y++)for(int oz=-12;oz<=12;oz++)for(int ox=-12;ox<=12;ox++){
            int q=ox*ox+oz*oz;
            if(q>=42&&q<=140)put(19+ox,y,65+oz,VEIN_PROBE);
        }
    }
    private static double height(double t) {
        final double[] k={0,.25,.75,1.25,1.75,2};final int[] h={196,201,211,225,249,255};
        int i=0;while(i<k.length-2&&t>k[i+1])i++;
        return h[i]+(h[i+1]-h[i])*(t-k[i])/(k[i+1]-k[i]);
    }
    private void streetLighting(){
        for(int i=5;i<1440;i+=19){
            double t=i/720.0,a=Math.PI*(1+2*t);
            int y=(int)height(t);
            double vx=Math.cos(a),vz=Math.sin(a),k=Math.sqrt(Math.max(.14,1-Math.pow((y-227)/46.0,2)));
            int x=(int)Math.round(vx*84*k*.93-4*vx),z=(int)Math.round(vz*116*k*.93-4*vz);
            put(x,y+1,z,COPPER);
            put(x,y+2,z,AMBER);
            put(x,y+3,z,BRICK);
            if(i%57==5){
                int cx=x-(int)Math.round(6*vx),cz=z-(int)Math.round(6*vz);
                put(cx,y+6,cz,AMBER);
                put(cx,y+7,cz,COPPER);
            }
        }
    }
    private void bridgeLighting(){
        for(int z=-88;z<=88;z+=11)for(int x:new int[]{-7,7}){
            put(x,237,z,COPPER);put(x,236,z,AMBER);
            if(z%22==0){
                for(int y=232;y<=235;y++)put(x,y,z,Blocks.CHAIN.defaultBlockState());
                put(x,231,z,AMBER);put(x,230,z,DARK);
            }
        }
    }
    private void deepLighting(){
        // Recessed turquoise edge lamps; do not replace the water column or bedrock.
        for(int y=-52;y<=190;y+=12)
            for(int[] a:new int[][]{{5,0},{-5,0},{0,5},{0,-5}})inset(19+a[0],y,65+a[1],y<10?PEARL:AMBER);
        for(int x=-11;x<=11;x+=5)for(int z=-11;z<=11;z+=5){
            if(x*x+z*z>130 || x*x+z*z<20)continue;
            inset(19+x,-61,65+z,PEARL);
            if((x*x+z*z)>=40)inset(19+x,-53,65+z,PEARL);
        }
    }
}
