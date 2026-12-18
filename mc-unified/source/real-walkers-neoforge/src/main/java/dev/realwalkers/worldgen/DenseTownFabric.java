package dev.realwalkers.worldgen;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.chunk.ChunkAccess;
import static dev.realwalkers.worldgen.ClaimCityLayout.*;

/** Two attached narrow houses around a shared recessed passage; both keep real doors and street access. */
final class DenseTownFabric {
    private DenseTownFabric(){}
    static boolean compact(int u,int v){return Math.abs(u)+Math.abs(v)<=12&&Math.max(Math.abs(u),Math.abs(v))<=8;}
    static boolean rows(int u,int v,CityFirstLayout.Parcel lot){
        return lot.use()==CityFirstLayout.Use.HOME&&compact(u,v)&&(lot.faceX()!=0||lot.faceZ()!=0);
    }
    static boolean rows(int u,int v,CityFirstLayout.Parcel lot,int revision){
        return rows(u,v,lot)||revision>=25&&Math.abs(u)+Math.abs(v)<=15&&Math.max(Math.abs(u),Math.abs(v))<=10&&
            lot.use()==CityFirstLayout.Use.HOME&&(lot.faceX()!=0||lot.faceZ()!=0);
    }
    static BlockState pane(boolean alongX){
        return Blocks.GLASS_PANE.defaultBlockState()
            .setValue(IronBarsBlock.EAST,alongX).setValue(IronBarsBlock.WEST,alongX)
            .setValue(IronBarsBlock.NORTH,!alongX).setValue(IronBarsBlock.SOUTH,!alongX);
    }
    private static Direction towardStreet(CityFirstLayout.Parcel lot){
        return lot.faceX()<0?Direction.WEST:lot.faceX()>0?Direction.EAST:
            lot.faceZ()<0?Direction.NORTH:Direction.SOUTH;
    }
    private static int x(CityFirstLayout.Parcel lot,int u,int v){return lot.faceX()==0?u:lot.faceX()<0?v:15-v;}
    private static int z(CityFirstLayout.Parcel lot,int u,int v){return lot.faceZ()==0?u:lot.faceZ()<0?v:15-v;}
    static BlockPos bed(int x,int y,int z,CityFirstLayout.Parcel lot,int bay){
        int u=bay==0?3:12,v=9;
        return new BlockPos(x+x(lot,u,v),y+1,z+z(lot,u,v));
    }
    static void build(ChunkAccess chunk,int y,int palette,CityFirstLayout.Parcel lot,long worldSeed,boolean crafted){
        var cp=chunk.getPos();
        int x0=cp.getMinBlockX(),z0=cp.getMinBlockZ();
        long seed=style(worldSeed,cp.x,cp.z,palette);
        var out=towardStreet(lot);
        var towardRear=out.getOpposite();
        Block wallBase=palette==1?Blocks.TUFF_BRICKS:palette==3?Blocks.DEEPSLATE_BRICKS:Blocks.STONE_BRICKS;
        boolean pass=(seed&15)==1;
        for(int bay=0;bay<2;bay++){
            long k=mix(seed+bay*0x632be59bd9b4e019L);
            int lo=bay*8+(pass&&bay==1?1:0),hi=bay*8+7-(pass&&bay==0?1:0);
            int front=1+(int)(k&1),rear=11+(int)(k>>>5&3);
            int floors=(k&16)==0?2:3,body=5*floors;
            int entrance=bay==0?3:12;
            Block infill=switch((int)Math.floorMod(k>>>8,4L)){case 0->Blocks.CALCITE;case 1->Blocks.SMOOTH_SANDSTONE;
                case 2->Blocks.OAK_PLANKS;default->Blocks.WHITE_TERRACOTTA;};
            Block timber=(k&128)==0?Blocks.STRIPPED_DARK_OAK_WOOD:Blocks.STRIPPED_SPRUCE_WOOD;
            Block ridge=switch((int)Math.floorMod(k>>>11,4L)){case 0->Blocks.DARK_OAK_STAIRS;
                case 1->Blocks.BRICK_STAIRS;case 2->Blocks.DEEPSLATE_TILE_STAIRS;default->Blocks.SPRUCE_STAIRS;};
            var across=lot.faceX()==0?Direction.EAST:Direction.SOUTH;
            for(int v=0;v<16;v++)for(int u=lo;u<=hi;u++){
                int wx=x0+x(lot,u,v),wz=z0+z(lot,u,v);
                if(v<front){put(chunk,wx,y,wz,v==0?Blocks.COBBLESTONE:wallBase);continue;}
                if(v>rear){
                    if(v<15&&((u+v)&3)==0)put(chunk,wx,y+1,wz,Blocks.FERN);
                    continue;
                }
                boolean shell=u==lo||u==hi||v==front||v==rear;
                boolean stair=u==lo+1&&v>=front+1&&v<=front+5;
                boolean returnStair=floors==3&&u==lo+2&&v>=front+1&&v<=front+5;
                put(chunk,wx,y,wz,shell?wallBase:Blocks.SPRUCE_PLANKS);
                for(int h=1;h<=body;h++){
                    boolean landing=h%5==0;
                    if(shell){
                        if(v==front&&u==entrance&&h<=2)continue;
                        if(crafted){
                            boolean facade=v==front||v==rear;
                            boolean post=u==lo||u==hi;
                            int within=h%5;
                            int w=u-entrance;
                            boolean tall=(k&32)!=0;
                            boolean win=facade&&!post&&(
                                h==2&&Math.abs(w)==2&&v==front||
                                h>=6&&(within==2||within==3&&tall)&&
                                   (tall?Math.abs(w)==1:w==0||w==1));
                            boolean sill=facade&&!post&&h>=6&&within==1&&(tall?Math.abs(w)==1:w==0||w==1);
                            boolean sash=facade&&!post&&tall&&h>=6&&within>=2&&within<=3&&w==0;
                            boolean sideBrace=!facade&&(v==front+2||v==rear-2)&&
                                (within==2||within==3||(within==1&&v==front+2));
                            if(win)put(chunk,wx,y+h,wz,pane(lot.faceX()==0));
                            else put(chunk,wx,y+h,wz,sill?Blocks.CHISELED_STONE_BRICKS:
                                post||landing||sash||sideBrace?timber:h==1?wallBase:infill);
                            continue;
                        }
                        boolean glass=(v==rear||v==front)&&(u==entrance||u==entrance+1)&&
                            (h%5==2||h%5==3)&&!(h<=3&&u==entrance&&v==front);
                        boolean storefront=v==front&&h<=3&&h>=1&&Math.abs(u-entrance)==2;
                        boolean beam=landing||u==lo||u==hi;
                        put(chunk,wx,y+h,wz,beam?timber:glass||storefront?Blocks.GLASS:h==1?wallBase:infill);
                    }else if(landing&&!(stair&&v>=front+3&&h==5||returnStair&&v<=front+3&&h==10)){
                        put(chunk,wx,y+h,wz,Blocks.SPRUCE_PLANKS);
                    }
                }
                if(stair)put(chunk,wx,y+v-front,wz,Blocks.SPRUCE_STAIRS.defaultBlockState().setValue(StairBlock.FACING,towardRear));
                if(returnStair)put(chunk,wx,y+11-(v-front),wz,Blocks.SPRUCE_STAIRS.defaultBlockState().setValue(StairBlock.FACING,out));
                // Ridge faces the street, so adjacent houses read as individual narrow gables.
                int pitch=Math.min(u-lo,hi-u);
                for(int h=body+1;h<=body+pitch;h++)if(v==front||v==rear)put(chunk,wx,y+h,wz,infill);
                Direction slope=u<=entrance?across:across.getOpposite();
                put(chunk,wx,y+body+1+pitch,wz,ridge.defaultBlockState().setValue(StairBlock.FACING,slope));
                if(v==front&&u==entrance){
                    if(crafted)put(chunk,wx,y+3,wz,timber);
                    else put(chunk,wx,y+4,wz,Blocks.SPRUCE_TRAPDOOR);
                }
            }
            int wx=x0+x(lot,entrance,front),wz=z0+z(lot,entrance,front);
            var door=Blocks.SPRUCE_DOOR.defaultBlockState().setValue(DoorBlock.FACING,out);
            put(chunk,wx,y+1,wz,door);
            put(chunk,wx,y+2,wz,door.setValue(DoorBlock.HALF,DoubleBlockHalf.UPPER));
            var p=bed(x0,y,z0,lot,bay);var foot=p.relative(out);
            var bed=Blocks.GREEN_BED.defaultBlockState().setValue(BedBlock.FACING,towardRear);
            put(chunk,foot.getX(),foot.getY(),foot.getZ(),bed);
            put(chunk,p.getX(),p.getY(),p.getZ(),bed.setValue(BedBlock.PART,BedPart.HEAD));
            defer(chunk,foot);defer(chunk,p);
        }
        if(pass)for(int u=7;u<=8;u++)for(int v=0;v<15;v++)
            put(chunk,x0+x(lot,u,v),y,z0+z(lot,u,v),Blocks.COBBLESTONE);
    }
    private static void defer(ChunkAccess c,BlockPos p){
        var n=new CompoundTag();n.putString("id","DUMMY");n.putInt("x",p.getX());n.putInt("y",p.getY());n.putInt("z",p.getZ());c.setBlockEntityNbt(n);
    }
    private static void put(ChunkAccess c,int x,int y,int z,Block b){put(c,x,y,z,b.defaultBlockState());}
    private static void put(ChunkAccess c,int x,int y,int z,BlockState b){c.setBlockState(new BlockPos(x,y,z),b,false);}
}
