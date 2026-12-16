package dev.realwalkers;

import dev.realwalkers.camp.PrayerPerimeter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;
import java.util.HashSet;
import java.util.Set;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.EntityType;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.NeutralMob;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.event.entity.living.MobSpawnEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityTeleportEvent;
import net.neoforged.neoforge.event.entity.living.LivingChangeTargetEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.level.ExplosionEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;

/** Temporary NPC prayer wards. Coordinates are immutable until the camp disbands. */
@EventBusSubscriber(modid="realwalkers")
public final class RoadPrayerWard {
    public record Wall(PrayerPerimeter.Edge edge,double floorY,int rgb,ResourceLocation material) {}
    static final double CAMP_HALF_SIZE=3.5;
    private record Footprint(UUID household,ResourceLocation deity,PrayerPerimeter.Prayer area,double y,
                             double centerY,int color,ResourceLocation material) {
        boolean covers(double x,double height,double z){
            return Math.abs(height-centerY)<=CAMP_HALF_SIZE&&area.covers(x,z);
        }
    }
    private record VisibleLayer(ResourceLocation deity,UUID household,int groundY) {}
    private record Snapshot(MinecraftServer server,ResourceLocation dimension,List<Wall> walls) {}
    private static final Map<ServerLevel,Map<UUID,Footprint>> BY_LEVEL=new WeakHashMap<>();
    private static volatile List<Snapshot> snapshots=List.of();
    private record Petition(UUID household,long expires,Display.TextDisplay bubble,List<PixelDialogue.Choice> choices,Vec3 right) {
        void discard(){if(bubble!=null)bubble.discard();choices.forEach(PixelDialogue.Choice::discard);}
        void follow(Entity person){
            var base=person.position().add(0,person.getBbHeight()+.50,0);
            if(bubble!=null)bubble.setPos(base.x,base.y+.37,base.z);
            for(var choice:choices)choice.place(base.add(right.scale(choice.allow()?-.57:.57)));
        }
    }
    private static final class Gate {
        final Map<UUID,Petition> waiting=new HashMap<>();
        final Map<UUID,Set<UUID>> admitted=new HashMap<>();
        final Map<UUID,Long> denied=new HashMap<>();
    }
    private static final Map<ServerLevel,Gate> GATES=new WeakHashMap<>();
    private RoadPrayerWard() {}

