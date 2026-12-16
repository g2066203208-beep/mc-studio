package dev.realwalkers;

import dev.realwalkers.camp.PrayerPerimeter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;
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
    private record Footprint(ResourceLocation deity,PrayerPerimeter.Prayer area,double y,int color,ResourceLocation material) {}
    private record Snapshot(MinecraftServer server,ResourceLocation dimension,List<Wall> walls) {}
    private static final Map<ServerLevel,Map<UUID,Footprint>> BY_LEVEL=new WeakHashMap<>();
    private static volatile List<Snapshot> snapshots=List.of();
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
        sites.put(npc.getUUID(),new Footprint(deity,new PrayerPerimeter.Prayer(npc.getX(),npc.getZ(),3.0),
            npc.getY(),color.getTextureDiffuseColor(),sprite));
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
        BY_LEVEL.keySet().removeIf(l->l.getServer()==event.getServer());publish();
    }
    private static void publish() {
        var result=new ArrayList<Snapshot>();
        BY_LEVEL.forEach((level,sites)->{
            var clans=new HashMap<ResourceLocation,List<Footprint>>();
            sites.forEach((id,f)->clans.computeIfAbsent(f.deity(),key->new ArrayList<>()).add(f));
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
    private static boolean covered(ServerLevel l,double x,double z){
        var sites=BY_LEVEL.get(l);
        if(sites==null)return false;
        for(var f:sites.values()){
            var a=f.area();
            if(Math.abs(x-a.x())<=a.radius()&&Math.abs(z-a.z())<=a.radius())return true;
        }
        return false;
    }
    static boolean protects(Entity e) { return covered(e); }
    static boolean protectsGround(ServerLevel level,BlockPos point){
        return covered(level,point.getX()+.5,point.getZ()+.5);
    }
    private static boolean covered(Entity e) {
        return e!=null && e.level() instanceof ServerLevel l && covered(l,e.getX(),e.getZ());
    }
    private static boolean hostile(Entity e) {
        return e instanceof Mob && e.getType().getCategory()==MobCategory.MONSTER;
    }
    private static boolean hostileTravel(Entity e) {
        return hostile(e) || e instanceof Projectile p && hostile(p.getOwner());
    }
    public static Vec3 clip(Entity e, Vec3 move) {
        if(!(e.level() instanceof ServerLevel l)||!hostileTravel(e))return move;
        var sites=BY_LEVEL.get(l);
        if(sites==null||covered(e))return move;
        double entry=1;
        for(var f:sites.values()){
            var a=f.area();
            double[] ax=axis(e.getX(),move.x,a.x()-a.radius(),a.x()+a.radius());
            double[] az=axis(e.getZ(),move.z,a.z()-a.radius(),a.z()+a.radius());
            double start=Math.max(0,Math.max(ax[0],az[0])),end=Math.min(1,Math.min(ax[1],az[1]));
            if(start<=end)entry=Math.min(entry,Math.max(0,start-.002/Math.max(.002,move.horizontalDistance())));
        }
        return entry<1?new Vec3(move.x*entry,move.y,move.z*entry):move;
    }
    private static double[] axis(double p,double d,double lo,double hi) {
        if(d==0)return p<lo||p>hi?new double[]{1,0}:new double[]{Double.NEGATIVE_INFINITY,Double.POSITIVE_INFINITY};
        double a=(lo-p)/d,b=(hi-p)/d;
        return new double[]{Math.min(a,b),Math.max(a,b)};
    }
    @SubscribeEvent public static void target(LivingChangeTargetEvent event){
        if(hostile(event.getEntity())&&event.getNewAboutToBeSetTarget()!=null&&covered(event.getNewAboutToBeSetTarget()))
            event.setNewAboutToBeSetTarget(null);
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
        if(e.level() instanceof ServerLevel l && hostile(e)&&!covered(e)&&covered(l,event.getTargetX(),event.getTargetZ()))event.setCanceled(true);
    }
    @SubscribeEvent public static void damage(LivingIncomingDamageEvent event){
        if(covered(event.getEntity())&&(hostile(event.getSource().getEntity())||hostileTravel(event.getSource().getDirectEntity())))
            event.setCanceled(true);
    }
    @SubscribeEvent public static void explosion(ExplosionEvent.Detonate event){
        if(event.getLevel() instanceof ServerLevel l&&hostile(event.getExplosion().getDirectSourceEntity())) {
            event.getAffectedEntities().removeIf(RoadPrayerWard::covered);
            event.getAffectedBlocks().removeIf(p->covered(l,p.getX()+.5,p.getZ()+.5));
        }
    }
}
