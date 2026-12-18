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
 private static int compactFront(CivicHallSite p){return depth(p)>=48?25:15;}
 private static int pairs(CivicHallSite p){return depth(p)>=48?4:2;}
 private static int bayV(int front,int i){return front+7+3*i;}
 static CityFirstGenerator.PrecinctPins pins(CivicHallSite p,int floor,boolean compact){
    int m=p.width()/2;
    var cells=new ArrayList<BlockPos>();
    if(compact){
        for(int i=0;i<pairs(p);i++)for(int side:new int[]{-1,1})
            cells.add(point(p,m+3*side,bayV(compactFront(p),i),floor+1));
    }else for(int d:cellOffsets(p))cells.add(point(p,m+d,cellV(p),floor+1));
    return new CityFirstGenerator.PrecinctPins(point(p,m,officeFront(),floor+1),
        point(p,m-5,officeFront()+5,floor+2),point(p,m+5,officeFront()+5,floor+2),
        point(p,m,(compact?compactFront(p):jailFront(p)),floor+1),face(p),List.copyOf(cells));
 }
 static void build(ChunkAccess c,CivicHallSite p,int y,int palette,boolean compact){build(c,p,y,palette,compact,false);}
 static void build(ChunkAccess c,CivicHallSite p,int y,int palette,boolean compact,boolean secure){
    var cp=c.getPos();
    int m=p.width()/2,front=officeFront(),jail=compact?compactFront(p):jailFront(p),borderDepth=depth(p);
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
        if(compact&&v>=jail&&v<=last&&dist<=8){
            compactPrison(c,wx,wz,y,u,v,m,jail,last,pairs(p),base,trim,out,across);continue;
        }
        boolean holding=!compact&&dist<=half&&v>=jail&&v<=last;
        boolean approach=v<front&&(Math.abs(u-port)<=2||v>=1&&v<=4&&u>=Math.min(port,m)-2&&u<=Math.max(port,m)+2);
        boolean court=v>officeBack&&v<jail&&dist<=(compact?8:half);
        if(compact&&court&&dist>=6){
            put(c,wx,y,wz,trim);
            if(v==officeBack+1||v==jail-1){
                put(c,wx,y+1,wz,Blocks.STONE_BRICK_WALL);
                if(dist==6)put(c,wx,y+2,wz,Blocks.LANTERN);
            }else if(dist==7)put(c,wx,y+1,wz,Blocks.DARK_OAK_SLAB);
            continue;
        }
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
        if(office&&v==front+1&&dist==3){
            if(secure){
                put(c,wx,y+1,wz,Blocks.TUFF_BRICK_WALL);
                put(c,wx,y+2,wz,Blocks.CHISELED_TUFF_BRICKS);
            }
            put(c,wx,y+3,wz,Blocks.LANTERN);
        }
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
 /** Mirrored bays open onto a five-block aisle; all walls and floor finishes are local columns. */
 private static void compactPrison(ChunkAccess c,int x,int z,int y,int u,int v,int m,int front,int back,
         int pairs,Block base,Block trim,Direction out,Direction across){
    int d=Math.abs(u-m), step=v-front, far=v==back?1:0;
    Direction towardAisle=u<m?across:across.getOpposite();
    Block masonry=Blocks.ANDESITE, cap=Blocks.POLISHED_ANDESITE;
    put(c,x,y,z,d==2?cap:d<=1?Blocks.SMOOTH_STONE:base);
    boolean end=step==0||far==1;
    boolean buttress=d>=7&&(step==0||far==1||step==5||step==12||step==17);
    int wallHeight=6;
    if(d>=7||end)for(int h=1;h<=wallHeight;h++){
        if(step==0&&d==0&&h<=2)continue;
        boolean window=(d==7&&!end&&!buttress&&(step==3||step==9||step==15)&&h>=3&&h<=4)
            ||(end&&d==4&&h>=3&&h<=4);
        if(d==8&&!buttress&&h!=wallHeight)continue;
        boolean arch=step==0&&(d==1&&h<=3||d==0&&h==4||d==2&&h==2);
        put(c,x,y+h,z,window?Blocks.IRON_BARS:arch||h==5?trim:h<=2||buttress?base:masonry);
    }
    if(step==0&&d==0)door(c,x,y+1,z,Blocks.SPRUCE_DOOR,out);
    // Tall central gable, stone eaves and dark slate stair roof, rather than a flat slab lid.
    int rise=Math.max(0,(8-d)/2),roof=7+rise;
    if(end)for(int h=7;h<roof;h++)put(c,x,y+h,z,h==roof-1?trim:base);
    put(c,x,y+roof,z,d==0?Blocks.DEEPSLATE_TILE_SLAB.defaultBlockState():
        Blocks.DEEPSLATE_TILE_STAIRS.defaultBlockState().setValue(StairBlock.FACING,towardAisle));
    if(step==1&&d==1||d==0&&step>=5&&v<back&&step%4==1){
        put(c,x,y+5,z,base);
        put(c,x,y+4,z,Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING,true));
    }
    if(step==3&&d==4)put(c,x,y+1,z,Blocks.DARK_OAK_STAIRS.defaultBlockState().setValue(StairBlock.FACING,towardAisle));
    if(step==4&&d==5)put(c,x,y+1,z,Blocks.BARREL);
    if(far==0&&v==back-1&&d>=3&&d<=5)put(c,x,y+1,z,Blocks.DARK_OAK_SLAB);
    if(d<3||d>6)return;
    for(int i=0;i<pairs;i++){
        int lateral=Math.abs(v-bayV(front,i));
        if(lateral>1)continue;
        put(c,x,y+4,z,base);
        if(d==3&&lateral==0){
            door(c,x,y+1,z,Blocks.IRON_DOOR,towardAisle);
            put(c,x,y+3,z,trim);
        }else if(d==3||d==6||lateral==1)for(int h=1;h<=3;h++)
            put(c,x,y+h,z,d==3&&h<=2?Blocks.IRON_BARS:base);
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