    static boolean start(ServerLevel level,Walker npc) {
        String name=npc.getPersistentData().getString("GodoneDeity");
        ResourceLocation deity=name.isBlank()?null:ResourceLocation.tryParse(name);
        if(deity==null || level!=level.getServer().overworld())return false;
        Map<UUID,Footprint> sites=BY_LEVEL.computeIfAbsent(level,key->new HashMap<>());
        if(sites.containsKey(npc.getUUID()))return true;
        if(sites.size()>=32)return false;
        var color=DyeColor.byName(ConcreteTerritories.color(npc.social.faction),DyeColor.WHITE);
        var sprite=dev.realwalkers.territory.TerritoryHundredRuntime.claims(level.getServer()).stream()
            .filter(c->c.id().equals(npc.social.faction)).findFirst()
            .map(c->dev.realwalkers.territory.TerritoryNativeItems.sprite(c.banner())).orElse(null);
        sites.put(npc.getUUID(),new Footprint(FactionNightCamp.wardHousehold(npc),deity,new PrayerPerimeter.Prayer(npc.getX(),npc.getZ(),CAMP_HALF_SIZE),
            npc.getY(),entityCenterY(npc),color.getTextureDiffuseColor(),sprite));
        publish();return true;
    }
    static void stop(Walker npc) {
        if(!(npc.level() instanceof ServerLevel level))return;
        var sites=BY_LEVEL.get(level);
        if(sites!=null && sites.remove(npc.getUUID())!=null){
            if(sites.isEmpty())BY_LEVEL.remove(level);
            publish();
        }
    }
    @SubscribeEvent public static void stopServer(ServerStoppingEvent event) {
        BY_LEVEL.keySet().removeIf(l->l.getServer()==event.getServer());
        GATES.entrySet().removeIf(row->{
            if(row.getKey().getServer()!=event.getServer())return false;
            row.getValue().waiting.values().forEach(Petition::discard);
            return true;
        });publish();
    }
    private static void publish() {
        var result=new ArrayList<Snapshot>();
        BY_LEVEL.forEach((level,sites)->{
            var clans=new HashMap<VisibleLayer,List<Footprint>>();
            sites.forEach((id,f)->clans.computeIfAbsent(new VisibleLayer(f.deity(),f.household(),(int)Math.floor(f.y())),key->new ArrayList<>()).add(f));
            var walls=new ArrayList<Wall>();
            for(var group:clans.values()) {
                for(var edge:PrayerPerimeter.outline(group.stream().map(Footprint::area).toList())){
                    double x=(edge.x0()+edge.x1())*.5,z=(edge.z0()+edge.z1())*.5;
                    var closest=group.stream().min(java.util.Comparator.<Footprint>comparingDouble(f->
                        Math.pow(x-f.area().x(),2)+Math.pow(z-f.area().z(),2))
                        .thenComparingDouble(f->f.area().x()).thenComparingDouble(f->f.area().z())).orElseThrow();
                    walls.add(new Wall(edge,closest.y(),closest.material()==null?closest.color():0xffffff,closest.material()));
                }
            }
            result.add(new Snapshot(level.getServer(),level.dimension().location(),List.copyOf(walls)));
        });
        snapshots=List.copyOf(result);
    }
    /** Integrated client render bridge only; dedicated-server packet transport remains separate. */
    public static List<Wall> walls(MinecraftServer server,ResourceLocation dimension) {
        if(server==null)return List.of();
        for(var s:snapshots)if(s.server()==server&&s.dimension().equals(dimension))return s.walls();
        return List.of();
    }
    private static boolean covered(ServerLevel l,double x,double y,double z){
        var sites=BY_LEVEL.get(l);
        if(sites==null)return false;
        for(var f:sites.values()){
            if(f.covers(x,y,z))return true;
        }
        return false;
    }
    static boolean protects(Entity e) { return covered(e); }
    static boolean protectsGround(ServerLevel level,BlockPos point){
        return covered(level,point.getX()+.5,point.getY()+.5,point.getZ()+.5);
    }
    private static boolean covered(Entity e) {
        return e!=null && e.level() instanceof ServerLevel l && covered(l,e.getX(),entityCenterY(e),e.getZ());
    }
    private static double entityCenterY(Entity e){return e.getY()+e.getBbHeight()*.5;}
    private static boolean hostile(Entity e) {
        return e instanceof Mob && e.getType().getCategory()==MobCategory.MONSTER;
    }
    private static boolean hostileTravel(Entity e) {
        return hostile(e) || e instanceof Projectile p && hostile(p.getOwner());
    }
    public static Vec3 clip(Entity e, Vec3 move) {
        if(!(e.level() instanceof ServerLevel l)||move.lengthSqr()<1e-12)return move;
        boolean monster=hostileTravel(e), visitor=e instanceof Walker||e instanceof ServerPlayer p&&!p.isSpectator();
        if(!monster&&!visitor)return move;
        var sites=BY_LEVEL.get(l);
        if(sites==null||monster&&covered(e))return move;
        var gate=visitor?GATES.computeIfAbsent(l,key->new Gate()):null;
        double entry=1;
        var from=new Vec3(e.getX(),entityCenterY(e),e.getZ());
        for(var f:sites.values()){
            var a=f.area();
            if(visitor&&(e instanceof Walker w&&FactionNightCamp.wardHousehold(w).equals(f.household())||
                    gate.admitted.getOrDefault(f.household(),Set.of()).contains(e.getUUID())||
                    coveredBy(sites,f.household(),from.x,from.y,from.z)))continue;
            double hit=wardEntry(from,move,a.x(),f.centerY(),a.z());
            if(hit<=entry){
                entry=Math.max(0,hit-.002/Math.max(.002,move.length()));
            }
        }
        return entry<1?move.scale(entry):move;
    }
    static double wardEntry(Vec3 from,Vec3 move,double x,double y,double z){
        double[] ax=axis(from.x,move.x,x-CAMP_HALF_SIZE,x+CAMP_HALF_SIZE);
        double[] ay=axis(from.y,move.y,y-CAMP_HALF_SIZE,y+CAMP_HALF_SIZE);
        double[] az=axis(from.z,move.z,z-CAMP_HALF_SIZE,z+CAMP_HALF_SIZE);
        double start=Math.max(0,Math.max(ay[0],Math.max(ax[0],az[0])));
        double end=Math.min(1,Math.min(ay[1],Math.min(ax[1],az[1])));
        return start<=end?start:Double.POSITIVE_INFINITY;
    }
    private static boolean coveredBy(Map<UUID,Footprint> sites,UUID household,double x,double y,double z){
        for(var f:sites.values())if(f.household().equals(household)){
            if(f.covers(x,y,z))return true;
        }
        return false;
    }
    private static boolean ask(ServerLevel l,Gate gate,Entity visitor,UUID household){
        var id=visitor.getUUID();long now=l.getGameTime();
        if(gate.waiting.containsKey(id)||gate.waiting.size()>=24||gate.denied.getOrDefault(id,0L)>now)return false;
        var point=visitor.position().add(0,visitor.getBbHeight()+.5,0);
        var plots=BY_LEVEL.getOrDefault(l,Map.of());
        var here=plots.values().stream().filter(p->p.household.equals(household))
            .min(java.util.Comparator.comparingDouble(p->Math.hypot(p.area.x()-visitor.getX(),p.area.z()-visitor.getZ())));
        Vec3 normal=here.map(p->new Vec3(p.area.x()-visitor.getX(),0,p.area.z()-visitor.getZ()).normalize()).orElse(new Vec3(0,0,1));
        if(normal.lengthSqr()<.01)normal=new Vec3(0,0,1);
        var right=new Vec3(-normal.z,0,normal.x);
        var bubble=PixelDialogue.make(l,"能让我进去避一晚吗？",0xfff0d2,point.add(0,.37,0));
        var petition=new Petition(household,now+420,bubble,PixelDialogue.controls(l,point,right),right);
        gate.waiting.put(id,petition);
        com.mojang.logging.LogUtils.getLogger().info("GODONE_WARD_KNOCK visitor={} bubble={}",visitor.getUUID(),bubble!=null);
        return true;
    }
    /** Explicit decisions only. Being the same faction does not grant passage. */
    public static boolean decideAdmission(Entity resident,Entity visitor,boolean permit){
        if(resident==visitor||!(resident.level() instanceof ServerLevel l)||visitor.level()!=l||
             !resident.isAlive()||!visitor.isAlive()||resident.isSpectator()||resident.distanceToSqr(visitor)>34)return false;
        var gate=GATES.get(l);var sites=BY_LEVEL.get(l);
        if(gate==null||sites==null)return false;
        var req=gate.waiting.get(visitor.getUUID());
        if(req==null||l.getGameTime()>req.expires()||!coveredBy(sites,req.household(),resident.getX(),entityCenterY(resident),resident.getZ()))return false;
        gate.waiting.remove(visitor.getUUID());
        req.discard();
        if(permit){
            var approved=gate.admitted.computeIfAbsent(req.household(),key->new HashSet<>());
            if(approved.size()>=24)return false;
            approved.add(visitor.getUUID());
        }else gate.denied.put(visitor.getUUID(),l.getGameTime()+140);
        return true;
    }
    private static boolean press(ServerPlayer player,Entity target){
        var level=player.serverLevel();
        var gate=GATES.get(level);
        if(gate==null||player.distanceToSqr(target)>25)return false;
        var eye=player.getEyePosition();var button=target.getBoundingBox().getCenter();
        var sight=level.clip(new net.minecraft.world.level.ClipContext(eye,button,
            net.minecraft.world.level.ClipContext.Block.COLLIDER,net.minecraft.world.level.ClipContext.Fluid.NONE,player));
        if(sight.getType()!=net.minecraft.world.phys.HitResult.Type.MISS)return false;
        for(var row:new ArrayList<>(gate.waiting.entrySet())){
            var visitor=level.getEntity(row.getKey());
            if(visitor==null)continue;
            for(var item:row.getValue().choices)if(item.hit()==target){
                boolean decided=decideAdmission(player,visitor,item.allow());
                if(decided)com.mojang.logging.LogUtils.getLogger().info("GODONE_WARD_BUBBLE_CLICK allow={} visitor={}",item.allow(),visitor.getUUID());
                return decided;
            }
        }
        return false;
    }
    @SubscribeEvent public static void choose(PlayerInteractEvent.EntityInteract event){
        if(event.getHand()==InteractionHand.MAIN_HAND&&event.getEntity() instanceof ServerPlayer p&&press(p,event.getTarget())){
            event.setCancellationResult(InteractionResult.SUCCESS);event.setCanceled(true);
        }
    }
    @SubscribeEvent public static void chooseAt(PlayerInteractEvent.EntityInteractSpecific event){
        if(event.getHand()==InteractionHand.MAIN_HAND&&event.getEntity() instanceof ServerPlayer p&&press(p,event.getTarget())){
            event.setCancellationResult(InteractionResult.SUCCESS);event.setCanceled(true);
        }
    }
    @SubscribeEvent public static void gates(ServerTickEvent.Post event){
        if(event.getServer().getTickCount()%5!=0)return;
        GATES.entrySet().removeIf(row->{
            var level=row.getKey();if(level.getServer()!=event.getServer())return false;
            var gate=row.getValue();var sites=BY_LEVEL.get(level);long now=level.getGameTime();
            var active=new HashSet<UUID>();if(sites!=null)sites.values().forEach(f->active.add(f.household()));
            gate.waiting.entrySet().removeIf(req->{
                var petition=req.getValue();var visitor=level.getEntity(req.getKey());
                boolean clear=visitor==null||!visitor.isAlive()||now>petition.expires()||!active.contains(petition.household());
                if(clear)petition.discard();
                else petition.follow(visitor);
                if(clear&&visitor!=null)gate.denied.put(req.getKey(),now+70);
                return clear;
            });
            gate.admitted.keySet().retainAll(active);
            gate.denied.values().removeIf(expiry->expiry<=now);
            return active.isEmpty()&&gate.waiting.isEmpty()&&gate.denied.isEmpty();
        });
    }
    private static double[] axis(double p,double d,double lo,double hi) {
        if(d==0)return p<lo||p>hi?new double[]{1,0}:new double[]{Double.NEGATIVE_INFINITY,Double.POSITIVE_INFINITY};
        double a=(lo-p)/d,b=(hi-p)/d;
        return new double[]{Math.min(a,b),Math.max(a,b)};
    }
    @SubscribeEvent(priority=EventPriority.LOWEST)
    public static void placement(MobSpawnEvent.SpawnPlacementCheck e){
        if(e.getEntityType().getCategory()==MobCategory.MONSTER&&e.getLevel().getLevel() instanceof ServerLevel l
            &&protectsGround(l,e.getPos()))e.setResult(MobSpawnEvent.SpawnPlacementCheck.Result.FAIL);
    }
    @SubscribeEvent(priority=EventPriority.LOWEST)
    public static void position(MobSpawnEvent.PositionCheck e){
        if(e.getLevel().getLevel() instanceof ServerLevel l&&hostile(e.getEntity())
            &&covered(e.getEntity()))
            e.setResult(MobSpawnEvent.PositionCheck.Result.FAIL);
    }
    @SubscribeEvent public static void target(LivingChangeTargetEvent event){
        if(hostile(event.getEntity())&&event.getNewAboutToBeSetTarget()!=null&&covered(event.getNewAboutToBeSetTarget()))
            event.setNewAboutToBeSetTarget(null);
    }
    /** Call only from a deliberate visitor task, not from movement or collision. */
    public static boolean requestEntry(Walker visitor,UUID wardOwner){
        if(!(visitor.level() instanceof ServerLevel level)||!visitor.isAlive()||
                visitor.isPassenger()||visitor.hasPose(net.minecraft.world.entity.Pose.SLEEPING))return false;
        var sites=BY_LEVEL.get(level);if(sites==null)return false;
        var f=sites.get(wardOwner);if(f==null||Math.abs(visitor.getY()-f.y())>1.25)return false;
        var a=f.area();
        double x=net.minecraft.util.Mth.clamp(visitor.getX(),a.x()-a.radiusX(),a.x()+a.radiusX());
        double z=net.minecraft.util.Mth.clamp(visitor.getZ(),a.z()-a.radiusZ(),a.z()+a.radiusZ());
        if(Math.hypot(x-visitor.getX(),z-visitor.getZ())>.95||!canRequest(level,sites,visitor,f))return false;
        if(!ask(level,GATES.computeIfAbsent(level,key->new Gate()),visitor,f.household()))return false;
        visitor.getLookControl().setLookAt(x,f.y()+.55,z);
        visitor.swing(InteractionHand.MAIN_HAND);
        return true;
    }

