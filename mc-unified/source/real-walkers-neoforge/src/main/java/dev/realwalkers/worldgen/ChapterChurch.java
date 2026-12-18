package dev.realwalkers.worldgen;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BellAttachType;
import net.minecraft.world.level.chunk.ChunkAccess;

/** Streetside worship landmark: a bell tower, vaulted-looking timber nave, and a choir. */
final class ChapterChurch {
    private ChapterChurch(){}
    private static int start(CivicHallSite p){return p.width()==48?8:6;}
    private static int end(CivicHallSite p){return p.width()-7;}
    static BlockPos lectern(CivicHallSite p,int y){
        return new BlockPos(p.worldX(p.width()/2,end(p)-5),y+2,p.worldZ(p.width()/2,end(p)-5));
    }
    static void build(ChunkAccess c,CivicHallSite p,int y,int palette){
        var cp=c.getPos();int mid=p.width()/2,front=start(p),back=end(p);
        int half=p.width()==48?12:9,port=p.port()*16+8;
        Direction inner=switch(p.facing()){case 1->Direction.EAST;case 2->Direction.WEST;case 4->Direction.SOUTH;default->Direction.NORTH;};
        Direction across=(p.facing()&12)!=0?Direction.EAST:Direction.SOUTH;
        Block base=switch(palette){case 1->Blocks.TUFF_BRICKS;case 3->Blocks.POLISHED_BLACKSTONE_BRICKS;
            case 4->Blocks.MUD_BRICKS;default->Blocks.STONE_BRICKS;};
        Block dressed=switch(palette){case 1->Blocks.POLISHED_ANDESITE;case 2->Blocks.CALCITE;
            case 3->Blocks.POLISHED_BLACKSTONE;default->Blocks.SMOOTH_SANDSTONE;};
        Block trim=palette==3?Blocks.POLISHED_BASALT:Blocks.POLISHED_ANDESITE;
        Block color=switch(palette){case 1->Blocks.ORANGE_STAINED_GLASS;case 2->Blocks.PURPLE_STAINED_GLASS;
            case 3->Blocks.RED_STAINED_GLASS;case 4->Blocks.CYAN_STAINED_GLASS;default->Blocks.LIME_STAINED_GLASS;};
        Block offset=palette==3?Blocks.PURPLE_STAINED_GLASS:Blocks.YELLOW_STAINED_GLASS;
        Block emblem=switch(palette){case 1->Blocks.WAXED_CUT_COPPER;case 2->Blocks.AMETHYST_BLOCK;
            case 3->Blocks.REDSTONE_BLOCK;case 4->Blocks.LAPIS_BLOCK;default->Blocks.EMERALD_BLOCK;};
        Block roof=palette==1?Blocks.BRICK_STAIRS:palette==4?Blocks.DARK_OAK_STAIRS:Blocks.DEEPSLATE_TILE_STAIRS;
        var stairs=Blocks.SPRUCE_STAIRS.defaultBlockState().setValue(StairBlock.FACING,inner);
        var hanging=Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING,true);
        var stand=lectern(p,y);
        for(int wz=cp.getMinBlockZ();wz<=cp.getMaxBlockZ();wz++)for(int wx=cp.getMinBlockX();wx<=cp.getMaxBlockX();wx++){
            int u=p.u(wx,wz),v=p.v(wx,wz),d=Math.abs(u-mid),side=u-mid;
            if(v<front&&(d<=5||v<=3&&Math.abs(u-port)<=2||
                    v>=2&&v<=4&&u>=Math.min(mid,port)-2&&u<=Math.max(mid,port)+2))
                put(c,wx,y,wz,d<=1?trim:base);
            boolean nave=d<=half&&v>=front&&v<=back;
            boolean tower=d<=5&&v>=front-2&&v<=front+7;
            if(!nave&&!tower){
                if(d>=half+2&&u>=1&&u<=p.width()-2&&v>=front+6&&v<=back-2){
                    shelter(c,p,y,wx,wz,u,v,front,back,half,base,dressed,inner,side>0);
                    continue;
                }
                if((d==half+3||d==half+4)&&v>=4&&v<front+6)put(c,wx,y,wz,base);
                if(v>=front&&v<=back&&(d==half+1)&&(v-front)%8==2)
                    for(int h=1;h<=6;h++)put(c,wx,y+h,wz,h==6?trim:base);
                if(v<front-2&&d==8&&v==3){
                    put(c,wx,y+1,wz,trim);put(c,wx,y+2,wz,Blocks.LANTERN);
                }
                continue;
            }
            boolean facade=v==front||v==back||d==half;
            int porch=Math.abs(side)<=3?8-Math.max(0,d-1):0;
            if(nave){
                put(c,wx,y,wz,d<=2?trim:base);
                if(facade)for(int h=1;h<=15;h++){
                    if(v==front&&h<=porch)continue;
                    int bay=(v-front)%8;
                    boolean tall=d==half&&bay>=2&&bay<=4&&(h>=4&&h<=11&&(!(h==11)||bay==3));
                    boolean rose=v==back&&Math.abs(d)+Math.abs(h-10)<=5;
                    Block b=tall||rose?((h+v+u)%5==0?offset:color):
                        h==1||h==3||h==13||h==15||d==half&&bay<=1?base:dressed;
                    put(c,wx,y+h,wz,b);
                }
                int rise=(half-d)*3/4;
                if(v==front||v==back)for(int h=16;h<16+rise;h++)put(c,wx,y+h,wz,dressed);
                put(c,wx,y+16+rise,wz,roof.defaultBlockState().setValue(StairBlock.FACING,side<0?across:across.getOpposite()));
                if(!facade){
                    if((v-front)%8==3){
                        put(c,wx,y+13,wz,Blocks.STRIPPED_SPRUCE_WOOD);
                        if(d==5){
                            for(int h=8;h<=12;h++)put(c,wx,y+h,wz,Blocks.CHAIN);
                            put(c,wx,y+7,wz,hanging);
                        }
                    }
                    if(v>=front+6&&v<=back-8&&(v-front)%4==2&&d>=3&&d<=half-2)
                        put(c,wx,y+1,wz,stairs);
                    if(v>=back-7&&v<=back-2&&d<=half-2)put(c,wx,y+1,wz,trim);
                    if(v==back-3&&d<=3)put(c,wx,y+2,wz,Blocks.SMOOTH_QUARTZ);
                    if(v==back-3&&d==3)put(c,wx,y+3,wz,Blocks.LANTERN);
                    if(v<back-7&&d==0&&(v-front)%3!=0)
                        put(c,wx,y+1,wz,palette==3?Blocks.RED_CARPET:Blocks.GREEN_CARPET);
                }
            }
            if(tower){
                int lower=front-2,upper=front+7,tc=front+2,dv=Math.abs(v-tc);
                boolean edge=d==5||v==lower||v==upper;
                if(edge)for(int h=1;h<=27;h++){
                    if(h<=porch&&(v==lower||v==upper))continue;
                    boolean belfry=h>=21&&h<=25&&(d==5&&dv<=2||v==lower&&d<=2||v==upper&&d<=2);
                    if(belfry)continue;
                    boolean sigil=v==lower&&d+Math.abs(h-17)<=2;
                    put(c,wx,y+h,wz,sigil?emblem:h==3||h==12||h==20||h==26||d==5&&dv==4?trim:dressed);
                }
                if(!edge)for(int h=16;h<=26;h++)put(c,wx,y+h,wz,Blocks.AIR);
                put(c,wx,y+27,wz,base);
                int rise=(5-Math.max(d,Math.min(5,dv)))*(palette==2?3:palette==1||palette==4?1:2);
                for(int h=28;h<28+Math.max(0,rise);h++)put(c,wx,y+h,wz,base);
                var climb=d>=dv?(side<0?across:across.getOpposite()):(v<tc?inner:inner.getOpposite());
                put(c,wx,y+28+Math.max(0,rise),wz,roof.defaultBlockState().setValue(StairBlock.FACING,climb));
                if(d==0&&v==tc){
                    put(c,wx,y+25,wz,Blocks.SPRUCE_PLANKS);
                    put(c,wx,y+24,wz,Blocks.BELL.defaultBlockState().setValue(BellBlock.FACING,inner)
                        .setValue(BellBlock.ATTACHMENT,BellAttachType.CEILING));
                    defer(c,wx,y+24,wz);
                }
            }
            if(wx==stand.getX()&&wz==stand.getZ()){
                put(c,wx,y+2,wz,Blocks.LECTERN.defaultBlockState().setValue(LecternBlock.FACING,inner.getOpposite()));
                defer(c,wx,y+2,wz);
            }
        }
    }
    private static void shelter(ChunkAccess c,CivicHallSite p,int y,int x,int z,int u,int v,int start,int end,
                                int half,Block base,Block dressed,Direction in,boolean childWing){
        int mid=p.width()/2,near=start+6,far=end-2;
        int lo=childWing?mid+half+2:1,hi=childWing?p.width()-2:mid-half-2;
        int door=childWing?lo+1:hi-1,bedU=childWing?hi-1:lo+1;
        boolean edge=u==lo||u==hi||v==near||v==far;
        put(c,x,y,z,edge?base:Blocks.SPRUCE_PLANKS);
        if(edge)for(int h=1;h<=5;h++){
            if(v==near&&u==door&&h<=2)continue;
            boolean window=(u==lo||u==hi)&&v%5==2&&h>=2&&h<=3;
            put(c,x,y+h,z,h==1?base:window?Blocks.GLASS:dressed);
        }
        if(v==near&&u==door){
            var state=(childWing?Blocks.BIRCH_DOOR:Blocks.SPRUCE_DOOR).defaultBlockState().setValue(DoorBlock.FACING,in.getOpposite());
            put(c,x,y+1,z,state);
            put(c,x,y+2,z,state.setValue(DoorBlock.HALF,net.minecraft.world.level.block.state.properties.DoubleBlockHalf.UPPER));
        }
        int inset=Math.min(u-lo,hi-u)/2;
        boolean first=u<=(lo+hi)/2;
        Direction cross=(p.facing()&12)!=0?Direction.EAST:Direction.SOUTH;
        for(int h=6;h<6+inset;h++)if(v==near||v==far)put(c,x,y+h,z,dressed);
        Block tile=childWing?Blocks.SPRUCE_STAIRS:Blocks.DARK_OAK_STAIRS;
        put(c,x,y+6+inset,z,tile.defaultBlockState().setValue(StairBlock.FACING,first?cross:cross.getOpposite()));
        if(u==door&&v>near+2&&v<far-1&&(v-near)%6==2)
            put(c,x,y+5,z,Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING,true));
        if(u==bedU&&v>near+1&&v<far-1){
            int b=Math.floorMod(v-near,4);
            if(b==2||b==3){
                var part=b==3?net.minecraft.world.level.block.state.properties.BedPart.HEAD:net.minecraft.world.level.block.state.properties.BedPart.FOOT;
                var bed=childWing?Blocks.YELLOW_BED:Blocks.BROWN_BED;
                put(c,x,y+1,z,bed.defaultBlockState().setValue(BedBlock.FACING,in).setValue(BedBlock.PART,part));
                defer(c,x,y+1,z);
            }
        }
    }
    private static void defer(ChunkAccess c,int x,int y,int z){
        var n=new CompoundTag();n.putString("id","DUMMY");n.putInt("x",x);n.putInt("y",y);n.putInt("z",z);
        c.setBlockEntityNbt(n);
    }
    private static void put(ChunkAccess c,int x,int y,int z,Block b){put(c,x,y,z,b.defaultBlockState());}
    private static void put(ChunkAccess c,int x,int y,int z,BlockState b){c.setBlockState(new BlockPos(x,y,z),b,false);}
}
