package dev.aeroprobe;

import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;

final class DwarfGrandMineAccess {
    private static final BlockState FLOOR=Blocks.POLISHED_DEEPSLATE.defaultBlockState();
    private static final BlockState SUPPORT=Blocks.TUFF_BRICKS.defaultBlockState();
    private static final BlockState AIR=Blocks.AIR.defaultBlockState();
    private static final BlockState AMBER=Blocks.OCHRE_FROGLIGHT.defaultBlockState();
    private static final BlockState WALL=Blocks.DEEPSLATE_BRICK_WALL.defaultBlockState();
    private static final int X=DwarfGrandMineShape.X,Z=DwarfGrandMineShape.Z;
    private final Map<BlockPos,BlockState> edits=new LinkedHashMap<>();
    static Map<BlockPos,BlockState> build(){var a=new DwarfGrandMineAccess();a.draw();return a.edits;}
    private void set(int x,int y,int z,BlockState s){edits.put(new BlockPos(x,y,z),s);}
    private void draw(){
        for(int i=0;i<=2160;i++){
            double t=i/2160.0;
            double angle=Math.PI*(.42+6.7*t);
            int y=(int)Math.floor(196-238*t);
            double ux=Math.cos(angle),uz=Math.sin(angle);
            double shift=Math.clamp((196-y)/60.0,0,1);
            double collarX=X-39-shift*24,collarZ=Z+44-shift*25;
            if(y>=155){
                collarX=X-39-shift*24;
            }
            double factor=Math.sqrt(Math.max(.05,1-Math.pow((y-38)/121.,2)));
            double rx=126*factor*.86,rz=119*factor*.86;
            double mix=Math.clamp((153.0-y)/17.0,0,1);
            double cx=collarX*(1-mix)+(X-10*Math.sin(y*.023))*mix;
            double cz=collarZ*(1-mix)+(Z+8*Math.cos(y*.028))*mix;
            double ringX=(22+shift*11)*(1-mix)+rx*mix;
            double ringZ=(25+shift*12)*(1-mix)+rz*mix;
            int px=(int)Math.round(cx+ringX*ux),pz=(int)Math.round(cz+ringZ*uz);
            if(y>=192)mix=0;
            for(int dx=-4;dx<=4;dx++)for(int dz=-4;dz<=4;dz++){
                if(dx*dx+dz*dz>16)continue;
                int x=px+dx,z=pz+dz;
                if(y<190&&!DwarfGrandMineShape.hollow(x,y,z))continue;
                double edge=dx*ux+dz*uz;
                set(x,y-1,z,Math.abs(edge)>2.8?SUPPORT:FLOOR);
                if(Math.abs(edge)<2.3)for(int dy=0;dy<3;dy++)set(x,y+dy,z,AIR);
                else if(edge>2.5)set(x,y-2,z,SUPPORT);
                if(i%7==0&&edge< -3.4)set(x,y,z,WALL);
                if(i%31==0&&edge< -3.25)set(x,y+1,z,AMBER);
            }
            int next=i==2160?y:(int)Math.floor(196-238*(i+1)/2160.0);
            if(next<y){
                Direction face=Math.abs(ux)>=Math.abs(uz)?(ux>0?Direction.NORTH:Direction.SOUTH):(uz>0?Direction.EAST:Direction.WEST);
                for(int j=-1;j<=1;j++){
                    int x=px+(face.getAxis()==Direction.Axis.Z?j:0),z=pz+(face.getAxis()==Direction.Axis.X?j:0);
                    var block=new BlockPos(x,y-1,z);
                    if(edits.get(block)==FLOOR)set(x,y-1,z,Blocks.TUFF_BRICK_STAIRS.defaultBlockState().setValue(StairBlock.FACING,face));
                }
            }
        }
        // Guard the public rim; a three-block entry remains open at the beginning of the ramp.
        for(int i=0;i<260;i++){
            double a=i*Math.PI*2/260.;
            if(Math.abs(a-Math.PI*.42)<.18)continue;
            int x=X-39+(int)Math.round(27*Math.cos(a)),z=Z+44+(int)Math.round(30*Math.sin(a));
            set(x,195,z,SUPPORT);set(x,196,z,i%20==0?AMBER:WALL);
        }
    }
}