    private static boolean canRequest(ServerLevel l,Map<UUID,Footprint> sites,Entity visitor,Footprint site){
        var gate=GATES.get(l);
        return !visitor.isSpectator() &&
            !(visitor instanceof Walker w && site.household().equals(FactionNightCamp.wardHousehold(w))) &&
            (gate==null || !gate.admitted.getOrDefault(site.household(),Set.of()).contains(visitor.getUUID())) &&
            !coveredBy(sites,site.household(),visitor.getX(),entityCenterY(visitor),visitor.getZ());
    }

    static double rayWall(Vec3 eye,Vec3 dir,PrayerPerimeter.Edge edge,double floor){
        boolean fixedX=Math.abs(edge.x0()-edge.x1())<1e-7;
        double d=fixedX?dir.x:dir.z;
        if(Math.abs(d)<1e-7)return Double.POSITIVE_INFINITY;
        double t=((fixedX?edge.x0()-eye.x:edge.z0()-eye.z))/d;
        if(t<0||eye.y+dir.y*t<floor-.05||eye.y+dir.y*t>floor+1.05)return Double.POSITIVE_INFINITY;
        double along=fixedX?eye.z+dir.z*t:eye.x+dir.x*t;
        double u=fixedX?edge.z0():edge.x0(),v=fixedX?edge.z1():edge.x1();
        return along>=Math.min(u,v)-1e-7&&along<=Math.max(u,v)+1e-7?t:Double.POSITIVE_INFINITY;
    }

