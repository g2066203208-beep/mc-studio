package dev.realwalkers.worldgen;

import dev.realwalkers.territory.TerritoryHundredPlan.Claim;
import java.util.*;
import net.minecraft.core.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import static dev.realwalkers.worldgen.ClaimCityLayout.*;

/** Inner-wall food belt. No arterial, civic site, wall, or foreign block is repurposed. */
final class FoodDistrict {
    record District(List<ChunkPos> fields,List<ChunkPos> paddocks,int fieldFront,int stockFront,boolean broad){
        boolean farm(ChunkPos p){return fields.contains(p);}
        boolean ranch(ChunkPos p){return paddocks.contains(p);}
    }
    private FoodDistrict(){}
    private static final int[] DIRS={WEST,EAST,NORTH,SOUTH};
    static int dx(int f){return f==WEST?-1:f==EAST?1:0;}
    static int dz(int f){return f==NORTH?-1:f==SOUTH?1:0;}
    private static boolean owns(CivicHallSite s,int x,int z){return s!=null&&s.owns(x,z);}
    private static boolean open(Claim c,OldTownRoadPlan p,int x,int z,int margin){
        return c.owns(x,z)&&edge(c,x,z)==0&&!p.road(x,z)&&!p.scenery(x,z)&&
            Math.max(Math.abs(x-(c.centerX()>>4)),Math.abs(z-(c.centerZ()>>4)))>=margin&&
            !owns(p.hall,x,z)&&!owns(p.chapel,x,z)&&!owns(p.precinct,x,z)&&!owns(p.market,x,z)&&!owns(p.inn,x,z);
    }
    static District plan(Claim c,OldTownRoadPlan p,long seed,int faction){
        int extent=c.size()>=400?20:c.size()>=220?12:7;
        var farm=pick(c,p,seed,faction,Set.of(),extent);
        var stock=pick(c,p,seed^0x8735d90aL,faction,new HashSet<>(farm),Math.max(5,extent-4));
        return new District(farm,stock,front(p,farm),front(p,stock),false);
    }
    static District scenic(Claim c,OldTownRoadPlan p,long seed,int faction){
        var field=pick(c,p,seed,faction,Set.of(),42);
        var ranch=pick(c,p,seed^0x8735d90aL,faction,new HashSet<>(field),32);
        return new District(field,ranch,front(p,field),front(p,ranch),true);
    }
    static District expand(Claim c,OldTownRoadPlan p,District old){
        if(old.fields.isEmpty()||old.paddocks.isEmpty())return old;
        var east=old.fields.getFirst();
        var west=old.paddocks.getFirst();
        boolean useX=Math.abs(east.x-west.x)>=Math.abs(east.z-west.z);
        var field=grow(c,p,old.fields,new HashSet<>(old.paddocks),east,west,useX,88);
        var ranch=grow(c,p,old.paddocks,new HashSet<>(field),west,east,useX,72);
        return new District(field,ranch,old.fieldFront,old.stockFront,true);
    }
    private static List<ChunkPos> grow(Claim c,OldTownRoadPlan p,List<ChunkPos> start,Set<ChunkPos> forbidden,
             ChunkPos anchor,ChunkPos competitor,boolean useX,int size){
        int midX=(anchor.x+competitor.x)/2,midZ=(anchor.z+competitor.z)/2;
        int side=useX?Integer.signum(anchor.x-competitor.x):Integer.signum(anchor.z-competitor.z);
        var ranked=new PriorityQueue<>(Comparator.comparingInt((ChunkPos q)->{
            int dx=q.x-anchor.x,dz=q.z-anchor.z;
            int cross=useX?q.x-midX:q.z-midZ;
            return 6*Math.max(0,-side*cross)+2*Math.abs(dx)+2*Math.abs(dz)+
                Math.max(0,Math.abs(dx)+Math.abs(dz)-12)+Math.max(0,Math.abs(dx)+Math.abs(dz)-18);
        }).thenComparingLong(ChunkPos::toLong));
        var visited=new HashSet<ChunkPos>();var used=new LinkedHashSet<>(start);
        ranked.addAll(start);visited.addAll(start);
        while(used.size()<size&&!ranked.isEmpty()){
            var q=ranked.remove();
            if(open(c,p,q.x,q.z,3))used.add(q);
            for(int f:DIRS){
                var next=new ChunkPos(q.x+dx(f),q.z+dz(f));
                if(forbidden.contains(next)||!c.owns(next.x,next.z)||edge(c,next.x,next.z)!=0)continue;
                if((p.road(next.x,next.z)||open(c,p,next.x,next.z,3))&&visited.add(next))ranked.add(next);
            }
        }
        return List.copyOf(used);
    }
    private static int kind(District d,ChunkPos p,long seed){
        if(!d.broad)return (d.fields.indexOf(p)+(int)Math.floorMod(seed,3))%5;
        return (int)Math.floorMod(Math.floorDiv(p.x,3)+2L*Math.floorDiv(p.z,6)+Math.floorMod(seed,5),5);
    }
    private static int penStride(District d){return d.broad?8:3;}
    private static int front(OldTownRoadPlan p,List<ChunkPos> q){
        if(!q.isEmpty()){
            var at=q.getFirst();for(int f:DIRS)if(p.road(at.x+dx(f),at.z+dz(f)))return f;
        }
        return SOUTH;
    }
    private static List<ChunkPos> pick(Claim c,OldTownRoadPlan p,long seed,int faction,Set<ChunkPos> skip,int limit){
        int cx=c.centerX()>>4,cz=c.centerZ()>>4;
        for(int margin:new int[]{c.size()>=400?5:3,2,1}){
            var roots=new ArrayList<ChunkPos>();
            for(int x=c.minX();x<=c.maxX();x++)for(int z=c.minZ();z<=c.maxZ();z++){
                if(!open(c,p,x,z,margin))continue;
                var pos=new ChunkPos(x,z);if(skip.contains(pos))continue;
                for(int f:DIRS)if(p.road(x+dx(f),z+dz(f))){roots.add(pos);break;}
            }
            roots.sort(Comparator.comparingLong((ChunkPos q)->-90L*(Math.abs(q.x-cx)+Math.abs(q.z-cz))
                 +Math.floorMod(style(seed,q.x,q.z,faction),800L)));
            List<ChunkPos> best=List.of();
            for(var root:roots){
                var acc=new LinkedHashSet<ChunkPos>();var pending=new ArrayDeque<ChunkPos>();
                acc.add(root);pending.add(root);
                while(!pending.isEmpty()&&acc.size()<limit){
                    var a=pending.remove();
                    for(int f:DIRS){
                        var b=new ChunkPos(a.x+dx(f),a.z+dz(f));
                        if(!skip.contains(b)&&open(c,p,b.x,b.z,margin)&&acc.add(b)){pending.add(b);if(acc.size()>=limit)break;}
                    }
                }
                if(acc.size()==limit)return List.copyOf(acc);
                if(acc.size()>best.size())best=List.copyOf(acc);
            }
            if(margin==1)return best;
        }
        return List.of();
    }
    static CityFirstGenerator.AgricultureSite pins(District d,int y){
        if(d.fields.isEmpty()||d.paddocks.isEmpty())return null;
        var f=d.fields.getFirst();var r=d.paddocks.getFirst();
        var pens=new ArrayList<CityFirstGenerator.Pen>();
        for(int i=0;i<d.paddocks.size();i++){
            if(i%penStride(d)!=0)continue;
            var q=d.paddocks.get(i);
            pens.add(new CityFirstGenerator.Pen(new BlockPos(q.getMinBlockX()+9,y+1,q.getMinBlockZ()+9),(i/penStride(d))%3));
        }
        return new CityFirstGenerator.AgricultureSite(new BlockPos(f.getMinBlockX()+4,y+1,f.getMinBlockZ()+4),
            new BlockPos(f.getMinBlockX()+9,y+1,f.getMinBlockZ()+9),new BlockPos(r.getMinBlockX()+8,y+1,r.getMinBlockZ()+8),
            List.copyOf(pens),d.fields.size(),d.paddocks.size());
    }
    static CityFirstGenerator.FoodRoute route(District d,OldTownRoadPlan town,long seed,int y){
        return route(d,town,seed,y,20);
    }
    static CityFirstGenerator.FoodRoute route(District d,OldTownRoadPlan town,long seed,int y,int revision){
        if(d.fields.isEmpty()||town.inn==null)return null;
        var root=d.fields.getFirst();
        var patch=d.fields.stream().filter(q->kind(d,q,seed)==3)
            .min(Comparator.comparingInt(q->Math.abs(q.x-root.x)+Math.abs(q.z-root.z))).orElse(null);
        if(patch==null)return null;
        var crops=new ArrayList<BlockPos>();
        var surface=revision>=21&&d.broad?town.fieldTracks(seed,0,revision>=22).surface(patch,seed,patch.equals(root),true):null;
        for(int v=2;v<=13;v++)for(int u:new int[]{3,6,8,9,10,11,13}){
            if(surface!=null&&(surface[v*16+u]!=0||channel(d,patch,u)||patch.equals(root)&&u>=2&&u<=8&&v<=6))continue;
            crops.add(new BlockPos(patch.getMinBlockX()+u,y+1,patch.getMinBlockZ()+v));
        }
        var fieldTrail=path(patch,root,q->d.fields.contains(q)||d.broad&&town.road(q.x,q.z),y);
        var hotel=town.inn;
        var start=new ChunkPos(root.x+dx(d.fieldFront),root.z+dz(d.fieldFront));
        int portX=hotel.facing()==WEST?hotel.x()-1:hotel.facing()==EAST?hotel.x()+2:hotel.x()+hotel.port();
        int portZ=hotel.facing()==NORTH?hotel.z()-1:hotel.facing()==SOUTH?hotel.z()+2:hotel.z()+hotel.port();
        var road=path(start,new ChunkPos(portX,portZ),q->town.road(q.x,q.z),y);
        if(fieldTrail.isEmpty()||road.isEmpty())return null;
        var doorway=new BlockPos(hotel.worldX(16,5),y+1,hotel.worldZ(16,5));
        var station=new BlockPos(hotel.worldX(23,17),y+1,hotel.worldZ(23,17));
        var fieldEntry=new BlockPos(patch.getMinBlockX()+8,y+1,patch.getMinBlockZ()+8);
        var load=new BlockPos(root.getMinBlockX()+5,y+1,root.getMinBlockZ()+5);
        var cropWalk=new ArrayList<>(fieldTrail.reversed());cropWalk.add(fieldEntry);
        var haul=new ArrayList<>(road);
        // Keep a waypoint on each side of the actual front door.
        haul.add(doorway.offset(hotel.dx()*2,0,hotel.dz()*2));
        haul.add(doorway.offset(-hotel.dx()*2,0,-hotel.dz()*2));
        haul.add(station);
        return new CityFirstGenerator.FoodRoute(load,fieldEntry,List.copyOf(crops),List.copyOf(cropWalk),List.copyOf(haul));
    }
    private static List<BlockPos> path(ChunkPos start,ChunkPos end,java.util.function.Predicate<ChunkPos> allowed,int y){
        if(!allowed.test(start)||!allowed.test(end))return List.of();
        var queue=new ArrayDeque<ChunkPos>();var from=new HashMap<ChunkPos,ChunkPos>();
        queue.add(start);from.put(start,null);
        while(!queue.isEmpty()){
            var a=queue.remove();
            if(a.equals(end)){
                var route=new ArrayList<BlockPos>();
                for(var p=a;p!=null;p=from.get(p))route.add(new BlockPos(p.getMinBlockX()+8,y+1,p.getMinBlockZ()+8));
                Collections.reverse(route);
                return route;
            }
            for(int f:DIRS){
                var n=new ChunkPos(a.x+dx(f),a.z+dz(f));
                if(!from.containsKey(n)&&allowed.test(n)){from.put(n,a);queue.add(n);}
            }
        }
        return List.of();
    }
    private static boolean channel(District d,ChunkPos p,int u){
        return d.broad&&!p.equals(d.fields.getFirst())?Math.floorMod(p.getMinBlockX()+u,9)==4:u==5||u==12;
    }
    static void build(ChunkAccess c,District d,int y,long seed,int faction,SpringFieldTracks tracks){
        build(c,d,y,seed,faction,tracks,false);
    }
    static void build(ChunkAccess c,District d,int y,long seed,int faction,SpringFieldTracks tracks,boolean detailed){
        var cp=c.getPos();boolean field=d.farm(cp);
        var lots=field?d.fields:d.paddocks;
        int ix=lots.indexOf(cp);
        if(ix<0)return;
        var surface=field&&tracks!=null?tracks.surface(cp,seed,ix==0,cropPatch(d,cp,seed)):null;
        int gateAt=ix==0?(field?d.fieldFront:d.stockFront):SOUTH;
        int crop=field?kind(d,cp,seed):0;
        boolean pen=ix%penStride(d)==0, broadField=d.broad&&field&&ix!=0, broadRanch=d.broad&&!field&&!pen;
        boolean west=!lots.contains(new ChunkPos(cp.x-1,cp.z)),east=!lots.contains(new ChunkPos(cp.x+1,cp.z));
        boolean north=!lots.contains(new ChunkPos(cp.x,cp.z-1)),south=!lots.contains(new ChunkPos(cp.x,cp.z+1));
        Block planted=crop<3?Blocks.WHEAT:crop==3?Blocks.POTATOES:Blocks.CARROTS;
        for(int v=0;v<16;v++)for(int u=0;u<16;u++){
            int x=cp.getMinBlockX()+u,z=cp.getMinBlockZ()+v;
            boolean outer=u==1||u==14||v==1||v==14;
            boolean edgeGap=(gateAt==WEST&&u==1||gateAt==EAST&&u==14)&&v==8||
                (gateAt==NORTH&&v==1||gateAt==SOUTH&&v==14)&&u==8;
            boolean road=(gateAt==WEST||gateAt==EAST?v==8:u==8);
            boolean edge=u==0&&west||u==15&&east||v==0&&north||v==15&&south;
            boolean verge=broadField?
                edge||Math.floorMod(z,32)==0||Math.floorMod(x,48)==0||
                (u>=7&&u<=9&&v>=7&&v<=9)||v==7&&u>=3&&u<=13:
                broadRanch?edge||Math.floorMod(z,48)==0||Math.floorMod(x,48)==0:
                u==0||u==15||v==0||v==15||road;
            if(surface==null&&verge){
                put(c,x,y,z,((u+v)&3)==0?Blocks.GRAVEL:Blocks.COARSE_DIRT);
            }
            if(field){
                if(ix==0&&u>=2&&u<=8&&v>=2&&v<=6){
                    if(outer)continue;
                    if(detailed){granary(c,x,y,z,u,v);continue;}
                    put(c,x,y,z,Blocks.STONE_BRICKS);
                    boolean wall=u==2||u==8||v==2||v==6;
                    boolean door=v==6&&u>=5&&u<=6;
                    if(wall&&!door)for(int h=1;h<=3;h++)put(c,x,y+h,z,(u+v)%3==0?Blocks.STRIPPED_SPRUCE_WOOD:Blocks.STONE_BRICKS);
                    put(c,x,y+4+(u==5?2:u==4||u==6?1:0),z,Blocks.SPRUCE_PLANKS);
                    if((u==4||u==5||u==6)&&v==4){put(c,x,y+1,z,Blocks.BARREL);defer(c,x,y+1,z);}
                    if(u==5&&v==5)put(c,x,y+3,z,Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING,true));
                    continue;
                }
                if(surface!=null){
                    int rank=surface[v*16+u];
                    if(rank!=0){
                        // Short timber crossings over channels; keep water visible on both sides.
                        if(channel(d,cp,u)&&(rank==1||u>0&&u<15&&surface[v*16+u-1]>0&&surface[v*16+u+1]>0)){
                            put(c,x,y-1,z,Blocks.WATER);
                            put(c,x,y,z,Blocks.SPRUCE_PLANKS);
                        }else{
                            long wear=style(seed,x,z,faction);
                            var material=tracks.quiet()?
                                (rank==1?((wear&3)==0?Blocks.GRASS_BLOCK:Blocks.DIRT_PATH):
                                    ((wear&7)==0?Blocks.COARSE_DIRT:Blocks.PACKED_MUD)):
                                rank==1?((wear&3)==0?Blocks.GRASS_BLOCK:Blocks.DIRT_PATH)
                                    : (wear&15)==0?Blocks.GRAVEL:(wear&3)==0?Blocks.COARSE_DIRT:Blocks.PACKED_MUD;
                            put(c,x,y,z,material);
                        }
                        continue;
                    }
                    if(edge||tracks.quiet()&&ix==0&&(u<=1||u>=14||v<=1||v>=14))continue;
                }else if(broadField?verge:(u<=1||u>=14||v<=1||v>=14||road))continue;
                if(channel(d,cp,u)){put(c,x,y,z,Blocks.WATER);continue;}
                put(c,x,y,z,Blocks.FARMLAND.defaultBlockState().setValue(FarmBlock.MOISTURE,7));
                int age=3+(int)Math.floorMod(style(seed,x,z,faction),5);
                if(tracks!=null&&tracks.quiet()){
                    // Neighbouring crop rows ripen together instead of speckling a field by block.
                    long band=style(seed,Math.floorDiv(x,9),Math.floorDiv(z,24),faction);
                    age=5+(int)Math.floorMod(band,3);
                    if(planted==Blocks.WHEAT&&age==5)age=7;
                }
                put(c,x,y+1,z,planted.defaultBlockState().setValue(CropBlock.AGE,age));
            }else{
                if(broadRanch?edge:outer){
                    boolean runX=broadRanch?v==0&&north||v==15&&south:v==1||v==14;
                    boolean runZ=broadRanch?u==0&&west||u==15&&east:u==1||u==14;
                    boolean broadGate=broadRanch&&ix%7==2&&(runX&&u==8||runZ&&v==8);
                    if(broadGate||edgeGap&&!broadRanch)put(c,x,y+1,z,Blocks.OAK_FENCE_GATE.defaultBlockState()
                        .setValue(FenceGateBlock.FACING,runX?Direction.SOUTH:Direction.EAST));
                    else put(c,x,y+1,z,Blocks.OAK_FENCE.defaultBlockState()
                        .setValue(FenceBlock.EAST,runX).setValue(FenceBlock.WEST,runX)
                        .setValue(FenceBlock.NORTH,runZ).setValue(FenceBlock.SOUTH,runZ));
                }
                if((!broadRanch||ix%11==0)&&u>=3&&u<=7&&v>=3&&v<=6){
                    if(detailed){stockShelter(c,x,y,z,u,v);continue;}
                    if((u==3||u==7)&&(v==3||v==6))for(int j=1;j<=3;j++)put(c,x,y+j,z,Blocks.SPRUCE_FENCE);
                    put(c,x,y+4,z,Blocks.SPRUCE_SLAB);
                    if(u==5&&v==4)put(c,x,y+1,z,Blocks.HAY_BLOCK);
                    if(u==6&&v==4)put(c,x,y+1,z,Blocks.WATER_CAULDRON);
                }
            }
        }
    }
    // Keep the loading apron, food barrels and every crop/animal pin unchanged.
    private static void granary(ChunkAccess c,int x,int y,int z,int u,int v){
        boolean side=u==2||u==8, end=v==2||v==6, corner=side&&end;
        boolean entry=v==6&&(u==5||u==6);
        put(c,x,y,z,side||end?Blocks.TUFF_BRICKS:Blocks.SPRUCE_PLANKS);
        if(side||end)for(int h=1;h<=3;h++){
            if(entry&&h<3)continue;
            boolean vent=h==2&&(side&&v==4||v==2&&(u==4||u==6));
            put(c,x,y+h,z,vent?Blocks.SPRUCE_FENCE:corner||h==3?Blocks.STRIPPED_SPRUCE_WOOD:
                h==1?Blocks.TUFF_BRICKS:Blocks.PACKED_MUD);
        }
        int pitch=Math.min(u-2,8-u);
        if(end)for(int h=4;h<4+pitch;h++)
            put(c,x,y+h,z,u==5?Blocks.STRIPPED_SPRUCE_WOOD:Blocks.CALCITE);
        if(u==5)put(c,x,y+4+pitch,z,v==2||v==6?Blocks.DARK_OAK_SLAB:Blocks.BRICK_SLAB);
        else put(c,x,y+4+pitch,z,(v==2||v==6?Blocks.DARK_OAK_STAIRS:Blocks.BRICK_STAIRS).defaultBlockState()
            .setValue(StairBlock.FACING,u<5?Direction.EAST:Direction.WEST));
        if(u>=4&&u<=6&&v==4){put(c,x,y+1,z,Blocks.BARREL);defer(c,x,y+1,z);}
        if(u==5&&v==5){
            put(c,x,y+4,z,Blocks.STRIPPED_SPRUCE_WOOD);
            put(c,x,y+3,z,Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING,true));
        }
    }
    private static void stockShelter(ChunkAccess c,int x,int y,int z,int u,int v){
        boolean jamb=u==3||u==7, end=v==3||v==6;
        if(jamb&&end){
            put(c,x,y+1,z,Blocks.TUFF_BRICKS);
            put(c,x,y+2,z,Blocks.STRIPPED_SPRUCE_WOOD);
            put(c,x,y+3,z,Blocks.STRIPPED_SPRUCE_WOOD);
        }
        if(jamb&&!end)put(c,x,y+3,z,Blocks.STRIPPED_SPRUCE_WOOD);
        int pitch=Math.min(u-3,7-u);
        if(u==5)put(c,x,y+4+pitch,z,Blocks.SPRUCE_SLAB);
        else put(c,x,y+4+pitch,z,(end?Blocks.DARK_OAK_STAIRS:Blocks.SPRUCE_STAIRS).defaultBlockState()
            .setValue(StairBlock.FACING,u<5?Direction.EAST:Direction.WEST));
        if(v==4&&u==5)put(c,x,y+1,z,Blocks.HAY_BLOCK);
        if(v==4&&u==6)put(c,x,y+1,z,Blocks.WATER_CAULDRON);
        if(v==5&&u==5){
            put(c,x,y+4,z,Blocks.STRIPPED_SPRUCE_WOOD);
            put(c,x,y+3,z,Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING,true));
        }
    }
    private static boolean cropPatch(District d,ChunkPos p,long seed){
        var root=d.fields.getFirst();
        return d.fields.stream().filter(q->kind(d,q,seed)==3)
            .min(Comparator.comparingInt(q->Math.abs(q.x-root.x)+Math.abs(q.z-root.z))).filter(p::equals).isPresent();
    }
    private static void defer(ChunkAccess c,int x,int y,int z){var n=new CompoundTag();n.putString("id","DUMMY");n.putInt("x",x);n.putInt("y",y);n.putInt("z",z);c.setBlockEntityNbt(n);}
    private static void put(ChunkAccess c,int x,int y,int z,Block b){put(c,x,y,z,b.defaultBlockState());}
    private static void put(ChunkAccess c,int x,int y,int z,BlockState s){c.setBlockState(new BlockPos(x,y,z),s,false);}
}
