package dev.realwalkers.worldgen;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.chunk.ChunkAccess;

/** Two ordinary civic buildings and a shared access court, generated within the original claim. */
final class PrecinctBuilding {
 private PrecinctBuilding(){}
 static int depth(CivicHallSite p){return p.size()>=4?48:p.size()==3?48:32;}
 static boolean covers(CivicHallSite p,int cx,int cz){return p.owns(cx,cz)&&p.v(cx*16+8,cz*16+8)<depth(p);}
 private static Direction face(CivicHallSite p){
    return switch(p.facing()){case 1->Direction.WEST;case 2->Direction.EAST;case 4->Direction.NORTH;default->Direction.SOUTH;};
 }
 private static BlockPos point(CivicHallSite p,int u,int v,int y){return new BlockPos(p.worldX(u,v),y,p.worldZ(u,v));}
 private static int officeFront(){return 5;}
 private static int jailFront(CivicHallSite p){return depth(p)>=48?28:17;}
 private static int cellV(CivicHallSite p){return depth(p)-9;}
 private static int[] cellOffsets(CivicHallSite p){return p.size()>=3?new int[]{-9,0,9}:new int[]{-5,5};}
 static CityFirstGenerator.PrecinctPins pins(CivicHallSite p,int floor){
    int m=p.width()/2;
    var cells=new ArrayList<BlockPos>();
    for(int d:cellOffsets(p))cells.add(point(p,m+d,cellV(p),floor+1));
    return new CityFirstGenerator.PrecinctPins(point(p,m,officeFront(),floor+1),
        point(p,m-5,officeFront()+5,floor+2),point(p,m+5,officeFront()+5,floor+2),
        point(p,m,jailFront(p),floor+1),face(p),List.copyOf(cells));
 }
 static void build(ChunkAccess c,CivicHallSite p,int y,int palette){
    var cp=c.getPos();
    int m=p.width()/2,front=officeFront(),jail=jailFront(p),borderDepth=depth(p);
    int officeBack=Math.min(19,jail-4), half=p.size()>=3?14:10, last=borderDepth-3;
    int port=p.port()*16+8;
    Block base=palette==1?Blocks.TUFF_BRICKS:palette==3?Blocks.DEEPSLATE_BRICKS:Blocks.STONE_BRICKS;
    Block trim=palette==3?Blocks.POLISHED_BLACKSTONE:Blocks.POLISHED_ANDESITE;
    Block wall=palette==3?Blocks.TUFF_BRICKS:Blocks.SMOOTH_SANDSTONE;
    Direction out=face(p),in=out.getOpposite();
    Direction across=(p.facing()&12)!=0?Direction.EAST:Direction.SOUTH;
    for(int wz=cp.getMinBlockZ();wz<=cp.getMaxBlockZ();wz++)for(int wx=cp.getMinBlockX();wx<=cp.getMaxBlockX();wx++){
        int u=p.u(wx,wz),v=p.v(wx,wz),dist=Math.abs(u-m);
        boolean office=dist<=half&&v>=front&&v<=officeBack;
        boolean holding=dist<=half&&v>=jail&&v<=last;
        boolean approach=v<front&&(Math.abs(u-port)<=2||v>=1&&v<=4&&u>=Math.min(port,m)-2&&u<=Math.max(port,m)+2);
        boolean court=v>officeBack&&v<jail&&dist<=half;
        boolean sideRoute=v>=front&&v<=jail+2&&(dist>=half+1&&dist<=half+3&&u>=2&&u<p.width()-2);
        if(!(office||holding||approach||court||sideRoute))continue;
        put(c,wx,y,wz,dist==2?trim:base);
        if(court&&dist>5&&(v==officeBack+2||v==jail-2)&&dist%5==0)
            put(c,wx,y+1,wz,Blocks.LANTERN);
        if(!office&&!holding)continue;
        int a=office?front:jail,b=office?officeBack:last,ceiling=office?10:7;
        boolean shell=dist==half||v==a||v==b;
        boolean door=dist==0&&(v==a||office&&v==b);
        if(shell)for(int h=1;h<=ceiling;h++){
            if(door&&h<=2)continue;
            boolean pane=office&&dist>2&&dist<half-1&&dist%5>=1&&dist%5<=3&&h>=3&&h<=6&&(v==a||v==b);
            put(c,wx,y+h,wz,pane?Blocks.GLASS:h==1||h==2||h==ceiling-1||dist==half?base:wall);
        }
        if(door)door(c,wx,y+1,wz,Blocks.SPRUCE_DOOR,v==a?out:in);
        int h=ceiling+1+(office?Math.max(0,(half-dist)/3):0);
        if(office&&(v==a||v==b))for(int n=ceiling+1;n<h;n++)put(c,wx,y+n,wz,wall);
        put(c,wx,y+h,wz,office?Blocks.SPRUCE_STAIRS.defaultBlockState().setValue(StairBlock.FACING,
            u<m?across:across.getOpposite()):Blocks.STONE_BRICK_SLAB.defaultBlockState());
        if(office&&v==front+5&&dist>=3&&dist<=8){
            put(c,wx,y+1,wz,Blocks.DARK_OAK_PLANKS);
            if(dist==5){put(c,wx,y+2,wz,Blocks.LECTERN.defaultBlockState().setValue(LecternBlock.FACING,out));defer(c,wx,y+2,wz);}
        }
        if(office&&v>=front+2&&v<=officeBack-2&&dist==half-1&&(v&1)==0)
            put(c,wx,y+1,wz,Blocks.SPRUCE_STAIRS.defaultBlockState().setValue(StairBlock.FACING,u<m?across:across.getOpposite()));
        if(office&&v==officeBack-1&&dist>=6&&dist<=8){
            put(c,wx,y+1,wz,Blocks.BARREL);defer(c,wx,y+1,wz);
        }
        if(office&&v==front+1&&dist==3)put(c,wx,y+3,wz,Blocks.LANTERN);
        if(office&&dist==4&&v==front-1)put(c,wx,y+6,wz,Blocks.LANTERN);
        if(holding&&v==jail+3&&dist%5==0&&dist<=10)put(c,wx,y+1,wz,Blocks.LANTERN);
        if(holding)for(int bay:cellOffsets(p)){
            int offset=Math.abs(u-(m+bay)),back=v-cellV(p);
            if(offset>1||back<0||back>3)continue;
            put(c,wx,y+4,wz,base);
            if(back==0&&offset==0){
                door(c,wx,y+1,wz,Blocks.IRON_DOOR,out);put(c,wx,y+3,wz,base);
            }else if(back==0||back==3||offset>0)
                for(int k=1;k<=3;k++)put(c,wx,y+k,wz,back==0&&k<=2?Blocks.IRON_BARS:base);
        }
    }
 }
 private static void door(ChunkAccess c,int x,int y,int z,Block block,Direction face){
    var b=block.defaultBlockState().setValue(DoorBlock.FACING,face);
    put(c,x,y,z,b);put(c,x,y+1,z,b.setValue(DoorBlock.HALF,DoubleBlockHalf.UPPER));
 }
 private static void defer(ChunkAccess c,int x,int y,int z){
    var n=new CompoundTag();n.putString("id","DUMMY");n.putInt("x",x);n.putInt("y",y);n.putInt("z",z);c.setBlockEntityNbt(n);
 }
 private static void put(ChunkAccess c,int x,int y,int z,Block b){put(c,x,y,z,b.defaultBlockState());}
 private static void put(ChunkAccess c,int x,int y,int z,BlockState b){c.setBlockState(new BlockPos(x,y,z),b,false);}
}