    static boolean requestClickedWard(ServerPlayer p){
        var l=p.serverLevel();var sites=BY_LEVEL.get(l);
        if(sites==null||p.isSpectator()||!p.isAlive())return false;
        var eye=p.getEyePosition();var dir=p.getLookAngle();
        double reach=Math.min(4.5,p.blockInteractionRange());
        var block=l.clip(new net.minecraft.world.level.ClipContext(eye,eye.add(dir.scale(reach)),
            net.minecraft.world.level.ClipContext.Block.OUTLINE,net.minecraft.world.level.ClipContext.Fluid.NONE,p));
        double limit=block.getLocation().distanceTo(eye)+.001;
        Footprint selected=null;
        for(var f:sites.values()){
            if(!canRequest(l,sites,p,f))continue;
            var a=f.area();double x=a.x()-a.radiusX(),xx=a.x()+a.radiusX(),z=a.z()-a.radiusZ(),zz=a.z()+a.radiusZ();
            for(var e:List.of(new PrayerPerimeter.Edge(x,z,x,zz),new PrayerPerimeter.Edge(xx,z,xx,zz),
                    new PrayerPerimeter.Edge(x,z,xx,z),new PrayerPerimeter.Edge(x,zz,xx,zz))){
                double t=rayWall(eye,dir,e,f.y());
                if(t<=reach && t<limit){limit=t;selected=f;}
            }
        }
        return selected!=null&&ask(l,GATES.computeIfAbsent(l,key->new Gate()),p,selected.household());
    }

