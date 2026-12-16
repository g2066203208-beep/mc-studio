package dev.realwalkers.territory;

import java.util.*;
import java.util.function.Predicate;
import java.util.function.BiPredicate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.AABB;
import static dev.realwalkers.territory.CapitalWaterWorks.*;

/** Explicit opt-in native commit of small surveyed spaces only. Never forces a chunk. */
public final class CapitalWaterWorksNative {
    public static final String ENABLE_PROPERTY="godone.capitalWaterWorks";
    public enum Status { READY, NO_SAFE_SITE, CHANGED, DISABLED, BUILT, FAILED }
    public record Results(Status status,Plan plan,int edits){}
    private record Edit(BlockPos where,BlockState before,BlockState after){}
    /** Caller must identify exact, replaceable civic floor and natural substrate positions, not blanket block types. */
    public record TerrainPolicy(BiPredicate<BlockPos,BlockState> openCivicPaver,
                                BiPredicate<BlockPos,BlockState> surveyedFlatSubstrate){
        public TerrainPolicy{Objects.requireNonNull(openCivicPaver);Objects.requireNonNull(surveyedFlatSubstrate);}
        public static TerrainPolicy turfOnly(){return new TerrainPolicy((p,s)->false,(p,s)->false);}
    }
    public static final class Plan {
        private final ServerLevel owner;
        private final CapitalWard.Volume ward;
        private final Blueprint design;
        private final BlockPos origin;
        private final List<Edit> edits;
        private final AABB bounds;
        private final TerrainPolicy terrain;
        private Plan(ServerLevel owner,CapitalWard.Volume ward,Blueprint b,BlockPos o,List<Edit> e,AABB target,TerrainPolicy terrain){
            this.owner=owner;this.ward=ward;design=b;origin=o;edits=List.copyOf(e);bounds=target;this.terrain=terrain;
        }
        public Blueprint blueprint(){return design;}
        public BlockPos origin(){return origin;}
        public int changedBlocks(){return edits.size();}
        public List<BlockPos> portFeet(){
            return design.ports().stream().map(p->origin.offset(p.feet().x(),p.feet().y(),p.feet().z())).toList();
        }
    }
    private static final int MAX_VOLUME=5800,MAX_EDITS=5000,MAX_CANDIDATES=65;
    private static final int FLAGS=Block.UPDATE_CLIENTS|Block.UPDATE_KNOWN_SHAPE;
    private CapitalWaterWorksNative(){}
    /**
     * reserved identifies any road prism, planned facility, claim barrier or structure that must not be touched.
     * center is a locality hint, not a hard-coded site. For a bridge every supplied cart port must pass
     * actualRoadPort, which should verify lane width, grade and prior reserved approach without creating anything.
     * Returns NO_SAFE_SITE for unknown, occupied, unsupported soil, blocked road or insufficient loaded terrain.
     */
    public static Results find(ServerLevel l,CapitalWard.Volume ward,Blueprint shape,BlockPos center,
                               Predicate<BlockPos> reserved,Predicate<BlockPos> actualRoadPort,long seed){
        return find(l,ward,shape,center,reserved,actualRoadPort,seed,TerrainPolicy.turfOnly());
    }
    public static Results find(ServerLevel l,CapitalWard.Volume ward,Blueprint shape,BlockPos center,
                               Predicate<BlockPos> reserved,Predicate<BlockPos> actualRoadPort,long seed,TerrainPolicy terrain){
        main(l);
        Objects.requireNonNull(terrain);
        Objects.requireNonNull(ward);Objects.requireNonNull(shape);Objects.requireNonNull(center);Objects.requireNonNull(reserved);Objects.requireNonNull(actualRoadPort);
        if(l.dimension()!=Level.OVERWORLD||shape.blocks().size()>MAX_EDITS||shape.width()<1||shape.depth()<1||
            shape.width()>57||shape.depth()>76||shape.width()*shape.depth()>1900||!waterContained(shape))return result(Status.NO_SAFE_SITE,null,0);
        var palette=new HashMap<String,BlockState>();
        for(var id:new HashSet<>(shape.blocks().values())){
            var state=resolve(id);
            if(state==null)return result(Status.NO_SAFE_SITE,null,0);
            palette.put(id,state);
        }
        var attempts=new ArrayList<BlockPos>();
        // First prefer a tight walk from the suggested hub, then widen the search without loading terrain.
        for(int dx=-48;dx<=48;dx+=6)for(int dz=-48;dz<=48;dz+=6)
            attempts.add(new BlockPos(center.getX()+dx-shape.width()/2,ward.core(),center.getZ()+dz-shape.depth()/2));
        attempts.sort(Comparator.comparingLong((BlockPos p)->{
            long x=p.getX()+shape.width()/2L-center.getX(),z=p.getZ()+shape.depth()/2L-center.getZ();return x*x+z*z;
        }).thenComparingLong(p->Long.rotateLeft(p.asLong()^seed,19)).thenComparingLong(BlockPos::asLong));
        int budget=MAX_CANDIDATES;
        for(var origin:attempts){
            var target=sample(l,ward,shape,origin,reserved,actualRoadPort,palette,terrain);
            if(target!=null)return result(Status.READY,target,0);
            if(--budget==0)break;
        }
        return result(Status.NO_SAFE_SITE,null,0);
    }
    private static Plan sample(ServerLevel l,CapitalWard.Volume ward,Blueprint b,BlockPos origin,
            Predicate<BlockPos> reserved,Predicate<BlockPos> actualRoadPort,Map<String,BlockState> palette,TerrainPolicy terrain){
        int floor=origin.getY(),w=b.width(),d=b.depth();
        if(!bounds(l,ward,origin.offset(0,-1,0))||!bounds(l,ward,origin.offset(w-1,3,d-1)))return null;
        var target=new AABB(origin.getX(),floor,origin.getZ(),origin.getX()+w,floor+4,origin.getZ()+d);
        if(b.kind()==Kind.BRIDGED_RIVER){
            for(Port port:b.ports()){
                var a=origin.offset(port.feet().x(),port.feet().y(),port.feet().z());
                var external=a.relative(net.minecraft.core.Direction.valueOf(port.outward().name()));
                if(!loaded(l,external)||!actualRoadPort.test(external))return null;
                for(int k=-port.clearWidth()/2;k<=port.clearWidth()/2;k++){
                    var lip=external.offset(port.outward()==Facing.NORTH||port.outward()==Facing.SOUTH?k:0,0,
                        port.outward()==Facing.EAST||port.outward()==Facing.WEST?k:0);
                    if(!bounds(l,ward,lip)||!loaded(l,lip)||!dryEntry(l,lip))return null;
                }
            }
        }
        // Check entire reserved parcel, not just the blocks we happen to place. No adjacency to an
        // existing wall/service is inferred; the authoritative reserve grid must supply that information.
        int inspected=0;
        for(int x=0;x<w;x++)for(int z=0;z<d;z++){
            var ground=origin.offset(x,-1,z);
            if(!loaded(l,ground)||!floorEligible(ground,l.getBlockState(ground),terrain))return null;
            for(int y=-1;y<=3;y++){
                var p=origin.offset(x,y,z);
                if(++inspected>MAX_VOLUME||reserved.test(p)||l.getBlockEntity(p)!=null||!l.getFluidState(p).isEmpty()
                    ||y>=0&&!l.getBlockState(p).isAir())return null;
            }
        }
        if(occupied(l,target))return null;
        var edits=new ArrayList<Edit>();
        for(var pair:b.blocks().entrySet()){
            Pos rel=pair.getKey();
            if(rel.x()<0||rel.x()>=w||rel.z()<0||rel.z()>=d||rel.y()<-8||rel.y()>3)return null;
            var p=origin.offset(rel.x(),rel.y(),rel.z());
            if(!bounds(l,ward,p)||!loaded(l,p)||reserved.test(p)||l.getBlockEntity(p)!=null||!l.getFluidState(p).isEmpty())return null;
            var from=l.getBlockState(p);var to=palette.get(pair.getValue());
            if(rel.y()>=0&&!from.isAir()||rel.y()==-1&&!floorEligible(p,from,terrain)
                ||rel.y()<-1&&!substrateEligible(p,from,terrain))return null;
            // Cave air is intentionally left alone when already clear above grade.
            if(!from.equals(to)&&!(from.isAir()&&to.isAir()))edits.add(new Edit(p,from,to));
        }
        if(edits.isEmpty())return null;
        edits.sort(Comparator.comparing((Edit e)->e.after.is(Blocks.WATER)).thenComparingInt(e->e.where.getY())
            .thenComparingInt(e->e.where.getX()).thenComparingInt(e->e.where.getZ()));
        return new Plan(l,ward,b,origin,edits,target,terrain);
    }
    public static Results apply(ServerLevel l,Plan proposed,Predicate<BlockPos> reserved,Predicate<BlockPos> actualRoadPort){
        return apply(l,proposed,reserved,actualRoadPort,proposed==null?TerrainPolicy.turfOnly():proposed.terrain);
    }
    public static Results apply(ServerLevel l,Plan proposed,Predicate<BlockPos> reserved,Predicate<BlockPos> actualRoadPort,TerrainPolicy terrain){
        if(!Boolean.getBoolean(ENABLE_PROPERTY))return result(Status.DISABLED,proposed,0);
        return applyCapitalStage(l,proposed,reserved,actualRoadPort,terrain);
    }
    static Results applyCapitalStage(ServerLevel l,Plan proposed,Predicate<BlockPos> reserved,Predicate<BlockPos> actualRoadPort,TerrainPolicy terrain){
        main(l);Objects.requireNonNull(terrain);
        if(proposed==null||proposed.owner!=l)return result(Status.CHANGED,null,0);
        var palette=new HashMap<String,BlockState>();
        for(var id:new HashSet<>(proposed.design.blocks().values()))palette.put(id,resolve(id));
        var fresh=sample(l,proposed.ward,proposed.design,proposed.origin,reserved,actualRoadPort,palette,terrain);
        if(fresh==null||!fresh.edits.equals(proposed.edits))return result(Status.CHANGED,proposed,0);
        int done=0;
        try{
            for(var edit:fresh.edits){
                if(!l.getBlockState(edit.where).equals(edit.before)||!l.setBlock(edit.where,edit.after,FLAGS))
                    throw new IllegalStateException("construction refused at "+edit.where);
                done++;
            }
            for(var edit:fresh.edits)if(!l.getBlockState(edit.where).equals(edit.after))
                throw new IllegalStateException("unexpected readback "+edit.where);
        }catch(RuntimeException failure){
            // Reverse order removes source water before reopening the clay/stone basin.
            for(int i=done-1;i>=0;i--){
                var edit=fresh.edits.get(i);
                if(l.getBlockState(edit.where).equals(edit.after))l.setBlock(edit.where,edit.before,FLAGS);
            }
            return result(Status.FAILED,proposed,done);
        }
        for(var edit:fresh.edits)if(edit.after.is(Blocks.WATER))l.scheduleTick(edit.where,Fluids.WATER,1);
        return result(Status.BUILT,fresh,done);
    }
    private static boolean floorEligible(BlockPos p,BlockState state,TerrainPolicy t){
        return state.is(Blocks.GRASS_BLOCK)||((state.is(Blocks.STONE_BRICKS)
            ||state.is(Blocks.POLISHED_ANDESITE)||state.is(Blocks.SMOOTH_STONE))
            &&t.openCivicPaver.test(p,state));
    }
    private static boolean substrateEligible(BlockPos p,BlockState state,TerrainPolicy t){
        return state.is(Blocks.DIRT)||state.is(Blocks.COARSE_DIRT)||
            (state.is(Blocks.STONE)&&t.surveyedFlatSubstrate.test(p,state));
    }
    private static boolean dryEntry(ServerLevel l,BlockPos p){
        if(!l.getBlockState(p.below()).isFaceSturdy(l,p.below(),net.minecraft.core.Direction.UP))return false;
        for(int i=0;i<=3;i++){var q=p.above(i);if(!l.getFluidState(q).isEmpty()||!l.getBlockState(q).getCollisionShape(l,q).isEmpty())return false;}
        return true;
    }
    private static boolean occupied(ServerLevel l,AABB a){return !l.getEntities((Entity)null,a,e->!e.isRemoved()).isEmpty();}
    private static boolean loaded(ServerLevel l,BlockPos p){return l.getChunkSource().getChunkNow(p.getX()>>4,p.getZ()>>4)!=null;}
    private static boolean bounds(ServerLevel l,CapitalWard.Volume w,BlockPos p){
        return p.getY()>=l.getMinBuildHeight()&&p.getY()<l.getMaxBuildHeight()&&l.getWorldBorder().isWithinBounds(p)
            &&w.contains(p.getX()+.5,p.getY()+.5,p.getZ()+.5);
    }
    private static void main(ServerLevel l){if(!l.getServer().isSameThread())throw new IllegalStateException("server thread only");}
    private static Results result(Status s,Plan p,int count){return new Results(s,p,count);}
    private static boolean waterContained(Blueprint shape){
        var cells=shape.blocks();
        var seal=Set.of("minecraft:stone_bricks","minecraft:packed_mud","minecraft:cobblestone",
            "minecraft:polished_andesite","minecraft:mossy_stone_bricks","minecraft:water[level=0]");
        for(var entry:cells.entrySet())if(entry.getValue().equals("minecraft:water[level=0]")){
            var p=entry.getKey();
            if(p.y()>-3||!barrier(cells,seal,new Pos(p.x(),p.y()-1,p.z())))return false;
            for(var delta:new int[][]{{-1,0},{1,0},{0,-1},{0,1}})
                if(!barrier(cells,seal,new Pos(p.x()+delta[0],p.y(),p.z()+delta[1])))return false;
        }
        return true;
    }
    private static boolean barrier(Map<Pos,String> cells,Set<String> seal,Pos p){
        String id=cells.get(p);return id!=null&&seal.contains(id);
    }
    private static BlockState resolve(String id){
        if(id.equals("minecraft:water[level=0]"))return Blocks.WATER.defaultBlockState();
        if(!Set.of("minecraft:stone_bricks","minecraft:packed_mud","minecraft:air","minecraft:polished_andesite",
                "minecraft:andesite","minecraft:smooth_stone","minecraft:cobblestone","minecraft:mossy_stone_bricks").contains(id))return null;
        return BuiltInRegistries.BLOCK.getOptional(ResourceLocation.parse(id)).orElseThrow().defaultBlockState();
    }
}
