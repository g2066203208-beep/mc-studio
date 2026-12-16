package dev.realwalkers.territory;

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityTeleportEvent;
import net.neoforged.neoforge.event.entity.living.MobSpawnEvent;

/** The village capital uses a finite volume, not a world-height chunk column. */
@EventBusSubscriber(modid="realwalkers")
public final class CapitalWard {
    public static final String ID="realm_001";
    private record Snapshot(MinecraftServer server,Volume volume) {}
    private static volatile Snapshot live;
    private CapitalWard(){}

    public static boolean villageCapital(MinecraftServer server,TerritoryHundredPlan.Claim claim){
        return server!=null&&ID.equals(claim.id())&&"Godone 超平坦".equals(server.getWorldData().getLevelName());
    }
    public record Volume(double x0,double x1,double z0,double z1,int core,int bottom,int top){
        public boolean contains(double x,double y,double z){
            return x>=x0&&x<x1&&z>=z0&&z<z1&&y>=bottom&&y<top;
        }
        public double entry(Vec3 p,Vec3 delta){
            if(contains(p.x,p.y,p.z))return Double.POSITIVE_INFINITY;
            double[] interval={0,1};
            return slab(interval,p.x,delta.x,x0,x1)&&slab(interval,p.y,delta.y,bottom,top)&&
                slab(interval,p.z,delta.z,z0,z1)?interval[0]:Double.POSITIVE_INFINITY;
        }
        private static boolean slab(double[] interval,double p,double d,double lo,double hi){
            if(d==0)return p>=lo&&p<hi;
            double a=(lo-p)/d,b=(hi-p)/d;
            interval[0]=Math.max(interval[0],Math.min(a,b));
            interval[1]=Math.min(interval[1],Math.max(a,b));
            return interval[0]<=interval[1];
        }
    }
    /** Size baseline comes from floor area; a registered construction plan can enlarge it. */
    public static Volume calculate(TerritoryHundredPlan.Claim c,int core,int buildLow,int buildHigh,
                                   int worldMin,int worldTop){
        if(buildLow>core||buildHigh<core)throw new IllegalArgumentException("construction elevation range");
        double citySpan=16*Math.sqrt(c.size());
        int depth=(int)Math.ceil(citySpan*.21),height=(int)Math.ceil(citySpan*.42);
        int reserveAbove=Math.max(32,(worldTop-worldMin)/8);
        int reserveBelow=Math.max(16,(worldTop-worldMin)/12);
        int low=Math.max(worldMin+reserveBelow,Math.min(core-depth,buildLow-8));
        int high=Math.min(worldTop-reserveAbove,Math.max(core+height,buildHigh+8));
        if(low>buildLow||high<=buildHigh)throw new IllegalArgumentException("planned buildings intrude into reserved sky or deep strata");
        return new Volume(c.minX()*16.0,(c.maxX()+1)*16.0,c.minZ()*16.0,(c.maxZ()+1)*16.0,core,low,high);
    }
    public static Volume visible(MinecraftServer s){
        var view=live;return view!=null&&view.server()==s?view.volume():null;
    }
    public static Volume active(ServerLevel l){
        if(!l.dimension().equals(Level.OVERWORLD)||!"Godone 超平坦".equals(l.getServer().getWorldData().getLevelName()))return null;
        var result=visible(l.getServer());if(result!=null)return result;
        var claims=TerritoryHundredRuntime.claims(l.getServer());
        if(claims.isEmpty()||!ID.equals(claims.getFirst().id()))return null;
        var c=claims.getFirst();
        var gen=l.getChunkSource().getGenerator();
        int core=gen.getBaseHeight(c.centerX(),c.centerZ(),net.minecraft.world.level.levelgen.Heightmap.Types.WORLD_SURFACE_WG,
                                 l,l.getChunkSource().randomState());
        var data=l.getDataStorage().computeIfAbsent(PlanData.FACTORY,"godone_capital_vertical_plan");
        int low=data.configured?Math.min(core,data.low):core,high=data.configured?Math.max(core,data.high):core;
        result=calculate(c,core,low,high,l.getMinBuildHeight(),l.getMaxBuildHeight());
        live=new Snapshot(l.getServer(),result);return result;
    }
    /** Later city construction registers its true planned floor and roof; update only on success. */
    public static Volume reserveConstruction(ServerLevel l,int low,int high){
        if(low>high)throw new IllegalArgumentException("inverted construction range");
        var now=active(l);if(now==null)throw new IllegalStateException("no active village capital");
        var c=TerritoryHundredRuntime.claims(l.getServer()).getFirst();
        var data=l.getDataStorage().computeIfAbsent(PlanData.FACTORY,"godone_capital_vertical_plan");
        int min=Math.min(now.core(),data.configured?Math.min(low,data.low):low);
        int max=Math.max(now.core(),data.configured?Math.max(high,data.high):high);
        var result=calculate(c,now.core(),min,max,l.getMinBuildHeight(),l.getMaxBuildHeight());
        data.low=min;data.high=max;data.configured=true;data.setDirty();
        live=new Snapshot(l.getServer(),result);return result;
    }
    private static final class PlanData extends net.minecraft.world.level.saveddata.SavedData {
        static final Factory<PlanData> FACTORY=new Factory<>(PlanData::new,PlanData::load,null);
        int low,high;boolean configured;
        static PlanData load(net.minecraft.nbt.CompoundTag n,net.minecraft.core.HolderLookup.Provider provider){
            var d=new PlanData();d.low=n.getInt("MinBuild");d.high=n.getInt("MaxBuild");
            d.configured=n.contains("MinBuild")&&n.contains("MaxBuild");return d;
        }
        @Override public net.minecraft.nbt.CompoundTag save(net.minecraft.nbt.CompoundTag n,net.minecraft.core.HolderLookup.Provider p){
            if(configured){n.putInt("MinBuild",low);n.putInt("MaxBuild",high);}return n;
        }
    }
    @SubscribeEvent public static void update(net.neoforged.neoforge.event.tick.ServerTickEvent.Post e){
        if(visible(e.getServer())==null&&e.getServer().getTickCount()%20==0)active(e.getServer().overworld());
    }
    @SubscribeEvent public static void stop(net.neoforged.neoforge.event.server.ServerStoppingEvent e){
        if(visible(e.getServer())!=null)live=null;
    }
    private static boolean monster(Entity e){
        return e instanceof Mob&&e.getType().getCategory()==MobCategory.MONSTER;
    }
    static boolean eligible(Entity e){
        return monster(e)||e instanceof Projectile p&&monster(p.getOwner());
    }
    static Vec3 clip(Entity e,Vec3 m){
        if(!eligible(e)||!(e.level() instanceof ServerLevel l)||m.lengthSqr()<1e-12)return m;
        var ward=active(l);if(ward==null)return m;
        var from=new Vec3(e.getX(),e.getY()+e.getBbHeight()*.5,e.getZ());
        double hit=ward.entry(from,m);
        return hit<=1?m.scale(Math.max(0,hit-.002/Math.max(.002,m.length()))):m;
    }
    @SubscribeEvent(priority=EventPriority.LOWEST)
    public static void spawn(MobSpawnEvent.SpawnPlacementCheck e){
        if(e.getEntityType().getCategory()!=MobCategory.MONSTER||!(e.getLevel().getLevel() instanceof ServerLevel l))return;
        var ward=active(l);var pos=e.getPos();
        if(ward!=null&&ward.contains(pos.getX()+.5,pos.getY()+.5,pos.getZ()+.5))
            e.setResult(MobSpawnEvent.SpawnPlacementCheck.Result.FAIL);
    }
    @SubscribeEvent(priority=EventPriority.LOWEST)
    public static void spawnPosition(MobSpawnEvent.PositionCheck e){
        var mob=e.getEntity();
        if(!monster(mob)||!(mob.level() instanceof ServerLevel l))return;
        var ward=active(l);
        if(ward!=null&&ward.contains(mob.getX(),mob.getY()+mob.getBbHeight()*.5,mob.getZ()))
            e.setResult(MobSpawnEvent.PositionCheck.Result.FAIL);
    }
    @SubscribeEvent public static void teleport(EntityTeleportEvent e){
        var actor=e.getEntity();
        if(!monster(actor)||!(actor.level() instanceof ServerLevel l))return;
        var ward=active(l);double center=actor.getBbHeight()*.5;
        if(ward!=null&&!ward.contains(actor.getX(),actor.getY()+center,actor.getZ())&&
            ward.contains(e.getTargetX(),e.getTargetY()+center,e.getTargetZ()))e.setCanceled(true);
    }
}