    @SubscribeEvent public static void tick(EntityTickEvent.Post event){
        if(!(event.getEntity().level() instanceof ServerLevel l)||!BY_LEVEL.containsKey(l))return;
        if(event.getEntity() instanceof Mob m && hostile(m) && m.getTarget()!=null && covered(m.getTarget())){
            if(m instanceof NeutralMob neutral)neutral.stopBeingAngry();
            m.setTarget(null);
        }
        if(event.getEntity() instanceof NeutralMob neutral && event.getEntity() instanceof Mob mob && hostile(mob)
                && neutral.getPersistentAngerTarget()!=null
                && covered(l.getEntity(neutral.getPersistentAngerTarget())))neutral.stopBeingAngry();
        if(event.getEntity() instanceof Projectile p && hostile(p.getOwner()) && covered(p))p.discard();
    }
    @SubscribeEvent public static void teleport(EntityTeleportEvent event){
        Entity e=event.getEntity();
        if(e.level() instanceof ServerLevel l && hostile(e)&&!covered(e)&&covered(l,event.getTargetX(),event.getTargetY()+e.getBbHeight()*.5,event.getTargetZ()))event.setCanceled(true);
    }
    @SubscribeEvent public static void damage(LivingIncomingDamageEvent event){
        if(covered(event.getEntity())&&(hostile(event.getSource().getEntity())||hostileTravel(event.getSource().getDirectEntity())))
            event.setCanceled(true);
    }
    @SubscribeEvent public static void explosion(ExplosionEvent.Detonate event){
        if(event.getLevel() instanceof ServerLevel l&&hostile(event.getExplosion().getDirectSourceEntity())) {
            event.getAffectedEntities().removeIf(RoadPrayerWard::covered);
            event.getAffectedBlocks().removeIf(p->covered(l,p.getX()+.5,p.getY()+.5,p.getZ()+.5));
        }
    }
}
