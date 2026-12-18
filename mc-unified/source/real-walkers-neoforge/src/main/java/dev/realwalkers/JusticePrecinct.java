package dev.realwalkers;

import java.util.*;
import dev.realwalkers.territory.CapitalWard;
import net.minecraft.commands.Commands;
import net.minecraft.core.*;
import net.minecraft.nbt.*;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.*;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.*;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

@EventBusSubscriber(modid="realwalkers")
public final class JusticePrecinct extends SavedData {
    static final String OFFICER="GodoneInvestigator";
    static final Factory<JusticePrecinct> FACTORY=new Factory<>(JusticePrecinct::new,JusticePrecinct::load,null);
    record Site(BlockPos office,BlockPos prison,UUID officer,List<CivicCell.Cell> bays){}
    final Map<String,Site> sites=new HashMap<>();
    final Map<UUID,Long> cooldown=new HashMap<>();
    final Map<String,Long> surveys=new HashMap<>();
    static JusticePrecinct get(ServerLevel l){return l.getDataStorage().computeIfAbsent(FACTORY,"godone_justice_precinct");}
    static boolean owns(Walker w){return w.getPersistentData().contains(OFFICER);}
    static boolean officer(Walker w){return CityPatrols.ownsMotion(w)||owns(w);}
    static boolean barrier(ServerLevel l,BlockPos p){
        var s=l.getBlockState(p);return s.is(Blocks.IRON_BARS)||s.isCollisionShapeFullBlock(l,p);
    }
    static boolean clear(ServerLevel l,BlockPos p,boolean allowCarpet){
        var b=l.getBlockState(p);return b.isAir()||allowCarpet&&b.is(Blocks.GRAY_CARPET);
    }
    record Room(ChunkPos lot,BlockPos entry,int bars,int work,int grind,int drawers,int lecterns){}
    static Room room(ServerLevel l,ChunkPos q,int y,String town){
        int bars=0,work=0,grind=0,drawers=0,lecterns=0;BlockPos entry=null;
        for(int x=q.getMinBlockX();x<=q.getMaxBlockX();x++)for(int z=q.getMinBlockZ();z<=q.getMaxBlockZ();z++){
            var p=new BlockPos(x,y,z);
            if(!l.hasChunkAt(p)||!town.equals(WantedWarrants.location(l,p)))return null;
            var s=l.getBlockState(p);
            if(s.is(Blocks.IRON_BARS))bars++;
            if(s.is(Blocks.LECTERN))lecterns++;
            if(s.is(Blocks.SMITHING_TABLE))work++;
            if(s.is(Blocks.GRINDSTONE))grind++;
            if(s.is(Blocks.BARREL))drawers++;
            if(s.getBlock() instanceof DoorBlock&&s.getValue(DoorBlock.HALF)==DoubleBlockHalf.LOWER){
                var f=s.getValue(DoorBlock.FACING);
                if(CityPatrols.walkable(l,p.relative(f))&&CityPatrols.walkable(l,p.relative(f.getOpposite())))entry=p;
            }
        }
        return entry==null?null:new Room(q,entry,bars,work,grind,drawers,lecterns);
    }
    static Map<BlockPos,BlockState> changes(ServerLevel l,CivicCell.Cell c,ChunkPos lot){
        var map=new LinkedHashMap<BlockPos,BlockState>();var side=c.front().getClockWise();
        for(int back=-3;back<=0;back++)for(int x=-1;x<=1;x++){
            var p=c.door().relative(c.front(),back).relative(side,x);
            if(!new ChunkPos(p).equals(lot)||!l.hasChunkAt(p)||!barrier(l,p.above(3))
                 ||!l.getBlockState(p.below()).isFaceSturdy(l,p.below(),Direction.UP))return Map.of();
            if(back==0&&x==0){
                if(!clear(l,p,true)||!clear(l,p.above(),false)||!CityPatrols.walkable(l,c.outside()))return Map.of();
                var door=Blocks.IRON_DOOR.defaultBlockState().setValue(DoorBlock.FACING,c.front());
                map.put(p,door);map.put(p.above(),door.setValue(DoorBlock.HALF,DoubleBlockHalf.UPPER));
            }else if(back==-3||back==0||x!=0){
                for(int y=0;y<3;y++){
                    var wall=p.above(y);
                    if(barrier(l,wall))continue;
                    if(!clear(l,wall,y==0))return Map.of();
                    map.put(wall,y<2?Blocks.IRON_BARS.defaultBlockState():Blocks.STONE_BRICKS.defaultBlockState());
                }
            }else{
                if(!clear(l,p,true)||!clear(l,p.above(),false))return Map.of();
                if(!l.isEmptyBlock(p))map.put(p,Blocks.AIR.defaultBlockState());
            }
            if(!l.getEntities((Entity)null,new AABB(p).expandTowards(0,2,0),e->!e.isSpectator()).isEmpty())return Map.of();
        }
        return map;
    }
    static List<CivicCell.Cell> existingBays(ServerLevel l,Room r){
        var found=new ArrayList<CivicCell.Cell>();
        for(var q:BlockPos.betweenClosed(r.lot.getMinBlockX(),r.entry.getY(),r.lot.getMinBlockZ(),r.lot.getMaxBlockX(),r.entry.getY(),r.lot.getMaxBlockZ())){
            if(!l.hasChunkAt(q))continue;
            var state=l.getBlockState(q);
            if(!state.is(Blocks.IRON_DOOR)||state.getValue(DoorBlock.HALF)!=DoubleBlockHalf.LOWER)continue;
            var cell=new CivicCell.Cell(q.immutable(),state.getValue(DoorBlock.FACING),true);
            if(CivicCell.valid(l,cell))found.add(cell);
        }
        return found.size()>=2&&connected(l,r,found)?List.copyOf(found):List.of();
    }
    static List<CivicCell.Cell> fit(ServerLevel l,Room r){
        var picked=new ArrayList<CivicCell.Cell>();
        var undo=new LinkedHashMap<BlockPos,BlockState>();
        var candidates=BlockPos.betweenClosedStream(r.lot.getMinBlockX()+2,r.entry.getY(),r.lot.getMinBlockZ()+2,
              r.lot.getMaxBlockX()-2,r.entry.getY(),r.lot.getMaxBlockZ()-2).map(BlockPos::immutable)
            .sorted(Comparator.<BlockPos>comparingDouble(p->p.distSqr(r.entry)).reversed()).toList();
        var front=l.getBlockState(r.entry).getValue(DoorBlock.FACING);
        var facings=List.of(front,front.getClockWise(),front.getCounterClockWise(),front.getOpposite());
        for(var point:candidates){
            if(picked.size()>=3)break;
            for(var f:facings){
                var cell=new CivicCell.Cell(point,f,true);
                if(cell.outside().distSqr(r.entry)<9||picked.stream().anyMatch(c->c.inside().distSqr(cell.inside())<9))continue;
                var edits=changes(l,cell,r.lot);if(edits.isEmpty())continue;
                var local=new LinkedHashMap<BlockPos,BlockState>();
                edits.forEach((p,s)->local.put(p,l.getBlockState(p)));
                edits.forEach((p,s)->{if(!s.is(Blocks.IRON_DOOR))l.setBlock(p,s,Block.UPDATE_CLIENTS|Block.UPDATE_KNOWN_SHAPE);});
                edits.forEach((p,s)->{if(s.is(Blocks.IRON_DOOR))l.setBlock(p,s,Block.UPDATE_CLIENTS|Block.UPDATE_KNOWN_SHAPE);});
                var prospective=new ArrayList<>(picked);prospective.add(cell);
                if(!CivicCell.valid(l,cell)||!connected(l,r,prospective)){local.forEach((p,s)->l.setBlock(p,s,Block.UPDATE_ALL));continue;}
                local.forEach(undo::putIfAbsent);picked.add(cell);break;
            }
        }
        if(picked.size()<2||!connected(l,r,picked)){
            System.out.println("GODONE_JUSTICE_FIT_REJECT "+r+" bays="+picked);
            undo.forEach((p,s)->l.setBlock(p,s,Block.UPDATE_ALL));return List.of();}

        return List.copyOf(picked);
    }
    static boolean connected(ServerLevel l,Room r,List<CivicCell.Cell> picked){
        var face=l.getBlockState(r.entry).getValue(DoorBlock.FACING);
        var mouth=r.entry.relative(face.getOpposite());
        var visited=new HashSet<BlockPos>();var queue=new ArrayDeque<BlockPos>();
        queue.add(mouth);visited.add(mouth);
        while(!queue.isEmpty()&&visited.size()<225){
            var pos=queue.removeFirst();
            for(var d:Direction.Plane.HORIZONTAL){
                var q=pos.relative(d);if(!new ChunkPos(q).equals(r.lot)||!CityPatrols.walkable(l,q)||!visited.add(q))continue;
                queue.add(q);
            }
        }
        return picked.stream().allMatch(c->visited.contains(c.outside()));
    }
    static dev.realwalkers.worldgen.CityFirstGenerator.PrecinctPins generated(ServerLevel l,String town){
        if(!(l.getChunkSource().getGenerator() instanceof dev.realwalkers.worldgen.CityFirstGenerator g))return null;
        return g.precinct(l.getSeed(),town).orElse(null);
    }
    private static Site commissionGenerated(ServerLevel l,String town,
                    dev.realwalkers.worldgen.CityFirstGenerator.PrecinctPins pins){
        var desk=pins.office().relative(pins.outward().getOpposite(),3);
        if(!l.hasChunkAt(pins.office())||!l.hasChunkAt(pins.prison())||!l.hasChunkAt(pins.report())||
           !l.hasChunkAt(pins.notices())||!CityPatrols.walkable(l,desk)||
           !l.getBlockState(pins.office()).is(Blocks.SPRUCE_DOOR)||
           !l.getBlockState(pins.prison()).is(Blocks.SPRUCE_DOOR)||
           !l.getBlockState(pins.report()).is(Blocks.LECTERN)||!l.getBlockState(pins.notices()).is(Blocks.LECTERN))return null;
        var cells=new ArrayList<CivicCell.Cell>(pins.cells().size());
        for(var at:pins.cells()){
            if(!l.hasChunkAt(at))return null;
            var state=l.getBlockState(at);
            if(!state.is(Blocks.IRON_DOOR)||state.getValue(DoorBlock.HALF)!=DoubleBlockHalf.LOWER)return null;
            cells.add(new CivicCell.Cell(at,state.getValue(DoorBlock.FACING),true));
        }
        if(cells.size()<2||cells.stream().anyMatch(c->!CivicCell.valid(l,c)))return null;
        var view=Vec3.atBottomCenterOf(desk);
        var officer=Walkers.TYPE.get().create(l);
        if(officer==null)return null;
        officer.moveTo(view.x,view.y,view.z,0,0);
        if(!l.noCollision(officer,officer.getBoundingBox())||
           !l.getEntities((Entity)null,officer.getBoundingBox(),x->x instanceof Walker).isEmpty())return null;
        officer.setPersistenceRequired();officer.assignSocial(town,"reserved");
        officer.getPersistentData().putString(OFFICER,town);officer.setCustomName(Component.literal("警务所 · 值勤警员"));
        NpcUniforms.forEscort(officer);GuardKit.issue(officer);
        if(!l.addFreshEntity(officer))return null;
        var s=new Site(pins.office(),pins.prison(),officer.getUUID(),List.copyOf(cells));var d=get(l);
        d.sites.put(town,s);d.setDirty();
        CivicCell.get(l).cells.put(town,cells.getFirst());CivicCell.get(l).setDirty();
        sign(l,pins.office(),"警 务 所","报案与签发");
        sign(l,pins.prison(),"城 市 监 狱","地面羁押区");
        System.out.println("GODONE_GENERATED_PRECINCT town="+town+" bays="+cells.size()+" officer="+officer.getUUID());
        return s;
    }
    static Site commission(ServerLevel l,String town,BlockPos near){
        var d=get(l);var old=d.sites.get(town);if(old!=null)return old;
        var generated=generated(l,town);
        if(generated!=null)return commissionGenerated(l,town,generated);
        var ward=CapitalWard.active(l);int y=ward==null?near.getY():ward.core();
        var origin=new ChunkPos(near);Room jail=null,bureau=null;
        for(int dz=-1;dz<=1;dz++)for(int dx=-1;dx<=1;dx++){
            var q=new ChunkPos(origin.x+dx,origin.z+dz);var r=room(l,q,y,town);
            if(r==null||r.bars<6||r.lecterns<1)r=room(l,q,y+1,town);
            if(r==null||r.bars<6||r.lecterns<1)continue;
            for(var facing:Direction.Plane.HORIZONTAL){
                var b=room(l,new ChunkPos(q.x+facing.getStepX(),q.z+facing.getStepZ()),r.entry.getY(),town);
                if(b!=null&&b.work>0&&b.grind>0&&b.drawers>=3){jail=r;bureau=b;break;}
            }
            if(jail!=null)break;
        }
        if(jail==null||bureau==null)return null;
        var desk=bureau.entry.relative(l.getBlockState(bureau.entry).getValue(DoorBlock.FACING).getOpposite());
        if(!CityPatrols.walkable(l,desk))return null;

        var existing=l.getEntitiesOfClass(Walker.class,new AABB(desk).inflate(33,3,33),
            w->w.isAlive()&&town.equals(w.getPersistentData().getString(OFFICER))
               ).stream().findFirst().orElse(null);
        var officer=existing==null?Walkers.TYPE.get().create(l):existing;
        if(officer==null)return null;
        if(existing==null){
            var view=Vec3.atBottomCenterOf(desk);officer.moveTo(view.x,view.y,view.z,0,0);
            if(!l.noCollision(officer,officer.getBoundingBox())
               ||!l.getEntities((Entity)null,officer.getBoundingBox(),x->x instanceof Walker).isEmpty())return null;
        }
        var bays=existingBays(l,jail);
        if(bays.isEmpty())bays=fit(l,jail);
        if(bays.size()<2)return null;
        if(existing==null){
            officer.setPersistenceRequired();officer.assignSocial(town,"reserved");
            officer.getPersistentData().putString(OFFICER,town);officer.setCustomName(Component.literal("侦查局 · 警员"));
            NpcUniforms.forEscort(officer);GuardKit.issue(officer);
            if(!l.addFreshEntity(officer))return null;
        }
        var out=new Site(bureau.entry,jail.entry,officer.getUUID(),bays);d.sites.put(town,out);d.setDirty();
        CivicCell.get(l).cells.put(town,bays.getFirst());CivicCell.get(l).setDirty();
        sign(l,bureau.entry,"侦 查 局","报案与勘验");
        sign(l,jail.entry,"城 市 监 狱",bays.size()+" 间拘押室");
        return out;
    }
    static void sign(ServerLevel l,BlockPos door,String heading,String subtitle){
        var state=l.getBlockState(door);if(!(state.getBlock() instanceof DoorBlock))return;
        var f=state.getValue(DoorBlock.FACING);var bracket=door.relative(f.getClockWise()).above();
        var sign=bracket.relative(f);
        if(!l.isEmptyBlock(sign)||!barrier(l,bracket))return;
        l.setBlock(sign,Blocks.SPRUCE_WALL_SIGN.defaultBlockState().setValue(WallSignBlock.FACING,f),Block.UPDATE_ALL);
        if(l.getBlockEntity(sign) instanceof SignBlockEntity b){
            b.setText(b.getFrontText().setMessage(0,Component.literal(heading)).setMessage(1,Component.literal(subtitle)),true);
            b.setWaxed(true);b.setChanged();l.sendBlockUpdated(sign,l.getBlockState(sign),l.getBlockState(sign),Block.UPDATE_CLIENTS);
        }
    }
    static void autoSetup(ServerLevel l,int tick){
        if(tick%100!=0||l.players().isEmpty())return;
        var p=l.players().get(Math.floorMod(tick/100,l.players().size()));
        var town=WantedWarrants.location(l,p.blockPosition());var d=get(l);long now=l.getGameTime();
        if(town.isEmpty()||d.sites.containsKey(town)||now<d.surveys.getOrDefault(town,0L))return;
        d.surveys.put(town,now+180);
        var commissioned=commission(l,town,p.blockPosition());
        if(commissioned!=null)System.out.println("GODONE_DISTRICT_AUTOMATIC town="+town+" bays="+commissioned.bays.size());
    }
    static void tick(ServerLevel l,CitySafety safety){
        var d=get(l);long now=l.getGameTime();
        for(var entry:d.sites.entrySet()){
            var s=entry.getValue();var town=entry.getKey();
            if(!(l.getEntity(s.officer) instanceof Walker officer)||!officer.isAlive()||CivicCell.busy(l,officer)
               ||!CityPatrols.audience(l,officer))continue;
            if(now<d.cooldown.getOrDefault(s.officer,0L))continue;
            d.cooldown.put(s.officer,now+20);
            var c=safety.cases.values().stream().filter(v->v.stage()==CitySafety.Stage.REPORTED&&v.town().equals(town)
                     &&v.scene().distSqr(s.office)<64*64).findFirst().orElse(null);
            if(c==null)continue;
            var a=l.getEntity(c.suspect());
            if(!(a instanceof net.minecraft.world.entity.LivingEntity suspect)||!suspect.isAlive()||!CitySafety.same(l,town,suspect))continue;
            if(officer.hasLineOfSight(suspect))officer.getLookControl().setLookAt(suspect,35,25);
            if(CitySafety.attend(l,town,officer,suspect))continue;
            var stop=CityPatrols.stopNear(l,officer.hasLineOfSight(suspect)?suspect.blockPosition():c.scene(),town,0);
            if(stop==null)continue;
            var op=officer.blockPosition();
            if(l.getBlockState(s.office).getBlock() instanceof DoorBlock opening&&op.distSqr(s.office)<20)
                opening.setOpen(officer,l,l.getBlockState(s.office),s.office,true);
            CivicCell.route(l,town,officer,stop,.87);
        }
    }
    @SubscribeEvent public static void commands(RegisterCommandsEvent e){
        e.getDispatcher().register(Commands.literal("godone_justice_office").requires(s->s.hasPermission(2)).executes(c->{
            var p=c.getSource().getPlayerOrException();var l=p.serverLevel();var town=WantedWarrants.location(l,p.blockPosition());
            var site=town.isEmpty()?null:commission(l,town,p.blockPosition());
            if(site==null){c.getSource().sendFailure(Component.literal("附近没有相邻、可通行的侦查局和预留监狱，未动住宅。"));return 0;}
            c.getSource().sendSuccess(()->Component.literal("侦查局与相邻监狱已登记： "+site.bays.size()+" 间牢房。"),true);return 1;
        }));
    }
    static JusticePrecinct load(CompoundTag n,HolderLookup.Provider ignored){
        var out=new JusticePrecinct();
        for(var raw:n.getList("Sites",Tag.TAG_COMPOUND)){
            var t=(CompoundTag)raw;var name=t.getString("Town");if(!TownReputation.validTown(name)||!t.hasUUID("Officer"))continue;
            var bays=new ArrayList<CivicCell.Cell>();
            for(var v:t.getList("Bays",Tag.TAG_COMPOUND)){
                var x=(CompoundTag)v;var f=Direction.byName(x.getString("Face"));
                if(f!=null&&f.getAxis().isHorizontal())bays.add(new CivicCell.Cell(BlockPos.of(x.getLong("Door")),f,true));
            }
            if(bays.size()>=2)out.sites.put(name,new Site(BlockPos.of(t.getLong("Office")),BlockPos.of(t.getLong("Prison")),t.getUUID("Officer"),List.copyOf(bays)));
        }
        return out;
    }
    @Override public CompoundTag save(CompoundTag tag,HolderLookup.Provider ignored){
        var list=new ListTag();sites.forEach((town,site)->{
            var row=new CompoundTag();row.putString("Town",town);row.putLong("Office",site.office.asLong());row.putLong("Prison",site.prison.asLong());row.putUUID("Officer",site.officer);
            var bays=new ListTag();for(var c:site.bays){var b=new CompoundTag();b.putLong("Door",c.door().asLong());b.putString("Face",c.front().getName());bays.add(b);}
            row.put("Bays",bays);list.add(row);
        });tag.put("Sites",list);return tag;
    }
}
