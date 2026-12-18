package dev.realwalkers.worldgen;

import java.util.*;
import net.minecraft.core.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.chunk.ChunkAccess;
import static dev.realwalkers.worldgen.ClaimCityLayout.style;

/** Everyday market: shops around the edges; close-set stalls around a small pedestrian court. */
final class MarketCourt {
    private record Booth(int x,int z,int w,int d,boolean shop,int facing,int hue){}
    private MarketCourt(){}
    static int shops(int width){return (int)layout(width).stream().filter(Booth::shop).count();}
    static int stalls(int width){return (int)layout(width).stream().filter(p->!p.shop()).count();}
    private static List<Booth> layout(int w){
        var b=new ArrayList<Booth>();int end=w-11,mid=w/2;
        for(int z=11;z+6<=end;z+=6){
            b.add(new Booth(7,z,7,6,true,1,z/6));
            b.add(new Booth(w-14,z,7,6,true,3,2+z/6));
        }
        for(int x=15;x+6<=w-15;x+=6)b.add(new Booth(x,w-11,6,6,true,2,x/6+2));
        for(int z=15;z+5<=w-13;z+=6){
            if(Math.abs(z+2-(mid+2))<=4)continue;
            int inset=z<mid?1:0;
            b.add(new Booth(mid-10+inset,z,6,5,false,1,z/6));
            b.add(new Booth(mid+4-inset,z+(z&1),6,5,false,3,1+z/6));
            if(w>=64){
                b.add(new Booth(17,z,4,5,false,3,z/6+2));
                b.add(new Booth(w-21,z+(z&1),4,5,false,1,3+z/6));
            }
        }
        return List.copyOf(b);
    }
    static List<CityFirstGenerator.MarketWorkplace> workplaces(CivicHallSite site,int y){
        var result=new ArrayList<CityFirstGenerator.MarketWorkplace>();
        for(var b:layout(site.width()))if(b.shop()){
            int door=(b.facing==2?b.w:b.d)/2;
            result.add(new CityFirstGenerator.MarketWorkplace(
                workPin(site,b,y,door,1),workPin(site,b,y,door,b.facing==2?b.d-2:b.w-2),
                workPin(site,b,y,1,b.facing==2?b.d-2:b.w-2),
                workPin(site,b,y,1,1),
                workPin(site,b,y,(b.facing==2?b.w:b.d)-2,1)));
        }
        return List.copyOf(result);
    }
    static List<BlockPos> approach(CivicHallSite site,BlockPos target){
        int w=site.width(),u=site.u(target.getX(),target.getZ()),v=site.v(target.getX(),target.getZ()),y=target.getY();
        for(var b:layout(w))if(b.shop()&&u>b.x&&u<b.x+b.w-1&&v>b.z&&v<b.z+b.d-1){
            int port=site.port()*16+8,cross=8,aisle=u<w/2?15:w-16;
            var points=new ArrayList<BlockPos>();
            point(points,site,y,port,-4);
            run(points,site,y,port,-4,port,cross);
            run(points,site,y,port,cross,aisle,cross);
            int landing=b.facing==2?w-12:v;
            run(points,site,y,aisle,cross,aisle,landing);
            if(b.facing==2)run(points,site,y,aisle,landing,u,landing);
            points.add(target);
            return List.copyOf(points);
        }
        return List.of();
    }
    private static void point(List<BlockPos> points,CivicHallSite s,int y,int u,int v){
        points.add(new BlockPos(s.worldX(u,v),y,s.worldZ(u,v)));
    }
    private static void run(List<BlockPos> points,CivicHallSite s,int y,int u,int v,int endU,int endV){
        int length=Math.abs(endU-u)+Math.abs(endV-v);
        int du=Integer.signum(endU-u),dv=Integer.signum(endV-v);
        for(int k=10;k<length;k+=10)point(points,s,y,u+k*du,v+k*dv);
        if(length>0)point(points,s,y,endU,endV);
    }
    private static BlockPos workPin(CivicHallSite s,Booth b,int y,int along,int in){
        int u=b.x+(b.facing==2?along:b.facing==1?b.w-1-in:in),v=b.z+(b.facing==2?in:along);
        return new BlockPos(s.worldX(u,v),y,s.worldZ(u,v));
    }
    static void build(ChunkAccess c,CivicHallSite site,int y,int palette,long seed){build(c,site,y,palette,seed,false);}
    static void build(ChunkAccess c,CivicHallSite site,int y,int palette,long seed,boolean crafted){build(c,site,y,palette,seed,crafted,false);}
    static void build(ChunkAccess c,CivicHallSite site,int y,int palette,long seed,boolean crafted,boolean streetCraft){
        int w=site.width(),mid=w/2,port=site.port()*16+8;
        var booths=layout(w);
        var wood=Blocks.STRIPPED_SPRUCE_WOOD;
        var inside=Direction.fromDelta(-site.dx(),0,-site.dz());
        var across=Direction.fromDelta(site.worldX(1,0)-site.worldX(0,0),0,site.worldZ(1,0)-site.worldZ(0,0));
        Block[] awnings=palette==3?new Block[]{Blocks.GRAY_WOOL,Blocks.BROWN_WOOL,Blocks.LIGHT_GRAY_WOOL,Blocks.PURPLE_WOOL}:
            new Block[]{Blocks.BROWN_WOOL,Blocks.RED_WOOL,Blocks.YELLOW_WOOL,Blocks.GREEN_WOOL};
        var cp=c.getPos();
        for(int z=cp.getMinBlockZ();z<=cp.getMaxBlockZ();z++)for(int x=cp.getMinBlockX();x<=cp.getMaxBlockX();x++){
            int u=site.u(x,z),v=site.v(x,z);if(u<0||v<0||u>=w||v>=w)continue;
            int edge=Math.min(u,w-1-u);
            boolean entry=v<=6&&Math.abs(u-port)<=5;
            boolean apron=v>=4&&v<=9&&Math.abs(u-port)<=5;
            boolean cross=v>=7&&v<=10&&u>=2&&u<=w-3;
            boolean carts=edge>=1&&edge<=6&&v>=7&&v<=w-3;
            boolean rear=v>=w-5&&v<=w-3&&u>=2&&u<=w-3;
            boolean core=v>=11&&v<=w-6&&u>=7&&u<w-7;
            if(!(entry||apron||cross||carts||rear||core))continue;
            long h=style(seed,x,z,palette);
            Block ground=entry||apron?((h&15)==0?Blocks.ANDESITE:Blocks.COBBLESTONE):
                carts||rear?(Math.floorMod(h,9)==0?Blocks.COARSE_DIRT:Blocks.GRAVEL):
                (h&15)==0?Blocks.MOSSY_COBBLESTONE:(h&3)==0?Blocks.ANDESITE:Blocks.COBBLESTONE;
            put(c,x,y,z,ground);
            Booth b=null;for(var k:booths)if(u>=k.x&&u<k.x+k.w&&v>=k.z&&v<k.z+k.d){b=k;break;}
            if(b==null)continue;
            int a=u-b.x,j=v-b.z;
            int depth=b.facing==2?b.d:b.w,longer=b.facing==2?b.w:b.d;
            int along=b.facing==2?a:j;
            int in=b.facing==1?b.w-1-a:b.facing==3?a:j;
            int door=longer/2;
            Direction face=b.facing==1?across:b.facing==3?across.getOpposite():inside.getOpposite();
            if(b.shop){
                boolean corner=along==0||along==longer-1;
                boolean wall=corner||in==0||in==depth-1;
                boolean entrance=along==door&&(in==0||in==depth-1);
                put(c,x,y,z,streetCraft&&entrance?Blocks.POLISHED_ANDESITE:Blocks.SPRUCE_PLANKS);
                if(wall)for(int k=1;k<=4;k++){
                    if(entrance&&k<=2)continue;
                    boolean pane=in==0&&k==2&&Math.abs(along-door)==1;
                    var plaster=streetCraft?switch(Math.floorMod(b.hue,4)){
                        case 0->Blocks.CALCITE;case 1->Blocks.WHITE_TERRACOTTA;
                        case 2->Blocks.PACKED_MUD;default->Blocks.LIGHT_GRAY_TERRACOTTA;
                    }:(b.hue&1)==0?Blocks.CALCITE:Blocks.WHITE_TERRACOTTA;
                    if(!crafted)put(c,x,y+k,z,pane?Blocks.GLASS:corner||k==4?wood:k==1?Blocks.COBBLESTONE:plaster);
                    else if(pane)put(c,x,y+k,z,DenseTownFabric.pane(face.getAxis()==Direction.Axis.Z));
                    else {
                        boolean jamb=in==0&&Math.abs(along-door)==1&&k==3;
                        boolean sill=in==0&&Math.abs(along-door)==1&&k==1;
                        Block frame=corner||k==4||jamb?wood:k==1?(sill?Blocks.POLISHED_ANDESITE:Blocks.TUFF_BRICKS):plaster;
                        put(c,x,y+k,z,frame);
                    }
                }
                if(entrance){
                    var s=Blocks.SPRUCE_DOOR.defaultBlockState().setValue(DoorBlock.FACING,in==0?face:face.getOpposite());
                    put(c,x,y+1,z,s);put(c,x,y+2,z,s.setValue(DoorBlock.HALF,DoubleBlockHalf.UPPER));
                }
                int pitch=Math.min(in,depth-1-in);
                if(corner)for(int k=5;k<=4+pitch;k++)put(c,x,y+k,z,wood);
                var roof=(b.hue&3)==1?Blocks.DARK_OAK_STAIRS:(b.hue&3)==2?Blocks.DEEPSLATE_TILE_STAIRS:Blocks.BRICK_STAIRS;
                var slope=in<depth/2?face.getOpposite():face;
                int height=y+5+pitch;
                if(crafted&&in*2>=depth-2&&in*2<=depth){
                    var cap=roof==Blocks.DARK_OAK_STAIRS?Blocks.DARK_OAK_SLAB:roof==Blocks.BRICK_STAIRS?Blocks.BRICK_SLAB:Blocks.DEEPSLATE_TILE_SLAB;
                    put(c,x,height,z,cap.defaultBlockState().setValue(SlabBlock.TYPE,net.minecraft.world.level.block.state.properties.SlabType.TOP));
                }else put(c,x,height,z,roof.defaultBlockState().setValue(StairBlock.FACING,slope));
                if(crafted&&(in==0||in==depth-1)&&along==door)
                    put(c,x,y+3,z,Blocks.DARK_OAK_STAIRS.defaultBlockState().setValue(StairBlock.FACING,slope)
                        .setValue(StairBlock.HALF,net.minecraft.world.level.block.state.properties.Half.TOP));
                if(crafted&&corner&&(in==0||in==depth-1))put(c,x,y+4,z,Blocks.DARK_OAK_WOOD);
                if(streetCraft&&in==0){
                    if(corner)put(c,x,y+1,z,Blocks.POLISHED_ANDESITE);
                    if(!corner&&Math.abs(along-door)==1)put(c,x,y+4,z,Blocks.DARK_OAK_WOOD);
                    if(along==door)put(c,x,y+4,z,Blocks.STRIPPED_DARK_OAK_WOOD);
                }
                if(in==depth-2&&(along==1||along==longer-2))barrel(c,x,y+1,z);
                if(in==1&&along==longer-2)put(c,x,y+1,z,Blocks.CRAFTING_TABLE);
                if(in==0&&along==1)put(c,x,y+3,z,Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING,true));
            }else{
                int roof=3+(b.hue&1);
                boolean end=along==0||along==longer-1;
                if(end&&(in==0||in==depth-1))for(int k=1;k<roof;k++)put(c,x,y+k,z,Blocks.SPRUCE_FENCE);
                if(in==0&&!end)put(c,x,y+1,z,Blocks.SPRUCE_SLAB);
                if(in==depth-2&&along==door)barrel(c,x,y+1,z);
                if(in==1&&along==2)put(c,x,y+1,z,(b.hue&1)==0?Blocks.COMPOSTER:Blocks.OAK_TRAPDOOR);
                int arch=along==longer/2||along==(longer-1)/2?1:0;
                var color=awnings[Math.floorMod(b.hue+palette,awnings.length)];
                put(c,x,y+roof+arch,z,(along==0||along==longer-1)?Blocks.SPRUCE_SLAB:color);
                if(in==0&&!end)put(c,x,y+roof-1,z,crafted&&along%2==0?Blocks.WHITE_WOOL:color);
                if(crafted&&!end&&along%2==0)put(c,x,y+roof+arch,z,Blocks.WHITE_WOOL);
                if(streetCraft&&!end){
                    Block stripe=(along+(b.hue&1))%3==0?Blocks.WHITE_WOOL:color;
                    put(c,x,y+roof+arch,z,stripe);
                    if(in==0)put(c,x,y+roof-1,z,stripe);
                    if((in==0||in==depth-1)&&arch==1)put(c,x,y+roof,z,wood);
                }
                if(crafted&&end&&(in==0||in==depth-1)){
                    put(c,x,y+1,z,Blocks.TUFF_BRICK_WALL);
                    put(c,x,y+roof,z,Blocks.STRIPPED_SPRUCE_WOOD);
                }
                if(crafted&&end&&in==1)put(c,x,y+roof-1,z,Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING,true));
            }
        }
    }
    private static void barrel(ChunkAccess c,int x,int y,int z){
        put(c,x,y,z,Blocks.BARREL);
        var n=new CompoundTag();n.putString("id","DUMMY");n.putInt("x",x);n.putInt("y",y);n.putInt("z",z);c.setBlockEntityNbt(n);
    }
    private static void put(ChunkAccess c,int x,int y,int z,Block b){put(c,x,y,z,b.defaultBlockState());}
    private static void put(ChunkAccess c,int x,int y,int z,BlockState b){c.setBlockState(new BlockPos(x,y,z),b,false);}
}
