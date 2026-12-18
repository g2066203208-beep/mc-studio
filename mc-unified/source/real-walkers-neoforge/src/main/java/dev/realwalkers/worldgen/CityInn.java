package dev.realwalkers.worldgen;

import java.util.*;
import net.minecraft.core.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.*;
import net.minecraft.world.level.chunk.ChunkAccess;
import static dev.realwalkers.worldgen.ClaimCityLayout.*;

final class CityInn {
    private CityInn(){}
    static CivicHallSite find(dev.realwalkers.territory.TerritoryHundredPlan.Claim c,OldTownRoadPlan plan,long seed,int faction){
        var market=plan.market;
        if(market==null)return null;
        CivicHallSite best=null;long score=Long.MAX_VALUE;
        for(int x=c.minX()+1;x<c.maxX()-1;x++)for(int z=c.minZ()+1;z<c.maxZ()-1;z++){
            boolean valid=true;
            for(int a=x;a<=x+1;a++)for(int b=z;b<=z+1;b++)
                if(!c.owns(a,b)||edge(c,a,b)!=0||plan.road(a,b)||plan.scenery(a,b)||market.owns(a,b)||
                   plan.hall!=null&&plan.hall.owns(a,b)||plan.chapel!=null&&plan.chapel.owns(a,b)||
                   plan.precinct!=null&&plan.precinct.owns(a,b))valid=false;
            if(!valid)continue;
            for(int face:new int[]{WEST,EAST,NORTH,SOUTH})for(int port=0;port<2;port++){
                int ax=face==WEST?x-1:face==EAST?x+2:x+port;
                int az=face==NORTH?z-1:face==SOUTH?z+2:z+port;
                if(!plan.road(ax,az))continue;
                long s=100L*(Math.abs(x+1-market.x()-market.size()/2)+Math.abs(z+1-market.z()-market.size()/2))+
                        Math.floorMod(style(seed,x,z,faction+face*17+port),89L);
                if(s<score){score=s;best=new CivicHallSite(x,z,2,face,port);}
            }
        }
        return best;
    }
    private static BlockPos at(CivicHallSite s,int u,int v,int y){return new BlockPos(s.worldX(u,v),y,s.worldZ(u,v));}
    static CityFirstGenerator.InnSite pins(CivicHallSite s,int y){
        var tables=new ArrayList<CityFirstGenerator.InnTable>();
        for(int v:new int[]{8,14,18})for(int u:new int[]{7,10,13})
            tables.add(new CityFirstGenerator.InnTable(tables.size()+1,at(s,u,v,y+2),at(s,u,v-1,y+1),at(s,u-1,v,y+1)));
        return new CityFirstGenerator.InnSite(at(s,16,5,y+1),at(s,19,8,y+2),at(s,24,16,y+1),
            at(s,24,17,y+1),at(s,23,17,y+1),at(s,11,11,y+1),at(s,16,24,y+1),at(s,23,15,y+2),
            List.of(at(s,8,8,y+6),at(s,8,17,y+6),at(s,23,8,y+6),at(s,23,17,y+6)),List.copyOf(tables));
    }
    static void build(ChunkAccess c,CivicHallSite site,int y,int palette){build(c,site,y,palette,false);}
    static void build(ChunkAccess c,CivicHallSite site,int y,int palette,boolean crafted){build(c,site,y,palette,crafted,false);}
    static void build(ChunkAccess c,CivicHallSite site,int y,int palette,boolean crafted,boolean secure){build(c,site,y,palette,crafted,secure,false);}
    static void build(ChunkAccess c,CivicHallSite site,int y,int palette,boolean crafted,boolean secure,boolean streetCraft){
        var cp=c.getPos();
        Direction out=switch(site.facing()){case WEST->Direction.WEST;case EAST->Direction.EAST;case NORTH->Direction.NORTH;default->Direction.SOUTH;};
        Direction in=out.getOpposite(), across=(site.facing()&12)!=0?Direction.EAST:Direction.SOUTH;
        Block stone=palette==1?Blocks.TUFF_BRICKS:palette==3?Blocks.DEEPSLATE_BRICKS:Blocks.STONE_BRICKS;
        Block panel=palette==3?Blocks.POLISHED_TUFF:palette==2?Blocks.TERRACOTTA:Blocks.CALCITE;
        Block roof=palette==1||palette==3?Blocks.DEEPSLATE_TILE_STAIRS:Blocks.DARK_OAK_STAIRS;
        Block timber=palette==3?Blocks.STRIPPED_SPRUCE_WOOD:Blocks.STRIPPED_DARK_OAK_WOOD;
        int port=site.port()*16+8;
        for(int z=cp.getMinBlockZ();z<=cp.getMaxBlockZ();z++)for(int x=cp.getMinBlockX();x<=cp.getMaxBlockX();x++){
            int u=site.u(x,z),v=site.v(x,z);
            boolean shell=u>=4&&u<=27&&v>=5&&v<=21;
            if(v<5&&(Math.abs(u-port)<=2||v>=1&&v<=4&&u>=Math.min(port,16)-2&&u<=Math.max(port,16)+2)||
               u>=5&&u<=26&&v>=22&&v<=28||u>=28&&u<=31&&v>=5&&v<=25){
                put(c,x,y,z,(u+v)%5==0?Blocks.GRAVEL:stone);
                if(v==28&&(u==6||u==24)){
                    put(c,x,y+1,z,Blocks.COBBLESTONE_WALL);put(c,x,y+2,z,Blocks.LANTERN);
                }
            }
            if(crafted&&v==4&&u>=13&&u<=19){
                if(secure&&(u==13||u==19))put(c,x,y+4,z,timber);
                else put(c,x,y+4,z,Blocks.DARK_OAK_SLAB.defaultBlockState().setValue(SlabBlock.TYPE,SlabType.TOP));
                if(u==13||u==19){
                    put(c,x,y+3,z,Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING,true));
                    put(c,x,y+5,z,Blocks.DARK_OAK_STAIRS.defaultBlockState().setValue(StairBlock.FACING,in));
                }
            }
            if(!shell)continue;
            boolean wall=u==4||u==27||v==5||v==21;
            put(c,x,y,z,wall?stone:Blocks.SPRUCE_PLANKS);
            boolean step=u>=14&&u<=15&&v>=13&&v<=17;
            if(!step||v==17)put(c,x,y+5,z,wall?timber:Blocks.SPRUCE_PLANKS);
            if(step){
                int h=v-12;
                if(h>1)put(c,x,y+h-1,z,Blocks.SPRUCE_PLANKS);
                var stair=Blocks.SPRUCE_STAIRS.defaultBlockState().setValue(StairBlock.FACING,in);
                put(c,x,y+h,z,h==5?Blocks.SPRUCE_PLANKS.defaultBlockState():stair);
            }
            boolean door=u==16&&(v==5||v==21)||u==27&&v==17;
            if(wall)for(int h=1;h<=10;h++){
                if(door&&h<=2)continue;
                boolean pane=(v==5||v==21)?u%6==2||u%6==3:v%5==2||v%5==3;
                boolean beam=h==5||h==10||((u==4||u==27)?v%5==0:u%6==0);
                if(!crafted)put(c,x,y+h,z,h==1?stone:beam?timber:pane&&(h==3||h==4||h==7||h==8)?Blocks.GLASS_PANE:panel);
                else {
                    boolean front=v==5||v==21;
                    boolean corner=(u==4||u==27)&&front;
                    boolean threshold=door&&h==3;
                    boolean sill=pane&&(h==2||h==6);
                    if(!beam&&pane&&(h==3||h==4||h==7||h==8)){
                        Direction wallFace=front?out:across;
                        put(c,x,y+h,z,DenseTownFabric.pane(wallFace.getAxis()==Direction.Axis.Z));
                    }else put(c,x,y+h,z,threshold||sill?Blocks.POLISHED_ANDESITE:corner||beam?timber:h==1?stone:panel);
                }
            }
            if(door){
                var face=v==5?out:v==21?in:across;
                var d=Blocks.SPRUCE_DOOR.defaultBlockState().setValue(DoorBlock.FACING,face);
                put(c,x,y+1,z,d);put(c,x,y+2,z,d.setValue(DoorBlock.HALF,DoubleBlockHalf.UPPER));
            }
            int rise=Math.min(v-5,21-v),top=11+(rise+1)/2;
            if(u==4||u==27)for(int k=11;k<top;k++)put(c,x,y+k,z,panel);
            if(crafted&&v==13){
                Block cap=roof==Blocks.DARK_OAK_STAIRS?Blocks.DARK_OAK_SLAB:Blocks.DEEPSLATE_TILE_SLAB;
                put(c,x,y+top,z,cap.defaultBlockState().setValue(SlabBlock.TYPE,SlabType.TOP));
            }else put(c,x,y+top,z,roof.defaultBlockState().setValue(StairBlock.FACING,v<=13?in:out));
            if(crafted&&(u==8||u==9||u==10||u==22||u==23||u==24)&&v>=6&&v<=8){
                int middle=u<16?9:23,riseWing=1-Math.abs(u-middle);
                if(secure){
                    for(int k=top+1;k<14+riseWing;k++)
                        put(c,x,y+k,z,v==6&&u==middle&&k==13?DenseTownFabric.pane(out.getAxis()==Direction.Axis.Z):timber.defaultBlockState());
                }else if(v==6)put(c,x,y+13,z,u==middle?DenseTownFabric.pane(out.getAxis()==Direction.Axis.Z):timber.defaultBlockState());
                put(c,x,y+14+riseWing,z,Blocks.BRICK_STAIRS.defaultBlockState().setValue(StairBlock.FACING,u<=middle?across:across.getOpposite()));
                if(secure)ArchitectureChecks.roofColumn(c,new BlockPos(x,y+14+riseWing,z));
            }
            // Projected timber gable rises from the existing roof, above every circulation floor.
            if(streetCraft&&u>=14&&u<=18&&v>=5&&v<=9){
                int crest=16-Math.abs(u-16);
                for(int k=top+1;k<crest;k++){
                    boolean light=v==5&&u==16&&(k==13||k==14);
                    put(c,x,y+k,z,light?DenseTownFabric.pane(out.getAxis()==Direction.Axis.Z):
                        (v==5&&(k==12||u==14||u==18)?timber:panel).defaultBlockState());
                }
                Block cap=roof==Blocks.DARK_OAK_STAIRS?Blocks.DARK_OAK_SLAB:Blocks.DEEPSLATE_TILE_SLAB;
                if(u==16)put(c,x,y+crest,z,cap.defaultBlockState().setValue(SlabBlock.TYPE,SlabType.TOP));
                else put(c,x,y+crest,z,roof.defaultBlockState().setValue(StairBlock.FACING,u<16?across:across.getOpposite()));
                ArchitectureChecks.roofColumn(c,new BlockPos(x,y+crest,z));
            }
            if(streetCraft&&(u==13||u==19)&&v==5){
                put(c,x,y+1,z,Blocks.POLISHED_ANDESITE);
                for(int k=2;k<=4;k++)put(c,x,y+k,z,timber);
            }
            if(u==19&&v==8){put(c,x,y+1,z,Blocks.DARK_OAK_PLANKS);entity(c,x,y+2,z,Blocks.LECTERN);}
            if((u==7||u==10||u==13)&&(v==8||v==14||v==18)){
                put(c,x,y+1,z,Blocks.DARK_OAK_PLANKS);entity(c,x,y+2,z,Blocks.LECTERN);
            }
            if((u==6||u==9||u==12)&&(v==8||v==14||v==18))entity(c,x,y+1,z,Blocks.BARREL);
            if((u==7||u==10||u==13)&&(v==9||v==15||v==19))
                put(c,x,y+1,z,Blocks.SPRUCE_STAIRS.defaultBlockState().setValue(StairBlock.FACING,out));
            if(u==24&&v==16)entity(c,x,y+1,z,Blocks.FURNACE);
            if(u==24&&v==17)entity(c,x,y+1,z,Blocks.BARREL);
            if(u>=22&&u<=25&&v==15)put(c,x,y+1,z,Blocks.SMOOTH_STONE);
            if(u==23&&v==15)entity(c,x,y+2,z,Blocks.LECTERN);
            if((u==6||u==25)&&(v==7||v==19))put(c,x,y+4,z,Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING,true));
            if(u==25&&v==16){for(int h=1;h<=top+2;h++)put(c,x,y+h,z,h<4?stone:Blocks.BRICKS);}
            // Private rooms flank an upstairs hall, with continuous clear access to the stair landing.
            if(!wall&&((u==12||u==20)&&v>=6&&v<=20||v==13&&(u<=12||u>=20))){
                boolean roomDoor=(u==12||u==20)&&(v==9||v==17);
                for(int h=6;h<=9;h++)if(!roomDoor||h>=8)put(c,x,y+h,z,h==9?timber:panel);
            }
            if((u==8||u==9||u==22||u==23)&&(v==8||v==17)){
                Direction facing=u<16?across.getOpposite():across;
                var bed=(palette==3?Blocks.PURPLE_BED:Blocks.RED_BED).defaultBlockState()
                    .setValue(BedBlock.FACING,facing).setValue(BedBlock.PART,u==8||u==23?BedPart.HEAD:BedPart.FOOT);
                put(c,x,y+6,z,bed);
            }
            if((u==10||u==21)&&(v==7||v==18))entity(c,x,y+6,z,Blocks.BARREL);
            if((u==8||u==23)&&(v==10||v==19)){
                put(c,x,y+9,z,timber);
                put(c,x,y+8,z,Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING,true));
            }
        }
    }
    private static void entity(ChunkAccess c,int x,int y,int z,Block b){
        put(c,x,y,z,b);var n=new CompoundTag();n.putString("id","DUMMY");n.putInt("x",x);n.putInt("y",y);n.putInt("z",z);c.setBlockEntityNbt(n);
    }
    private static void put(ChunkAccess c,int x,int y,int z,Block b){put(c,x,y,z,b.defaultBlockState());}
    private static void put(ChunkAccess c,int x,int y,int z,BlockState s){c.setBlockState(new BlockPos(x,y,z),s,false);}
}
