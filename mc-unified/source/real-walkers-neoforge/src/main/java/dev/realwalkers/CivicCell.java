package dev.realwalkers;

import java.util.*;
import net.minecraft.core.*;
import net.minecraft.nbt.*;
import net.minecraft.server.level.*;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.*;

public final class CivicCell extends SavedData {
    static final Factory<CivicCell> FACTORY=new Factory<>(CivicCell::new,CivicCell::load,null);
    static final int INTAKE_MAX=4, HOLD_TICKS=600;
    record Cell(BlockPos door,Direction front,boolean retrofit){
        Cell(BlockPos door,Direction front){this(door,front,false);}
        BlockPos outside(){return door.relative(front);}
        BlockPos inside(){return door.relative(front.getOpposite(),2);}
    }
    enum Phase { ESCORT, ENTER, HELD, EXIT }
    record Intake(UUID suspect,UUID officer,String town,Phase phase,long until){
        Intake next(Phase p,long time){return new Intake(suspect,officer,town,p,time);}
    }
    final Map<String,Cell> cells=new HashMap<>();
    final Map<String,Intake> active=new HashMap<>();
    final Map<String,Long> retry=new HashMap<>();
    static CivicCell get(ServerLevel l){return l.getDataStorage().computeIfAbsent(FACTORY,"godone_civic_cells");}
    static boolean busy(ServerLevel l,Walker w){return get(l).active.values().stream().anyMatch(a->w.getUUID().equals(a.officer)&&a.phase!=Phase.HELD);}
    static boolean hasCase(ServerLevel l,UUID suspect){return get(l).active.values().stream().anyMatch(a->suspect.equals(a.suspect));}
    static Map<BlockPos,BlockState> blueprint(Cell c){
        var result=new LinkedHashMap<BlockPos,BlockState>();var side=c.front.getClockWise();
        for(int k=-3;k<=0;k++)for(int x=-1;x<=1;x++){
            var p=c.door.relative(c.front,k).relative(side,x);
            result.put(p.above(3),Blocks.SPRUCE_PLANKS.defaultBlockState());
            if(k==-3||k==0||x!=0){
                if(k==0&&x==0){
                    var facing=c.front;
                    var lower=Blocks.IRON_DOOR.defaultBlockState().setValue(DoorBlock.FACING,facing).setValue(DoorBlock.HALF,DoubleBlockHalf.LOWER);
                    result.put(p,lower);result.put(p.above(),lower.setValue(DoorBlock.HALF,DoubleBlockHalf.UPPER));
                    result.put(p.above(2),Blocks.STONE_BRICKS.defaultBlockState());
                }else for(int y=0;y<=2;y++)result.put(p.above(y),Blocks.STONE_BRICKS.defaultBlockState());
            }
        }
        return result;
    }
    static boolean install(ServerLevel l,String town,Cell c,List<BlockPos> patrol){
        if(get(l).cells.containsKey(town)||!CityPatrols.walkable(l,c.outside())
           ||!CityPatrols.walkable(l,c.inside())||!CityPatrols.walkable(l,c.door.relative(c.front.getOpposite())))return false;
        var side=c.front.getClockWise();
        for(int k=-3;k<=0;k++)for(int x=-1;x<=1;x++){
            var p=c.door.relative(c.front,k).relative(side,x);
            if(!CityPatrols.walkable(l,p)||!town.equals(WantedWarrants.location(l,p))||protectedLane(p,patrol))return false;
            for(int y=0;y<=3;y++)if(!l.isEmptyBlock(p.above(y)))return false;
            if(!l.getEntities((Entity)null,new AABB(p).expandTowards(0,3,0),a->!a.isSpectator()).isEmpty())return false;
        }
        var plans=blueprint(c);
        System.out.println("GODONE_CELL_BUILD_CLEAR "+c);
        plans.forEach((p,s)->{if(!s.is(Blocks.IRON_DOOR))l.setBlock(p,s,Block.UPDATE_CLIENTS|Block.UPDATE_KNOWN_SHAPE);});
        plans.forEach((p,s)->{if(s.is(Blocks.IRON_DOOR))l.setBlock(p,s,Block.UPDATE_CLIENTS|Block.UPDATE_KNOWN_SHAPE);});
        if(!valid(l,c)){
            System.out.println("GODONE_CELL_BUILD_REJECT_VALID "+c+" lower="+l.getBlockState(c.door)+" upper="+l.getBlockState(c.door.above()));
            for(var pos:plans.keySet())l.setBlock(pos,Blocks.AIR.defaultBlockState(),Block.UPDATE_ALL);
            return false;
        }
        get(l).cells.put(town,c);get(l).setDirty();return true;
    }
    static boolean protectedLane(BlockPos p,List<BlockPos> patrol){
        for(var road:RoadTravelers.registeredRoad())
            if(Math.abs(road.getY()-p.getY())<=2&&road.distSqr(p)<7*7)return true;
        if(patrol.isEmpty())return false;
        for(int i=0;i<patrol.size();i++){
            var a=patrol.get(i);var b=patrol.get((i+1)%patrol.size());
            if(Math.abs(a.getY()-p.getY())>2)continue;
            double dx=b.getX()-a.getX(),dz=b.getZ()-a.getZ(),u=p.getX()-a.getX(),v=p.getZ()-a.getZ();
            double run=dx*dx+dz*dz,k=run==0?0:Math.clamp((u*dx+v*dz)/run,0,1);
            if(Math.hypot(u-k*dx,v-k*dz)<3.5)return true;
        }
        return false;
    }
    static Cell locate(ServerLevel l,String town,List<BlockPos> around){
        var state=get(l);var known=state.cells.get(town);
        if(known!=null)return valid(l,known)?known:null;
        if(l.getGameTime()<state.retry.getOrDefault(town,0L))return null;
        state.retry.put(town,l.getGameTime()+1200);
        if(around.isEmpty())return null;
        var origin=around.getFirst();var probes=new ArrayList<Cell>();
        // Prefer vacant side yards. A short walk from paving is enough; never overwrite it.
        for(var anchor:around)for(int r=3;r<=37;r+=3)for(int i=-r;i<=r;i+=3)
            for(var dir:Direction.Plane.HORIZONTAL){
                var door=anchor.relative(dir,r).relative(dir.getClockWise(),i);
                if(door.distSqr(origin)>46*46||!CityPatrols.walkable(l,door))continue;
                for(var face:Direction.Plane.HORIZONTAL){
                    if(!CityPatrols.walkable(l,door.relative(face))||!CityPatrols.walkable(l,door.relative(face.getOpposite(),2)))continue;
                    if(around.stream().noneMatch(road->road.distSqr(door)<=21*21))continue;
                    probes.add(new Cell(door,face));
                }
            }
        var seen=new HashSet<Cell>();
        for(var cell:probes.stream().sorted(Comparator.comparingDouble(c->c.door.distSqr(origin))).toList()){
            if(!seen.add(cell)||seen.size()>1100)continue;
            if(install(l,town,cell,around))return cell;
        }
        return null;
    }
    static boolean valid(ServerLevel l,Cell c){
        var d=c.door;
        if(!l.hasChunkAt(d)||!l.hasChunkAt(d.above())||!l.hasChunkAt(c.inside())
           ||!l.getBlockState(d).is(Blocks.IRON_DOOR)||!l.getBlockState(d.above()).is(Blocks.IRON_DOOR))return false;
        if(c.retrofit){
            var side=c.front.getClockWise();
            for(int k=-3;k<=0;k++)for(int x=-1;x<=1;x++){
                var p=c.door.relative(c.front,k).relative(side,x);
                if(!l.hasChunkAt(p)||!JusticePrecinct.barrier(l,p.above(3)))return false;
                if(k==0&&x==0)continue;
                if(k==-3||k==0||x!=0)for(int y=0;y<3;y++)
                    if(!JusticePrecinct.barrier(l,p.above(y)))return false;
            }
            return CityPatrols.walkable(l,c.inside())&&CityPatrols.walkable(l,c.outside());
        }
        for(var wall:blueprint(c).entrySet())
            if(!l.hasChunkAt(wall.getKey())||!l.getBlockState(wall.getKey()).is(wall.getValue().getBlock()))return false;
        return CityPatrols.walkable(l,c.inside())&&CityPatrols.walkable(l,c.outside());
    }
    static boolean open(ServerLevel l,Cell c,boolean value){
        var d=c.door;
        if(!l.hasChunkAt(d)||!l.getBlockState(d).is(Blocks.IRON_DOOR)||!l.getBlockState(d.above()).is(Blocks.IRON_DOOR))return false;
        var door=(DoorBlock)Blocks.IRON_DOOR;door.setOpen(null,l,l.getBlockState(d),d,value);
        return l.getBlockState(d).getValue(DoorBlock.OPEN)==value;
    }
    static boolean begin(ServerLevel l,String town,Walker officer,Walker suspect){
        var d=get(l);var crew=CityPatrols.get(l).towns.get(town);
        if(d.active.containsKey(town)||d.active.size()>=INTAKE_MAX)return false;
        var precinct=JusticePrecinct.get(l).sites.get(town);
        var c=precinct==null?null:precinct.bays().stream().filter(x->valid(l,x)&&emptyRoom(l,x,suspect))
            .min(Comparator.comparingDouble(x->x.outside().distSqr(suspect.blockPosition()))).orElse(null);
        if(c==null)return false;
        d.cells.put(town,c);d.setDirty();
        var entrance=l.getBlockState(precinct.prison());
        if(entrance.getBlock() instanceof DoorBlock opening)opening.setOpen(officer,l,entrance,precinct.prison(),true);
        if(c==null||suspect.distanceToSqr(Vec3.atBottomCenterOf(c.outside()))>48*48||!emptyRoom(l,c,suspect))return false;
        d.active.put(town,new Intake(suspect.getUUID(),officer.getUUID(),town,Phase.ESCORT,l.getGameTime()+560));
        d.setDirty(); return true;
    }
    private static boolean emptyRoom(ServerLevel l,Cell c,Walker permitted){
        return l.getEntities((Entity)null,new AABB(c.inside()).inflate(.15,0,.15).expandTowards(0,1,0),
            x->x!=permitted&&!x.isSpectator()&&x instanceof net.minecraft.world.entity.LivingEntity).isEmpty();
    }
    static boolean route(ServerLevel l,String town,Walker w,BlockPos goal,double speed){
        if(!CityPatrols.loaded(l,goal))return false;
        if(w.reached(goal))return true;
        var n=w.getNavigation();
        if(!n.isDone()&&goal.equals(n.getTargetPos()))return true;
        var path=n.createPath(goal,0);
        return CityPatrols.sameLoadedPath(l,path,town)&&n.moveTo(path,speed);
    }
    static void logic(ServerLevel l){
        var d=get(l);var now=l.getGameTime();
        for(var a:new ArrayList<>(d.active.values())){
            var c=d.cells.get(a.town);
            if(c==null){d.active.remove(a.town);d.setDirty();continue;}
            if(!l.hasChunkAt(c.door))continue;
            var suspect=l.getEntity(a.suspect) instanceof Walker w?w:null;
            var officer=l.getEntity(a.officer) instanceof Walker w?w:null;
            if(!valid(l,c)){open(l,c,true);d.active.remove(a.town);d.setDirty();continue;}
            if(suspect==null){if(now>a.until+600){open(l,c,true);d.active.remove(a.town);d.setDirty();}continue;}
            if(!suspect.isAlive()||!CitySafety.same(l,a.town,suspect)){
                open(l,c,true);d.active.remove(a.town);d.setDirty();continue;
            }
            if(a.phase!=Phase.EXIT&&!suspect.isLawfullyRestrained()){
                if(officer==null||!GodoneRestraintsBridge.restore(officer,suspect)){open(l,c,true);d.active.remove(a.town);d.setDirty();continue;}
            }
            if(now>=a.until&&a.phase!=Phase.EXIT){
                if(a.phase==Phase.HELD){open(l,c,true);d.active.put(a.town,a.next(Phase.EXIT,now+200));d.setDirty();continue;}
                open(l,c,true);d.active.remove(a.town);d.setDirty();continue;
            }
            switch(a.phase){
                case ESCORT -> {
                    if(officer==null)continue;
                    if(officer.distanceToSqr(suspect)>16)officer.getNavigation().stop();
                    else route(l,a.town,officer,c.outside(),.82);
                    route(l,a.town,suspect,officer.reached(c.outside())?c.outside():officer.blockPosition(),.78);
                    if(officer.reached(c.outside())&&suspect.distanceToSqr(officer)<9&&emptyRoom(l,c,suspect)&&open(l,c,true)){
                        officer.getNavigation().stop();officer.swing(net.minecraft.world.InteractionHand.MAIN_HAND);
                        d.active.put(a.town,a.next(Phase.ENTER,now+220));d.setDirty();
                    }
                }
                case ENTER -> {
                    if(!emptyRoom(l,c,suspect))continue;
                    if(officer!=null&&officer.reached(c.outside()))route(l,a.town,officer,c.outside().relative(c.front),.70);
                    if(suspect.reached(c.inside())&&open(l,c,false)){
                        suspect.getNavigation().stop();d.active.put(a.town,a.next(Phase.HELD,now+HOLD_TICKS));d.setDirty();
                        CitySafety.jailed(l,a.suspect);
                    }else route(l,a.town,suspect,c.inside(),.75);
                }
                case HELD -> {if(!suspect.reached(c.inside()))route(l,a.town,suspect,c.inside(),.7);}
                case EXIT -> {
                    open(l,c,true);
                    if(suspect.reached(c.outside())||now>=a.until){d.active.remove(a.town);d.setDirty();}
                    else route(l,a.town,suspect,c.outside(),.79);
                }
            }
        }
    }
    private static final class GodoneRestraintsBridge {
        static boolean restore(Walker officer,Walker suspect){
            return dev.realwalkers.encounter.GodoneRestraints.restoreCivicHold(officer,suspect);
        }
    }
    static CivicCell load(CompoundTag n,HolderLookup.Provider p){
        var d=new CivicCell();
        for(var item:n.getList("Cells",Tag.TAG_COMPOUND)){
            var row=(CompoundTag)item;var f=Direction.byName(row.getString("Facing"));var town=row.getString("Town");
            if(f!=null&&f.getAxis().isHorizontal()&&TownReputation.validTown(town)&&d.cells.size()<100)
                d.cells.put(town,new Cell(BlockPos.of(row.getLong("Door")),f,row.getBoolean("Retrofit")));
        }
        for(var item:n.getList("Intake",Tag.TAG_COMPOUND)){
            var row=(CompoundTag)item;var town=row.getString("Town");
            if(!d.cells.containsKey(town)||!row.hasUUID("Officer")||!row.hasUUID("Suspect")||d.active.size()>=INTAKE_MAX)continue;
            try{d.active.put(town,new Intake(row.getUUID("Suspect"),row.getUUID("Officer"),town,Phase.valueOf(row.getString("Phase")),row.getLong("Until")));}
            catch(IllegalArgumentException ignored){}
        }
        return d;
    }
    @Override public CompoundTag save(CompoundTag tag,HolderLookup.Provider prov){
        var list=new ListTag();cells.forEach((town,c)->{
            var n=new CompoundTag();n.putString("Town",town);n.putLong("Door",c.door.asLong());n.putString("Facing",c.front.getName());n.putBoolean("Retrofit",c.retrofit);list.add(n);
        });
        var uses=new ListTag();active.forEach((town,a)->{
            var n=new CompoundTag();n.putString("Town",town);n.putUUID("Officer",a.officer);n.putUUID("Suspect",a.suspect);
            n.putString("Phase",a.phase.name());n.putLong("Until",a.until);uses.add(n);
        });
        tag.put("Cells",list);tag.put("Intake",uses);return tag;
    }
}
