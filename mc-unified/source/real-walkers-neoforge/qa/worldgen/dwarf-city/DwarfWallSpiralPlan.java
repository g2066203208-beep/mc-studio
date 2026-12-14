package dev.aeroprobe;

import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;


/** Wall-hugging twin turns and a separate shaft. Never clear the bedrock itself. */
final class DwarfWallSpiralPlan {
    static final int X=-8608,Z=8864, SX=19,SZ=65;
    static final int SHAFT_TOP=195, SHAFT_BOTTOM=-60;
    private static final BlockState AIR=Blocks.AIR.defaultBlockState();
    private static final BlockState DARK=Blocks.POLISHED_DEEPSLATE.defaultBlockState();
    private static final BlockState TUFF=Blocks.TUFF_BRICKS.defaultBlockState();
    private static final BlockState CUT=Blocks.DEEPSLATE_BRICKS.defaultBlockState();
    private static final BlockState WALL=Blocks.TUFF_BRICK_WALL.defaultBlockState();
    private static final BlockState LIGHT=Blocks.OCHRE_FROGLIGHT.defaultBlockState();
    private final Map<BlockPos,BlockState> edits=new LinkedHashMap<>();
    private void block(int x,int y,int z,BlockState s){
        // Preserve the complete railway clearance and its bridge/portal structure.
        if(Math.abs(x)<=9&&y>=233&&y<=245)return;
        if(Math.abs(z)<=96&&Math.abs(x)<=5&&y>=195&&y<233
                &&Math.abs(Math.floorMod(z+12,24)-12)>=10)return;
        edits.put(new BlockPos(X+x,y,Z+z),s);
    }
    static Map<BlockPos,BlockState> build(){
        var d=new DwarfWallSpiralPlan();
        d.spiral(); d.gradeSteps(); d.waterworks();
        return d.edits;
    }
    private static double height(double t) {
        final double[] k={0,.25,.75,1.25,1.75,2};
        final int[] h={196,201,211,225,249,255};
        int i=0;while(i<k.length-2&&t>k[i+1])i++;
        return h[i]+(h[i+1]-h[i])*(t-k[i])/(k[i+1]-k[i]);
    }
    private static double scale(int y){return Math.sqrt(Math.max(.14,1-Math.pow((y-227)/46.0,2)));}
    private static double angle(double t){return Math.PI*(1+2*t);}
    private void spiral(){
        for(int i=0;i<=1440;i++){
            double t=i/720.0, a=angle(t);
            int y=(int)Math.floor(height(t));
            double vx=Math.cos(a),vz=Math.sin(a), k=scale(y);
            int px=(int)Math.round(vx*84*k*.93),pz=(int)Math.round(vz*116*k*.93);
            for(int ox=-5;ox<=5;ox++) for(int oz=-5;oz<=5;oz++){
                if(ox*ox+oz*oz>25)continue;
                int x=px+ox,z=pz+oz;
                double side=(ox*vx+oz*vz);
                block(x,y-1,z,Math.abs(side)>3.4?TUFF:DARK);
                if(side>2)block(x,y-2,z,CUT);
                if(Math.abs(side)<2.8)for(int clear=0;clear<3;clear++)block(x,y+clear,z,AIR);
            }
            if(i%5==0){
                int nx=(int)Math.round(px-5*vx),nz=(int)Math.round(pz-5*vz);
                block(nx,y,nz,WALL);
                if(i%40==0)block(nx,y+1,nz,LIGHT);
            }
            if(i%12==0) {
                int nx=(int)Math.round(px+5*vx),nz=(int)Math.round(pz+5*vz);
                for(int y2=y-5;y2<=y-2;y2++)block(nx,y2,nz,CUT);
            }
            if(i%47==18&&i>28&&i<1380)wallRoom(a,y);
        }
    }
    private void gradeSteps(){
        for(int i=1;i<=1440;i++){
            double t=i/720.0;
            int y=(int)Math.floor(height(t));
            if(y==(int)Math.floor(height((i-1)/720.0)))continue;
            double a=angle(t), vx=Math.cos(a), vz=Math.sin(a), k=scale(y);
            int x=(int)Math.round(vx*84*k*.93),z=(int)Math.round(vz*116*k*.93);
            Direction face=Math.abs(vx)>=Math.abs(vz)?(vx>0?Direction.SOUTH:Direction.NORTH):(vz>0?Direction.WEST:Direction.EAST);
            for(int w=-2;w<=2;w++){
                int xx=x+(face.getAxis()==Direction.Axis.Z?w:0), zz=z+(face.getAxis()==Direction.Axis.X?w:0);
                var at=new BlockPos(X+xx,y-1,Z+zz);
                if(edits.get(at)==DARK||edits.get(at)==TUFF)block(xx,y-1,zz,
                    Blocks.TUFF_BRICK_STAIRS.defaultBlockState().setValue(StairBlock.FACING,face));
            }
        }
    }
    private void wallRoom(double a,int y){
        double vx=Math.cos(a),vz=Math.sin(a),k=scale(y);
        double bx=vx*84*k*.98,bz=vz*116*k*.98;
        // Radial arched rooms are cut back into the cliff, not freestanding houses.
        for(int u=-4;u<=4;u++)for(int d=0;d<=11;d++){
            int x=(int)Math.round(bx+vx*d-vz*u),z=(int)Math.round(bz+vz*d+vx*u);
            int roof=y+4+(Math.abs(u)<3?1:0)+(u==0?1:0);
            block(x,y-1,z,TUFF);
            for(int yy=y;yy<=roof;yy++){
                boolean skin=yy==roof||Math.abs(u)==4||d==11;
                block(x,yy,z,skin?(d==0||d==11?TUFF:CUT):AIR);
            }
            if(d==10&&(u==-2||u==2))block(x,y+2,z,LIGHT);
        }
    }
    private void waterworks(){
        // A protected 9-block headwall and tight lined shaft through the water chamber ceiling.
        for(int y=SHAFT_BOTTOM;y<=SHAFT_TOP+2;y++)for(int x=-5;x<=5;x++)for(int z=-5;z<=5;z++){
            int d=x*x+z*z;if(d>27)continue;
            if(y>=-29){
                if(d>=16)block(SX+x,y,SZ+z,y%12==0?TUFF:CUT);
                else if(y<SHAFT_TOP)block(SX+x,y,SZ+z,AIR);
            }
            if(y%17==0&&d>=16&&(x==0||z==0))block(SX+x,y,SZ+z,LIGHT);
        }
        // Bedrock-level reservoir. Bottom and lining stay intact; only the basin is flooded.
        for(int x=-16;x<=16;x++)for(int z=-16;z<=16;z++)for(int y=-62;y<=-27;y++){
            double q=(x*x+z*z)/243.0+Math.pow((y+47)/20.0,2);
            if(q>1.11)continue;
            int d=x*x+z*z;
            if(d<16&&y>=-35)block(SX+x,y,SZ+z,AIR);
            else if(q>=1||y<=-61)block(SX+x,y,SZ+z,y%7==0?TUFF:CUT);
            else block(SX+x,y,SZ+z,y<=-54?Blocks.WATER.defaultBlockState():AIR);
        }
        // Dry service ladder against one wall, separate from the water.
        for(int y=-53;y<=194;y++){
            block(SX+4,y,SZ,CUT);
            block(SX+3,y,SZ,Blocks.LADDER.defaultBlockState().setValue(LadderBlock.FACING,Direction.WEST));
        }
        for(int x=-5;x<=5;x++)for(int z=-5;z<=5;z++){
            if(x*x+z*z>=15&&x*x+z*z<=30){
                block(SX+x,194,SZ+z,TUFF);
                if(x!=3||z!=0)block(SX+x,195,SZ+z,WALL);
            }else if(x*x+z*z<15)block(SX+x,195,SZ+z,AIR);
        }
        block(SX+4,195,SZ,CUT);
    }
}
