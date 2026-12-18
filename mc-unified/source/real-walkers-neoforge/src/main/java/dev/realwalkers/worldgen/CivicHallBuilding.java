package dev.realwalkers.worldgen;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;

/** Quarried base, public portico, two usable floors and a steep civic roof. */
final class CivicHallBuilding {
    private CivicHallBuilding(){}
    private static int front(CivicHallSite site){return site.width()/4;}
    private static int depth(CivicHallSite site){return site.width()>=64?32:site.width()>=48?26:18;}
    static CityFirstGenerator.CivicDesks desks(CivicHallSite site,int y){
        int m=site.width()/2, v=front(site)+11;
        return new CityFirstGenerator.CivicDesks(
            new BlockPos(site.worldX(m-7,v),y+2,site.worldZ(m-7,v)),
            new BlockPos(site.worldX(m+7,v),y+2,site.worldZ(m+7,v)));
    }
    static void build(ChunkAccess c,CivicHallSite site,int y,int palette,int revision,boolean articulated){
        var pos=c.getPos();
        int width=site.width(), mid=width/2, half=width>=64?24:width>=48?19:13;
        int left=mid-half,right=mid+half-1, front=front(site),back=front+depth(site)-1;
        int gable=13, leftStair=left+3, stepStart=front+(width>=48?8:5), storey=10;
        int port=site.port()*16+8;
        Block base=palette==1?Blocks.POLISHED_DEEPSLATE:palette==3?Blocks.POLISHED_BLACKSTONE_BRICKS:Blocks.STONE_BRICKS;
        Block band=palette==4?Blocks.POLISHED_TUFF:Blocks.POLISHED_ANDESITE;
        Block wall=palette==1?Blocks.TUFF_BRICKS:palette==3?Blocks.DEEPSLATE_BRICKS:Blocks.SMOOTH_SANDSTONE;
        Block mullion=palette==3?Blocks.BLACK_STAINED_GLASS:Blocks.BROWN_STAINED_GLASS;
        Block beam=Blocks.STRIPPED_DARK_OAK_WOOD, roof=Blocks.DEEPSLATE_TILE_STAIRS;
        Block flag=switch(palette){case 1->Blocks.ORANGE_WOOL;case 2->Blocks.PURPLE_WOOL;case 3->Blocks.BLACK_WOOL;
            case 4->Blocks.RED_WOOL;default->Blocks.GREEN_WOOL;};
        Direction in=switch(site.facing()){case 1->Direction.EAST;case 2->Direction.WEST;case 4->Direction.SOUTH;default->Direction.NORTH;};
        Direction rightward=(site.facing()&12)!=0?Direction.EAST:Direction.SOUTH;
        var pair=desks(site,y);
        for(int wz=pos.getMinBlockZ();wz<=pos.getMaxBlockZ();wz++)for(int wx=pos.getMinBlockX();wx<=pos.getMaxBlockX();wx++){
            int u=site.u(wx,wz),v=site.v(wx,wz),du=Math.abs(u-mid);
            boolean inside=u>=left&&u<=right&&v>=front&&v<=back;
            boolean square=v>=3&&v<front&&u>=left+1&&u<right;
            boolean align=(Math.abs(u-port)<=2&&v<=front/2)||(v>=front/2-2&&v<=front/2+2&&u>=Math.min(port,mid)-2&&u<=Math.max(port,mid)+2);
            if(square||align||v<=front&&du<=5){
                Block paving=(v==front-2||u==left+1||u==right-1)?band:(u+v)%9==0?Blocks.COBBLESTONE:base;
                put(c,wx,y,wz,paving);
            }
            boolean column=v==front-3&&(du==5||du==11);
            if(articulated&&v>=front-4&&v<front&&du<=11){
                // Broad stone bases carry real columns; the projecting canopy rests on their beam.
                int hd=11-du;
                int cap=9+hd/2;
                put(c,wx,y,wz,base);
                if(v==front-4&&(du==5||du==10))
                    for(int h=1;h<=7;h++)put(c,wx,y+h,wz,h==1||h==7?band:wall);
                put(c,wx,y+8,wz,beam);
                for(int h=9;h<cap;h++)put(c,wx,y+h,wz,v==front-4?wall:base);
                if(du==0)put(c,wx,y+cap,wz,Blocks.DEEPSLATE_TILES);
                if(du!=0)put(c,wx,y+cap,wz,roof.defaultBlockState()
                    .setValue(StairBlock.FACING,u<mid?rightward:rightward.getOpposite()));
                if(v==front-3&&du==7){
                    put(c,wx,y+7,wz,Blocks.CHAIN);
                    put(c,wx,y+6,wz,Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING,true));
                }
            }
            if(!articulated&&v>=front-5&&v<front&&du<=12){
                int ped=9+Math.max(0,(12-du)/3);
                put(c,wx,y+8,wz,band);put(c,wx,y+ped,wz,base);
                if(column)for(int h=1;h<8;h++)put(c,wx,y+h,wz,h<=2||h==7?band:wall);
                if(v==front-2&&(du==5||du==11))
                    put(c,wx,y+7,wz,Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING,true));
            }
            if(!inside){
                if(square&&v==front-8&&du==15){
                    put(c,wx,y+1,wz,band);put(c,wx,y+2,wz,Blocks.LANTERN);
                }
                if(v==back+2&&du<half-2)put(c,wx,y,wz,Blocks.COARSE_DIRT);
                continue;
            }
            boolean outer=u==left||u==right||v==front||v==back;
            boolean pier=outer&&((v==front||v==back)?(u-left)%8<=1:(v-front)%8<=1);
            boolean stairs=u>=leftStair&&u<=leftStair+2&&v>=stepStart&&v<stepStart+storey;
            boolean stairVoid=stairs&&v>=stepStart+5;
            put(c,wx,y,wz,outer?base:du<=2?band:Blocks.POLISHED_ANDESITE);
            if(!stairVoid)put(c,wx,y+storey,wz,outer?band:Blocks.DARK_OAK_PLANKS);
            if(outer)for(int h=1;h<=20;h++){
                int entryTop=7-Math.max(0,du-1);
                if(v==front&&du<=4&&h<=entryTop)continue;
                if(v==back&&u>=right-6&&u<=right-4&&h<=4)continue;
                int panel=(v==front||v==back)?Math.floorMod(u-left,8):Math.floorMod(v-front,8);
                boolean opening=!pier&&panel>=3&&panel<=5&&((h>=4&&h<=7)||(h>=13&&h<=17));
                boolean tall=v==front&&du>=5&&du<=8&&h>=13&&h<=19;
                Block b=h==2||h==9||h==11||h==19||h==20?band:opening||tall?mullion:pier?base:wall;
                if(v==front&&du<=5&&h==entryTop+1)b=band;
                put(c,wx,y+h,wz,b);
            }
            if(stairs){
                int step=v-stepStart+1;
                if(step>1)put(c,wx,y+step-1,wz,base);
                put(c,wx,y+step,wz,Blocks.STONE_BRICK_STAIRS.defaultBlockState().setValue(StairBlock.FACING,in));
            }
            if(articulated&&v==front&&du>=12){
                // Each floor gets matching paired lights, lintel and sill. Masonry separates every bay.
                int bay=Math.floorMod(u-left,8);
                boolean light=bay==2||bay==3||bay==5||bay==6;
                for(int h=1;h<=20;h++){
                    boolean window=light&&(h>=4&&h<=7||h>=13&&h<=17);
                    boolean reveal=(bay>=1&&bay<=7)&&(h==3||h==8||h==12||h==18);
                    put(c,wx,y+h,wz,window?mullion:reveal||h==10||h==20?band:
                        h<=2||bay==0||bay==4?base:wall);
                }
            }
            int roofRise=(int)Math.floor((double)Math.min(v-front,back-v)*0.51);
            int top=21+roofRise;
            if(u==left||u==right)for(int h=21;h<top;h++)put(c,wx,y+h,wz,wall);
            put(c,wx,y+top,wz,roof.defaultBlockState().setValue(StairBlock.FACING,
                v-front<=back-v?in:in.getOpposite()));
            if(v>=front&&v<=front+5&&du<=gable){
                int high=articulated?32-du*11/gable:32-(du*10/gable);
                for(int h=20;h<high;h++){
                    boolean display=h>=23&&h<=29&&du<=4&&du+Math.abs(h-26)<=5;
                    Block surface=display?(du+Math.abs(h-26)==5?band:flag):h==21||h==high-1?band:wall;
                    if(display&&du==0&&h>=26&&h<=29)surface=Blocks.GOLD_BLOCK;
                    if(display&&u==mid+1&&h==26)surface=Blocks.GOLD_BLOCK;
                    if(v<=front+1||articulated&&h>21+roofRise)put(c,wx,y+h,wz,surface);
                }
                put(c,wx,y+high,wz,roof.defaultBlockState().setValue(StairBlock.FACING,u<mid?rightward:rightward.getOpposite()));
            }
            if(!outer&&!stairs){
                int deskV=front+11;
                if(v==deskV&&(u>=mid-10&&u<=mid-4||u>=mid+4&&u<=mid+10))
                    put(c,wx,y+1,wz,Blocks.DARK_OAK_PLANKS);
                if(v>=front+18&&v<=back-3&&(u==right-3||u==right-4)&&v%4!=0){
                    put(c,wx,y+11,wz,Blocks.BOOKSHELF);put(c,wx,y+12,wz,Blocks.BOOKSHELF);
                }
                if(v>=front+4&&v<=front+9&&(du==7||du==8))
                    put(c,wx,y+11,wz,Blocks.SPRUCE_STAIRS.defaultBlockState().setValue(StairBlock.FACING,in));
                if(v==front+8&&du<=2)put(c,wx,y+11,wz,Blocks.DARK_OAK_PLANKS);
                if(v==front+7&&du<=2)put(c,wx,y+1,wz,Blocks.GREEN_CARPET);
                if(v==front+7&&(du==5||du==11))put(c,wx,y+9,wz,Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING,true));
                if(revision>=11)fitOut(c,wx,wz,y,u,v,mid,left,right,front,back,in,flag,band,revision>=28);
            }
            for(BlockPos p:new BlockPos[]{pair.squad(),pair.property()})if(wx==p.getX()&&wz==p.getZ()){
                put(c,wx,y+2,wz,Blocks.LECTERN.defaultBlockState().setValue(LecternBlock.FACING,in.getOpposite()));
                var n=new CompoundTag();n.putString("id","DUMMY");n.putInt("x",wx);n.putInt("y",y+2);n.putInt("z",wz);
                c.setBlockEntityNbt(n);
            }
        }
    }
    private static void fitOut(ChunkAccess c,int wx,int wz,int y,int u,int v,int mid,
                               int left,int right,int front,int back,Direction in,Block flag,Block trim,boolean secure){
        int dx=u-mid,d=Math.abs(dx),r=v-front;
        var bench=Blocks.SPRUCE_STAIRS.defaultBlockState().setValue(StairBlock.FACING,in);
        var hanging=Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING,true);
        // Timber ceiling ribs and paired, lower light sources above the public route.
        if(r==5||r==13||r==21||r==27&&v<=back-2)put(c,wx,y+9,wz,Blocks.STRIPPED_DARK_OAK_WOOD);
        if((d==5||d==13)&&(r==5||r==13||r==21||r==27&&v<=back-2)){
            for(int h=6;h<=8;h++)put(c,wx,y+h,wz,Blocks.CHAIN);
            put(c,wx,y+5,wz,hanging);
        }
        // A central aisle stays clear; benches sit out of the desk queues.
        if((r==5||r==8)&&d>=10&&d<=14)put(c,wx,y+1,wz,bench);
        if((r==5||r==8)&&d==15)put(c,wx,y+1,wz,Blocks.SPRUCE_PLANKS);
        if(r<=14&&d<=2)put(c,wx,y,wz,d==2?trim:Blocks.GREEN_TERRACOTTA);
        if(Math.abs(r-20)+d<=5&&v<=back-3)put(c,wx,y,wz,
            Math.abs(r-20)+d==5?trim:Math.abs(dx)+Math.abs(r-20)<2?flag:Blocks.GREEN_TERRACOTTA);
        // Low wing partitions break up the big hall without walling off the rear passage.
        if(r==17&&d>=8&&d<=17&&d!=12&&v<back-2){
            for(int h=1;h<=2;h++)put(c,wx,y+h,wz,Blocks.DARK_OAK_PLANKS);
            put(c,wx,y+3,wz,Blocks.SPRUCE_TRAPDOOR.defaultBlockState().setValue(TrapDoorBlock.OPEN,true)
                .setValue(TrapDoorBlock.FACING,in));
        }
        if(r>=20&&v<=back-3&&d>=10&&d<=14){
            if(r==22||r==26)put(c,wx,y+1,wz,secure&&d==13?Blocks.SPRUCE_PLANKS:Blocks.SPRUCE_SLAB);
            if(r==21||r==27)put(c,wx,y+1,wz,bench);
            if((r==22||r==26)&&d==13)put(c,wx,y+2,wz,Blocks.LANTERN);
        }
        if(u==right-2&&r>=18&&v<=back-3){
            for(int h=1;h<=3;h++)put(c,wx,y+h,wz,(r&1)==0?Blocks.BOOKSHELF:Blocks.CHISELED_BOOKSHELF);
        }
        // Upper assembly has a real table, seating, and a lit central floor.
        if(d<=2&&r>=11&&r<=19&&v<back-2)put(c,wx,y+11,wz,secure&&d==0&&(r==12||r==17)?Blocks.DARK_OAK_PLANKS:Blocks.DARK_OAK_SLAB);
        if(d==4&&r>=11&&r<=19&&r%2==1&&v<back-2)put(c,wx,y+11,wz,bench);
        if(d==0&&(r==12||r==17)&&v<back-2)put(c,wx,y+12,wz,Blocks.LANTERN);
    }
    private static void put(ChunkAccess c,int x,int y,int z,Block b){put(c,x,y,z,b.defaultBlockState());}
    private static void put(ChunkAccess c,int x,int y,int z,BlockState b){c.setBlockState(new BlockPos(x,y,z),b,false);}
}
